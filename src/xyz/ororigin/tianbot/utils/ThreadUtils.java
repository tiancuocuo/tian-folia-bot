package xyz.ororigin.tianbot.utils;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

public class ThreadUtils {
   public static <T> CompletableFuture<T> runGlobalTask(Plugin plugin, Supplier<T> task) {
      CompletableFuture<T> future = new CompletableFuture<>();
      Bukkit.getGlobalRegionScheduler().run(plugin, scheduledTask -> {
         try {
            T result = task.get();
            future.complete(result);
         } catch (Throwable var4) {
            future.completeExceptionally(var4);
         }
      });
      return future;
   }
}
