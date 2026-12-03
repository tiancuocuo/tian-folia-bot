package xyz.ororigin.tianbot.bot;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * 假人自动补货：主手 / 副手的物品用完（变空）时，从背包（含其它快捷栏与主背包）
 * 里找同一种物品补到原来的位置（主手补到当前快捷栏）。
 */
public final class AutoRefill {
   private AutoRefill() {
   }

   public static void tick(Bot bot) {
      if (bot == null || bot.serverPlayer == null) {
         return;
      }

      Player player;
      try {
         player = (Player)bot.serverPlayer.getBukkitEntity();
      } catch (Throwable ignored) {
         return;
      }

      if (player == null) {
         return;
      }

      PlayerInventory inv;
      try {
         inv = player.getInventory();
      } catch (Throwable ignored) {
         return;
      }

      refill(bot, inv, true);
      refill(bot, inv, false);
   }

   private static void refill(Bot bot, PlayerInventory inv, boolean main) {
      ItemStack current;
      try {
         current = main ? inv.getItemInMainHand() : inv.getItemInOffHand();
      } catch (Throwable ignored) {
         return;
      }

      ItemStack last = main ? bot.autoRefillMain : bot.autoRefillOff;
      boolean empty = isEmpty(current);

      if (empty) {
         if (last == null || isEmpty(last)) {
            return;
         }

         ItemStack found = takeSimilar(inv, last, main);
         if (found != null) {
            try {
               if (main) {
                  inv.setItemInMainHand(found);
                  bot.autoRefillMain = found.clone();
               } else {
                  inv.setItemInOffHand(found);
                  bot.autoRefillOff = found.clone();
               }
            } catch (Throwable ignored) {
            }

            return;
         }

         if (main) {
            bot.autoRefillMain = null;
         } else {
            bot.autoRefillOff = null;
         }
      } else if (main) {
         if (bot.autoRefillMain == null || !bot.autoRefillMain.isSimilar(current)) {
            bot.autoRefillMain = current.clone();
         }
      } else if (bot.autoRefillOff == null || !bot.autoRefillOff.isSimilar(current)) {
         bot.autoRefillOff = current.clone();
      }
   }

   private static ItemStack takeSimilar(PlayerInventory inv, ItemStack template, boolean skipHeldSlot) {
      int held;
      try {
         held = inv.getHeldItemSlot();
      } catch (Throwable ignored) {
         held = -1;
      }

      for (int i = 0; i < 36; i++) {
         if (skipHeldSlot && i == held) {
            continue;
         }

         ItemStack slot;
         try {
            slot = inv.getItem(i);
         } catch (Throwable ignored) {
            continue;
         }

         if (isEmpty(slot) || !slot.isSimilar(template)) {
            continue;
         }

         ItemStack copy = slot.clone();
         try {
            inv.setItem(i, null);
         } catch (Throwable ignored) {
            continue;
         }

         return copy;
      }

      return null;
   }

   private static boolean isEmpty(ItemStack item) {
      return item == null || item.getType().isAir() || item.getAmount() <= 0;
   }
}
