package xyz.ororigin.tianbot.gui;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import xyz.ororigin.tianbot.TianBotPlugin;
import xyz.ororigin.tianbot.api.event.BotQuitEvent;
import xyz.ororigin.tianbot.bot.Bot;
import xyz.ororigin.tianbot.bot.action.ActionState;
import xyz.ororigin.tianbot.bot.BotManager;
import xyz.ororigin.tianbot.command.TainBotAdminCommand;

/**
 * 假人背包 GUI：主人空手右键假人打开，直接编辑假人的盔甲 / 副手 / 快捷栏 / 主背包，
 * 并提供停止动作、持续攻击、持续放置、长按右键等快捷按钮。
 *
 * 布局（6 行 54 格）：
 *   0        返回详情
 *   1-4      头盔 / 胸甲 / 护腿 / 靴子
 *   5        每 12gt 攻击一次（纸=关闭，屏障=已启用）
 *   6        每 1gt 使用（放置）一次（纸=关闭，屏障=已启用）
 *   7        副手
 *   8        停止所有动作
 *   9-17     快捷栏 1-9 选择器（默认全是纸，点哪格切到哪格并变屏障，再点屏障取消回纸）
 *   18-26    假人快捷栏 1-9 的实际物品
 *   27-53    假人主背包 27 格
 *
 * <p>「长按右键」开关在假人管理面板的「动作面板」里。</p>
 */
public final class BotInventoryGui implements Listener {
   private static final int SIZE = 54;
   private static final int SLOT_BACK = 0;
   private static final int SLOT_HELMET = 1;
   private static final int SLOT_CHEST = 2;
   private static final int SLOT_LEGS = 3;
   private static final int SLOT_BOOTS = 4;
   private static final int SLOT_ATTACK = 5;
   private static final int SLOT_PLACE = 6;
   private static final int SLOT_OFFHAND = 7;
   private static final int SLOT_STOP = 8;
   private static final int SELECTOR_START = 9;
   private static final int HOTBAR_START = 18;
   private static final int MAIN_START = 27;

   private static NamespacedKey tagKey;
   private static boolean registered;

   private BotInventoryGui() {
   }

   public static void register(TianBotPlugin plugin) {
      if (registered) {
         return;
      }

      registered = true;
      tagKey = new NamespacedKey(plugin, "bot_gui_tag");
      Bukkit.getPluginManager().registerEvents(new BotInventoryGui(), plugin);
   }

   public static final class Holder implements InventoryHolder {
      private final String botName;
      private Inventory inventory;
      private int selectedSlot;

      Holder(String botName) {
         this.botName = botName;
      }

      @Override
      public Inventory getInventory() {
         return this.inventory;
      }
   }

   @EventHandler
   public void onInteract(PlayerInteractEntityEvent event) {
      if (event.getHand() != EquipmentSlot.HAND) {
         return;
      }

      Player viewer = event.getPlayer();
      ItemStack hand = viewer.getInventory().getItemInMainHand();
      if (hand != null && !hand.getType().isAir()) {
         return;
      }

      Bot bot = findBot(event.getRightClicked());
      if (bot == null || !bot.isSpawned() || bot.serverPlayer == null) {
         return;
      }

      UUID owner = TainBotAdminCommand.getOwnerOf(bot.name());
      event.setCancelled(true);
      if (owner == null || !owner.equals(viewer.getUniqueId())) {
         viewer.sendPlainMessage("假人 " + bot.name() + " 不是你召唤的，只有它的主人才能打开背包");
         return;
      }

      open(viewer, bot);
   }

   private static Bot findBot(Entity entity) {
      return entity == null ? null : BotManager.getBot(entity.getUniqueId()).orElse(null);
   }

   public static void open(Player viewer, Bot bot) {
      if (!bot.isSpawned() || botPlayer(bot) == null) {
         viewer.sendPlainMessage("假人尚未生成，无法打开背包");
         return;
      }

      Holder holder = new Holder(bot.name());
      Inventory gui = Bukkit.createInventory(holder, SIZE, bot.name());
      holder.inventory = gui;
      holder.selectedSlot = heldSlot(bot);
      render(gui, bot, holder.selectedSlot);
      viewer.openInventory(gui);
   }

   private static Player botPlayer(Bot bot) {
      try {
         return bot.serverPlayer == null ? null : (Player)bot.serverPlayer.getBukkitEntity();
      } catch (Throwable ignored) {
         return null;
      }
   }

   private static int heldSlot(Bot bot) {
      Player player = botPlayer(bot);
      if (player == null) {
         return 0;
      }

      try {
         int slot = player.getInventory().getHeldItemSlot();
         return slot >= 0 && slot <= 8 ? slot : 0;
      } catch (Throwable ignored) {
         return 0;
      }
   }

