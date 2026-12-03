package xyz.ororigin.tianbot.bot;

import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * 让服务器列表（多人游戏界面）里的“在线人数”不含假人。
 *
 * <p>假人默认以 ghost 方式生成，本身就不在 {@code PlayerList#players} 里，人数天然不含它。
 * 这里再兜一层底：如果管理员用 {@code /player <假人> ghostmode false} 把假人放回玩家列表，
 * 就把这些“可见假人”的数量从 ping 人数里减掉，保证显示的数字始终是真实玩家数。</p>
 */
public final class PlayerCountListener implements Listener {
   @EventHandler(priority = EventPriority.HIGHEST)
   public void onPing(PaperServerListPingEvent event) {
      int visibleBots = 0;

      for (Bot bot : BotManager.bots()) {
         if (bot != null && bot.isVisible() && bot.isSpawned()) {
            visibleBots++;
         }
      }

      if (visibleBots > 0) {
         int shown = event.getNumPlayers();
         if (shown > 0) {
            event.setNumPlayers(Math.max(0, shown - visibleBots));
         }
      }
   }
}
