package xyz.ororigin.tianbot;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.List;
import java.util.logging.Level;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import xyz.ororigin.tianbot.api.BotPropertyApi;
import xyz.ororigin.tianbot.api.TianBotApi;
import xyz.ororigin.tianbot.bot.Bot;
import xyz.ororigin.tianbot.bot.BotBilling;
import xyz.ororigin.tianbot.bot.BotManager;
import xyz.ororigin.tianbot.bot.BotNamePrefix;
import xyz.ororigin.tianbot.bot.GhostInfoListener;
import xyz.ororigin.tianbot.bot.PlayerCountListener;
import xyz.ororigin.tianbot.bot.fakes.FakeChannel;
import xyz.ororigin.tianbot.command.CommandRegistration;
import xyz.ororigin.tianbot.command.TainBotAdminCommand;
import xyz.ororigin.tianbot.data.BotPropertyRegistry;
import xyz.ororigin.tianbot.data.DatabaseManager;
import xyz.ororigin.tianbot.service.BotPropertyServiceImpl;
import xyz.ororigin.tianbot.service.TianBotServiceImpl;
import xyz.ororigin.tianbot.utils.AuthMeCompat;
import xyz.ororigin.tianbot.utils.EconomyCompat;
import xyz.ororigin.tianbot.utils.Lang;
import xyz.ororigin.tianbot.utils.LuckPermsCompat;
import xyz.ororigin.tianbot.utils.PreventKickingCompat;

public final class TianBotPlugin extends JavaPlugin {
   public static TianBotPlugin instance;
   private boolean folia;
   public boolean isLoaded = false;
   private static TianBotApi api;
   private final CommandRegistration commandRegistration = new CommandRegistration(this);
   private static volatile boolean shuttingDown = false;
   public static int scriptMaxBurst = 128;