   private static void render(Inventory gui, Bot bot, int selected) {
      Player player = botPlayer(bot);
      if (player == null) {
         return;
      }

      PlayerInventory inv = player.getInventory();
      ItemStack[] storage = inv.getStorageContents();
      ItemStack[] armor = inv.getArmorContents();

      gui.setItem(SLOT_BACK, button("back", Material.ARROW, "返回详情", "回到假人详情面板"));
      gui.setItem(SLOT_STOP, button("stop", Material.REDSTONE_BLOCK, "停止所有动作", "点击让假人停下所有动作"));
      refreshToggles(gui, bot.name());

      gui.setItem(SLOT_HELMET, cloneOf(armor.length > 3 ? armor[3] : null));
      gui.setItem(SLOT_CHEST, cloneOf(armor.length > 2 ? armor[2] : null));
      gui.setItem(SLOT_LEGS, cloneOf(armor.length > 1 ? armor[1] : null));
      gui.setItem(SLOT_BOOTS, cloneOf(armor.length > 0 ? armor[0] : null));
      gui.setItem(SLOT_OFFHAND, cloneOf(inv.getItemInOffHand()));

      for (int i = 0; i < 9; i++) {
         gui.setItem(SELECTOR_START + i, selectorItem(i, selected));
         gui.setItem(HOTBAR_START + i, cloneOf(i < storage.length ? storage[i] : null));
      }

      for (int i = 0; i < 27; i++) {
         int storageSlot = 9 + i;
         gui.setItem(MAIN_START + i, cloneOf(storageSlot < storage.length ? storage[storageSlot] : null));
      }
   }

   private static ItemStack selectorItem(int index, int selected) {
      if (index == selected) {
         return button("select", Material.BARRIER, "第 " + (index + 1) + " 格（已选中）", "点击取消选中，变回纸");
      } else {
         return button("select", Material.PAPER, String.valueOf(index + 1), "点击切换到快捷栏 " + (index + 1));
      }
   }

   private static String toggleKind(int slot) {
      if (slot == SLOT_ATTACK) {
         return "attack";
      } else {
         return slot == SLOT_PLACE ? "place" : null;
      }
   }

   private static String toggleLabel(String kind) {
      switch (kind) {
         case "attack":
            return "每 12gt 攻击";
         case "place":
            return "每 1gt 放置";
         default:
            return "长按右键";
      }
   }

   private static int maskOf(String kind) {
      switch (kind) {
         case "attack":
            return ActionState.ATTACK;
         case "place":
            return ActionState.PLACE;
         default:
            return ActionState.RIGHT;
      }
   }

   /** 直接读假人当前真实动作状态，所以关掉界面再打开也能对上。 */
   private static boolean isActive(String botName, String kind) {
      return ActionState.has(botName, maskOf(kind));
   }

   private static ItemStack toggleButton(String kind, boolean active) {
      return active
         ? button(kind, Material.BARRIER, toggleLabel(kind) + "（已启用）", "点击关闭该动作")
         : button(kind, Material.PAPER, toggleLabel(kind) + "（未启用）", "点击开启该动作");
   }

   private static void refreshToggles(Inventory gui, String botName) {
      if (gui == null) {
         return;
      }

      gui.setItem(SLOT_ATTACK, toggleButton("attack", isActive(botName, "attack")));
      gui.setItem(SLOT_PLACE, toggleButton("place", isActive(botName, "place")));
   }

   private static void applyAction(Bot bot, String kind) {
      try {
         switch (kind) {
            case "attack":
               bot.attackInterval(12);
               break;
            case "place":
               bot.useInterval(1);
               break;
            case "right":
               bot.useContinuous();
               break;
            default:
               break;
         }
      } catch (Throwable ignored) {
      }
   }

   /** 切换一个动作开关，返回切换后是否处于启用状态。 */
   public static boolean toggleAction(Bot bot, String kind) {
      int mask = maskOf(kind);
      int current = ActionState.of(bot.name());
      boolean active = (current & mask) != 0;
      int next;

      if (active) {
         next = current & ~mask;
      } else {
         // 「放置」和「长按右键」底层都是 UseAction，同时开只会留下后开的那个，
         // 所以这里把另一个一并关掉，避免界面显示和实际行为不一致。
         next = (current & ~mask) & ~(ActionState.PLACE | ActionState.RIGHT);
         next |= mask;
      }

      ActionState.set(bot.name(), next);
      if (!active) {
         applyAction(bot, kind);
         return true;
      }

      final int target = next;
      bot.stopCurrentActions().whenComplete((unused, error) -> applyFlags(bot, target));
      return false;
   }

   private static void applyFlags(Bot bot, int flags) {
      if ((flags & ActionState.ATTACK) != 0) {
         applyAction(bot, "attack");
      }

      if ((flags & ActionState.PLACE) != 0) {
         applyAction(bot, "place");
      }

      if ((flags & ActionState.RIGHT) != 0) {
         applyAction(bot, "right");
      }
   }

