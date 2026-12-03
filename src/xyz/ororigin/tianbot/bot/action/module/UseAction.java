package xyz.ororigin.tianbot.bot.action.module;

import ca.spottedleaf.moonrise.common.util.TickThread;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResult.Success;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import xyz.ororigin.tianbot.bot.action.ActionResource;
import xyz.ororigin.tianbot.bot.action.FinishReason;
import xyz.ororigin.tianbot.bot.action.PersistentAction;
import xyz.ororigin.tianbot.bot.action.util.BotTracer;

public class UseAction extends PersistentAction {
   private final UseAction.Mode mode;
   private final int interval;
   private int count;
   private int next;
   private int itemUseCooldown;

   private UseAction(UseAction.Mode mode, int interval) {
      super(false, 0L);
      this.mode = mode;
      this.interval = interval;
      this.next = interval;
   }

   public static UseAction once() {
      return new UseAction(UseAction.Mode.ONCE, 1);
   }

   public static UseAction continuous() {
      return new UseAction(UseAction.Mode.CONTINUOUS, 1);
   }

   public static UseAction interval(int ticks) {
      return new UseAction(UseAction.Mode.INTERVAL, ticks);
   }

   @Override
   public Set<ActionResource> occupiedResources() {
      return Set.of(ActionResource.RIGHT_CLICK);
   }

   @Override
   protected void onStart() {
      this.count = 0;
      this.next = this.interval;
      this.itemUseCooldown = 0;
   }

   @Override
   protected void onTick() {
      ServerPlayer player = this.player();
      if (player != null && !player.isRemoved()) {
         this.next--;
         if (this.next <= 0) {
            if (this.interval == 1 && this.mode != UseAction.Mode.CONTINUOUS) {
               this.inactiveTick();
            }

            this.executeUse();
            this.count++;
            if (this.mode == UseAction.Mode.ONCE) {
               this.finish(FinishReason.SUCCESS);
               return;
            }

            this.next = this.interval;
         } else {
            this.inactiveTick();
         }
      } else {
         this.finish(FinishReason.FAILED);
      }
   }

   @Override
   protected void onFinish(FinishReason reason) {
      this.inactiveTick();
   }

   private HitResult getTarget(ServerPlayer player) {
      double reach = player.gameMode.isCreative() ? 5.0 : 4.5;
      return BotTracer.rayTrace(player, 1.0F, reach, false);
   }

   private boolean executeUse() {
      ServerPlayer player = this.player();
      if (player == null) {
         return false;
      } else if (this.itemUseCooldown > 0) {
         this.itemUseCooldown--;
         return false;
      } else if (player.isUsingItem()) {
         return true;
      } else {
         HitResult hit = this.getTarget(player);

         for (InteractionHand hand : InteractionHand.values()) {
            if (hit != null && hit.getType() == Type.BLOCK) {
               player.resetLastActionTime();
               BlockHitResult blockHit = (BlockHitResult)hit;
               BlockPos pos = blockHit.getBlockPos();
               Direction side = blockHit.getDirection();
               if (pos.getY() < player.level().getMaxY() - (side == Direction.UP ? 1 : 0) && player.level().mayInteract(player, pos)) {
                  InteractionResult result = player.gameMode.useItemOn(player, player.level(), player.getItemInHand(hand), hand, blockHit);
                  if (result instanceof Success) {
                     SwingCompat.swing(player, hand);
                     this.itemUseCooldown = 3;
                     return true;
                  }
               }
            } else if (hit != null && hit.getType() == Type.ENTITY) {
               player.resetLastActionTime();
               EntityHitResult entityHit = (EntityHitResult)hit;
               Entity target = entityHit.getEntity();
               if (!TickThread.isTickThreadFor(target)) {
                  return false;
               }

               boolean handWasEmpty = player.getItemInHand(hand).isEmpty();
               boolean itemFrameEmpty = target instanceof ItemFrame && ((ItemFrame)target).getItem().isEmpty();
               Vec3 relativeHitPos = entityHit.getLocation().subtract(target.getX(), target.getY(), target.getZ());
               if (target.interact(player, hand, relativeHitPos).consumesAction()) {
                  this.itemUseCooldown = 3;
                  return true;
               }

               if (player.interactOn(target, hand, relativeHitPos).consumesAction() && (!handWasEmpty || !itemFrameEmpty)) {
                  this.itemUseCooldown = 3;
                  return true;
               }
            }

            if (player.gameMode.useItem(player, player.level(), player.getItemInHand(hand), hand).consumesAction()) {
               player.resetLastActionTime();
               this.itemUseCooldown = 3;
               return true;
            }
         }

         return false;
      }
   }

   private void inactiveTick() {
      ServerPlayer player = this.player();
      if (player != null) {
         this.itemUseCooldown = 0;
         player.releaseUsingItem();
      }
   }

   public static enum Mode {
      ONCE,
      CONTINUOUS,
      INTERVAL;
   }
}
