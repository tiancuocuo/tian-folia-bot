package xyz.ororigin.tianbot.gui;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import xyz.ororigin.tianbot.TianBotPlugin;
import xyz.ororigin.tianbot.api.event.BotQuitEvent;
import xyz.ororigin.tianbot.bot.Bot;
import xyz.ororigin.tianbot.bot.BotBilling;
import xyz.ororigin.tianbot.bot.BotManager;
import xyz.ororigin.tianbot.bot.BotNamePrefix;
import xyz.ororigin.tianbot.bot.BotSpawnState;
import xyz.ororigin.tianbot.bot.action.ActionState;
import xyz.ororigin.tianbot.command.TainBotAdminCommand;
import xyz.ororigin.tianbot.utils.EconomyCompat;

/**
 * 假人管理面板（对普通玩家开放）。
 *
 * <p>列表展示「已创建的假人档案」，未召唤时也常驻；创建需要输入名字并扣除金币，
 * 假人在线后按小时计费。所有 /player 子命令都能通过面板完成，每个子页面左下角都有返回键。</p>
 */
public final class BotManagerGui implements Listener {
    private static final int SIZE = 54;
    private static final int LIST_CAPACITY = 45;
    private static final int SLOT_PREV = 45;
    private static final int SLOT_FILTER = 46;
    private static final int SLOT_NEXT = 47;
    private static final int SLOT_REFRESH = 48;
    private static final int SLOT_CREATE = 49;
    private static final int SLOT_CLOSE = 53;
    private static final int SLOT_BACK = 4;

    private static final long CHAT_INPUT_TIMEOUT_MS = 30_000L;
    private static final long CREATE_INPUT_TIMEOUT_MS = 60_000L;

    /** 这些操作要求假人在线（Bot 实例非空），离线时直接拒绝。 */
    private static final java.util.Set<String> NEEDS_ONLINE = java.util.Set.of(
        "teleport", "inventory", "stop", "stop_all",
        "attack", "use", "right", "jump_once", "jump_continuous",
        "attack_once", "use_once", "drop_item", "drop_stack", "swap_hands",
        "sneak", "unsneak", "sprint", "unsprint",
        "mount", "mount_any", "dismount",
        "move_forward", "move_backward", "move_left", "move_right", "move_stop",
        "look_north", "look_south", "look_east", "look_west", "look_up", "look_down",
        "turn_left", "turn_right", "turn_back", "look_at_me");

    private static NamespacedKey actionKey;
    private static NamespacedKey targetKey;
    private static boolean registered;
    private static boolean debugGui;
    private static final Map<UUID, PendingInput> PENDING_INPUT = new ConcurrentHashMap<>();

    private BotManagerGui() {
    }

    public static void register(TianBotPlugin plugin) {
        if (registered) {
            return;
        }

        registered = true;
        actionKey = new NamespacedKey(plugin, "bot_manager_action");
        targetKey = new NamespacedKey(plugin, "bot_manager_target");
        debugGui = plugin.getConfig().getBoolean("bot.gui-debug", true);
        Bukkit.getPluginManager().registerEvents(new BotManagerGui(), plugin);
        plugin.getLogger().info("假人管理面板已注册（点击调试日志: " + (debugGui ? "开" : "关") + "）");
    }

    private enum Page {
        LIST, DETAIL, ACTIONS, MOVE_LOOK
    }

    private enum InputKind {
        CHAT, SCRIPT, CREATE
    }

    private record PendingInput(InputKind kind, String botName, long expiresAt) {
    }

    /** 一条假人档案：已创建即存在，bot 为 null 或未生成时表示当前离线。 */
    private record Archive(UUID owner, String botName, Bot bot) {
        boolean online() {
            return bot != null && bot.isSpawned();
        }

        String display() {
            return BotNamePrefix.getDisplayName(botName);
        }
    }

    public static final class Holder implements InventoryHolder {
        private final Page page;
        private final String botName;
        private int listPage;
        private int filter;
        private boolean confirmKill;
        private Inventory inventory;

        private Holder(Page page, String botName, int listPage, int filter) {
            this.page = page;
            this.botName = botName;
            this.listPage = listPage;
            this.filter = filter;
        }

        @Override
        public Inventory getInventory() {
            return this.inventory;
        }
    }

    public static void open(Player viewer) {
        openList(viewer, 0, 0);
    }

    /** 供背包界面返回详情页使用。 */
    public static void openDetailFor(Player viewer, Bot bot) {
        Archive archive = archiveOf(bot.name());
        if (archive == null) {
            openList(viewer, 0, 0);
            return;
        }

        openDetail(viewer, archive, 0, 0);
    }

    // ---------------------------------------------------------------- pages

    private static void openList(Player viewer, int page, int filter) {
        Holder holder = new Holder(Page.LIST, null, page, filter);
        Inventory gui = Bukkit.createInventory(holder, SIZE, "假人管理");
        holder.inventory = gui;
        renderList(gui, viewer, holder);
        viewer.openInventory(gui);
    }

    private static void openDetail(Player viewer, Archive archive, int listPage, int filter) {
        Holder holder = new Holder(Page.DETAIL, archive.botName(), listPage, filter);
        Inventory gui = Bukkit.createInventory(holder, SIZE, "假人: " + archive.display());
        holder.inventory = gui;
        renderDetail(gui, viewer, archive, holder);
        viewer.openInventory(gui);
    }

    private static void openActions(Player viewer, Archive archive, int listPage, int filter) {
        Holder holder = new Holder(Page.ACTIONS, archive.botName(), listPage, filter);
        Inventory gui = Bukkit.createInventory(holder, SIZE, "动作: " + archive.display());
        holder.inventory = gui;
        renderActions(gui, archive.bot(), holder);
        viewer.openInventory(gui);
    }

