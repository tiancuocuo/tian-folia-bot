package xyz.ororigin.tianbot.api;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.Nullable;

public interface BotHandle {
   String name();

   UUID uuid();

   boolean isVisible();

   boolean isSpawned();

   CompletableFuture<Void> attack();

   CompletableFuture<Void> attackContinuous();

   CompletableFuture<Void> attackInterval(int var1);

   CompletableFuture<Void> use();

   CompletableFuture<Void> useContinuous();

   CompletableFuture<Void> useInterval(int var1);

   CompletableFuture<Void> dropItem();

   CompletableFuture<Void> dropStack();

   CompletableFuture<Void> dropItemContinuous();

   CompletableFuture<Void> dropStackContinuous();

   CompletableFuture<Void> dropItemInterval(int var1);

   CompletableFuture<Void> dropStackInterval(int var1);

   CompletableFuture<Void> jump();

   CompletableFuture<Void> jumpContinuous();

   CompletableFuture<Void> jumpInterval(int var1);

   CompletableFuture<Void> swapHand();

   CompletableFuture<Void> swapHandContinuous();

   CompletableFuture<Void> swapHandInterval(int var1);

   CompletableFuture<Void> sneak();

   CompletableFuture<Void> unsneak();

   CompletableFuture<Void> sprint();

   CompletableFuture<Void> unsprint();

   CompletableFuture<Void> mount();

   CompletableFuture<Void> mountAny();

   CompletableFuture<Void> dismount();

   CompletableFuture<Void> lookNorth();

   CompletableFuture<Void> lookSouth();

   CompletableFuture<Void> lookEast();

   CompletableFuture<Void> lookWest();

   CompletableFuture<Void> lookUp();

   CompletableFuture<Void> lookDown();

   CompletableFuture<Void> lookAt(double var1, double var3, double var5);

   CompletableFuture<Void> look(float var1, float var2);

   CompletableFuture<Void> turn(float var1, float var2);

   CompletableFuture<Void> moveForward();

   CompletableFuture<Void> moveBackward();

   CompletableFuture<Void> moveLeft();

   CompletableFuture<Void> moveRight();

   CompletableFuture<Void> moveVector(float var1, float var2);

   CompletableFuture<Void> stopMoving();

   CompletableFuture<Void> sleep(int var1);

   CompletableFuture<Void> say(String var1);

   CompletableFuture<Void> say(String var1, @Nullable CommandSender var2);

   CompletableFuture<Void> runScript(String var1);

   CompletableFuture<Void> stopActions();

   CompletableFuture<Void> stopCurrentActions();
}
