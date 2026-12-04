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
 * <p>规则（全部为「预扣」，下线不退）：
 * 召唤上线时先扣 1 份费用，之后每满 1 小时再预扣下一份。
 * 例如每次 6 金币：召唤扣 6，上线满 1 小时再扣 6（覆盖第 2 小时），满 2 小时再扣 6，以此类推。</p>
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
            // 召唤时已预扣第 1 小时，所以上线即记为已付 1 小时；
            // 满 1 小时后才会扣第 2 笔，以此类推。
            int billed = BILLED_HOURS.getOrDefault(name, 1);
            long hours = (now - since) / 3_600_000L;
            if (billed > hours) {
                continue;
            }

            Bot bot = entry.getValue();
            while (billed <= hours) {
                if (!chargeHour(bot)) {
                    evict(bot);
                    break;
                }

                billed++;
                BILLED_HOURS.put(name, billed);
            }
        }
    }

    /**
     * 召唤上线时调用：记录计时起点，并标记第 1 小时已预付。
     */
    public static void markOnline(String botName) {
        if (botName == null) {
            return;
        }

        ONLINE_SINCE.put(botName, System.currentTimeMillis());
        BILLED_HOURS.put(botName, 1);
    }

    /**
     * 召唤前预扣第 1 小时费用。无主假人（控制台创建）不收费。
     *
     * @return false 表示主人余额不足，不应该召唤
     */
    public static boolean chargeSpawn(Bot bot) {
        if (hourlyCost <= 0L || bot == null) {
            return true;
        }

        UUID owner = TainBotAdminCommand.getOwnerOf(bot.name());
        if (owner == null) {
            return true;
        }

        return EconomyCompat.charge(Bukkit.getOfflinePlayer(owner), hourlyCost);
    }

    /** 给指定主人预扣首小时费用（GUI 召唤时使用）。 */
    public static boolean chargeSpawn(UUID owner) {
        if (hourlyCost <= 0L || owner == null) {
            return true;
        }

        boolean paid = EconomyCompat.charge(Bukkit.getOfflinePlayer(owner), hourlyCost);
        log("召唤预扣首小时 " + hourlyCost + " 金币 " + (paid ? "成功" : "失败（余额不足）")
            + "，owner=" + owner + "，余额=" + EconomyCompat.balance(Bukkit.getOfflinePlayer(owner)));
        return paid;
    }

    private static void log(String message) {
        if (TianBotPlugin.instance != null) {
            TianBotPlugin.instance.getLogger().info("[计费] " + message);
        }
    }

    /** 召唤失败时退还首小时费用。 */
    public static void refundSpawn(UUID owner) {
        if (hourlyCost <= 0L || owner == null) {
            return;
        }

        EconomyCompat.deposit(Bukkit.getOfflinePlayer(owner), hourlyCost);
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
            log("在线续费 " + hourlyCost + " 金币成功，假人=" + bot.name()
                + "，剩余余额=" + EconomyCompat.balance(player));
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
