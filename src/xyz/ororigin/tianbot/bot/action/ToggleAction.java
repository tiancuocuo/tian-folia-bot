package xyz.ororigin.tianbot.bot.action;

import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

public abstract class ToggleAction extends Action {
   public abstract void release(ServerPlayer var1, Consumer<FinishReason> var2);

   public abstract Class<? extends Action> undoActionClass();
}
