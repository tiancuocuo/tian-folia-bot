package xyz.ororigin.tianbot.utils;

import java.lang.reflect.Method;
import org.bukkit.Bukkit;
import xyz.ororigin.tianbot.TianBotPlugin;

/**
 * 让假人不出现在 TAB 插件的 Tab 列表里。
 *
 * <p>TAB 插件自己维护玩家列表（监听 PlayerJoinEvent），不依赖原版 PlayerList，
 * 因此仅靠 {@code ServerPlayer.allowsListing=false} 无法把它从 TAB 的 Tab 列表里去掉。</p>
 *
 * <p>TAB 6.x 的公开 API 没有「移除某个玩家」的方法，正确做法是实现并注册一个
 * {@code me.neznamy.tab.api.integration.VanishIntegration}（见 {@link TabVanishIntegration}），
 * 让 TAB 把假人当作「已隐身」。TAB 不存在或 API 不匹配时静默跳过，不影响假人功能。</p>
 *
 * <p>本类刻意只用反射引用 TAB 相关类，<b>不在自身字节码里直接 new / 强转 TAB 类型</b>，
 * 以免在没有 TAB 的环境下链接本类时抛 NoClassDefFoundError。</p>
 *
 * <p>TianBot 以 {@code load: STARTUP} 加载，早于 TAB；因此启动后会延迟重试几次，等 TAB 就绪。</p>
 */
public final class TabCompat {
    private static final long[] RETRY_DELAYS = new long[]{40L, 100L, 200L, 400L, 800L};
    private static final String VANISH_CLASS = "me.neznamy.tab.api.integration.VanishIntegration";
    private static final String IMPL_CLASS = "xyz.ororigin.tianbot.utils.TabVanishIntegration";
    /** 已注册的 VanishIntegration 实例（Object 持有）。 */
    private static volatile Object integration;
    private static volatile boolean available;
    private static volatile boolean initStarted;

    private TabCompat() {
    }

    public static synchronized void init(TianBotPlugin plugin) {
        if (initStarted) {
            return;
        }

        initStarted = true;
        if (tryRegister(plugin)) {
            return;
        }

        scheduleRetry(plugin, 0);
    }

    private static void scheduleRetry(TianBotPlugin plugin, int index) {
        if (index >= RETRY_DELAYS.length || available) {
            return;
        }

        try {
            long delay = RETRY_DELAYS[index];
            Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> {
                if (!available && tryRegister(plugin)) {
                    return;
                }
                scheduleRetry(plugin, index + 1);
            }, delay);
        } catch (Throwable ignored) {
        }
    }

    private static boolean tryRegister(TianBotPlugin plugin) {
        if (available) {
            return true;
        }

        try {
            // TAB 不存在时首先这里抛 ClassNotFoundException，直接跳过。
            Class.forName(VANISH_CLASS);
            // 反射实例化实现类，避免本类字节码直接引用 TAB 类型。
            Class<?> implClass = Class.forName(IMPL_CLASS);
            Object inst = implClass.getDeclaredConstructor().newInstance();
            Method register = implClass.getMethod("register");
            register.invoke(inst);
            integration = inst;
            available = true;
            plugin.getLogger().info("已接入 TAB：假人将从 Tab 列表隐藏（VanishIntegration）");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isAvailable() {
        return available;
    }

    /**
     * 兼容旧调用。假人的 Tab 隐藏现在由 {@link TabVanishIntegration} 统一处理，这里保留空实现。
     */
    public static void hide(String name) {
    }

    /**
     * 通过 TAB 内部 API 把某玩家从 Tab 列表彻底移除（兜底手段）。
     * TAB 6.2.1 的公开 API 没有移除方法，这里反射调用其内部
     * {@code me.neznamy.tab.shared.TAB#removePlayer(TabPlayer)}。
     * 任一环节失败都静默忽略。
     */
    public static void forceRemove(String name) {
        if (name == null) {
            return;
        }

        try {
            Class<?> tabClass = Class.forName("me.neznamy.tab.shared.TAB");
            Object tab = tabClass.getMethod("getInstance").invoke(null);
            if (tab == null) {
                return;
            }

            Object tabPlayer = tabClass.getMethod("getPlayer", String.class).invoke(tab, name);
            if (tabPlayer == null) {
                return;
            }

            Class<?> tabPlayerClass = Class.forName("me.neznamy.tab.shared.platform.TabPlayer");
            tabClass.getMethod("removePlayer", tabPlayerClass).invoke(tab, tabPlayer);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 按 UUID 把假人从 TAB 的内部数据里移除（TAB 就不会再把它列回 Tab 列表）。
     * 只删 TAB 内部结构，不发删除实体包，因此假人实体仍在、可渲染、可攻击。
     */
    public static void forceRemoveUuid(java.util.UUID uuid) {
        if (uuid == null) {
            return;
        }

        try {
            Class<?> tabClass = Class.forName("me.neznamy.tab.shared.TAB");
            Object tab = tabClass.getMethod("getInstance").invoke(null);
            if (tab == null) {
                return;
            }

            Object dataObj = tabClass.getMethod("getData").invoke(tab);
            if (!(dataObj instanceof java.util.Map<?, ?> data)) {
                return;
            }

            Object tabPlayer = data.get(uuid);
            if (tabPlayer == null) {
                return;
            }

            Class<?> tabPlayerClass = Class.forName("me.neznamy.tab.shared.platform.TabPlayer");
            tabClass.getMethod("removePlayer", tabPlayerClass).invoke(tab, tabPlayer);
        } catch (Throwable ignored) {
        }
    }

    public static synchronized void reset() {
        available = false;
        initStarted = false;
        Object inst = integration;
        integration = null;
        if (inst == null) {
            return;
        }

        try {
            Method unregister = inst.getClass().getMethod("unregister");
            unregister.invoke(inst);
        } catch (Throwable ignored) {
        }
    }
}
