package xyz.ororigin.tianbot.bot.action.module;

import net.minecraft.server.level.ServerPlayer;
import xyz.ororigin.tianbot.bot.action.FinishReason;
import xyz.ororigin.tianbot.bot.action.PersistentAction;

public class JumpAction extends PersistentAction {
   private final JumpAction.Mode mode;
   private final int interval;
   private int count;
   private int next;

   private JumpAction(JumpAction.Mode mode, int interval) {
      super(false, 0L);
      this.mode = mode;
      this.interval = interval;
      this.next = interval;
   }

   public static JumpAction once() {
      return new JumpAction(JumpAction.Mode.ONCE, 1);
   }

   public static JumpAction continuous() {
      return new JumpAction(JumpAction.Mode.CONTINUOUS, 1);
   }

   public static JumpAction interval(int ticks) {
      return new JumpAction(JumpAction.Mode.INTERVAL, ticks);
   }

   @Override
   protected void onStart() {
      this.count = 0;
      this.next = this.interval;
   }

   @Override
   protected void onTick() {
      ServerPlayer player = this.player();
      if (player != null && !player.isRemoved()) {
         this.next--;
         if (this.next <= 0) {
            if (this.interval == 1 && this.mode != JumpAction.Mode.CONTINUOUS) {
               this.inactiveTick();
            }

            this.executeJump(player);
            this.count++;
            if (this.mode == JumpAction.Mode.ONCE) {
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

   private void executeJump(ServerPlayer player) {
      if (this.mode == JumpAction.Mode.ONCE) {
         if (player.onGround()) {
            player.jumpFromGround();
         } else if (!player.onClimbable()) {
            player.tryToStartFallFlying();
         }
      } else {
         player.setJumping(true);
      }
   }

   private void inactiveTick() {
      ServerPlayer player = this.player();
      if (player != null) {
         player.setJumping(false);
      }
   }

   public static enum Mode {
      ONCE,
      CONTINUOUS,
      INTERVAL;
   }
}