    private static void openMoveLook(Player viewer, Archive archive, int listPage, int filter) {
        Holder holder = new Holder(Page.MOVE_LOOK, archive.botName(), listPage, filter);
        Inventory gui = Bukkit.createInventory(holder, SIZE, "移动与视角: " + archive.display());
        holder.inventory = gui;
        renderMoveLook(gui, archive.bot(), holder);
        viewer.openInventory(gui);
    }

    // -------------------------------------------------------------- rendering

    private static void renderList(Inventory gui, Player viewer, Holder holder) {
        fill(gui, Material.GRAY_STAINED_GLASS_PANE);
        List<Archive> archives = archives(viewer, holder.filter);
        int pages = Math.max(1, (archives.size() + LIST_CAPACITY - 1) / LIST_CAPACITY);
        holder.listPage = Math.max(0, Math.min(holder.listPage, pages - 1));
        int start = holder.listPage * LIST_CAPACITY;
        int end = Math.min(archives.size(), start + LIST_CAPACITY);
        for (int i = start; i < end; i++) {
            gui.setItem(i - start, archiveItem(archives.get(i)));
        }

        if (archives.isEmpty()) {
            gui.setItem(22, button(null, Material.PAPER, "还没有假人",
                holder.filter == 0 ? "点击下方「创建假人」开始" : "当前筛选条件下没有假人"));
        }

        if (holder.listPage > 0) {
            gui.setItem(SLOT_PREV, button("page_prev", Material.ARROW, "上一页",
                "第 " + (holder.listPage + 1) + " / " + pages + " 页"));
        }

        if (holder.listPage + 1 < pages) {
            gui.setItem(SLOT_NEXT, button("page_next", Material.ARROW, "下一页",
                "第 " + (holder.listPage + 1) + " / " + pages + " 页"));
        }

        gui.setItem(SLOT_FILTER, button("filter", filterMaterial(holder.filter),
            "筛选: " + filterName(holder.filter), "点击切换：全部 / 在线 / 离线"));
        gui.setItem(SLOT_REFRESH, button("refresh", Material.SUNFLOWER, "刷新列表",
            "重新读取假人档案与在线状态"));
        gui.setItem(SLOT_CREATE, button("create", Material.ARMOR_STAND, "创建假人",
            "消耗 " + formatCost(TainBotAdminCommand.createCost()) + " 金币",
            "点击后在聊天栏输入假人名字", "输入 stop 可取消"));
        gui.setItem(SLOT_CLOSE, button("close", Material.BARRIER, "关闭", "关闭假人管理界面"));
    }

    private static void renderDetail(Inventory gui, Player viewer, Archive archive, Holder holder) {
        fill(gui, Material.GRAY_STAINED_GLASS_PANE);
        Bot bot = archive.bot();
        boolean online = archive.online();
        gui.setItem(SLOT_BACK, button("back_list", Material.ARROW, "返回列表", "回到假人列表"));

        List<String> info = new ArrayList<>();
        info.add("主人: " + ownerName(archive.owner()));
        info.add("状态: " + (online ? "在线" : "未召唤"));
        if (online && bot != null && bot.serverPlayer != null) {
            info.add("世界: " + bot.serverPlayer.level().dimension().identifier());
            info.add("坐标: " + bot.serverPlayer.getBlockX() + ", "
                + bot.serverPlayer.getBlockY() + ", " + bot.serverPlayer.getBlockZ());
            info.add("动作: " + actionText(ActionState.of(bot.name())));
        }
        info.add("计费: 召唤时预扣 " + formatCost(BotBilling.hourlyCost())
            + " 金币，之后每小时预扣 " + formatCost(BotBilling.hourlyCost()) + " 金币");
        info.add("下线不退已扣费用；余额不足时无法召唤");
        gui.setItem(13, item(null, archive.botName(), Material.PLAYER_HEAD, archive.display(), info));

        gui.setItem(20, online
            ? button("despawn", Material.RED_DYE, "让假人下线", "保留档案，随时可以再次召唤",
                "已扣费用不退")
            : button("summon", Material.EMERALD_BLOCK, "★ 召唤上线 ★",
                "召唤时预扣 " + formatCost(BotBilling.hourlyCost()) + " 金币",
                "之后每小时预扣 " + formatCost(BotBilling.hourlyCost()) + " 金币，下线不退",
                "金币不足 " + formatCost(BotBilling.hourlyCost()) + " 时无法召唤",
                "未上线时，下方功能不可用"));

        gui.setItem(22, online
            ? button("teleport", Material.ENDER_PEARL, "传送到我身边", "把假人移动到您的当前位置")
            : grayButton("传送到我身边", "假人当前不在线"));
        gui.setItem(24, online
            ? button("inventory", Material.CHEST, "打开背包", "编辑假人的装备与物品")
            : grayButton("打开背包", "假人当前不在线"));

        gui.setItem(29, online
            ? button("page_actions", Material.IRON_SWORD, "动作面板",
                "攻击 / 使用 / 跳跃 / 丢弃", "换手 / 骑乘 / 潜行 / 冲刺")
            : grayButton("动作面板", "假人当前不在线"));
        gui.setItem(31, online
            ? button("page_move_look", Material.COMPASS, "移动与视角",
                "前后左右移动、八方向转向", "左转 / 右转 / 转身 / 看向我")
            : grayButton("移动与视角", "假人当前不在线"));
        gui.setItem(33, online
            ? button("page_chat", Material.WRITABLE_BOOK, "让假人说话",
                "点击后关闭界面，在聊天栏输入内容")
            : grayButton("让假人说话", "假人当前不在线"));
        gui.setItem(35, online
            ? button("page_script", Material.COMMAND_BLOCK, "执行脚本",
                "点击后关闭界面，在聊天栏输入 JSON 脚本")
            : grayButton("执行脚本", "假人当前不在线"));

        gui.setItem(39, online
            ? button("stop", Material.REDSTONE_BLOCK, "停止所有动作", "终止假人当前所有行为")
            : grayButton("停止所有动作", "假人当前不在线"));
        gui.setItem(41, holder.confirmKill
            ? button("kill_confirm", Material.REDSTONE_BLOCK, "再次点击确认删除",
                "将假人下线并删除档案", "创建费用不退还")
            : button("kill", Material.BARRIER, "删除假人", "需要二次确认", "创建费用不退还"));
    }