   /** 动作是异步停/起，等几 tick 再按真实状态刷一遍，防止极端情况下显示和实际不同步。 */
   private static void refreshLater(Player viewer, Inventory gui, String botName) {
      if (gui == null) {
         return;
      }

      try {
         viewer.getScheduler().runDelayed(TianBotPlugin.instance, task -> {
            refreshToggles(gui, botName);
            viewer.updateInventory();
         }, null, 6L);
      } catch (Throwable ignored) {
      }
   }

   private static ItemStack button(String tag, Material material, String name, String lore) {
      ItemStack item = new ItemStack(material);
      ItemMeta meta = item.getItemMeta();
      if (meta != null) {
         meta.displayName(Component.text(name).decoration(TextDecoration.ITALIC, false));
         meta.lore(List.of(Component.text(lore).decoration(TextDecoration.ITALIC, false)));
         if (tagKey != null) {
            meta.getPersistentDataContainer().set(tagKey, PersistentDataType.STRING, tag);
         }

         item.setItemMeta(meta);
      }

      return item;
   }

   private static ItemStack cloneOf(ItemStack item) {
      if (item == null || item.getType().isAir()) {
         return null;
      }

      return item.clone();
   }

   private static boolean isGuiItem(ItemStack item) {
      if (item == null || item.getType().isAir() || tagKey == null) {
         return false;
      }

      ItemMeta meta = item.getItemMeta();
      return meta != null && meta.getPersistentDataContainer().has(tagKey, PersistentDataType.STRING);
   }

   private static String tagOf(ItemStack item) {
      if (item == null) {
         return null;
      }

      ItemMeta meta = item.getItemMeta();
      return meta == null ? null : (String)meta.getPersistentDataContainer().get(tagKey, PersistentDataType.STRING);
   }

   private static boolean editable(int slot) {
      if (slot >= SLOT_HELMET && slot <= SLOT_BOOTS) {
         return true;
      } else if (slot == SLOT_OFFHAND) {
         return true;
      } else {
         return slot >= HOTBAR_START && slot < SIZE;
      }
   }

   private static boolean isArmorFor(int slot, Material material) {
      if (material == null) {
         return false;
      }

      String name = material.name();
      switch (slot) {
         case SLOT_HELMET:
            return name.endsWith("_HELMET") || name.endsWith("_HEAD") || name.endsWith("_SKULL")
               || name.equals("CARVED_PUMPKIN");
         case SLOT_CHEST:
            return name.endsWith("_CHESTPLATE") || name.equals("ELYTRA");
         case SLOT_LEGS:
            return name.endsWith("_LEGGINGS");
         case SLOT_BOOTS:
            return name.endsWith("_BOOTS");
         default:
            return true;
      }
   }

   private static String armorLabel(int slot) {
      switch (slot) {
         case SLOT_HELMET:
            return "头盔";
         case SLOT_CHEST:
            return "胸甲";
         case SLOT_LEGS:
            return "护腿";
         case SLOT_BOOTS:
            return "靴子";
         default:
            return "盔甲";
      }
   }

   @EventHandler
   public void onClick(InventoryClickEvent event) {
      if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) {
         return;
      }

      if (!(event.getWhoClicked() instanceof Player viewer)) {
         return;
      }

      Bot bot = BotManager.getBot(holder.botName).orElse(null);
      if (bot == null || !bot.isSpawned()) {
         viewer.closeInventory();
         return;
      }

      int slot = event.getRawSlot();
      if (slot >= SIZE) {
         if (event.isShiftClick()) {
            event.setCancelled(true);
         }

         return;
      }

      if (slot < 0) {
         event.setCancelled(true);
         return;
      }

      if (event.isShiftClick() || event.getClick() == ClickType.NUMBER_KEY || event.getClick() == ClickType.DOUBLE_CLICK
         || event.getClick() == ClickType.SWAP_OFFHAND) {
         event.setCancelled(true);
         return;
      }

      if (slot >= SLOT_HELMET && slot <= SLOT_BOOTS) {
         ItemStack cursor = event.getCursor();
         if (cursor != null && !cursor.getType().isAir() && !isArmorFor(slot, cursor.getType())) {
            event.setCancelled(true);
            viewer.sendPlainMessage("这个格子只能放" + armorLabel(slot));
            return;
         }

         scheduleSync(holder, bot);
         return;
      }

      if (editable(slot)) {
         scheduleSync(holder, bot);
         return;
      }

      event.setCancelled(true);
      if (slot == SLOT_BACK) {
         BotManagerGui.openDetailFor(viewer, bot);
         return;
      }

