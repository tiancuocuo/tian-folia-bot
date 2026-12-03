package xyz.ororigin.tianbot.utils;

import java.lang.reflect.Method;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import xyz.ororigin.tianbot.TianBotPlugin;

/**
 * 通过反射接入 Vault 经济系统，不增加编译期依赖。
 *
 * <p>经济插件（CMI / Essentials 等）往往比本插件更晚向 Vault 注册 Economy，
 * 所以这里既在启用时重试，也在真正扣费前做一次惰性检测。</p>
 *
 * <p>没有安装 Vault 或没有经济实现时，所有扣费方法返回 true（视为免费），
 * 不影响假人功能本身。</p>
 */
public final class EconomyCompat {
    private static final long RETRY_DELAY_TICKS = 100L;
    private static final int MAX_RETRIES = 6;
    private static final long LAZY_RETRY_INTERVAL_MS = 5_000L;

    private static volatile boolean available;
    private static volatile Object economy;
    private static volatile Method hasMethod;
    private static volatile Method withdrawMethod;
    private static volatile Method depositMethod;
    private static volatile Method balanceMethod;
    private static volatile long lastAttemptAt;

    private EconomyCompat() {
    }

    public static void init(TianBotPlugin plugin) {
        reset();
        if (!plugin.getConfig().getBoolean("economy.enabled", true)) {
            plugin.getLogger().info("经济系统已在 config (economy.enabled) 中关闭，创建与计费不扣金币");
            return;
        }

        if (!detect(plugin)) {
            plugin.getLogger().info("经济系统暂未注册，稍后自动重试");
            retry(plugin, 1);
        }
    }

    private static void retry(TianBotPlugin plugin, int attempt) {
        if (available || attempt > MAX_RETRIES) {
            return;
        }

        Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> {
            if (detect(plugin)) {
                return;
            }

            retry(plugin, attempt + 1);
        }, RETRY_DELAY_TICKS);
    }

    private static boolean detect(TianBotPlugin plugin) {
        lastAttemptAt = System.currentTimeMillis();
        try {
            Class<?> economyClass = Class.forName("net.milkbowl.vault.economy.Economy");
            Method getRegistration = Bukkit.getServicesManager().getClass()
                .getMethod("getRegistration", Class.class);
            Object registration = getRegistration.invoke(Bukkit.getServicesManager(), economyClass);
            if (registration == null) {
                return false;
            }

            Object provider = registration.getClass().getMethod("getProvider").invoke(registration);
            if (provider == null) {
                return false;
            }

            hasMethod = economyClass.getMethod("has", OfflinePlayer.class, double.class);
            withdrawMethod = economyClass.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            depositMethod = economyClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            balanceMethod = economyClass.getMethod("getBalance", OfflinePlayer.class);
            economy = provider;
            available = true;
            plugin.getLogger().info("已接入 Vault 经济系统，假人创建与在线将按配置扣除金币");
            return true;
        } catch (Throwable error) {
            return false;
        }
    }

    /** Vault 未就绪时每 5 秒惰性重试一次，避免经济插件晚加载导致永久免费。 */
    private static void lazyDetect() {
        TianBotPlugin plugin = TianBotPlugin.instance;
        if (plugin == null || available) {
            return;
        }

        if (System.currentTimeMillis() - lastAttemptAt < LAZY_RETRY_INTERVAL_MS) {
            return;
        }

        if (!plugin.getConfig().getBoolean("economy.enabled", true)) {
            return;
        }

        detect(plugin);
    }

    public static boolean isAvailable() {
        if (!available) {
            lazyDetect();
        }

        return available && economy != null;
    }

    public static double balance(OfflinePlayer player) {
        if (!isAvailable() || player == null) {
            return 0.0D;
        }

        try {
            Object value = balanceMethod.invoke(economy, player);
            return value instanceof Number number ? number.doubleValue() : 0.0D;
        } catch (Throwable ignored) {
            return 0.0D;
        }
    }

    public static boolean has(OfflinePlayer player, double amount) {
        if (!isAvailable() || player == null || amount <= 0.0D) {
            return true;
        }

        try {
            Object value = hasMethod.invoke(economy, player, amount);
            return value instanceof Boolean result && result;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 扣除金币；经济系统不可用时视为成功，不阻塞假人功能。 */
    public static boolean withdraw(OfflinePlayer player, double amount) {
        if (!isAvailable() || player == null || amount <= 0.0D) {
            return true;
        }

        try {
            Object response = withdrawMethod.invoke(economy, player, amount);
            return success(response);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean deposit(OfflinePlayer player, double amount) {
        if (!isAvailable() || player == null || amount <= 0.0D) {
            return true;
        }

        try {
            Object response = depositMethod.invoke(economy, player, amount);
            return success(response);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 先检查余额再扣款，避免半成功状态。 */
    public static boolean charge(OfflinePlayer player, double amount) {
        if (!isAvailable() || player == null || amount <= 0.0D) {
            return true;
        }

        return has(player, amount) && withdraw(player, amount);
    }

    private static boolean success(Object response) {
        if (response == null) {
            return false;
        }

        try {
            Object value = response.getClass().getMethod("transactionSuccess").invoke(response);
            return value instanceof Boolean result && result;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static synchronized void reset() {
        available = false;
        economy = null;
        hasMethod = null;
        withdrawMethod = null;
        depositMethod = null;
        balanceMethod = null;
        lastAttemptAt = 0L;
    }
}
