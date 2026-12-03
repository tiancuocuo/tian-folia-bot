package xyz.ororigin.tianbot.data;

import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.bukkit.plugin.java.JavaPlugin;
import xyz.ororigin.tianbot.utils.Lang;

public final class DatabaseManager {
   private static DatabaseManager instance;
   private final JavaPlugin plugin;
   private final Path dbPath;
   private final ExecutorService executor;
   private final SqliteBotDatabase database;

   private DatabaseManager(JavaPlugin plugin) {
      this.plugin = plugin;
      this.dbPath = resolveDbPath(plugin);
      this.executor = Executors.newSingleThreadExecutor(r -> {
         Thread thread = new Thread(r, "TianBot-Sqlite");
         thread.setDaemon(true);
         return thread;
      });
      this.database = new SqliteBotDatabase(this.dbPath, this.executor);
   }

   public static synchronized void init(JavaPlugin plugin) throws Exception {
      if (instance != null) {
         throw new IllegalStateException(Lang.get("error.db-already-init"));
      } else {
         instance = new DatabaseManager(plugin);
         instance.plugin.getLogger().info(Lang.t("log.db-init", "path", instance.dbPath.toAbsolutePath()));
         SqliteSchemaMigrator.migrate(instance.dbPath, instance.plugin.getLogger());
         instance.plugin.getLogger().info(Lang.get("log.db-migrated"));
      }
   }

   public static synchronized void shutdown() {
      if (instance != null) {
         instance.executor.shutdown();

         try {
            if (!instance.executor.awaitTermination(3L, TimeUnit.SECONDS)) {
               instance.executor.shutdownNow();
            }
         } catch (InterruptedException var1) {
            instance.executor.shutdownNow();
            Thread.currentThread().interrupt();
         }

         instance = null;
      }
   }

   public static IBotDatabase getDatabase() {
      return instance != null ? instance.database : null;
   }

   public static boolean isReady() {
      return instance != null;
   }

   private static Path resolveDbPath(JavaPlugin plugin) {
      String fileName = plugin.getConfig().getString("database.file", "bots.db");
      return plugin.getDataFolder().toPath().resolve(fileName);
   }
}
