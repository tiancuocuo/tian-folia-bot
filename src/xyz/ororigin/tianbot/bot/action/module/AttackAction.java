package xyz.ororigin.tianbot.bot.action.module;

import ca.spottedleaf.moonrise.common.util.TickThread;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;
import xyz.ororigin.tianbot.bot.action.ActionResource;
import xyz.ororigin.tianbot.bot.action.FinishReason;
import xyz.ororigin.tianbot.bot.action.PersistentAction;
import xyz.ororigin.tianbot.bot.action.util.BotTracer;

public class AttackAction extends PersistentAction {
   private final AttackAction.Mode mode;
   private final int interval;
   private int count;
   private int next;
   private BlockPos currentBlock;
   private int blockHitDelay;
   private float curBlockDamageMP;

   private AttackAction(AttackAction.Mode mode, int interval) {
      super(false, 0L);
      this.mode = mode;
      this.interval = interval;
      this.next = interval;
   }

   public static AttackAction once() {
      return new AttackAction(AttackAction.Mode.ONCE, 1);
   }

   public static AttackAction continuous() {
      return new AttackAction(AttackAction.Mode.CONTINUOUS, 1);
   }

   public static AttackAction interval(int ticks) {
      return new AttackAction(AttackAction.Mode.INTERVAL, ticks);
   }

   @Override
   public Set<ActionResource> occupiedResources() {
      return Set.of(ActionResource.LEFT_CLICK);
   }

   @Override
   protected void onStart() {
      this.count = 0;
      this.next = this.interval;
      this.currentBlock = null;
      this.blockHitDelay = 0;
      this.curBlockDamageMP = 0.0F;
   }

   @Override
   protected void onTick() {
      ServerPlayer player = this.player();
      if (player != null && !player.isRemoved()) {
         this.next--;
         if (this.next <= 0) {
            if (this.interval == 1 && this.mode != AttackAction.Mode.CONTINUOUS) {
               this.inactiveTick();
            }

            this.executeAttack();
            this.count++;
            if (this.mode == AttackAction.Mode.ONCE) {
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

   private boolean executeAttack() {
      ServerPlayer player = this.player();
      if (player == null) {
         return false;
      } else {
         HitResult hit = this.getTarget(player);
         if (hit != null && hit.getType() != Type.MISS) {
            switch (hit.getType()) {
               case ENTITY:
                  EntityHitResult entityHit = (EntityHitResult)hit;
                  Entity target = entityHit.getEntity();
                  if (this.mode != AttackAction.Mode.CONTINUOUS) {
                     if (!TickThread.isTickThreadFor(target)) {
                        return false;
                     }

                     player.attack(target);
                     SwingCompat.swing(player, InteractionHand.MAIN_HAND);
                  }

                  player.resetAttackStrengthTicker();
                  player.resetLastActionTime();
                  return true;
               case BLOCK:
                  if (this.blockHitDelay > 0) {
                     this.blockHitDelay--;
                     return false;
                  } else {
                     BlockHitResult blockHit = (BlockHitResult)hit;
                     BlockPos pos = blockHit.getBlockPos();
                     Direction side = blockHit.getDirection();
                     if (player.blockActionRestricted(player.level(), pos, player.gameMode.getGameModeForPlayer())) {
                        return false;
                     } else {
                        if (this.currentBlock != null && player.level().getBlockState(this.currentBlock).isAir()) {
                           this.currentBlock = null;
                           return false;
                        }

                        BlockState state = player.level().getBlockState(pos);
                        boolean blockBroken = false;
                        if (player.gameMode.getGameModeForPlayer().isCreative()) {
                           player.gameMode.handleBlockBreakAction(pos, Action.START_DESTROY_BLOCK, side, player.level().getMaxY(), -1);
                           this.blockHitDelay = 5;
                           blockBroken = true;
                        } else if (this.currentBlock != null && this.currentBlock.equals(pos)) {
                           this.curBlockDamageMP = this.curBlockDamageMP + state.getDestroyProgress(player, player.level(), pos);
                           if (this.curBlockDamageMP >= 1.0F) {
                              player.gameMode.handleBlockBreakAction(pos, Action.STOP_DESTROY_BLOCK, side, player.level().getMaxY(), -1);
                              this.currentBlock = null;
                              this.blockHitDelay = 5;
                              blockBroken = true;
                           }

                           player.level().destroyBlockProgress(-1, pos, (int)(this.curBlockDamageMP * 10.0F));
                        } else {
                           if (this.currentBlock != null) {
                              player.gameMode.handleBlockBreakAction(this.currentBlock, Action.ABORT_DESTROY_BLOCK, side, player.level().getMaxY(), -1);
                           }

                           player.gameMode.handleBlockBreakAction(pos, Action.START_DESTROY_BLOCK, side, player.level().getMaxY(), -1);
                           boolean notAir = !state.isAir();
                           if (notAir && this.curBlockDamageMP == 0.0F) {
                              state.attack(player.level(), pos, player);
                           }

                           if (notAir && state.getDestroyProgress(player, player.level(), pos) >= 1.0F) {
                              this.currentBlock = null;
                              blockBroken = true;
                           } else {
                              this.currentBlock = pos;
                              this.curBlockDamageMP = 0.0F;
                           }
                        }

                        player.resetLastActionTime();
                        SwingCompat.swing(player, InteractionHand.MAIN_HAND);
                        return blockBroken;
                     }
                  }
               default:
                  return false;
            }
         } else {
            return false;
         }
      }
   }

   private void inactiveTick() {
      ServerPlayer player = this.player();
      if (player != null && this.currentBlock != null) {
         player.level().destroyBlockProgress(-1, this.currentBlock, -1);
         player.gameMode.handleBlockBreakAction(this.currentBlock, Action.ABORT_DESTROY_BLOCK, Direction.DOWN, player.level().getMaxY(), -1);
         this.currentBlock = null;
      }
   }

   public static enum Mode {
      ONCE,
      CONTINUOUS,
      INTERVAL;
   }
}
