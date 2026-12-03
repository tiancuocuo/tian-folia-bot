package xyz.ororigin.tianbot.bot.action;

import io.papermc.paper.threadedregions.RegionizedServer;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import xyz.ororigin.tianbot.bot.Bot;
import xyz.ororigin.tianbot.bot.action.module.AttackAction;
import xyz.ororigin.tianbot.bot.action.module.UseAction;
import xyz.ororigin.tianbot.utils.Lang;

public class ActionHandler {
   private final Bot bot;
   private final Queue<Action> actionQueue = new LinkedList<>();
   private final LinkedList<TickContainer> tickLinkList = new LinkedList<>();
    private final List<TickContainer> tickSnapshot = new ArrayList<>();
   private final TerminateController terminateController = new TerminateController();
   private final EnumMap<ActionResource, Action> resourceOwners = new EnumMap<>(ActionResource.class);
   private boolean blockState = false;
   private boolean isHandlingQueue = false;
   private boolean shutdown = false;
   private static final Field USE_MODE = resolveUseMode();

   public ActionHandler(Bot bot) {
      this.bot = bot;
   }

   public TerminateController terminateController() {
      return this.terminateController;
   }

   public boolean isBlocked() {
      return this.blockState;
   }

   public int activePersistentCount() {
      return this.tickLinkList.size();
   }

   public CompletableFuture<Void> addAction(Action action) {
      return this.runOnBotRegion(() -> this.doAddAction(action));
   }

   public CompletableFuture<Void> blockAddAction(PersistentAction action) {
      return this.runOnBotRegion(() -> this.doAddAction(action));
   }

   public CompletableFuture<Void> addSequence(List<Action> steps, long loops) {
      return this.runOnBotRegion(() -> this.doAddAction(new SequenceAction(this, steps, loops)));
   }

   void enqueueActions(List<Action> actions) {
      this.actionQueue.addAll(actions);
   }

   public CompletableFuture<Void> terminate() {
      return this.runOnBotRegion(this::doTerminate);
   }

   public CompletableFuture<Void> shutdown() {
      return this.runOnBotRegion(() -> {
         this.shutdown = true;
         this.doTerminate();
      });
   }

   public CompletableFuture<Void> stopCurrent() {
      return this.runOnBotRegion(this::doStopCurrent);
   }

   private void doAddAction(Action action) {
      if (this.shutdown) {
         throw new IllegalStateException(Lang.get("error.handler-closed"));
      } else {
         ServerPlayer sp = this.activePlayer();
         if (sp == null) {
            throw new IllegalStateException(Lang.get("error.bot-not-spawned-action"));
         } else {
            if (action.isPersistent() && !action.isBlocking()) {
               this.replaceRunningOfSameType((PersistentAction)action);
            }

            this.actionQueue.offer(action);
            if (!this.isHandlingQueue && !this.blockState) {
               this.handleActionQueue();
            }
         }
      }
   }

   private void replaceRunningOfSameType(PersistentAction fresh) {
      this.actionQueue.removeIf(a -> a.isPersistent() && !a.isBlocking() && a.getClass() == fresh.getClass());
      List<TickContainer> toReplace = new ArrayList<>();

      for (TickContainer tc : this.tickLinkList) {
         if (!tc.action().isBlocking() && tc.action().getClass() == fresh.getClass()) {
            toReplace.add(tc);
         }
      }

      this.tickLinkList.removeAll(toReplace);

      for (TickContainer tcx : toReplace) {
         tcx.action().finish(FinishReason.CANCELLED);
      }
   }

   private void handleActionQueue() {
      if (!this.isHandlingQueue) {
         this.isHandlingQueue = true;

         try {
            while (!this.actionQueue.isEmpty()) {
               Action action = this.actionQueue.poll();
               this.resolveResources(action);
               if (action.isPersistent()) {
                  PersistentAction pa = (PersistentAction)action;
                  UUID id = UUID.randomUUID();
                  pa.id(id);
                  this.tickLinkList.add(new TickContainer(pa, id, stateFlagOf(pa)));
               }

               action.exec(this.activePlayer(), reason -> this.onActionFinished(action, reason));
               if (action.isBlocking()) {
                  this.blockState = true;
                  return;
               }
            }
         } finally {
            this.isHandlingQueue = false;
         }
      }
   }

   private void resolveResources(Action action) {
      for (ActionResource resource : action.releasedResources()) {
         this.releaseResource(resource);
      }

      if (!action.isBlocking()) {
         for (ActionResource resource : action.occupiedResources()) {
            this.releaseResource(resource);
         }
      }

      for (ActionResource resource : action.occupiedResources()) {
         this.resourceOwners.put(resource, action);
      }
   }

