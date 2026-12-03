package xyz.ororigin.tianbot.bot.action;

public class TerminateController {
   private volatile boolean terminated = false;

   public void requestTerminate() {
      this.terminated = true;
   }

   public boolean isTerminated() {
      return this.terminated;
   }

   public void reset() {
      this.terminated = false;
   }
}
