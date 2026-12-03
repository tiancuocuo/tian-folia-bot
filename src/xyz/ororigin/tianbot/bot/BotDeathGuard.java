package xyz.ororigin.tianbot.bot;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import xyz.ororigin.tianbot.TianBotPlugin;

/**
 * 假人可以被玩家打死，但「血量归零」时直接下线，不进入原版死亡流程。
 *
 * <p>这样既满足「打死假人 = 假人下线」，又避免假人死亡事件触发其他插件
 * （例如 CraftEngine 的 EntityDeathLootListener 会在非它管理的实体上抛 NPE）。</p>
 */
public final class BotDeathGuard implements Listener {
    public static void init(TianBotPlugin plugin) {
        Bukkit.getPluginManager().registerEvents(new BotDeathGuard(), plugin);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLethalDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        Bot bot = BotManager.getBot(player.getUniqueId()).orElse(null);
        if (bot == null || !bot.isSpawned()) {
            return;
        }

        double remaining = player.getHealth() + player.getAbsorptionAmount() - event.getFinalDamage();
        if (remaining > 0.0D) {
            return;
        }

        // 先取消这次伤害，避免进入 die() -> PlayerDeathEvent，再让假人下线。
        event.setCancelled(true);
        player.getScheduler().runDelayed(TianBotPlugin.instance, task -> {
            if (bot.isSpawned()) {
                bot.logout();
            }
        }, null, 1L);
    }

    /** 兜底：若假人仍进入死亡流程（例如 /kill），清掉落并立即下线。 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Bot bot = BotManager.getBot(event.getEntity().getUniqueId()).orElse(null);
        if (bot == null) {
            return;
        }

        event.getDrops().clear();
        event.setDroppedExp(0);
        event.deathMessage(null);
        Player player = event.getEntity();
        player.getScheduler().runDelayed(TianBotPlugin.instance, task -> {
            if (bot.isSpawned() || bot.serverPlayer != null) {
                bot.logout();
            }
        }, null, 1L);
    }
}