    private static void renderActions(Inventory gui, Bot bot, Holder holder) {
        fill(gui, Material.GRAY_STAINED_GLASS_PANE);
        gui.setItem(SLOT_BACK, button("back_detail", Material.ARROW, "返回详情", "回到假人详情"));

        gui.setItem(10, actionButton("attack", bot, Material.IRON_SWORD, "持续攻击"));
        gui.setItem(12, actionButton("use", bot, Material.BLAZE_ROD, "持续使用/放置"));
        gui.setItem(14, actionButton("right", bot, Material.FISHING_ROD, "长按右键"));
        gui.setItem(16, button("jump_once", Material.RABBIT_FOOT, "跳跃一次", "让假人跳一下"));
        gui.setItem(17, button("attack_once", Material.WOODEN_SWORD, "攻击一次", "挥击一次"));
        gui.setItem(18, button("use_once", Material.STICK, "使用一次", "使用/放置一次"));

        gui.setItem(19, button("jump_continuous", Material.RABBIT_HIDE, "持续跳跃", "让假人不断跳跃"));
        gui.setItem(21, button("drop_item", Material.DROPPER, "丢弃物品", "丢弃主手一个物品"));
        gui.setItem(23, button("drop_stack", Material.HOPPER, "丢弃整组", "丢弃主手整组物品"));
        gui.setItem(25, button("swap_hands", Material.SHIELD, "切换主副手", "交换主手与副手物品"));

        gui.setItem(28, button("sneak", Material.LEATHER_BOOTS, "潜行", "让假人蹲下"));
        gui.setItem(30, button("unsneak", Material.IRON_BOOTS, "取消潜行", "让假人站起"));
        gui.setItem(32, button("sprint", Material.FEATHER, "冲刺", "让假人开始疾跑"));
        gui.setItem(34, button("unsprint", Material.SLIME_BALL, "取消冲刺", "让假人停止疾跑"));

        gui.setItem(37, button("mount", Material.SADDLE, "骑乘最近实体", "骑上附近可骑乘实体"));
        gui.setItem(39, button("mount_any", Material.IRON_HORSE_ARMOR, "骑乘任意实体",
            "尝试骑上任意附近实体"));
        gui.setItem(41, button("dismount", Material.LEAD, "下骑", "让假人离开坐骑"));
        gui.setItem(43, button("stop_all", Material.BARRIER, "停止所有动作", "终止全部行为"));
    }

    private static void renderMoveLook(Inventory gui, Bot bot, Holder holder) {
        fill(gui, Material.GRAY_STAINED_GLASS_PANE);
        gui.setItem(SLOT_BACK, button("back_detail", Material.ARROW, "返回详情", "回到假人详情"));

        gui.setItem(10, button("move_forward", Material.LIME_WOOL, "前进", "向前走一步"));
        gui.setItem(12, button("move_backward", Material.RED_WOOL, "后退", "向后走一步"));
        gui.setItem(14, button("move_left", Material.BLUE_WOOL, "左移", "向左横移一步"));
        gui.setItem(16, button("move_right", Material.YELLOW_WOOL, "右移", "向右横移一步"));
        gui.setItem(18, button("move_stop", Material.BARRIER, "停止移动", "停止当前移动"));

        gui.setItem(28, button("look_north", Material.COMPASS, "朝向: 北", "-Z 方向"));
        gui.setItem(30, button("look_south", Material.COMPASS, "朝向: 南", "+Z 方向"));
        gui.setItem(32, button("look_east", Material.COMPASS, "朝向: 东", "+X 方向"));
        gui.setItem(34, button("look_west", Material.COMPASS, "朝向: 西", "-X 方向"));
        gui.setItem(36, button("look_up", Material.COMPASS, "朝向: 上", "抬头"));
        gui.setItem(38, button("look_down", Material.COMPASS, "朝向: 下", "低头"));

        gui.setItem(40, button("turn_left", Material.ARROW, "左转 90°", "逆时针转"));
        gui.setItem(42, button("turn_right", Material.ARROW, "右转 90°", "顺时针转"));
        gui.setItem(44, button("turn_back", Material.ARROW, "转身 180°", "转到背面"));

        gui.setItem(46, button("look_at_me", Material.ENDER_EYE, "看向我", "让假人转向您的位置"));
    }

    // ------------------------------------------------------------------ items

    private static ItemStack archiveItem(Archive archive) {
        List<String> lore = new ArrayList<>();
        lore.add("主人: " + ownerName(archive.owner()));
        lore.add("状态: " + (archive.online() ? "在线" : "未召唤"));
        if (archive.online() && archive.bot() != null && archive.bot().serverPlayer != null) {
            Bot bot = archive.bot();
            lore.add("世界: " + bot.serverPlayer.level().dimension().identifier());
            lore.add("坐标: " + bot.serverPlayer.getBlockX() + ", "
                + bot.serverPlayer.getBlockY() + ", " + bot.serverPlayer.getBlockZ());
            lore.add("动作: " + actionText(ActionState.of(bot.name())));
        }
        lore.add("左键打开详情");
        return item("detail", archive.botName(), Material.PLAYER_HEAD, archive.display(), lore);
    }

    private static ItemStack grayButton(String name, String lore) {
        return button(null, Material.GRAY_DYE, name, lore);
    }

    private static String filterName(int filter) {
        return switch (filter) {
            case 1 -> "在线";
            case 2 -> "离线";
            default -> "全部";
        };
    }

    private static Material filterMaterial(int filter) {
        return switch (filter) {
            case 1 -> Material.LIME_DYE;
            case 2 -> Material.GRAY_DYE;
            default -> Material.HOPPER;
        };
    }