   private void releaseResource(ActionResource resource) {
      Action owner = this.resourceOwners.get(resource);
      if (owner != null) {
         if (owner instanceof ToggleAction toggle) {
            toggle.release(this.activePlayer(), reason -> {
            });
         }

         if (owner instanceof PersistentAction persistent) {
            persistent.finish(FinishReason.CANCELLED);
         }

         this.resourceOwners.remove(resource);
      }
   }

   private void onActionFinished(Action action, FinishReason reason) {
      if (action.isPersistent()) {
         PersistentAction pa = (PersistentAction)action;
         this.tickLinkList.removeIf(tc -> Objects.equals(pa.id(), tc.id()));
      }

      if (!(action instanceof ToggleAction)) {
         this.resourceOwners.entrySet().removeIf(entry -> entry.getValue() == action);
      }

      if (action.isBlocking()) {
         this.blockState = false;
         if (!this.actionQueue.isEmpty() && !this.isHandlingQueue) {
            this.handleActionQueue();
         }
      }
   }

   public void tick() {
      if (this.tickLinkList.isEmpty()) {
         this.publishActionState(0);
         return;
      }

      this.tickSnapshot.clear();
      this.tickSnapshot.addAll(this.tickLinkList);
      for (TickContainer tc : this.tickSnapshot) {
         PersistentAction pa = tc.action();
         if (this.terminateController.isTerminated()) {
            pa.finish(FinishReason.CANCELLED);
         } else if (pa.hasTimedOut()) {
            pa.finish(FinishReason.TIMEOUT);
         } else {
            tc.runTick();
         }
      }

      this.publishActionState(this.currentStateFlags());
   }

   private static Field resolveUseMode() {
      try {
         Field field = UseAction.class.getDeclaredField("mode");
         field.setAccessible(true);
         return field;
      } catch (Throwable ignored) {
         return null;
      }
   }

   private static boolean isContinuousUse(Action action) {
      if (USE_MODE == null) {
         return false;
      }

      try {
         Object mode = USE_MODE.get(action);
         return mode instanceof Enum<?> value && "CONTINUOUS".equals(value.name());
      } catch (Throwable ignored) {
         return false;
      }
   }

   /** 把"当前真正在跑哪些持续动作"写进 ActionState，供背包界面回显。 */
   private static int stateFlagOf(Action action) {
       if (action instanceof AttackAction) {
          return ActionState.ATTACK;
       }

       if (action instanceof UseAction) {
          return isContinuousUse(action) ? ActionState.RIGHT : ActionState.PLACE;
       }

       return 0;
    }

    private int currentStateFlags() {
       int flags = 0;
       for (TickContainer tc : this.tickLinkList) {
          flags |= tc.stateFlag();
       }

       return flags;
    }

    private void publishActionState(int flags) {
      String name = this.bot.name();
      if (flags != ActionState.of(name)) {
         ActionState.set(name, flags);
      }
   }

   private void doTerminate() {
      this.terminateController.requestTerminate();

      for (ActionResource resource : ActionResource.values()) {
         Action owner = this.resourceOwners.get(resource);
         if (owner instanceof ToggleAction toggle) {
            toggle.release(this.activePlayer(), reason -> {
            });
         }
      }

      this.resourceOwners.clear();
      List<TickContainer> snapshot = new ArrayList<>(this.tickLinkList);
      this.tickLinkList.clear();
      this.actionQueue.clear();
      this.blockState = false;
      this.isHandlingQueue = false;

      for (TickContainer tc : snapshot) {
         tc.action().finish(FinishReason.CANCELLED);
      }

      this.terminateController.reset();
   }

   void doStopCurrent() {
      List<TickContainer> toCancel = new ArrayList<>();

      for (TickContainer tc : this.tickLinkList) {
         if (!tc.action().isBlocking()) {
            toCancel.add(tc);
         }
      }

      this.tickLinkList.removeAll(toCancel);

      for (TickContainer tcx : toCancel) {
         tcx.action().finish(FinishReason.CANCELLED);
      }
   }

   private ServerPlayer activePlayer() {
      return this.bot.serverPlayer;
   }

   private CompletableFuture<Void> runOnBotRegion(Runnable task) {
      CompletableFuture<Void> future = new CompletableFuture<>();
      ServerPlayer sp = this.bot.serverPlayer;
      ServerLevel level = sp != null ? sp.level() : null;
      if (level != null) {
         int chunkX = SectionPos.blockToSectionCoord(sp.getBlockX());
         int chunkZ = SectionPos.blockToSectionCoord(sp.getBlockZ());
         RegionizedServer.getInstance().taskQueue.queueOrExecuteTickTask(level, chunkX, chunkZ, () -> {
            try {
               task.run();
               future.complete(null);
            } catch (Throwable var3x) {
               future.completeExceptionally(var3x);
            }
         });
      } else {
         try {
            task.run();
            future.complete(null);
         } catch (Throwable var7) {
            future.completeExceptionally(var7);
         }
      }

      return future;
   }
}
