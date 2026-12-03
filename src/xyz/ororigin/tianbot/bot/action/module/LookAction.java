package xyz.ororigin.tianbot.bot.action.module;

import java.util.function.Consumer;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import xyz.ororigin.tianbot.bot.action.Action;
import xyz.ororigin.tianbot.bot.action.FinishReason;
import xyz.ororigin.tianbot.bot.action.util.BotLook;

public class LookAction extends Action {
   private final LookAction.Mode mode;
   private final Direction direction;
   private final float yaw;
   private final float pitch;
   private final Vec3 target;
   private FinishReason result;

   private LookAction(LookAction.Mode mode, Direction direction, float yaw, float pitch, Vec3 target) {
      this.mode = mode;
      this.direction = direction;
      this.yaw = yaw;
      this.pitch = pitch;
      this.target = target;
   }

   public static LookAction north() {
      return direction(Direction.NORTH);
   }

   public static LookAction south() {
      return direction(Direction.SOUTH);
   }

   public static LookAction east() {
      return direction(Direction.EAST);
   }

   public static LookAction west() {
      return direction(Direction.WEST);
   }

   public static LookAction up() {
      return direction(Direction.UP);
   }

   public static LookAction down() {
      return direction(Direction.DOWN);
   }

   public static LookAction direction(Direction direction) {
      return new LookAction(LookAction.Mode.DIRECTION, direction, 0.0F, 0.0F, null);
   }

   public static LookAction rotation(float yaw, float pitch) {
      return new LookAction(LookAction.Mode.ROTATION, null, yaw, pitch, null);
   }

   public static LookAction lookAt(Vec3 target) {
      return new LookAction(LookAction.Mode.AT, null, 0.0F, 0.0F, target);
   }

   public static LookAction turn(float deltaYaw, float deltaPitch) {
      return new LookAction(LookAction.Mode.TURN, null, deltaYaw, deltaPitch, null);
   }

   public FinishReason result() {
      return this.result;
   }

   @Override
   public void exec(ServerPlayer player, Consumer<FinishReason> onFinished) {
      FinishReason reason;
      try {
         if (player != null && !player.isRemoved()) {
            switch (this.mode) {
               case DIRECTION:
                  this.applyDirection(player);
                  break;
               case ROTATION:
                  this.applyRotation(player, this.yaw, this.pitch);
                  break;
               case AT:
                  BotLook.lookAt(player, this.target);
                  break;
               case TURN:
                  this.applyRotation(player, player.getYRot() + this.yaw, player.getXRot() + this.pitch);
            }

            reason = FinishReason.SUCCESS;
         } else {
            reason = FinishReason.FAILED;
         }
      } catch (Throwable var5) {
         reason = FinishReason.FAILED;
      }

      this.result = reason;
      onFinished.accept(reason);
   }

   private void applyDirection(ServerPlayer player) {
      switch (this.direction) {
         case NORTH:
            this.applyRotation(player, 180.0F, 0.0F);
            break;
         case SOUTH:
            this.applyRotation(player, 0.0F, 0.0F);
            break;
         case EAST:
            this.applyRotation(player, -90.0F, 0.0F);
            break;
         case WEST:
            this.applyRotation(player, 90.0F, 0.0F);
            break;
         case UP:
            this.applyRotation(player, player.getYRot(), -90.0F);
            break;
         case DOWN:
            this.applyRotation(player, player.getYRot(), 90.0F);
      }
   }

   private void applyRotation(ServerPlayer player, float yaw, float pitch) {
      player.setYRot(yaw % 360.0F);
      player.setXRot(Mth.clamp(pitch, -90.0F, 90.0F));
   }

   public static enum Mode {
      DIRECTION,
      ROTATION,
      AT,
      TURN;
   }
}
