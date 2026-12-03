package xyz.ororigin.tianbot.bot.action;

import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

public class PersistentAction extends Action {
   private final boolean block;
   private long timeoutMs;
   private UUID id;
   private boolean isActive = false;
   private PersistentAction.State state = PersistentAction.State.INIT;
   private ServerPlayer player;
   private long deadline = Long.MAX_VALUE;
   private Consumer<FinishReason> onFinished;

   public PersistentAction() {
      this(false, 0L);
   }

   public PersistentAction(boolean block, long timeoutMs) {
      this.block = block;
      this.timeoutMs = timeoutMs;
   }

   @Override
   public final boolean isPersistent() {
      return true;
   }

   @Override
   public boolean isBlocking() {
      return this.block;
   }

   @Override
   public final void exec(ServerPlayer player, Consumer<FinishReason> onFinished) {
      this.player = player;
      this.onFinished = onFinished;
      this.deadline = this.timeoutMs > 0L ? System.currentTimeMillis() + this.timeoutMs : Long.MAX_VALUE;
      this.isActive = true;
      this.state = PersistentAction.State.RUNNING;
      this.onStart();
   }

   public void setTimeoutMs(long timeoutMs) {
      this.timeoutMs = timeoutMs;
   }

   public ServerPlayer player() {
      return this.player;
   }

   public UUID id() {
      return this.id;
   }

   public void id(UUID id) {
      this.id = id;
   }

   public boolean isActive() {
      return this.isActive;
   }

   public PersistentAction.State state() {
      return this.state;
   }

   public boolean hasTimedOut() {
      return this.timeoutMs > 0L && System.currentTimeMillis() >= this.deadline;
   }

   protected void onStart() {
   }

   protected void onTick() {
   }

   protected void onFinish(FinishReason reason) {
   }

   public void tick() {
      if (this.isActive && this.state != PersistentAction.State.FINISHED) {
         this.onTick();
      }
   }

   public final void finish(FinishReason reason) {
      if (this.isActive && this.state != PersistentAction.State.FINISHED) {
         this.isActive = false;
         this.state = PersistentAction.State.FINISHED;

         try {
            this.onFinish(reason);
         } finally {
            Consumer<FinishReason> cb = this.onFinished;
            this.onFinished = null;
            if (cb != null) {
               cb.accept(reason);
            }
         }
      }
   }

   public static enum State {
      INIT,
      RUNNING,
      FINISHED;
   }
}
