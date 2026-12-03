package xyz.ororigin.tianbot.bot.action.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class BotLineOfSight {
   private BotLineOfSight() {
   }

   public static boolean hasLineOfSight(LivingEntity source, Entity target) {
      return source.hasLineOfSight(target);
   }

   public static boolean isVisible(Entity source, Vec3 targetPos, Block blockCtx, Fluid fluidCtx) {
      Vec3 eye = source.getEyePosition();
      BlockHitResult hit = source.level().clip(new ClipContext(eye, targetPos, blockCtx, fluidCtx, source));
      return hit.getType() == Type.MISS ? true : hit.getLocation().distanceToSqr(eye) >= eye.distanceToSqr(targetPos);
   }

   public static boolean isVisible(Entity source, Vec3 targetPos) {
      return isVisible(source, targetPos, Block.COLLIDER, Fluid.NONE);
   }
}
