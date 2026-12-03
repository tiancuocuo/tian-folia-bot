package xyz.ororigin.tianbot.bot.action.module;

import net.minecraft.server.level.ServerPlayer;
import xyz.ororigin.tianbot.bot.action.FinishReason;
import xyz.ororigin.tianbot.bot.action.PersistentAction;

public class WaitAction extends PersistentAction {
   private final int ticks;
   private int remaining;

   private WaitAction(int ticks) {
      super(true, 0L);
      this.ticks = ticks;
   }

   public static WaitAction of(int ticks) {
      return new WaitAction(Math.max(1, ticks));
   }

   @Override
   protected void onStart() {
      this.remaining = this.ticks;
   }

   @Override
   protected void onTick() {
      ServerPlayer player = this.player();
      if (player != null && !player.isRemoved()) {
         this.remaining--;
         if (this.remaining <= 0) {
            this.finish(FinishReason.SUCCESS);
         }
      } else {
         this.finish(FinishReason.FAILED);
      }
   }
}
