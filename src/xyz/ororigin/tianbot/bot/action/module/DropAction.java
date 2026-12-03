package xyz.ororigin.tianbot.bot.action.module;

import net.minecraft.server.level.ServerPlayer;
import xyz.ororigin.tianbot.bot.action.FinishReason;
import xyz.ororigin.tianbot.bot.action.PersistentAction;

public class DropAction extends PersistentAction {
   private final DropAction.DropType type;
   private final DropAction.Mode mode;
   private final int interval;
   private int count;
   private int next;

   private DropAction(DropAction.DropType type, DropAction.Mode mode, int interval) {
      super(false, 0L);
      this.type = type;
      this.mode = mode;
      this.interval = interval;
      this.next = interval;
   }

   public static DropAction item() {
      return new DropAction(DropAction.DropType.ITEM, DropAction.Mode.ONCE, 1);
   }

   public static DropAction itemContinuous() {
      return new DropAction(DropAction.DropType.ITEM, DropAction.Mode.CONTINUOUS, 1);
   }

   public static DropAction itemInterval(int ticks) {
      return new DropAction(DropAction.DropType.ITEM, DropAction.Mode.INTERVAL, ticks);
   }

   public static DropAction stack() {
      return new DropAction(DropAction.DropType.STACK, DropAction.Mode.ONCE, 1);
   }

   public static DropAction stackContinuous() {
      return new DropAction(DropAction.DropType.STACK, DropAction.Mode.CONTINUOUS, 1);
   }

   public static DropAction stackInterval(int ticks) {
      return new DropAction(DropAction.DropType.STACK, DropAction.Mode.INTERVAL, ticks);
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
            boolean dropped = this.executeDrop(player);
            this.count++;
            if (this.mode == DropAction.Mode.ONCE) {
               this.finish(dropped ? FinishReason.SUCCESS : FinishReason.FAILED);
               return;
            }

            this.next = this.interval;
         }
      } else {
         this.finish(FinishReason.FAILED);
      }
   }

   private boolean executeDrop(ServerPlayer player) {
      player.resetLastActionTime();
      return player.drop(this.type == DropAction.DropType.STACK);
   }

   public static enum DropType {
      ITEM,
      STACK;
   }

   public static enum Mode {
      ONCE,
      CONTINUOUS,
      INTERVAL;
   }
}
