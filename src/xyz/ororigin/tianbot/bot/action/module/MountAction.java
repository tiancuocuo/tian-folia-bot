package xyz.ororigin.tianbot.bot.action.module;

import ca.spottedleaf.moonrise.common.util.TickThread;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import xyz.ororigin.tianbot.bot.action.Action;
import xyz.ororigin.tianbot.bot.action.FinishReason;
import xyz.ororigin.tianbot.bot.action.ToggleAction;

public class MountAction extends ToggleAction {
   private final MountAction.Mode mode;
   private FinishReason result;

   private MountAction(MountAction.Mode mode) {
      this.mode = mode;
   }

   public static MountAction rideable() {
      return new MountAction(MountAction.Mode.RIDEABLE);
   }

   public static MountAction any() {
      return new MountAction(MountAction.Mode.ANY);
   }

   public FinishReason result() {
      return this.result;
   }

   @Override
   public void exec(ServerPlayer player, Consumer<FinishReason> onFinished) {
      FinishReason reason;
      try {
         reason = this.mount(player) ? FinishReason.SUCCESS : FinishReason.FAILED;
      } catch (Throwable var5) {
         reason = FinishReason.FAILED;
      }

      this.result = reason;
      onFinished.accept(reason);
   }

   private boolean mount(ServerPlayer player) {
      if (player != null && !player.isRemoved()) {
         List<Entity> entities;
         if (this.mode == MountAction.Mode.RIDEABLE) {
            entities = player.level()
               .getEntities(
                  player, player.getBoundingBox().inflate(3.0, 1.0, 3.0), ex -> ex instanceof Minecart || ex instanceof Boat || ex instanceof AbstractHorse
               );
         } else {
            entities = player.level().getEntities(player, player.getBoundingBox().inflate(3.0, 1.0, 3.0));
         }

         if (entities.isEmpty()) {
            return false;
         } else {
            Entity closest = null;
            double distance = Double.POSITIVE_INFINITY;
            Entity currentVehicle = player.getVehicle();

            for (Entity e : entities) {
               if (e != player && (currentVehicle == null || currentVehicle != e)) {
                  double dd = player.distanceToSqr(e);
                  if (dd < distance) {
                     distance = dd;
                     closest = e;
                  }
               }
            }

            if (closest == null) {
               return false;
            } else if (!TickThread.isTickThreadFor(closest)) {
               return false;
            } else {
               return closest instanceof AbstractHorse && this.mode == MountAction.Mode.RIDEABLE
                  ? ((AbstractHorse)closest).mobInteract(player, InteractionHand.MAIN_HAND).consumesAction()
                  : player.startRiding(closest, true, true);
            }
         }
      } else {
         return false;
      }
   }

   @Override
   public void release(ServerPlayer player, Consumer<FinishReason> onFinished) {
      DismountAction.once().exec(player, onFinished);
   }

   @Override
   public Class<? extends Action> undoActionClass() {
      return DismountAction.class;
   }

   public static enum Mode {
      RIDEABLE,
      ANY;
   }
}
