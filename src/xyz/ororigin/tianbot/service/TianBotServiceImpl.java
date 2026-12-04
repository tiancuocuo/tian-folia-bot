package xyz.ororigin.tianbot.service;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import org.bukkit.Location;
import xyz.ororigin.tianbot.TianBotPlugin;
import xyz.ororigin.tianbot.api.BotHandle;
import xyz.ororigin.tianbot.api.BotPropertyApi;
import xyz.ororigin.tianbot.api.TianBotApi;
import xyz.ororigin.tianbot.bot.Bot;
import xyz.ororigin.tianbot.bot.BotConfig;
import xyz.ororigin.tianbot.bot.BotManager;
import xyz.ororigin.tianbot.command.BotNameArgumentType;
import xyz.ororigin.tianbot.data.BotProperties;
import xyz.ororigin.tianbot.data.DatabaseManager;
import xyz.ororigin.tianbot.data.IBotDatabase;
import xyz.ororigin.tianbot.utils.Lang;

public class TianBotServiceImpl implements TianBotApi {
    private final BotPropertyApi botProperties;

    public TianBotServiceImpl(BotPropertyApi botProperties) {
       this.botProperties = botProperties;
    }

    @Override
    public BotPropertyApi properties() {
       return this.botProperties;
    }

    @Override
    public CompletableFuture<BotHandle> spawnBot(String name) {
       // 默认以 ghost 方式生成：不进入 Tab 玩家列表、不计入在线人数，但假人实体本身仍然可见、可交互。
       // 需要把它放回玩家列表时，可用 /player <假人> ghostmode false。
       return this.spawnBot(name, "127.0.0.1", 25565, true);
    }

    @Override
    public CompletableFuture<BotHandle> spawnBot(String name, String host, int port, boolean ghost) {
      return this.spawnBot(name, host, port, ghost, null);
    }

    @Override
    public CompletableFuture<BotHandle> spawnBotAt(String name, Location location) {
      return this.spawnBot(name, "127.0.0.1", 25565, true, location);
    }

    private CompletableFuture<BotHandle> spawnBot(String name, String host, int port, boolean ghost, Location location) {
       if (!BotNameArgumentType.isValidName(name)) {
          return CompletableFuture.failedFuture(new IllegalArgumentException(Lang.t("command.spawn.name-too-long", "max", 16)));
       } else {
          int maxOnline = TianBotPlugin.instance.getConfig().getInt("bot.max-online-bots", 0);
          if (maxOnline > 0) {
             long online = BotManager.bots().stream().filter(Bot::isSpawned).count();
             if (online >= maxOnline) {
                return CompletableFuture.failedFuture(
                   new IllegalStateException("在线假人已达上限 " + maxOnline + "，请稍后再试")
                );
             }
          }

          if (location != null && location.getWorld() == null) {
             return CompletableFuture.failedFuture(new IllegalArgumentException("Spawn location world is null"));
          }

          BotConfig config = new BotConfig();
          config.botName = name;
          config.address = host;
          config.port = port;
          config.isGhost = true; // 假人始终 Ghost：不进入 PlayerList，因此不会出现在 Tab 列表
          config.spawnLocation = location == null ? null : location.clone();
          Bot bot = new Bot(config);
          UUID botUuid = bot.getUUID(name);
          BotManager.register(bot);
          this.persist(botUuid, name);
          return bot.spawnBot().thenApply(unused -> bot);
       }
    }

    @Override
    public CompletableFuture<Void> stopBot(String name) {
       Bot bot = BotManager.getBot(name).orElseThrow(() -> new IllegalStateException(Lang.get("error.bot-not-found")));
       bot.logout();
       return CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletableFuture<Void> stopBot(UUID uuid) {
       Bot bot = BotManager.getBot(uuid).orElseThrow(() -> new IllegalStateException(Lang.get("error.bot-not-found")));
       bot.logout();
       return CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletableFuture<Void> setVisible(String name, boolean visible) {
       Bot bot = BotManager.getBot(name).orElseThrow(() -> new IllegalStateException(Lang.get("error.bot-not-found")));
       return bot.setVisible(visible);
    }

    @Override
    public CompletableFuture<Void> runScript(String name, String json) {
       Bot bot = BotManager.getBot(name).orElseThrow(() -> new IllegalStateException(Lang.get("error.bot-not-found")));
       return bot.runScript(json);
    }

    @Override
    public CompletableFuture<Void> shutdownAll() {
       BotManager.shutDown();
       return CompletableFuture.completedFuture(null);
    }

    @Override
    public Optional<BotHandle> getBot(String name) {
       return BotManager.getBot(name).map(bot -> (BotHandle)bot);
    }

    @Override
    public Optional<BotHandle> getBot(UUID uuid) {
       return BotManager.getBot(uuid).map(bot -> (BotHandle)bot);
    }

    @Override
    public Collection<BotHandle> getBots() {
       List<BotHandle> bots = BotManager.bots().stream().map(bot -> (BotHandle)bot).collect(Collectors.toList());
       return Collections.unmodifiableList(bots);
    }

    private void persist(UUID uuid, String name) {
       IBotDatabase db = DatabaseManager.getDatabase();
       if (db != null) {
          db.create(new BotProperties(uuid, name)).whenComplete((unused, throwable) -> {
             if (throwable != null) {
                TianBotPlugin.instance.getLogger().warning(Lang.t("log.persist-failed", "reason", throwable.getMessage()));
             }
          });
       }
    }
}
