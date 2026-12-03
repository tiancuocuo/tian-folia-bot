package xyz.ororigin.tianbot.bot.action.module;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import xyz.ororigin.tianbot.bot.action.FinishReason;
import xyz.ororigin.tianbot.bot.action.PersistentAction;

public class SwapHandAction extends PersistentAction {
   private final SwapHandAction.Mode mode;
   private final int interval;
   private int count;
   private int next;

   private SwapHandAction(SwapHandAction.Mode mode, int interval) {
      super(false, 0L);
      this.mode = mode;
      this.interval = interval;
      this.next = interval;
   }

   public static SwapHandAction once() {
      return new SwapHandAction(SwapHandAction.Mode.ONCE, 1);
   }

   public static SwapHandAction continuous() {
      return new SwapHandAction(SwapHandAction.Mode.CONTINUOUS, 1);
   }

   public static SwapHandAction interval(int ticks) {
      return new SwapHandAction(SwapHandAction.Mode.INTERVAL, ticks);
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
            this.executeSwap(player);
            this.count++;
            if (this.mode == SwapHandAction.Mode.ONCE) {
               this.finish(FinishReason.SUCCESS);
               return;
            }

            this.next = this.interval;
         }
      } else {
         this.finish(FinishReason.FAILED);
      }
   }

   private void executeSwap(ServerPlayer player) {
      player.resetLastActionTime();
      ItemStack offhand = player.getItemInHand(InteractionHand.OFF_HAND);
      player.setItemInHand(InteractionHand.OFF_HAND, player.getItemInHand(InteractionHand.MAIN_HAND));
      player.setItemInHand(InteractionHand.MAIN_HAND, offhand);
   }

   public static enum Mode {
      ONCE,
      CONTINUOUS,
      INTERVAL;
   }
}
