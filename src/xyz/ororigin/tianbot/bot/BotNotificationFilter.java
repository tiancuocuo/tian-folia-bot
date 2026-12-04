package xyz.ororigin.tianbot.bot;

import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import xyz.ororigin.tianbot.TianBotPlugin;

/**
 * 过滤假人产生的、玩家不需要的通知。
 *
 * <p>假人上线时可能触发「获得进度 / has made the advancement …」的全服广播，
 * 这类系统消息对真人无意义且会刷屏。这里在事件阶段把假人的进度广播内容置空，
 * 从而不向全服播报（不影响假人自身进度数据）。</p>
 */
public final class BotNotificationFilter implements Listener {

    public static void init(TianBotPlugin plugin) {
        Bukkit.getPluginManager().registerEvents(new BotNotificationFilter(), plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        if (event.getPlayer() == null) {
            return;
        }

        if (BotManager.getBot(event.getPlayer().getUniqueId()).isPresent()) {
            // 置空广播消息：不再向全服发送 "[bot]xxx has made the advancement …"
            try {
                event.message(null);
            } catch (Throwable ignored) {
            }
        }
    }
}
