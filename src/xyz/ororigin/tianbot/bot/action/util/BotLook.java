package xyz.ororigin.tianbot.bot.action.util;

import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

public final class BotLook {
   private BotLook() {
   }

   public static void lookAt(ServerPlayer player, Vec3 target) {
      player.lookAt(Anchor.EYES, target);
   }

   public static void lookAt(ServerPlayer player, Entity target) {
      lookAt(player, target.getEyePosition());
   }

   public static Vec3 getEyePosition(Entity entity) {
      return entity.getEyePosition(1.0F);
   }

   public static Vec3 getLookVector(Entity entity) {
      return entity.getViewVector(1.0F);
   }

   public static Vec2 yawPitchTo(Entity source, Vec3 target) {
      Vec3 from = source.getEyePosition();
      double xd = target.x - from.x;
      double yd = target.y - from.y;
      double zd = target.z - from.z;
      double horizontal = Math.sqrt(xd * xd + zd * zd);
      float pitch = Mth.wrapDegrees((float)(-(Mth.atan2(yd, horizontal) * (180.0 / Math.PI))));
      float yaw = Mth.wrapDegrees((float)(Mth.atan2(zd, xd) * (180.0 / Math.PI)) - 90.0F);
      return new Vec2(yaw, pitch);
   }

   public static Direction getFacing(Entity entity) {
      return Direction.getApproximateNearest(entity.getViewVector(1.0F));
   }
}