      if (slot == SLOT_STOP) {
         bot.stopActions();
         ActionState.set(bot.name(), 0);
         viewer.sendPlainMessage("已让假人 " + bot.name() + " 停止所有动作");
         open(viewer, bot);
         return;
      }

      String kind = toggleKind(slot);
      if (kind != null) {
         boolean enabled = toggleAction(bot, kind);
         viewer.sendPlainMessage("假人 " + bot.name() + " 已" + (enabled ? "开启" : "关闭") + "「" + toggleLabel(kind) + "」");
         open(viewer, bot);
         return;
      }

      if (slot >= SELECTOR_START && slot < SELECTOR_START + 9) {
         int index = slot - SELECTOR_START;
         Player botPlayer = botPlayer(bot);
         if (botPlayer != null) {
            try {
               botPlayer.getInventory().setHeldItemSlot(index);
            } catch (Throwable ignored) {
            }
         }

         holder.selectedSlot = index;
         viewer.sendPlainMessage("假人 " + bot.name() + " 已切换到快捷栏 " + (index + 1));
         open(viewer, bot);
      }
   }

   /** 假人下线时清掉它的开关状态，避免下次召唤同名假人时界面还显示“已启用”。 */
   @EventHandler
   public void onQuit(BotQuitEvent event) {
      if (event.getBot() != null) {
         ActionState.clear(event.getBot().name());
      }
   }

   /**
    * 拖拽只允许落在假人快捷栏 / 主背包区域。盔甲 4 格、副手、以及第一行的功能按钮都不接受拖拽，
    * 因为拖拽会一次铺到多格，没法逐格校验"这块盔甲是不是对应部位"。
    */
   private static boolean dragTarget(int slot) {
      return slot >= HOTBAR_START && slot < SIZE;
   }

   @EventHandler
   public void onDrag(InventoryDragEvent event) {
      if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) {
         return;
      }

      for (int slot : event.getRawSlots()) {
         if (slot >= 0 && slot < SIZE && !dragTarget(slot)) {
            event.setCancelled(true);
            return;
         }
      }

      Bot bot = BotManager.getBot(holder.botName).orElse(null);
      if (bot != null) {
         scheduleSync(holder, bot);
      }
   }

   @EventHandler
   public void onClose(InventoryCloseEvent event) {
      if (event.getView().getTopInventory().getHolder() instanceof Holder holder) {
         Bot bot = BotManager.getBot(holder.botName).orElse(null);
         if (bot != null && bot.isSpawned()) {
            scheduleSync(holder, bot);
         }
      }
   }

   private static void scheduleSync(Holder holder, Bot bot) {
      Player owner = botPlayer(bot);
      if (owner != null) {
         try {
            owner.getScheduler().run(TianBotPlugin.instance, task -> sync(holder, bot), null);
            return;
         } catch (Throwable ignored) {
         }
      }

      try {
         Bukkit.getGlobalRegionScheduler().runDelayed(TianBotPlugin.instance, task -> sync(holder, bot), 1L);
      } catch (Throwable ignored) {
         sync(holder, bot);
      }
   }

   private static void sync(Holder holder, Bot bot) {
      Player player = botPlayer(bot);
      if (player == null || holder.inventory == null) {
         return;
      }

      try {
         PlayerInventory inv = player.getInventory();
         ItemStack[] storage = new ItemStack[36];

         for (int i = 0; i < 9; i++) {
            storage[i] = take(holder.inventory, HOTBAR_START + i);
         }

         for (int i = 0; i < 27; i++) {
            storage[9 + i] = take(holder.inventory, MAIN_START + i);
         }

         ItemStack[] armor = new ItemStack[4];
         armor[3] = armorOrNull(SLOT_HELMET, take(holder.inventory, SLOT_HELMET));
         armor[2] = armorOrNull(SLOT_CHEST, take(holder.inventory, SLOT_CHEST));
         armor[1] = armorOrNull(SLOT_LEGS, take(holder.inventory, SLOT_LEGS));
         armor[0] = armorOrNull(SLOT_BOOTS, take(holder.inventory, SLOT_BOOTS));
         inv.setStorageContents(storage);
         inv.setArmorContents(armor);
         inv.setItemInOffHand(take(holder.inventory, SLOT_OFFHAND));
      } catch (Throwable ignored) {
      }
   }

   private static ItemStack take(Inventory inventory, int slot) {
      ItemStack item = inventory.getItem(slot);
      if (item == null || item.getType().isAir() || isGuiItem(item)) {
         return null;
      }

      return item.clone();
   }

   /** 最后一道保险：真正写进假人装备栏之前再校验一次，非对应部位的东西一律不装备。 */
   private static ItemStack armorOrNull(int slot, ItemStack item) {
      if (item == null || item.getType().isAir()) {
         return null;
      }

      return isArmorFor(slot, item.getType()) ? item : null;
   }
}
