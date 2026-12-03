package xyz.ororigin.tianbot.bot;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import io.papermc.paper.event.player.PlayerUntrackEntityEvent;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public class GhostInfoListener implements Listener {
   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void onTrack(PlayerTrackEntityEvent event) {
      Bot bot = BotManager.botMap.get(event.getEntity().getUniqueId());
      if (bot != null && !bot.visible && bot.serverPlayer != null) {
         ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(Action.ADD_PLAYER, bot.serverPlayer);
         ((CraftPlayer)event.getPlayer()).getHandle().connection.send(packet);
         ((CraftPlayer)event.getPlayer()).getHandle().connection.send(new ClientboundPlayerInfoUpdatePacket(Action.UPDATE_LISTED, bot.serverPlayer));
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onUntrack(PlayerUntrackEntityEvent event) {
      Bot bot = BotManager.botMap.get(event.getEntity().getUniqueId());
      if (bot != null && !bot.visible && bot.serverPlayer != null) {
         ClientboundPlayerInfoRemovePacket packet = new ClientboundPlayerInfoRemovePacket(List.of(bot.serverPlayer.getUUID()));
         ((CraftPlayer)event.getPlayer()).getHandle().connection.send(packet);
      }
   }
}
