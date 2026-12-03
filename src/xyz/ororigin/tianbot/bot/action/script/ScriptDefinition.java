package xyz.ororigin.tianbot.bot.action.script;

import java.util.List;
import xyz.ororigin.tianbot.bot.action.Action;

public record ScriptDefinition(long loops, List<Action> steps) {
   public static final long INFINITE = -1L;

   public ScriptDefinition(long loops, List<Action> steps) {
      steps = List.copyOf(steps);
      this.loops = loops;
      this.steps = steps;
   }
}
