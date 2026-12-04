package xyz.ororigin.tianbot.bot.fakes;

import io.papermc.paper.adventure.PaperAdventure;
import io.papermc.paper.connection.DisconnectionReason;
import io.papermc.paper.threadedregions.RegionizedServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.core.SectionPos;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerKickEvent.Cause;
import org.bukkit.event.player.PlayerQuitEvent.QuitReason;
import xyz.ororigin.tianbot.TianBotPlugin;
import xyz.ororigin.tianbot.bot.Bot;
import xyz.ororigin.tianbot.utils.Lang;
import xyz.ororigin.tianbot.utils.PreventKickingCompat;

public class FakeServerGamePacketListenerImpl extends ServerGamePacketListenerImpl {
   public Bot bot;
   private boolean kickHandled;

   public FakeServerGamePacketListenerImpl(MinecraftServer server, Connection connection, ServerPlayer player, CommonListenerCookie cookie) {
      super(server, connection, player, cookie);
      // 修复：假人没有真实客户端，永远不会发送 ServerboundPlayerLoadedPacket，
      // 导致 hasClientLoaded() 长期为 false；而 26.3 的 ServerPlayer.isInvulnerableTo
      // 会因 !hasClientLoaded() 直接判定为「免疫伤害」，于是玩家攻击假人没有伤害。
      // 这里把假连接标记为「客户端已加载」，使假人恢复可被伤害。
      try {
         this.markClientLoaded();
      } catch (Throwable ignored) {
      }
   }

   @Override
   public boolean hasClientLoaded() {
      return true;
   }

   public void disconnect(DisconnectionDetails details) {
      if (this.bot != null && this.player != null && !this.player.isRemoved()) {
         ServerLevel level = this.player.level();
         if (level != null) {
            int chunkX = SectionPos.blockToSectionCoord(this.player.getBlockX());
            int chunkZ = SectionPos.blockToSectionCoord(this.player.getBlockZ());
            RegionizedServer.getInstance().taskQueue.queueOrExecuteTickTask(level, chunkX, chunkZ, () -> this.processKick(details));
         }
      }
   }

   private void processKick(DisconnectionDetails details) {
      if (!this.kickHandled && !this.player.isRemoved()) {
         if (PreventKickingCompat.shouldPrevent(this.bot, details.reason())) {
            TianBotPlugin.instance
               .getLogger()
               .info(
                  Lang.t(
                     "log.kick-prevented", "player", this.player.getScoreboardName(), "reason", details.reason() == null ? "" : details.reason().getString()
                  )
               );
         } else {
            Component leaveMessage = Component.translatable(
               "multiplayer.player.left", NamedTextColor.YELLOW, new ComponentLike[]{Component.text(this.player.getScoreboardName())}
            );
            Cause cause = details.disconnectionReason().<Cause>flatMap(DisconnectionReason::game).orElse(Cause.UNKNOWN);
            PlayerKickEvent event = new PlayerKickEvent(this.player.getBukkitEntity(), PaperAdventure.asAdventure(details.reason()), leaveMessage, cause);
            if (this.server.isRunning()) {
               ((CraftServer)Bukkit.getServer()).getPluginManager().callEvent(event);
            }

            if (!event.isCancelled()) {
               this.player.quitReason = QuitReason.KICKED;
               this.kickHandled = true;
               this.bot.kick(PaperAdventure.asVanilla(event.reason()), event.leaveMessage());
            }
         }
      }
   }

   public void send(Packet<?> packet) {
      if (packet instanceof ClientboundSetEntityMotionPacket motion && motion.id() == this.player.getId()) {
         ServerLevel level = this.player.level();
         if (level != null) {
            int chunkX = SectionPos.blockToSectionCoord(this.player.getBlockX());
            int chunkZ = SectionPos.blockToSectionCoord(this.player.getBlockZ());
            RegionizedServer.getInstance().taskQueue.queueTickTaskQueue(level, chunkX, chunkZ, () -> this.player.lerpMotion(motion.movement()));
         }
      }
   }
}
