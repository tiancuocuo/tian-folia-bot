package xyz.ororigin.tianbot.bot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import xyz.ororigin.tianbot.TianBotPlugin;
import xyz.ororigin.tianbot.command.TainBotAdminCommand;
import xyz.ororigin.tianbot.utils.EconomyCompat;

/**
 * 假人在线计费。
 *
 * <p>规则：假人上线后每满 1 小时扣一次「每小时费用」（例如 6 金币）。
 * 上线 1 小时整扣第一次，上线 1 小时 01 分仍只扣过一次，满 2 小时再扣第二次。</p>
 *
 * <p>主人余额不足时，假人会被自动下线并通知主人在线时告知。</p>
 */
public final class BotBilling {
    private static final Map<String, Long> ONLINE_SINCE = new ConcurrentHashMap<>();
    private static final Map<String, Integer> BILLED_HOURS = new ConcurrentHashMap<>();
    private static long hourlyCost = 6L;
    private static int checkPeriodTicks = 1200;

    private BotBilling() {
    }

    public static void init(TianBotPlugin plugin) {
        hourlyCost = Math.max(0L, plugin.getConfig().getLong("economy.hourly-cost", 6L));
        checkPeriodTicks = Math.max(20, plugin.getConfig().getInt("economy.check-period-seconds", 60) * 20);
        if (hourlyCost <= 0L) {
            return;
        }

        Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> tick(), 200L, checkPeriodTicks);
    }

    /** 每 60 秒检查一次，按整小时扣费。 */
    public static void tick() {
        Map<String, Bot> online = new HashMap<>();
        for (Bot bot : BotManager.bots()) {
            if (bot != null && bot.isSpawned()) {
                online.put(bot.name(), bot);
            }
        }

        // 已下线的假人清除计时，下次上线重新从 0 开始。
        ONLINE_SINCE.keySet().retainAll(online.keySet());
        BILLED_HOURS.keySet().retainAll(online.keySet());

        long now = System.currentTimeMillis();
        for (Map.Entry<String, Bot> entry : online.entrySet()) {
            String name = entry.getKey();
            long since = ONLINE_SINCE.computeIfAbsent(name, key -> now);
            int billed = BILLED_HOURS.getOrDefault(name, 0);
            long hours = (now - since) / 3_600_000L;
            if (hours <= billed) {
                continue;
            }

            Bot bot = entry.getValue();
            while (billed < hours) {
                if (!chargeHour(bot)) {
                    evict(bot);
                    break;
                }

                billed++;
                BILLED_HOURS.put(name, billed);
            }
        }
    }

    private static boolean chargeHour(Bot bot) {
        if (hourlyCost <= 0L) {
            return true;
        }

        UUID owner = TainBotAdminCommand.getOwnerOf(bot.name());
        if (owner == null) {
            return true;
        }

        OfflinePlayer player = Bukkit.getOfflinePlayer(owner);
        if (EconomyCompat.charge(player, hourlyCost)) {
            Player online = player.getPlayer();
            if (online != null) {
                online.sendPlainMessage("假人 " + bot.name() + " 在线满 1 小时，已扣除 "
                    + format(hourlyCost) + " 金币（余额 " + format(EconomyCompat.balance(player)) + "）");
            }

            return true;
        }

        return false;
    }

    private static void evict(Bot bot) {
        String name = bot.name();
        ONLINE_SINCE.remove(name);
        BILLED_HOURS.remove(name);
        if (TianBotPlugin.getApi() != null) {
            TianBotPlugin.getApi().stopBot(name);
        }

        UUID owner = TainBotAdminCommand.getOwnerOf(name);
        if (owner != null) {
            Player online = Bukkit.getPlayer(owner);
            if (online != null) {
                online.sendPlainMessage("假人 " + name + " 因金币不足已自动下线（每小时 "
                    + format(hourlyCost) + " 金币）");
            }
        }
    }

    /** 假人下线后立即清除计时。 */
    public static void forget(String botName) {
        if (botName == null) {
            return;
        }

        ONLINE_SINCE.remove(botName);
        BILLED_HOURS.remove(botName);
    }

    public static long hourlyCost() {
        return hourlyCost;
    }

    private static String format(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    public static void reset() {
        ONLINE_SINCE.clear();
        BILLED_HOURS.clear();
        hourlyCost = 6L;
    }
}
