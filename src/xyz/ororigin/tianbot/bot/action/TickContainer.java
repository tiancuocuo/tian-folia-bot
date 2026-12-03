package xyz.ororigin.tianbot.bot.action;

import java.util.UUID;

public record TickContainer(PersistentAction action, UUID id, int stateFlag) {
   public void runTick() {
      this.action.tick();
   }
}