   public void onEnable() {
      shuttingDown = false;
      instance = this;
      this.folia = this.detectFolia();
      if (!this.folia) {
         instance = null;
         this.getServer().getPluginManager().disablePlugin(this);
      } else {
         this.saveDefaultConfig();
         this.ensureEconomyDefaults();
         this.ensurePerformanceDefaults();
         scriptMaxBurst = this.getConfig().getInt("script.max-burst-per-tick", 128);
         Bot.setAutoSaveIntervalSeconds(this.getConfig().getLong("bot.auto-save-interval-seconds", 300L));
         Bot.setViewDistance(this.getConfig().getInt("bot.view-distance", 6));
         Bot.setAutoRefillIntervalTicks(this.getConfig().getInt("bot.auto-refill-interval-ticks", 4));
         BotNamePrefix.init(this);
         Lang.init(this);
         AuthMeCompat.init(this);
         LuckPermsCompat.init(this);
         EconomyCompat.init(this);
         xyz.ororigin.tianbot.utils.TabCompat.init(this);
         BotBilling.init(this);
         PreventKickingCompat.init(this);
         this.getServer().getPluginManager().registerEvents(new GhostInfoListener(), this);
         this.getServer().getPluginManager().registerEvents(new PlayerCountListener(), this);
          xyz.ororigin.tianbot.bot.BotNotificationFilter.init(this);
         xyz.ororigin.tianbot.gui.BotInventoryGui.register(this);
         xyz.ororigin.tianbot.gui.BotManagerGui.register(this);
         xyz.ororigin.tianbot.bot.BotDeathGuard.init(this);

         try {
            DatabaseManager.init(this);
         } catch (Exception var2) {
            this.getLogger().log(Level.SEVERE, Lang.get("log.db-init-failed"), (Throwable)var2);
         }

         this.registerCommands();
         this.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> this.registerCommands());
         BotPropertyServiceImpl botProperties = new BotPropertyServiceImpl();
         api = new TianBotServiceImpl(botProperties);
         this.getServer().getServicesManager().register(TianBotApi.class, api, this, ServicePriority.Normal);
         this.getServer().getServicesManager().register(BotPropertyApi.class, botProperties, this, ServicePriority.Normal);
         this.getLogger().info(Lang.get("log.api-registered"));
         this.isLoaded = true;
      }
   }

   public void onDisable() {
      shuttingDown = true;
      this.commandRegistration.unregister();
      if (this.isLoaded) {
         BotManager.saveGhostBots();
         BotManager.shutDown();
         BotManager.reset();
         DatabaseManager.shutdown();
         BotPropertyRegistry.reset();
      }

      FakeChannel.shutdownEventLoop();
      this.getServer().getServicesManager().unregisterAll(this);
      api = null;
      this.isLoaded = false;
      this.getLogger().info(Lang.get("log.plugin-disabled"));
      Lang.reset();
      AuthMeCompat.reset();
      LuckPermsCompat.reset();
      EconomyCompat.reset();
      BotBilling.reset();
      PreventKickingCompat.reset();
      BotNamePrefix.reset();
      scriptMaxBurst = 128;
      Bot.autoSaveIntervalNanos = Bot.DEFAULT_AUTO_SAVE_INTERVAL_NANOS;
      instance = null;
   }

   private void registerCommands() {
      if (!this.commandRegistration.isRegistered()) {
         if (this.commandRegistration.register(TainBotAdminCommand.build(), Lang.get("command.description"), List.of())) {
            this.getLogger().info(Lang.t("log.command-registered", "command", "player"));
         }
      }
   }

   public static boolean isShuttingDown() {
      return shuttingDown;
   }

   public static boolean isUsable() {
      TianBotPlugin plugin = instance;
      return plugin != null && plugin.isEnabled() && plugin.isLoaded;
   }

   public static TianBotApi getApi() {
      return api;
   }

   /** 旧版 config.yml 没有 economy 段时自动补齐，避免用户手动修改。 */
   private void ensureEconomyDefaults() {
      // getConfig() 会合并 jar 内的默认值，这里必须检查磁盘上的真实文件。
      java.io.File file = new java.io.File(this.getDataFolder(), "config.yml");
      org.bukkit.configuration.file.YamlConfiguration raw =
         org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
      if (raw.isConfigurationSection("economy")) {
         return;
      }

      this.getConfig().set("economy.enabled", true);
      this.getConfig().set("economy.create-cost", 100);
      this.getConfig().set("economy.hourly-cost", 6);
      this.getConfig().set("economy.check-period-seconds", 60);
      this.saveConfig();
      this.getLogger().info("已为旧版 config.yml 自动补充 economy 配置段");
   }

   /** 旧版 config.yml 缺少性能相关配置时自动补齐。 */
   private void ensurePerformanceDefaults() {
      java.io.File file = new java.io.File(this.getDataFolder(), "config.yml");
      org.bukkit.configuration.file.YamlConfiguration raw =
         org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
      boolean changed = false;
      if (!raw.contains("bot.game-mode")) {
         this.getConfig().set("bot.game-mode", "survival");
         changed = true;
      }

      if (!raw.contains("bot.view-distance")) {
         this.getConfig().set("bot.view-distance", 6);
         changed = true;
      }

      if (!raw.contains("bot.auto-refill-interval-ticks")) {
         this.getConfig().set("bot.auto-refill-interval-ticks", 4);
         changed = true;
      }

      if (!raw.contains("bot.max-online-bots")) {
         this.getConfig().set("bot.max-online-bots", 0);
         changed = true;
      }

      if (changed) {
         this.saveConfig();
         this.getLogger().info("已为旧版 config.yml 自动补充假人性能配置项");
      }
   }

   private boolean detectFolia() {
      try {
         Class.forName("io.papermc.paper.threadedregions.RegionizedServerInitEvent");
         return true;
      } catch (ClassNotFoundException var2) {
         return false;
      }
   }
}
