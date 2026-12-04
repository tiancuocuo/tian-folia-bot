package xyz.ororigin.tianbot.utils;

import java.lang.reflect.Method;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import xyz.ororigin.tianbot.TianBotPlugin;

/**
 * 金币接口，自动选择可用后端：
 *
 * <ol>
 *   <li><b>Vault</b>：标准做法，适用于 EssentialsX 等直接注册 Vault Economy 的经济插件。</li>
 *   <li><b>CMI 直连</b>：CMI 的经济要暴露给 Vault 必须额外安装 CMIInjector 或定制 Vault，
 *       很多服没有装，所以这里直接用反射调用 CMI 自己的账户接口。</li>
 * </ol>
 *
 * <p>两者都不可用时视为免费（不扣费、不阻塞假人功能）。</p>
 */
public final class EconomyCompat {
    private enum Backend { NONE, VAULT, CMI }

    private static final long RETRY_DELAY_TICKS = 100L;
    private static final int MAX_RETRIES = 6;
    private static final long LAZY_RETRY_INTERVAL_MS = 5_000L;

    private static volatile Backend backend = Backend.NONE;
    private static volatile long lastAttemptAt;

    // Vault
    private static volatile Object vaultEconomy;
    private static volatile Method vaultHas;
    private static volatile Method vaultWithdraw;
    private static volatile Method vaultDeposit;
    private static volatile Method vaultBalance;

    // CMI
    private static volatile Object cmiPlayerManager;
    private static volatile Method cmiGetUser;
    private static volatile Method cmiHasMoney;
    private static volatile Method cmiGetAccount;
    private static volatile Method cmiBalance;
    private static volatile Method cmiWithdraw;
    private static volatile Method cmiDeposit;

    private EconomyCompat() {
    }

    public static void init(TianBotPlugin plugin) {
        reset();
        if (!plugin.getConfig().getBoolean("economy.enabled", true)) {
            plugin.getLogger().info("经济系统已在 config (economy.enabled) 中关闭，创建与计费不扣金币");
            return;
        }

        if (!detect(plugin, false)) {
            plugin.getLogger().info("经济系统暂未就绪，稍后自动重试");
            retry(plugin, 1);
        }
    }

