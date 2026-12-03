package xyz.ororigin.tianbot.bot.action;

import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

public abstract class Action {
   public abstract void exec(ServerPlayer var1, Consumer<FinishReason> var2);

   public boolean isPersistent() {
      return false;
   }

   public boolean isBlocking() {
      return false;
   }

   public Set<ActionResource> occupiedResources() {
      return Set.of();
   }

   public Set<ActionResource> releasedResources() {
      return Set.of();
   }
}