    private static String ownerName(UUID owner) {
        if (owner == null) {
            return "控制台/API";
        }

        String name = Bukkit.getOfflinePlayer(owner).getName();
        return name == null ? owner.toString() : name;
    }

    private static List<Archive> archives(Player viewer, int filter) {
        TainBotAdminCommand.ensureOwnersLoaded();
        boolean admin = viewer.hasPermission("tianbot.admin");
        List<Archive> list = new ArrayList<>();
        for (Map.Entry<UUID, String> entry : TainBotAdminCommand.ownerSnapshot().entrySet()) {
            if (!admin && !entry.getKey().equals(viewer.getUniqueId())) {
                continue;
            }

            Bot bot = BotManager.getBot(entry.getValue()).orElse(null);
            Archive archive = new Archive(entry.getKey(), entry.getValue(), bot);
            if (filter == 1 && !archive.online()) {
                continue;
            }

            if (filter == 2 && archive.online()) {
                continue;
            }

            list.add(archive);
        }

        list.sort(Comparator.comparing(Archive::botName, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    private static Archive archiveOf(String botName) {
        UUID owner = TainBotAdminCommand.getOwnerOf(botName);
        if (owner == null) {
            return null;
        }

        return new Archive(owner, botName, BotManager.getBot(botName).orElse(null));
    }

    private static boolean canManage(Player viewer, Archive archive) {
        return viewer.hasPermission("tianbot.admin")
            || (archive.owner() != null && archive.owner().equals(viewer.getUniqueId()));
    }

    // -------------------------------------------------------------- click flow

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Holder holder)) {
            return;
        }

        if (!(event.getWhoClicked() instanceof Player viewer)) {
            return;
        }

        event.setCancelled(true);
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0 || rawSlot >= holder.inventory.getSize()) {
            return;
        }

        // 优先读物品上的标签；标签丢失时按固定槽位兜底，避免「点了没反应」。
        String action = tagOf(event.getCurrentItem());
        if (action == null) {
            action = fallbackAction(holder, viewer, rawSlot);
            if (action == null) {
                return;
            }
        }

        if (debugGui && TianBotPlugin.instance != null) {
            TianBotPlugin.instance.getLogger().info("[GUI] " + viewer.getName()
                + " page=" + holder.page + " slot=" + rawSlot + " action=" + action);
        }

        switch (action) {
            case "close" -> viewer.closeInventory();
            case "page_prev" -> openList(viewer, holder.listPage - 1, holder.filter);
            case "page_next" -> openList(viewer, holder.listPage + 1, holder.filter);
            case "filter" -> openList(viewer, 0, (holder.filter + 1) % 3);
            case "refresh" -> openList(viewer, holder.listPage, holder.filter);
            case "create" -> {
                startCreate(viewer);
                return;
            }
            case "detail" -> {
                String target = targetOf(event.getCurrentItem());
                Archive archive = target == null ? null : archiveOf(target);
                if (archive == null) {
                    openList(viewer, holder.listPage, holder.filter);
                    return;
                }

                openDetail(viewer, archive, holder.listPage, holder.filter);
                return;
            }
            default -> {
                // handled below
            }
        }

        if (holder.page == Page.LIST) {
            return;
        }

        Archive archive = archiveOf(holder.botName);
        if (archive == null || !canManage(viewer, archive)) {
            viewer.sendPlainMessage("该假人档案不存在或您无权管理");
            openList(viewer, holder.listPage, holder.filter);
            return;
        }

        Bot bot = archive.bot();
        boolean online = archive.online();

        if (!online && NEEDS_ONLINE.contains(action)) {
            offlineHint(viewer);
            refresh(viewer, holder, archive);
            return;
        }

