package xyz.ororigin.tianbot.bot.action.module;

import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import xyz.ororigin.tianbot.bot.action.ActionResource;
import xyz.ororigin.tianbot.bot.action.FinishReason;
import xyz.ororigin.tianbot.bot.action.PersistentAction;

public class MoveAction extends PersistentAction {
   private final float forward;
   private final float strafing;
   private final boolean stop;

   private MoveAction(float forward, float strafing, boolean stop) {
      super(false, 0L);
      this.forward = forward;
      this.strafing = strafing;
      this.stop = stop;
   }

   public static MoveAction forward() {
      return vector(1.0F, 0.0F);
   }

   public static MoveAction backward() {
      return vector(-1.0F, 0.0F);
   }

   public static MoveAction left() {
      return vector(0.0F, 1.0F);
   }

   public static MoveAction right() {
      return vector(0.0F, -1.0F);
   }

   public static MoveAction vector(float forward, float strafing) {
      return new MoveAction(forward, strafing, false);
   }

   public static MoveAction stop() {
      return new MoveAction(0.0F, 0.0F, true);
   }

   @Override
   public Set<ActionResource> occupiedResources() {
      return Set.of(ActionResource.MOVE);
   }

   @Override
   protected void onStart() {
      if (this.stop) {
         this.finish(FinishReason.SUCCESS);
      } else {
         this.applyMove();
      }
   }

   @Override
   protected void onTick() {
      ServerPlayer player = this.player();
      if (player != null && !player.isRemoved()) {
         this.applyMove();
      } else {
         this.finish(FinishReason.FAILED);
      }
   }

   @Override
   protected void onFinish(FinishReason reason) {
      ServerPlayer player = this.player();
      if (player != null) {
         player.zza = 0.0F;
         player.xxa = 0.0F;
      }
   }

   private void applyMove() {
      ServerPlayer player = this.player();
      if (player != null) {
         float vel = player.isShiftKeyDown() ? 0.3F : 1.0F;
         player.zza = this.forward * vel;
         player.xxa = this.strafing * vel;
      }
   }
}
