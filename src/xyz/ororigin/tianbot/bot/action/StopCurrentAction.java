package xyz.ororigin.tianbot.bot.action;

import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

public class StopCurrentAction extends Action {
   private final ActionHandler handler;

   public StopCurrentAction(ActionHandler handler) {
      this.handler = handler;
   }

   @Override
   public void exec(ServerPlayer player, Consumer<FinishReason> onFinished) {
      this.handler.doStopCurrent();
      onFinished.accept(FinishReason.SUCCESS);
   }
}