    private static void retry(TianBotPlugin plugin, int attempt) {
        if (backend != Backend.NONE || attempt > MAX_RETRIES) {
            return;
        }

        Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> {
            // 前两次只等 Vault（正常服 CMI/Essentials 会稍后注册 Economy）；
            // 多次失败后才尝试 CMI 直连，避免 CMI 初始化早期抛出无意义的错误日志。
            if (detect(plugin, attempt >= 2)) {
                return;
            }

            retry(plugin, attempt + 1);
        }, RETRY_DELAY_TICKS);
    }

    private static boolean detect(TianBotPlugin plugin, boolean allowCmi) {
        lastAttemptAt = System.currentTimeMillis();
        if (detectVault(plugin)) {
            return true;
        }

        return allowCmi && detectCmi(plugin);
    }

    private static boolean detectVault(TianBotPlugin plugin) {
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

            vaultHas = economyClass.getMethod("has", OfflinePlayer.class, double.class);
            vaultWithdraw = economyClass.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            vaultDeposit = economyClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            vaultBalance = economyClass.getMethod("getBalance", OfflinePlayer.class);
            vaultEconomy = provider;
            backend = Backend.VAULT;
            plugin.getLogger().info("已接入 Vault 经济系统，假人创建与在线将按配置扣除金币");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean detectCmi(TianBotPlugin plugin) {
        try {
            Class<?> cmiClass = Class.forName("com.Zrips.CMI.CMI");
            Object cmi = cmiClass.getMethod("getInstance").invoke(null);
            if (cmi == null) {
                return false;
            }

            Object economyManager = cmiClass.getMethod("getEconomyManager").invoke(cmi);
            Object enabled = economyManager.getClass().getMethod("isEnabled").invoke(economyManager);
            if (!(enabled instanceof Boolean flag) || !flag) {
                return false;
            }

            Object playerManager = cmiClass.getMethod("getPlayerManager").invoke(cmi);
            Class<?> userClass = Class.forName("com.Zrips.CMI.Containers.CMIUser");
            Class<?> accountClass = Class.forName("com.Zrips.CMI.Modules.Economy.CMIEconomyAcount");

            cmiGetUser = playerManager.getClass().getMethod("getUser", Class.forName("org.bukkit.OfflinePlayer"));
            cmiHasMoney = userClass.getMethod("hasMoney", Double.class);
            cmiGetAccount = userClass.getMethod("getEconomyAccount");
            cmiBalance = accountClass.getMethod("getBalance");
            cmiWithdraw = accountClass.getMethod("withdraw", double.class);
            cmiDeposit = accountClass.getMethod("deposit", double.class);
            cmiPlayerManager = playerManager;
            backend = Backend.CMI;
            plugin.getLogger().info("已接入 CMI 经济系统（直连），假人创建与在线将按配置扣除金币");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void lazyDetect() {
        TianBotPlugin plugin = TianBotPlugin.instance;
        if (plugin == null || backend != Backend.NONE) {
            return;
        }

        if (System.currentTimeMillis() - lastAttemptAt < LAZY_RETRY_INTERVAL_MS) {
            return;
        }

        if (!plugin.getConfig().getBoolean("economy.enabled", true)) {
            return;
        }

        detect(plugin, true);
    }

    public static boolean isAvailable() {
        if (backend == Backend.NONE) {
            lazyDetect();
        }

        return backend != Backend.NONE;
    }

    public static String backendName() {
        return switch (backend) {
            case VAULT -> "Vault";
            case CMI -> "CMI";
            default -> "无";
        };
    }

    public static double balance(OfflinePlayer player) {
        if (!isAvailable() || player == null) {
            return 0.0D;
        }

        try {
            if (backend == Backend.VAULT) {
                Object value = vaultBalance.invoke(vaultEconomy, player);
                return value instanceof Number number ? number.doubleValue() : 0.0D;
            }

            Object account = cmiAccount(player);
            if (account == null) {
                return 0.0D;
            }

            Object value = cmiBalance.invoke(account);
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
            if (backend == Backend.VAULT) {
                Object value = vaultHas.invoke(vaultEconomy, player, amount);
                return value instanceof Boolean result && result;
            }

            Object user = cmiUser(player);
            if (user == null) {
                return false;
            }

            Object value = cmiHasMoney.invoke(user, Double.valueOf(amount));
            return value instanceof Boolean result && result;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean withdraw(OfflinePlayer player, double amount) {
        if (!isAvailable() || player == null || amount <= 0.0D) {
            return true;
        }

        try {
            if (backend == Backend.VAULT) {
                Object response = vaultWithdraw.invoke(vaultEconomy, player, amount);
                return success(response);
            }

            if (!has(player, amount)) {
                return false;
            }

            Object account = cmiAccount(player);
            if (account == null) {
                return false;
            }

            Object before = cmiBalance.invoke(account);
            cmiWithdraw.invoke(account, amount);
            Object after = cmiBalance.invoke(account);
            return !(before instanceof Number b) || !(after instanceof Number a) || a.doubleValue() < b.doubleValue();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean deposit(OfflinePlayer player, double amount) {
        if (!isAvailable() || player == null || amount <= 0.0D) {
            return true;
        }

        try {
            if (backend == Backend.VAULT) {
                Object response = vaultDeposit.invoke(vaultEconomy, player, amount);
                return success(response);
            }

            Object account = cmiAccount(player);
            if (account == null) {
                return false;
            }

            cmiDeposit.invoke(account, amount);
            return true;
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

    private static Object cmiUser(OfflinePlayer player) throws ReflectiveOperationException {
        return cmiGetUser.invoke(cmiPlayerManager, player);
    }

    private static Object cmiAccount(OfflinePlayer player) throws ReflectiveOperationException {
        Object user = cmiUser(player);
        return user == null ? null : cmiGetAccount.invoke(user);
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
        backend = Backend.NONE;
        lastAttemptAt = 0L;
        vaultEconomy = null;
        vaultHas = null;
        vaultWithdraw = null;
        vaultDeposit = null;
        vaultBalance = null;
        cmiPlayerManager = null;
        cmiGetUser = null;
        cmiHasMoney = null;
        cmiGetAccount = null;
        cmiBalance = null;
        cmiWithdraw = null;
        cmiDeposit = null;
    }
}
