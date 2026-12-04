package xyz.ororigin.tianbot.utils;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import xyz.ororigin.tianbot.TianBotPlugin;

/**
 * Loads fake-player permission users through the LuckPerms API without adding a
 * compile-time dependency. AuthMe queries groups from PlayerJoinEvent, but fake
 * players never pass AsyncPlayerPreLoginEvent where LuckPerms would normally
 * load them.
 */
public final class LuckPermsCompat {
    private static final int LOAD_TIMEOUT_SECONDS = 5;
    private static volatile boolean enabled;
    private static volatile boolean available;
    private static volatile Object userManager;
    private static volatile Method loadUserMethod;
    private static volatile Method fallbackLoadMethod;
    private static volatile boolean loadUserAcceptsName;
    /** Warning categories already logged; each kind of warning is logged once per plugin lifetime. */
    private static final Set<String> WARNED_CATEGORIES = ConcurrentHashMap.newKeySet();

    private LuckPermsCompat() {
    }

    public static void init(TianBotPlugin plugin) {
        enabled = plugin.getConfig().getBoolean("luckperms.enabled", true);
        if (!enabled) {
            plugin.getLogger().info(Lang.get("log.luckperms-disabled"));
            return;
        }

        if (!detect()) {
            Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> detect(), 40L);
        }
    }

    public static boolean isAvailable() {
        return available;
    }

    /**
     * Starts loading the user and completes when LuckPerms has cached it.
     * A failure is logged but does not prevent the bot from spawning.
     *
     * @param username the bot's plain name; passed to {@code loadUser(UUID, String)} when the
     *                 API supports it, so that lookups by name (e.g. AuthMe's {@code getUser(String)})
     *                 also resolve for a UUID LuckPerms has never stored before.
     */
    public static CompletableFuture<Boolean> preload(UUID uuid, String username) {
        if (!enabled || uuid == null) {
            return CompletableFuture.completedFuture(true);
        }

        if (!available && !detect()) {
            return CompletableFuture.completedFuture(true);
        }

        CompletableFuture<Boolean> result = new CompletableFuture<>();
        try {
            Object rawFuture = loadUserAcceptsName
                ? loadUserMethod.invoke(userManager, uuid, username)
                : loadUserMethod.invoke(userManager, uuid);
            if (rawFuture instanceof CompletableFuture<?> future) {
                future.orTimeout(LOAD_TIMEOUT_SECONDS, TimeUnit.SECONDS).whenComplete((user, error) -> {
                    if (error != null) {
                        warn("LuckPerms user load timed out or failed: " + error);
                        result.complete(false);
                    } else {
                        result.complete(user != null);
                    }
                });
            } else {
                result.complete(rawFuture != null);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Throwable cause = error;
            if (error instanceof java.lang.reflect.InvocationTargetException invocation
                && invocation.getCause() != null) {
                cause = invocation.getCause();
            }

            warn("LuckPerms user load failed (" + cause.getClass().getSimpleName() + "): " + cause.getMessage());

            // 带名字加载失败（例如名字含非法字符）时，退回按 UUID 加载，至少让权限数据可用。
            if (loadUserAcceptsName && fallbackLoadMethod != null) {
                try {
                    Object fallback = fallbackLoadMethod.invoke(userManager, uuid);
                    if (fallback instanceof CompletableFuture<?> future) {
                        future.orTimeout(LOAD_TIMEOUT_SECONDS, TimeUnit.SECONDS).whenComplete((user, ignored) ->
                            result.complete(user != null));
                    } else {
                        result.complete(fallback != null);
                    }
                } catch (ReflectiveOperationException | RuntimeException fallbackError) {
                    result.complete(false);
                }
            } else {
                result.complete(false);
            }
        }

        return result;
    }

    private static boolean detect() {
        if (available) {
            return true;
        }

        try {
            Plugin plugin = Bukkit.getPluginManager().getPlugin("LuckPerms");
            if (plugin == null || !plugin.isEnabled()) {
                return false;
            }

            Class<?> providerClass = Class.forName("net.luckperms.api.LuckPermsProvider");
            Class<?> apiClass = Class.forName("net.luckperms.api.LuckPerms");
            Class<?> userManagerClass = Class.forName("net.luckperms.api.model.user.UserManager");
            Object api = providerClass.getMethod("get").invoke(null);
            Object manager = apiClass.getMethod("getUserManager").invoke(api);
            Method loadMethod;
            boolean acceptsName;
            Method noNameMethod = userManagerClass.getMethod("loadUser", UUID.class);
            try {
                loadMethod = userManagerClass.getMethod("loadUser", UUID.class, String.class);
                acceptsName = true;
            } catch (NoSuchMethodException ignored) {
                loadMethod = noNameMethod;
                acceptsName = false;
            }

            userManager = manager;
            loadUserMethod = loadMethod;
            fallbackLoadMethod = noNameMethod;
            loadUserAcceptsName = acceptsName;
            available = true;
            TianBotPlugin.instance.getLogger().info(Lang.get("log.luckperms-compat-enabled"));
            return true;
        } catch (ReflectiveOperationException | RuntimeException error) {
            warn("LuckPerms compatibility detection failed: " + error);
            return false;
        }
    }

    /**
     * Logs a warning once per category. The category is the text before the first ':' so that a
     * timeout, a load failure and a detection failure are each reported, while repeated failures
     * of the same kind (e.g. for every bot) do not spam the log.
     */
    private static void warn(String message) {
        if (TianBotPlugin.instance == null) {
            return;
        }
        int separator = message.indexOf(':');
        String category = separator < 0 ? message : message.substring(0, separator);
        if (WARNED_CATEGORIES.add(category)) {
            TianBotPlugin.instance.getLogger().warning(message);
        }
    }

    public static synchronized void reset() {
        enabled = false;
        available = false;
        userManager = null;
        loadUserMethod = null;
        fallbackLoadMethod = null;
        loadUserAcceptsName = false;
        WARNED_CATEGORIES.clear();
    }
}