        switch (action) {
            case "back_list" -> openList(viewer, holder.listPage, holder.filter);
            case "back_detail" -> openDetail(viewer, archive, holder.listPage, holder.filter);
            case "page_actions" -> {
                if (online) {
                    openActions(viewer, archive, holder.listPage, holder.filter);
                } else {
                    offlineHint(viewer);
                }
            }
            case "page_move_look" -> {
                if (online) {
                    openMoveLook(viewer, archive, holder.listPage, holder.filter);
                } else {
                    offlineHint(viewer);
                }
            }
            case "page_chat" -> {
                if (online) {
                    beginChat(viewer, bot, InputKind.CHAT);
                } else {
                    offlineHint(viewer);
                }
            }
            case "page_script" -> {
                if (online) {
                    beginChat(viewer, bot, InputKind.SCRIPT);
                } else {
                    offlineHint(viewer);
                }
            }
            case "summon" -> summon(viewer, archive, holder);
            case "despawn" -> despawn(viewer, archive, holder);
            case "teleport" -> teleportBot(viewer, bot, holder);
            case "inventory" -> {
                if (online) {
                    BotInventoryGui.open(viewer, bot);
                }
            }
            case "stop", "stop_all" -> {
                if (!online) {
                    return;
                }

                try {
                    bot.stopActions().whenComplete((unused, error) -> {
                        if (error != null) {
                            runOnViewer(viewer, () -> viewer.sendPlainMessage("停止失败: " + error.getMessage()));
                        }
                    });
                    ActionState.set(bot.name(), 0);
                    viewer.sendPlainMessage("已停止所有动作");
                } catch (Throwable error) {
                    viewer.sendPlainMessage("停止失败: " + error.getMessage());
                }

                refresh(viewer, holder, archive);
            }
            case "attack", "use", "right" -> {
                if (!online) {
                    return;
                }

                boolean enabled = BotInventoryGui.toggleAction(bot, action);
                viewer.sendPlainMessage("已" + (enabled ? "开启" : "关闭") + "「"
                    + ("attack".equals(action) ? "持续攻击" : "持续使用") + "」");
                refresh(viewer, holder, archive);
            }
            case "jump_once" -> jump(viewer, bot, holder, archive, false);
            case "jump_continuous" -> jump(viewer, bot, holder, archive, true);
            case "attack_once" -> simpleAction(viewer, bot, holder, archive, bot.attack(), "假人攻击了一次");
            case "use_once" -> simpleAction(viewer, bot, holder, archive, bot.use(), "假人使用了一次");
            case "drop_item" -> simpleAction(viewer, bot, holder, archive, bot.dropItem(), "已丢弃一个物品");
            case "drop_stack" -> simpleAction(viewer, bot, holder, archive, bot.dropStack(), "已丢弃整组物品");
            case "swap_hands" -> simpleAction(viewer, bot, holder, archive, bot.swapHand(), "已切换主副手");
            case "sneak" -> simpleAction(viewer, bot, holder, archive, bot.sneak(), "假人已潜行");
            case "unsneak" -> simpleAction(viewer, bot, holder, archive, bot.unsneak(), "假人已站起");
            case "sprint" -> simpleAction(viewer, bot, holder, archive, bot.sprint(), "假人已开始冲刺");
            case "unsprint" -> simpleAction(viewer, bot, holder, archive, bot.unsprint(), "假人已停止冲刺");
            case "mount" -> simpleAction(viewer, bot, holder, archive, bot.mount(), "假人已尝试骑乘");
            case "mount_any" -> simpleAction(viewer, bot, holder, archive, bot.mountAny(), "假人已尝试骑乘任意实体");
            case "dismount" -> simpleAction(viewer, bot, holder, archive, bot.dismount(), "假人已下骑");
            case "move_forward" -> simpleAction(viewer, bot, holder, archive, bot.moveForward(), "假人已前进");
            case "move_backward" -> simpleAction(viewer, bot, holder, archive, bot.moveBackward(), "假人已后退");
            case "move_left" -> simpleAction(viewer, bot, holder, archive, bot.moveLeft(), "假人已左移");
            case "move_right" -> simpleAction(viewer, bot, holder, archive, bot.moveRight(), "假人已右移");
            case "move_stop" -> simpleAction(viewer, bot, holder, archive, bot.stopMoving(), "假人已停止移动");
            case "look_north" -> simpleAction(viewer, bot, holder, archive, bot.lookNorth(), "假人已朝北");
            case "look_south" -> simpleAction(viewer, bot, holder, archive, bot.lookSouth(), "假人已朝南");
            case "look_east" -> simpleAction(viewer, bot, holder, archive, bot.lookEast(), "假人已朝东");
            case "look_west" -> simpleAction(viewer, bot, holder, archive, bot.lookWest(), "假人已朝西");
            case "look_up" -> simpleAction(viewer, bot, holder, archive, bot.lookUp(), "假人已抬头");
            case "look_down" -> simpleAction(viewer, bot, holder, archive, bot.lookDown(), "假人已低头");
            case "turn_left" -> simpleAction(viewer, bot, holder, archive, bot.turn(-90.0F, 0.0F), "假人已左转 90°");
            case "turn_right" -> simpleAction(viewer, bot, holder, archive, bot.turn(90.0F, 0.0F), "假人已右转 90°");
            case "turn_back" -> simpleAction(viewer, bot, holder, archive, bot.turn(180.0F, 0.0F), "假人已转身 180°");
            case "look_at_me" -> simpleAction(viewer, bot, holder, archive,
                bot.lookAt(viewer.getX(), viewer.getEyeLocation().getY(), viewer.getZ()), "假人已看向您");
            case "kill" -> {
                holder.confirmKill = true;
                refresh(viewer, holder, archive);
            }
            case "kill_confirm" -> {
                String target = holder.botName;
                Bot existing = BotManager.getBot(target).orElse(null);
                if (existing != null) {
                    try {
                        existing.logout();
                    } catch (Throwable error) {
                        if (TianBotPlugin.instance != null) {
                            TianBotPlugin.instance.getLogger()
                                .warning("删除假人时下线失败: " + error.getMessage());
                        }
                    }
                }

                TainBotAdminCommand.clearOwner(target);
                BotBilling.forget(target);
                viewer.sendPlainMessage("假人 " + BotNamePrefix.getDisplayName(target) + " 已删除");
                openList(viewer, holder.listPage, holder.filter);
            }
            default -> {
                // 未知标签直接忽略
            }
        }
    }

    /**
     * 按固定槽位推导动作。物品标签丢失时也能用，避免「点了没反应」。
     * 列表项会直接打开详情并返回 null。
     */
    private static String fallbackAction(Holder holder, Player viewer, int slot) {
        switch (holder.page) {
            case LIST -> {
                if (slot < LIST_CAPACITY) {
                    List<Archive> list = archives(viewer, holder.filter);
                    int index = holder.listPage * LIST_CAPACITY + slot;
                    if (index < list.size()) {
                        openDetail(viewer, list.get(index), holder.listPage, holder.filter);
                    }

                    return null;
                }

                return switch (slot) {
                    case SLOT_PREV -> "page_prev";
                    case SLOT_FILTER -> "filter";
                    case SLOT_NEXT -> "page_next";
                    case SLOT_REFRESH -> "refresh";
                    case SLOT_CREATE -> "create";
                    case SLOT_CLOSE -> "close";
                    default -> null;
                };
            }
            case DETAIL -> {
                Archive archive = archiveOf(holder.botName);
                boolean online = archive != null && archive.online();
                return switch (slot) {
                    case SLOT_BACK -> "back_list";
                    case 20 -> online ? "despawn" : "summon";
                    case 22 -> "teleport";
                    case 24 -> "inventory";
                    case 29 -> "page_actions";
                    case 31 -> "page_move_look";
                    case 33 -> "page_chat";
                    case 35 -> "page_script";
                    case 39 -> "stop";
                    case 41 -> holder.confirmKill ? "kill_confirm" : "kill";
                    default -> null;
                };
            }
            case ACTIONS -> {
                return switch (slot) {
                    case SLOT_BACK -> "back_detail";
                    case 10 -> "attack";
                    case 12 -> "use";
                    case 14 -> "right";
                    case 16 -> "jump_once";
                    case 17 -> "attack_once";
                    case 18 -> "use_once";
                    case 19 -> "jump_continuous";
                    case 21 -> "drop_item";
                    case 23 -> "drop_stack";
                    case 25 -> "swap_hands";
                    case 28 -> "sneak";
                    case 30 -> "unsneak";
                    case 32 -> "sprint";
                    case 34 -> "unsprint";
                    case 37 -> "mount";
                    case 39 -> "mount_any";
                    case 41 -> "dismount";
                    case 43 -> "stop_all";
                    default -> null;
                };
            }
            case MOVE_LOOK -> {
                return switch (slot) {
                    case SLOT_BACK -> "back_detail";
                    case 10 -> "move_forward";
                    case 12 -> "move_backward";
                    case 14 -> "move_left";
                    case 16 -> "move_right";
                    case 18 -> "move_stop";
                    case 28 -> "look_north";
                    case 30 -> "look_south";
                    case 32 -> "look_east";
                    case 34 -> "look_west";
                    case 36 -> "look_up";
                    case 38 -> "look_down";
                    case 40 -> "turn_left";
                    case 42 -> "turn_right";
                    case 44 -> "turn_back";
                    case 46 -> "look_at_me";
                    default -> null;
                };
            }
            default -> {
                return null;
            }
        }
    }

    private static void offlineHint(Player viewer) {
        viewer.sendPlainMessage("假人当前未上线，请先点击「召唤上线」");
    }

    private static void jump(Player viewer, Bot bot, Holder holder, Archive archive, boolean continuous) {
        try {
            (continuous ? bot.jumpContinuous() : bot.jump()).whenComplete((unused, error) -> {
                if (error != null) {
                    runOnViewer(viewer, () -> viewer.sendPlainMessage("跳跃失败: " + error.getMessage()));
                }
            });
            viewer.sendPlainMessage(continuous ? "假人开始持续跳跃" : "假人跳跃了一次");
        } catch (Throwable error) {
            viewer.sendPlainMessage("跳跃失败: " + error.getMessage());
        }

        refresh(viewer, holder, archive);
    }

    private static void simpleAction(Player viewer, Bot bot, Holder holder, Archive archive,
                                     java.util.concurrent.CompletableFuture<Void> future, String success) {
        try {
            future.whenComplete((unused, error) -> {
                if (error != null) {
                    runOnViewer(viewer, () -> viewer.sendPlainMessage("执行失败: " + error.getMessage()));
                }
            });
            viewer.sendPlainMessage(success);
        } catch (Throwable error) {
            viewer.sendPlainMessage("执行失败: " + error.getMessage());
        }

        refresh(viewer, holder, archive);
    }

    private static void report(Player viewer, Throwable error, String success, String failure) {
        if (error != null) {
            viewer.sendPlainMessage(failure + ": " + error.getMessage());
        } else {
            viewer.sendPlainMessage(success);
        }
    }

    /**
     * 统一刷新：重新打开一个全新的界面。
     * 只改 Inventory 内容在 Folia 上客户端不一定重绘，重开界面才能保证「点了一定有变化」。
     */
    private static void refresh(Player viewer, Holder holder, Archive archive) {
        if (!(viewer.getOpenInventory().getTopInventory().getHolder() instanceof Holder current)
            || current != holder) {
            return;
        }

        reopen(viewer, holder);
    }

    private static void reopen(Player viewer, Holder holder) {
        Holder fresh = new Holder(holder.page, holder.botName, holder.listPage, holder.filter);
        fresh.confirmKill = holder.confirmKill;
        String title = switch (holder.page) {
            case LIST -> "假人管理";
            case DETAIL -> "假人: " + BotNamePrefix.getDisplayName(holder.botName);
            case ACTIONS -> "动作: " + BotNamePrefix.getDisplayName(holder.botName);
            case MOVE_LOOK -> "移动与视角: " + BotNamePrefix.getDisplayName(holder.botName);
        };

        Inventory gui = Bukkit.createInventory(fresh, SIZE, title);
        fresh.inventory = gui;
        fill(gui, Material.GRAY_STAINED_GLASS_PANE);
        Archive archive = holder.botName == null ? null : archiveOf(holder.botName);
        switch (holder.page) {
            case LIST -> renderList(gui, viewer, fresh);
            case DETAIL -> {
                if (archive == null) {
                    openList(viewer, holder.listPage, holder.filter);
                    return;
                }

                renderDetail(gui, viewer, archive, fresh);
            }
            case ACTIONS -> {
                if (archive == null || !archive.online()) {
                    openDetailOrList(viewer, holder);
                    return;
                }

                renderActions(gui, archive.bot(), fresh);
            }
            case MOVE_LOOK -> {
                if (archive == null || !archive.online()) {
                    openDetailOrList(viewer, holder);
                    return;
                }

                renderMoveLook(gui, archive.bot(), fresh);
            }
        }

        viewer.openInventory(gui);
    }

    private static void openDetailOrList(Player viewer, Holder holder) {
        Archive archive = holder.botName == null ? null : archiveOf(holder.botName);
        if (archive == null) {
            openList(viewer, holder.listPage, holder.filter);
        } else {
            openDetail(viewer, archive, holder.listPage, holder.filter);
        }
    }

    // ------------------------------------------------------------ summon/despawn

    private static void summon(Player viewer, Archive archive, Holder holder) {
        if (TianBotPlugin.getApi() == null) {
            viewer.sendPlainMessage("假人服务尚未就绪");
            return;
        }

        if (archive.online()) {
            viewer.sendPlainMessage("假人已经在线");
            refresh(viewer, holder, archive);
            return;
        }

        double cost = BotBilling.hourlyCost();
        UUID owner = archive.owner();
        if (!BotBilling.chargeSpawn(owner)) {
            viewer.sendPlainMessage("金币不足 " + formatCost(cost) + "，无法召唤假人（当前余额 "
                + formatCost(owner == null ? 0 : EconomyCompat.balance(Bukkit.getOfflinePlayer(owner))) + "）");
            return;
        }

        TianBotPlugin.getApi().spawnBotAt(archive.botName(), viewer.getLocation())
            .whenComplete((handle, error) -> runOnViewer(viewer, () -> {
                if (error != null) {
                    BotBilling.refundSpawn(owner);
                    viewer.sendPlainMessage("召唤失败: " + error.getMessage()
                        + "（已退还 " + formatCost(cost) + " 金币）");
                } else {
                    BotBilling.markOnline(archive.botName());
                    viewer.sendPlainMessage("假人 " + archive.display() + " 已上线，已预扣 "
                        + formatCost(cost) + " 金币（下线不退），之后每小时预扣 " + formatCost(cost) + " 金币");
                }

                Archive latest = archiveOf(holder.botName);
                if (latest == null) {
                    openList(viewer, holder.listPage, holder.filter);
                } else {
                    refresh(viewer, holder, latest);
                }
            }));
    }

    private static void despawn(Player viewer, Archive archive, Holder holder) {
        if (TianBotPlugin.getApi() == null) {
            return;
        }

        TianBotPlugin.getApi().stopBot(archive.botName()).whenComplete((unused, error) ->
            runOnViewer(viewer, () -> {
                BotBilling.forget(archive.botName());
                report(viewer, error, "假人已下线，档案保留（已扣费用不退）", "下线失败");
                Archive latest = archiveOf(holder.botName);
                if (latest == null) {
                    openList(viewer, holder.listPage, holder.filter);
                } else {
                    refresh(viewer, holder, latest);
                }
            }));
    }

    private static void teleportBot(Player viewer, Bot bot, Holder holder) {
        if (bot == null || bot.serverPlayer == null) {
            viewer.sendPlainMessage("假人尚未生成");
            return;
        }

        bot.serverPlayer.getBukkitEntity().teleportAsync(viewer.getLocation())
            .whenComplete((result, error) -> runOnViewer(viewer, () -> {
                if (error != null) {
                    viewer.sendPlainMessage("传送失败: " + error.getMessage());
                    return;
                }

                if (result == null || !result) {
                    viewer.sendPlainMessage("传送被拒绝");
                    return;
                }

                viewer.sendPlainMessage("假人已传送到您身边");
                viewer.getScheduler().runDelayed(TianBotPlugin.instance, task -> {
                    if (bot.tickTask == null && bot.isSpawned()) {
                        bot.spawnState = BotSpawnState.SPAWNED;
                        bot.start();
                    }
                }, null, 2L);
                Archive archive = archiveOf(holder.botName);
                if (archive != null) {
                    refresh(viewer, holder, archive);
                }
            }));
    }

    // ------------------------------------------------------------ create flow

    private static void startCreate(Player viewer) {
        if (TianBotPlugin.getApi() == null) {
            viewer.sendPlainMessage("假人服务尚未就绪");
            return;
        }

        String existing = TainBotAdminCommand.ownerSnapshot().get(viewer.getUniqueId());
        if (existing != null) {
            viewer.sendPlainMessage("你已经创建过假人 " + BotNamePrefix.getDisplayName(existing)
                + "，每个玩家只能创建 1 个");
            return;
        }

        double cost = TainBotAdminCommand.createCost();
        if (EconomyCompat.isAvailable() && !EconomyCompat.has(viewer, cost)) {
            viewer.sendPlainMessage("金币不足，创建假人需要 " + formatCost(cost)
                + " 金币（当前余额 " + formatCost(EconomyCompat.balance(viewer)) + "）");
            return;
        }

        PENDING_INPUT.put(viewer.getUniqueId(), new PendingInput(InputKind.CREATE, null,
            System.currentTimeMillis() + CREATE_INPUT_TIMEOUT_MS));
        viewer.closeInventory();
        viewer.sendPlainMessage("创建一个假人将消耗 " + formatCost(cost) + " 金币"
            + (EconomyCompat.isAvailable() ? "（当前余额 " + formatCost(EconomyCompat.balance(viewer)) + "）" : "（未接入经济系统，本次免费）"));
        viewer.sendPlainMessage("请在聊天栏输入假人名字（最长 " + BotNamePrefix.maxDisplayNameLength()
            + " 个字符，仅限字母/数字/下划线），输入 stop 取消");
        viewer.sendPlainMessage("创建只保存档案；召唤时预扣 " + formatCost(BotBilling.hourlyCost())
            + " 金币，之后每小时预扣 " + formatCost(BotBilling.hourlyCost()) + " 金币，下线不退");
    }

    private static void beginChat(Player viewer, Bot bot, InputKind kind) {
        PENDING_INPUT.put(viewer.getUniqueId(), new PendingInput(kind, bot.name(),
            System.currentTimeMillis() + CHAT_INPUT_TIMEOUT_MS));
        viewer.closeInventory();
        viewer.sendPlainMessage(kind == InputKind.SCRIPT
            ? "请在聊天栏输入 JSON 脚本并发送（30 秒内有效）"
            : "请在聊天栏输入要让假人说的话并发送（30 秒内有效）");
    }

    private static void completeCreate(Player viewer, String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            viewer.sendPlainMessage("名字不能为空");
            openList(viewer, 0, 0);
            return;
        }

        if ("stop".equalsIgnoreCase(name)) {
            viewer.sendPlainMessage("已取消创建假人");
            openList(viewer, 0, 0);
            return;
        }

        if (!BotNamePrefix.isDisplayNameValid(name)) {
            viewer.sendPlainMessage("名字过长，最长 " + BotNamePrefix.maxDisplayNameLength() + " 个字符");
            openList(viewer, 0, 0);
            return;
        }

        if (!name.matches("[A-Za-z0-9_]+")) {
            viewer.sendPlainMessage("名字只能包含字母、数字和下划线");
            openList(viewer, 0, 0);
            return;
        }

        String realName = BotNamePrefix.getBotRealName(name);
        if (TainBotAdminCommand.getOwnerOf(realName) != null || BotManager.getBot(realName).isPresent()) {
            viewer.sendPlainMessage("这个名字已经被占用，请换一个");
            openList(viewer, 0, 0);
            return;
        }

        double cost = TainBotAdminCommand.createCost();
        if (!EconomyCompat.charge(viewer, cost)) {
            viewer.sendPlainMessage("金币不足，创建假人需要 " + formatCost(cost)
                + " 金币（当前余额 " + formatCost(EconomyCompat.balance(viewer)) + "）");
            openList(viewer, 0, 0);
            return;
        }

        TainBotAdminCommand.setOwner(viewer.getUniqueId(), realName);
        viewer.sendPlainMessage("假人 " + name + " 创建成功，已扣除 " + formatCost(cost)
            + " 金币，档案已保存到列表");
        viewer.sendPlainMessage("点击「召唤上线」即可让它出现，召唤时预扣 "
            + formatCost(BotBilling.hourlyCost()) + " 金币，之后每小时预扣 "
            + formatCost(BotBilling.hourlyCost()) + " 金币，下线不退");

        Archive archive = archiveOf(realName);
        if (archive == null) {
            openList(viewer, 0, 0);
        } else {
            openDetail(viewer, archive, 0, 0);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        PendingInput input = PENDING_INPUT.remove(player.getUniqueId());
        if (input == null) {
            return;
        }

        if (System.currentTimeMillis() > input.expiresAt()) {
            return;
        }

        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        if (input.kind() == InputKind.CREATE) {
            player.getScheduler().run(TianBotPlugin.instance,
                task -> completeCreate(player, text), null);
            return;
        }

        Bot bot = BotManager.getBot(input.botName()).orElse(null);
        if (bot == null) {
            player.getScheduler().run(TianBotPlugin.instance,
                task -> player.sendPlainMessage("假人已下线，操作取消"), null);
            return;
        }

        player.getScheduler().run(TianBotPlugin.instance, task -> {
            try {
                if (input.kind() == InputKind.SCRIPT) {
                    bot.runScript(text);
                    player.sendPlainMessage("已让假人执行脚本");
                } else {
                    bot.say(text);
                    player.sendPlainMessage("已让假人说出: " + text);
                }
            } catch (Throwable error) {
                player.sendPlainMessage("执行失败: " + error.getMessage());
            }
        }, null);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        PENDING_INPUT.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBotQuit(BotQuitEvent event) {
        if (event.getBot() == null) {
            return;
        }

        String botName = event.getBot().name();
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            runOnViewer(viewer, () -> {
                if (viewer.getOpenInventory().getTopInventory().getHolder() instanceof Holder holder
                    && botName.equals(holder.botName)) {
                    Archive archive = archiveOf(botName);
                    if (archive == null) {
                        viewer.closeInventory();
                    } else {
                        refresh(viewer, holder, archive);
                    }
                }
            });
        }
    }

    private static void runOnViewer(Player viewer, Runnable task) {
        try {
            viewer.getScheduler().run(TianBotPlugin.instance, scheduled -> task.run(), null);
        } catch (Throwable ignored) {
            task.run();
        }
    }

    // ---------------------------------------------------------------- utilities

    private static String formatCost(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private static void fill(Inventory inventory, Material material) {
        ItemStack filler = new ItemStack(material);
        ItemMeta meta = filler.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(" ").decoration(TextDecoration.ITALIC, false));
            filler.setItemMeta(meta);
        }

        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler.clone());
        }
    }

    private static ItemStack button(String action, Material material, String name, String... lore) {
        return item(action, null, material, name, List.of(lore));
    }

    private static ItemStack actionButton(String action, Bot bot, Material material, String label) {
        int mask = switch (action) {
            case "attack" -> ActionState.ATTACK;
            case "right" -> ActionState.RIGHT;
            default -> ActionState.PLACE;
        };
        boolean active = (flags(bot) & mask) != 0;
        return button(action, active ? Material.LIME_STAINED_GLASS_PANE : material,
            label + (active ? "（已开启）" : "（未开启）"),
            active ? "点击关闭" : "点击开启");
    }

    private static int flags(Bot bot) {
        return bot == null ? 0 : ActionState.of(bot.name());
    }

    private static ItemStack item(String action, String target, Material material,
                                  String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(name).decoration(TextDecoration.ITALIC, false));
            List<Component> components = lore.stream()
                .map(line -> (Component) Component.text(line).decoration(TextDecoration.ITALIC, false))
                .toList();
            meta.lore(components);
            if (actionKey != null && action != null) {
                meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
            }

            if (targetKey != null && target != null) {
                meta.getPersistentDataContainer().set(targetKey, PersistentDataType.STRING, target);
            }

            item.setItemMeta(meta);
        }

        return item;
    }

    private static String tagOf(ItemStack item) {
        if (item == null || actionKey == null) {
            return null;
        }

        ItemMeta meta = item.getItemMeta();
        return meta == null ? null : meta.getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
    }

    private static String targetOf(ItemStack item) {
        if (item == null || targetKey == null) {
            return null;
        }

        ItemMeta meta = item.getItemMeta();
        return meta == null ? null : meta.getPersistentDataContainer().get(targetKey, PersistentDataType.STRING);
    }

    private static String actionText(int flags) {
        if (flags == 0) {
            return "无";
        }

        List<String> actions = new ArrayList<>();
        if ((flags & ActionState.ATTACK) != 0) {
            actions.add("攻击");
        }

        if ((flags & ActionState.PLACE) != 0) {
            actions.add("放置");
        }

        if ((flags & ActionState.RIGHT) != 0) {
            actions.add("长按右键");
        }

        return String.join(" / ", actions);
    }
}
