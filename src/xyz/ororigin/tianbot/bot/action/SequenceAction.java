package xyz.ororigin.tianbot.bot.action;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import xyz.ororigin.tianbot.TianBotPlugin;
import xyz.ororigin.tianbot.bot.action.module.WaitAction;

public class SequenceAction extends Action {
   public static final long INFINITE = -1L;
   private final ActionHandler handler;
   private final List<Action> steps;
   private final long remainingLoops;
   private final int maxBurst;

   public SequenceAction(ActionHandler handler, List<Action> steps, long loops) {
      this(handler, steps, loops, TianBotPlugin.scriptMaxBurst);
   }

   public SequenceAction(ActionHandler handler, List<Action> steps, long loops, int maxBurst) {
      if (loops != 0L && loops >= -1L) {
         this.handler = handler;
         this.steps = List.copyOf(steps);
         this.remainingLoops = loops;
         this.maxBurst = Math.max(1, maxBurst);
      } else {
         throw new IllegalArgumentException("loops must be >= 1 or -1 (infinite), got " + loops);
      }
   }

   @Override
   public void exec(ServerPlayer player, Consumer<FinishReason> onFinished) {
      List<Action> expanded = new ArrayList<>();
      boolean hasBlocking = false;
      int burst = 0;

      for (Action step : this.steps) {
         if (step.isBlocking()) {
            expanded.add(step);
            burst = 0;
            hasBlocking = true;
         } else {
            if (burst >= this.maxBurst) {
               expanded.add(WaitAction.of(1));
               hasBlocking = true;
               burst = 0;
            }

            burst++;
            expanded.add(step);
         }
      }

      if (!hasBlocking) {
         expanded.add(WaitAction.of(1));
      }

      this.handler.enqueueActions(expanded);
      if (this.remainingLoops != 0L) {
         long next = this.remainingLoops == -1L ? -1L : this.remainingLoops - 1L;
         this.handler.enqueueActions(List.of(new SequenceAction(this.handler, this.steps, next, this.maxBurst)));
      }

      onFinished.accept(FinishReason.SUCCESS);
   }
}
