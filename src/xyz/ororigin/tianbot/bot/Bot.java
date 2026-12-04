package xyz.ororigin.tianbot.bot;

import ca.spottedleaf.concurrentutil.util.Priority;
import ca.spottedleaf.moonrise.patches.chunk_system.player.RegionizedPlayerChunkLoader;
import com.mojang.authlib.GameProfile;
import io.papermc.paper.adventure.PaperAdventure;
import io.papermc.paper.threadedregions.RegionizedServer;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Position;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.level.ServerPlayer.SavedPosition;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.LevelData.RespawnData;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerQuitEvent.QuitReason;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xyz.ororigin.tianbot.TianBotPlugin;
import xyz.ororigin.tianbot.api.BotHandle;
import xyz.ororigin.tianbot.api.event.BotJoinEvent;
import xyz.ororigin.tianbot.api.event.BotQuitEvent;
import xyz.ororigin.tianbot.bot.action.ActionHandler;
import xyz.ororigin.tianbot.bot.action.module.AttackAction;
import xyz.ororigin.tianbot.bot.action.module.ChatAction;
import xyz.ororigin.tianbot.bot.action.module.DismountAction;
import xyz.ororigin.tianbot.bot.action.module.DropAction;
import xyz.ororigin.tianbot.bot.action.module.JumpAction;
import xyz.ororigin.tianbot.bot.action.module.LookAction;
import xyz.ororigin.tianbot.bot.action.module.MountAction;
import xyz.ororigin.tianbot.bot.action.module.MoveAction;
import xyz.ororigin.tianbot.bot.action.module.SneakAction;
import xyz.ororigin.tianbot.bot.action.module.SprintAction;
import xyz.ororigin.tianbot.bot.action.module.SwapHandAction;
import xyz.ororigin.tianbot.bot.action.module.UnSneakAction;
import xyz.ororigin.tianbot.bot.action.module.UnSprintAction;
import xyz.ororigin.tianbot.bot.action.module.UseAction;
import xyz.ororigin.tianbot.bot.action.module.WaitAction;
import xyz.ororigin.tianbot.bot.action.script.ScriptParser;
import xyz.ororigin.tianbot.bot.fakes.FakeConnection;
import xyz.ororigin.tianbot.bot.fakes.FakeServerGamePacketListenerImpl;
import xyz.ororigin.tianbot.utils.AuthMeCompat;
import xyz.ororigin.tianbot.utils.LuckPermsCompat;
import xyz.ororigin.tianbot.utils.Lang;

public class Bot implements BotHandle {
   public String botName;
   public GameProfile gameProfile;
   public MinecraftServer minecraftServer = ((CraftServer)Bukkit.getServer()).getServer();
   public ClientInformation cookie = ClientInformation.createDefault();
   public ServerPlayer serverPlayer;
   public NameAndId nameAndId;
   public FakeConnection fakeConnection;
   public BotConfig config;
   public SavedPosition savedPosition;
   public BotSpawnState spawnState = BotSpawnState.NONE;
   public ChunkPos spawnChunkPos;
   public ScheduledTask tickTask;
   public final ActionHandler actions = new ActionHandler(this);
   private boolean firstPhysicsTick = true;
   public boolean chunkLoaderActive = false;
   private int autoRefillTickCounter = 0;
   private int unlistRefreshCounter = 0;
   public int loaderGraceTicks = 20;
   public boolean visible;
   public boolean worldAdded = false;
   public org.bukkit.inventory.ItemStack autoRefillMain = null;
   public org.bukkit.inventory.ItemStack autoRefillOff = null;
   public long spawnedAtMillis = -1L;
   private static final Logger LOGGER = LoggerFactory.getLogger(Bot.class);
    private static final Field ALLOWS_LISTING_FIELD = findAllowListingField();
    private static volatile boolean allowListingWarningLogged;
   private static final double DEFAULT_MOVEMENT_SPEED = Player.createAttributes().build().getBaseValue(Attributes.MOVEMENT_SPEED);
   public static final long DEFAULT_AUTO_SAVE_INTERVAL_NANOS = TimeUnit.MINUTES.toNanos(5L);
   private static final long AUTO_SAVE_JITTER_NANOS = TimeUnit.SECONDS.toNanos(30L);
   public static volatile long autoSaveIntervalNanos = DEFAULT_AUTO_SAVE_INTERVAL_NANOS;
   /** 假人的区块加载半径。真实玩家默认跟随服务端 view-distance，假人没必要看那么远。 */
   public static volatile int viewDistance = 6;
   /** 自动补货检查间隔（tick）。空手挂机时每 tick 扫背包 36 格，降频能明显省 CPU。 */
   public static volatile int autoRefillIntervalTicks = 4;

   public static void setViewDistance(int distance) {
      viewDistance = Math.max(2, Math.min(32, distance));
   }

   public static void setAutoRefillIntervalTicks(int ticks) {
      autoRefillIntervalTicks = Math.max(1, Math.min(40, ticks));
   }
   private volatile long lastSaveNanos = -1L;

   public static void setAutoSaveIntervalSeconds(long seconds) {
      autoSaveIntervalNanos = seconds <= 0L ? 0L : TimeUnit.SECONDS.toNanos(seconds);
   }

   private static Field findAllowListingField() {
      for (String fieldName : List.of("allowsListing", "listed", "allowServerListing")) {
         try {
            Field field = ServerPlayer.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            return field;
         } catch (ReflectiveOperationException | RuntimeException ignored) {
         }
      }

      return null;
   }

   private void applyListingState(boolean listed) {
      if (this.serverPlayer == null) {
         return;
      }

      if (ALLOWS_LISTING_FIELD == null) {
         if (!listed && !allowListingWarningLogged) {
            allowListingWarningLogged = true;
            LOGGER.warn("{}[BOT] unable to locate the player listing field; ghost mode may still appear in Tab", this.serverPlayer.getPlainTextName());
         }

         return;
      }

      try {
         ALLOWS_LISTING_FIELD.setBoolean(this.serverPlayer, listed);
      } catch (ReflectiveOperationException | RuntimeException e) {
         if (!allowListingWarningLogged) {
            allowListingWarningLogged = true;
            LOGGER.warn("{}[BOT] failed to update the player listing state: {}", this.serverPlayer.getPlainTextName(), e.toString());
         }
      }
   }

   public Bot(@NotNull BotConfig config) {
      this.botName = config.getBotName();
      this.config = config;
      this.visible = !config.isGhost();
   }

   @NotNull
   public static World getMainWorld() {
      return Optional.ofNullable(Bukkit.getWorld("world")).orElseGet(() -> (World)Bukkit.getWorlds().get(0));
   }

   public CompletableFuture<Void> prepare() {
      CompletableFuture<Void> future = new CompletableFuture<>();
      if (this.spawnState == BotSpawnState.NONE) {
         RegionizedServer.getInstance()
            .addTask(
               () -> {
                  try {
                     UUID botUuid = this.getUUID(this.botName);
                     this.gameProfile = new GameProfile(botUuid, this.botName);
                     this.nameAndId = new NameAndId(this.gameProfile);
                     CompletableFuture<Boolean> permissionsReady = LuckPermsCompat.preload(botUuid, this.botName);
                     Optional<ValueInput> playerData = this.minecraftServer
                        .getPlayerList()
                        .loadPlayerData(this.nameAndId)
                        .map(tag -> TagValueInput.create(ProblemReporter.DISCARDING, this.minecraftServer.registryAccess(), tag));
                     this.savedPosition = playerData.<SavedPosition>flatMap(data -> data.read(SavedPosition.MAP_CODEC)).orElse(SavedPosition.EMPTY);
                     Location requestedLocation = this.config.getSpawnLocation();
                     if (requestedLocation != null) {
                        World requestedWorld = requestedLocation.getWorld();
                        if (requestedWorld == null) {
                           throw new IllegalStateException("Spawn location world is null");
                        }

                        ServerLevel requestedLevel = ((CraftWorld)requestedWorld).getHandle();
                        this.savedPosition = new SavedPosition(
                           Optional.of(requestedLevel.dimension()),
                           Optional.of(new Vec3(requestedLocation.getX(), requestedLocation.getY(), requestedLocation.getZ())),
                           Optional.of(new Vec2(requestedLocation.getYaw(), requestedLocation.getPitch()))
                        );
                     }

                     if (this.savedPosition.position().isEmpty()) {
                        RespawnData respawnData = this.minecraftServer.getWorldData().overworldData().getRespawnData();
                        this.savedPosition = new SavedPosition(
                           Optional.of(respawnData.dimension()),
                           Optional.of(Vec3.atBottomCenterOf(respawnData.pos())),
                           Optional.of(new Vec2(respawnData.yaw(), respawnData.pitch()))
                        );
                     }

                     ResourceKey levelResourceKey = (ResourceKey)this.savedPosition.dimension().orElse(null);
                     ServerLevel spawnLevel;
                     if (levelResourceKey != null) {
                        spawnLevel = this.minecraftServer.getLevel(levelResourceKey);
                     } else {
                        spawnLevel = ((CraftWorld)getMainWorld()).getHandle();
                     }

                     if (spawnLevel == null) {
                        future.completeExceptionally(new IllegalStateException(Lang.get("error.spawn-no-dimension")));
                        return;
                     }

                     this.serverPlayer = new ServerPlayer(this.minecraftServer, spawnLevel, this.gameProfile, this.cookie);
                     this.applyListingState(this.visible);
                     this.fakeConnection = new FakeConnection(new InetSocketAddress(this.config.getAddress(), this.config.getPort()), this.config.getHost());
                     FakeServerGamePacketListenerImpl listener = new FakeServerGamePacketListenerImpl(
                        this.minecraftServer, this.fakeConnection, this.serverPlayer, CommonListenerCookie.createInitial(this.gameProfile, false)
                     );
                     listener.bot = this;
                     this.serverPlayer.connection = listener;
                     this.fakeConnection.setGamePacketListener(listener);
                     SectionPos spawnChunkPos = SectionPos.of((Position)this.savedPosition.position().orElse(new Vec3(0.0, 0.0, 0.0)));
                     this.spawnChunkPos = new ChunkPos(spawnChunkPos.getX(), spawnChunkPos.getZ());
                     this.loadChunkEntityTickingAsync(spawnLevel, spawnChunkPos.getX(), spawnChunkPos.getZ())
                        .whenComplete(
                           (chunk, e) -> {
                              if (e != null) {
                                 future.completeExceptionally(e);
                              } else if (chunk == null) {
                                 future.completeExceptionally(new IllegalStateException(Lang.get("error.spawn-no-chunk")));
                              } else {
                                 permissionsReady.whenComplete((permissionsLoaded, permissionError) -> {
                                    if (permissionError != null) {
                                       future.completeExceptionally(permissionError);
                                       return;
                                    }

                                    try {
                                       spawnLevel.moonrise$getChunkTaskScheduler()
                                          .chunkHolderManager
                                          .addTicketAtLevel(TicketType.PLAYER_SPAWN, new ChunkPos(spawnChunkPos.getX(), spawnChunkPos.getZ()), 31, null);
                                       RegionizedServer.getInstance().taskQueue.queueTickTaskQueue(spawnLevel, spawnChunkPos.getX(), spawnChunkPos.getZ(), () -> {
                                          this.spawnState = BotSpawnState.PREPARE;
                                          future.complete(null);
                                       });
                                    } catch (Throwable var7x) {
                                       future.completeExceptionally(var7x);
                                    }
                                 });
                              }
                           }
                        );
                  } catch (Throwable var7) {
                     future.completeExceptionally(var7);
                  }
               }
            );
      }

      return future;
   }

   public CompletableFuture<Void> ready() {
      CompletableFuture<Void> future = new CompletableFuture<>();
      if (this.spawnState == BotSpawnState.PREPARE) {
         Optional<ValueInput> playerData = this.minecraftServer
            .getPlayerList()
            .loadPlayerData(this.nameAndId)
            .map(tagx -> TagValueInput.create(ProblemReporter.DISCARDING, this.minecraftServer.registryAccess(), tagx));
         playerData.ifPresent(this.serverPlayer::load);
         if (playerData.isEmpty()) {
            this.serverPlayer.spawnReason = SpawnReason.DEFAULT;
         }

         sanitizeMovementSpeed(this.serverPlayer);
         Vec2 spawnAngle = this.savedPosition.rotation().orElse(new Vec2(0.0F, 0.0F));
         this.serverPlayer.snapTo(this.savedPosition.position().orElse(new Vec3(0.0, 0.0, 0.0)), spawnAngle.x, spawnAngle.y);
         this.spawnState = BotSpawnState.READY;
         future.complete(null);
         if (playerData.isPresent()) {
            ValueInput tag = playerData.orElse(null);
            if (tag != null) {
               this.serverPlayer.loadAndSpawnEnderPearls(tag);
               this.serverPlayer.loadAndSpawnParentVehicle(tag);
            }
         }
      }

      return future;
   }

   private static void sanitizeMovementSpeed(ServerPlayer player) {
      AttributeInstance instance = player.getAttribute(Attributes.MOVEMENT_SPEED);
      if (instance != null) {
         double current = instance.getBaseValue();
         if (!(current > 0.0)) {
            instance.setBaseValue(DEFAULT_MOVEMENT_SPEED);
            player.getAbilities().setWalkingSpeed((float)DEFAULT_MOVEMENT_SPEED);
            LOGGER.warn(
               "{}[BOT] invalid walk speed {} found in player data, restored to {}", new Object[]{player.getPlainTextName(), current, DEFAULT_MOVEMENT_SPEED}
            );
         }
      }
   }

   public CompletableFuture<Void> spawn() {
      CompletableFuture<Void> future = new CompletableFuture<>();
      if (this.spawnState == BotSpawnState.READY) {
         try {
            this.serverPlayer.isRealPlayer = true;
            this.serverPlayer.loginTime = System.currentTimeMillis();
            this.serverPlayer.lastSave = System.nanoTime();
            PlayerList playerList = this.minecraftServer.getPlayerList();
            this.minecraftServer.services().nameToIdCache().add(this.nameAndId);
            MutableComponent component = Component.translatable("multiplayer.player.joined", new Object[]{this.serverPlayer.getDisplayName()});
            component.withStyle(ChatFormatting.YELLOW);
            if (this.visible) {
               playerList.getPlayers().add(this.serverPlayer);
               playerList.getPlayersByUUID().put(this.serverPlayer.getUUID(), this.serverPlayer);

               try {
                  Field byName = PlayerList.class.getDeclaredField("playersByName");
                  byName.setAccessible(true);
                  Map<String, ServerPlayer> playersByName = (Map<String, ServerPlayer>)byName.get(playerList);
                  playersByName.put(this.serverPlayer.getScoreboardName().toLowerCase(Locale.ROOT), this.serverPlayer);
               } catch (ReflectiveOperationException var11) {
                  TianBotPlugin.instance.getLogger().severe(Lang.get("log.bot-name-register-failed"));
                  TianBotPlugin.instance.getLogger().severe(Lang.t("log.bot-name-register-failed-detail", "reason", var11));
               }
            } else {
               // 关键：ghost 假人也必须进入 players，否则 Paper 的实体追踪/玩家同步不会把它
               // 推送给其他客户端，玩家看不到、也攻击不到它。
               // listed = false 让客户端 Tab 列表里不显示这个玩家。
               playerList.getPlayers().add(this.serverPlayer);
               playerList.getPlayersByUUID().put(this.serverPlayer.getUUID(), this.serverPlayer);
               if (!markNotListed()) {
                  LOGGER.warn("{}[BOT] listed field not found, bot may appear in tab list", this.name());
               }

               try {
                  Field byName = PlayerList.class.getDeclaredField("playersByName");
                  byName.setAccessible(true);
                  Map<String, ServerPlayer> playersByName = (Map<String, ServerPlayer>)byName.get(playerList);
                  playersByName.put(this.serverPlayer.getScoreboardName().toLowerCase(Locale.ROOT), this.serverPlayer);
               } catch (ReflectiveOperationException var12) {
                  TianBotPlugin.instance.getLogger().severe(Lang.get("log.bot-name-register-failed"));
                  TianBotPlugin.instance.getLogger().severe(Lang.t("log.bot-name-register-failed-detail", "reason", var12));
               }
            }

            this.serverPlayer.suppressTrackerForLogin = true;
            ServerLevel level = this.serverPlayer.level();
            level.addNewPlayer(this.serverPlayer);
            level.getCurrentWorldData().addConnection(this.serverPlayer);
            this.worldAdded = true;
            try {
                // 假人不需要和真实玩家一样大的视野：降低区块加载半径能显著省内存和 IO。
                this.serverPlayer.getBukkitEntity().setViewDistance(viewDistance);
            } catch (Throwable ignored) {
            }
            this.minecraftServer.getCustomBossEvents().onPlayerConnect(this.serverPlayer);
            this.serverPlayer.initInventoryMenu();
            this.serverPlayer.setHealth(20.0F);
            try {
               // 清掉出生保护（spawnInvulnerableTime），否则刚召唤的假人短时间内免伤。
               for (Class<?> type = this.serverPlayer.getClass(); type != null; type = type.getSuperclass()) {
                  try {
                     java.lang.reflect.Field f = type.getDeclaredField("spawnInvulnerableTime");
                     f.setAccessible(true);
                     f.setInt(this.serverPlayer, 0);
                     break;
                  } catch (NoSuchFieldException ignored) {
                  }
               }
            } catch (Throwable ignored) {
            }
            try {
                // 假人必须能被攻击：创造/旁观模式在服务端免伤，怪物也不会仇恨旁观者。
                net.minecraft.world.level.GameType mode = configuredGameMode();
                this.serverPlayer.setGameMode(mode);
                CraftPlayer bukkitPlayer = this.serverPlayer.getBukkitEntity();
                if (mode != net.minecraft.world.level.GameType.CREATIVE
                    && mode != net.minecraft.world.level.GameType.SPECTATOR) {
                    // setGameMode 在模式未变化时会直接返回，不会刷新 abilities，
                    // 所以这里强制清掉创造模式遗留的免伤/飞行标记。
                    clearInvulnerableAbilities(bukkitPlayer);
                }

                LOGGER.info("{}[BOT] game mode = {} (abilities cleared, damage enabled)", this.name(), mode);
            } catch (Throwable error) {
                LOGGER.warn("{}[BOT] failed to apply game mode", this.name(), error);
            }
            CraftPlayer bukkitPlayer = this.serverPlayer.getBukkitEntity();
            PlayerJoinEvent playerJoinEvent = new PlayerJoinEvent(bukkitPlayer, PaperAdventure.asAdventure(component));
            ((CraftServer)Bukkit.getServer()).getPluginManager().callEvent(playerJoinEvent);
            AuthMeCompat.forceSkipLogin(bukkitPlayer);
            try {
                // TAB 插件自己维护玩家列表，ghost 假人也会被加进去，这里延迟两 tick 再移除。
                bukkitPlayer.getScheduler().runDelayed(TianBotPlugin.instance,
                    task -> {
                       xyz.ororigin.tianbot.utils.TabCompat.hide(this.name());
                       xyz.ororigin.tianbot.utils.TabCompat.forceRemove(this.name());
                    }, null, 2L);
            } catch (Throwable ignored) {
            }
            net.kyori.adventure.text.Component jm = playerJoinEvent.joinMessage();
            if (this.visible && jm != null && !jm.equals(net.kyori.adventure.text.Component.empty())) {
               playerList.broadcastSystemMessage(PaperAdventure.asVanilla(jm), false);
            }

            ClientboundPlayerInfoUpdatePacket packet = this.visible
               ? ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(this.serverPlayer))
               : new ClientboundPlayerInfoUpdatePacket(Action.ADD_PLAYER, this.serverPlayer);

            for (ServerPlayer other : playerList.getPlayers()) {
               if (other != this.serverPlayer && other.getBukkitEntity().canSee(bukkitPlayer)) {
                  other.connection.send(packet);
                  if (!this.visible) {
                     other.connection.send(new ClientboundPlayerInfoUpdatePacket(Action.UPDATE_LISTED, this.serverPlayer));
                  }
               }
            }

            this.serverPlayer.sentListPacket = true;
            if (!this.visible) {
               xyz.ororigin.tianbot.utils.TabCompat.forceRemoveUuid(this.serverPlayer.getUUID());
               this.refreshUnlisted();
            }
            this.serverPlayer.suppressTrackerForLogin = false;
            this.serverPlayer.level().getChunkSource().addEntity(this.serverPlayer);
            this.chunkLoaderActive = this.serverPlayer.moonrise$getChunkLoader() != null;
            if (this.chunkLoaderActive) {
               LOGGER.info(
                  "{}[BOT] player chunk loader active, view distance {}",
                  this.serverPlayer.getPlainTextName(),
                  RegionizedPlayerChunkLoader.getAPIViewDistance(this.serverPlayer)
               );
            }

            this.minecraftServer.notificationManager().playerJoined(this.serverPlayer);
            LOGGER.info(
               "{}[BOT] logged in with entity id {} at ([{}]{}, {}, {})",
               new Object[]{
                  this.serverPlayer.getPlainTextName(),
                  this.serverPlayer.getId(),
                  level.dimension().identifier(),
                  this.serverPlayer.getX(),
                  this.serverPlayer.getY(),
                  this.serverPlayer.getZ()
               }
            );
            this.spawnedAtMillis = System.currentTimeMillis();
            this.spawnState = BotSpawnState.SPAWNED;
            ((CraftServer)Bukkit.getServer()).getPluginManager().callEvent(new BotJoinEvent(this));
            future.complete(null);
         } catch (Throwable var12) {
            future.completeExceptionally(var12);
         }
      }

      return future;
   }

   public CompletableFuture<Void> spawnBot() {
      return this.prepare().thenCompose(unused -> this.ready()).thenCompose(unused -> this.spawn()).thenCompose(unused -> this.start());
   }

   public CompletableFuture<LevelChunk> loadChunkEntityTickingAsync(ServerLevel level, int chunkX, int chunkZ) {
      CompletableFuture<LevelChunk> future = new CompletableFuture<>();
      level.moonrise$getChunkTaskScheduler().scheduleTickingState(chunkX, chunkZ, FullChunkStatus.ENTITY_TICKING, true, Priority.HIGHER, future::complete);
      return future.orTimeout(30L, TimeUnit.SECONDS);
   }

   public CompletableFuture<Void> start() {
      CompletableFuture<Void> future = new CompletableFuture<>();
      if (!TianBotPlugin.isShuttingDown() && TianBotPlugin.isUsable()) {
         if (this.spawnState == BotSpawnState.SPAWNED && this.serverPlayer != null && !this.serverPlayer.isRemoved()) {
            try {
               this.tickTask = this.serverPlayer
                  .getBukkitEntity()
                  .getScheduler()
                  .runAtFixedRate(TianBotPlugin.instance, this::tickPhysics, this::onTickRetired, 1L, 1L);
               if (this.tickTask == null) {
                  future.completeExceptionally(new IllegalStateException(Lang.get("error.tick-entity-removed")));
                  return future;
               }

               this.firstPhysicsTick = true;
               this.spawnState = BotSpawnState.TICKING;
               future.complete(null);
            } catch (Throwable var3) {
               future.completeExceptionally(var3);
            }
         } else {
            future.completeExceptionally(new IllegalStateException(Lang.t("error.tick-state", "state", this.spawnState)));
         }

         return future;
      } else {
         future.completeExceptionally(new IllegalStateException(Lang.get("error.plugin-unusable")));
         return future;
      }
   }

   private static final java.lang.reflect.Field ENTITY_INVULNERABLE_TIME = resolveInvulnerableTimeField();

   private static java.lang.reflect.Field resolveInvulnerableTimeField() {
      try {
         java.lang.reflect.Field field = net.minecraft.world.entity.Entity.class.getDeclaredField("invulnerableTime");
         field.setAccessible(true);
         return field;
      } catch (Throwable ignored) {
         return null;
      }
   }

   /** 清掉创造模式遗留的能力位，保证假人可被伤害。 */
   private void clearInvulnerableAbilities(CraftPlayer bukkitPlayer) {
      try {
         bukkitPlayer.setAllowFlight(false);
         bukkitPlayer.setFlying(false);
         bukkitPlayer.setInvulnerable(false);
      } catch (Throwable ignored) {
      }

      try {
         java.lang.reflect.Field abilitiesField = null;
         for (Class<?> type = this.serverPlayer.getClass(); type != null; type = type.getSuperclass()) {
            try {
               abilitiesField = type.getDeclaredField("abilities");
               break;
            } catch (NoSuchFieldException ignored) {
            }
         }

         if (abilitiesField == null) {
            return;
         }

         abilitiesField.setAccessible(true);
         Object abilities = abilitiesField.get(this.serverPlayer);
         if (abilities == null) {
            return;
         }

         for (String name : new String[]{"invulnerable", "instabuild", "mayfly", "flying"}) {
            try {
               java.lang.reflect.Field field = abilities.getClass().getDeclaredField(name);
               field.setAccessible(true);
               field.setBoolean(abilities, false);
            } catch (Throwable ignored) {
            }
         }

         this.serverPlayer.onUpdateAbilities();
      } catch (Throwable ignored) {
      }
   }

   /** 把假人标记为「不在 Tab 列表」，但仍留在 PlayerList 里以保证实体同步。 */
   private boolean markNotListed() {
      try {
         for (Class<?> type = this.serverPlayer.getClass(); type != null; type = type.getSuperclass()) {
            for (java.lang.reflect.Field field : type.getDeclaredFields()) {
               if (field.getType() != boolean.class) {
                  continue;
               }

               String name = field.getName();
               if (name.equals("allowsListing") || name.equals("listed")) {
                  field.setAccessible(true);
                  field.setBoolean(this.serverPlayer, false);
                  return true;
               }
            }
         }
      } catch (Throwable ignored) {
      }

      return false;
   }

   private static net.minecraft.world.level.GameType configuredGameMode() {
      String raw = TianBotPlugin.instance == null
         ? "survival"
         : TianBotPlugin.instance.getConfig().getString("bot.game-mode", "survival");
      if (raw == null) {
         return net.minecraft.world.level.GameType.SURVIVAL;
      }

      return switch (raw.trim().toLowerCase()) {
         case "adventure" -> net.minecraft.world.level.GameType.ADVENTURE;
         case "creative" -> net.minecraft.world.level.GameType.CREATIVE;
         case "spectator" -> net.minecraft.world.level.GameType.SPECTATOR;
         default -> net.minecraft.world.level.GameType.SURVIVAL;
      };
   }

   /**
    * 周期性把假人的 PlayerInfo 条目标记为「未列出(listed=false)」。
    * 关键：Minecraft 里玩家实体只有在 PlayerInfo 里存在才会被客户端渲染，所以不能直接删条目（删了就看不见、打不到）；
    * 但 listed=false 可以让条目保留（可渲染/可攻击）而不出现在 Tab 列表里。
    * TAB 等列表管理插件会反复把它标回 listed=true，因此定时重发一次纠正。
    */
   private void refreshUnlisted() {
      try {
         // 关键：这里必须显式构造 listed=false 的 Entry。
         // 单参构造 ClientboundPlayerInfoUpdatePacket(Action, ServerPlayer) 内部是 Entry(player, true) —— 恒为“已列出”！
         // 所以必须用公开的 Entry 全参构造，把 listed 置为 false，客户端才会把假人从 Tab 列表移除，
         // 同时保留玩家信息条目（实体仍然可渲染、可攻击）。
         ClientboundPlayerInfoUpdatePacket.Entry entry = new ClientboundPlayerInfoUpdatePacket.Entry(
            this.serverPlayer.getUUID(),
            this.serverPlayer.getGameProfile(),
            false,
            this.serverPlayer.connection != null ? this.serverPlayer.connection.latency() : 0,
            this.serverPlayer.gameMode(),
            this.serverPlayer.getTabListDisplayName(),
            this.serverPlayer.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.HAT),
            this.serverPlayer.getTabListOrder(),
            (net.minecraft.network.chat.RemoteChatSession.Data) null
         );
         ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(
            java.util.EnumSet.of(Action.UPDATE_LISTED), entry
         );
         for (ServerPlayer other : this.minecraftServer.getPlayerList().getPlayers()) {
            if (other != this.serverPlayer) {
               other.connection.send(packet);
            }
         }
      } catch (Throwable ignored) {
      }
   }

   private void tickInvulnerableTime() {      java.lang.reflect.Field field = ENTITY_INVULNERABLE_TIME;
      if (field == null || this.serverPlayer == null) {
         return;
      }

      try {
         // 假人常被当作「训练靶」，受击无敌帧会让连续攻击时有时无伤害，
         // 因此每 tick 直接把 invulnerableTime 清零，保证每次攻击都能造成伤害。
         field.setInt(this.serverPlayer, 0);
      } catch (Throwable ignored) {
      }
   }

   private void tickPhysics(ScheduledTask task) {
      if (this.serverPlayer != null && !this.serverPlayer.isRemoved() && !this.serverPlayer.isDeadOrDying()) {
         this.actions.tick();
         if (++this.autoRefillTickCounter >= autoRefillIntervalTicks) {
            this.autoRefillTickCounter = 0;
            try {
               xyz.ororigin.tianbot.bot.AutoRefill.tick(this);
            } catch (Throwable ignored) {
            }
         }
         if (this.firstPhysicsTick) {
            double x = this.serverPlayer.getX();
            double y = this.serverPlayer.getY();
            double z = this.serverPlayer.getZ();
            float yRot = this.serverPlayer.getYRot();
            float xRot = this.serverPlayer.getXRot();
            this.serverPlayer.xo = x;
            this.serverPlayer.yo = y;
            this.serverPlayer.zo = z;
            this.serverPlayer.doTick();
            this.serverPlayer.absSnapTo(x, y, z, yRot, xRot);
            this.firstPhysicsTick = false;
         } else {
            this.serverPlayer.doTick();
         }

         this.tickInvulnerableTime();

         if (!this.visible) {
            if (++this.unlistRefreshCounter >= 20) {
               this.unlistRefreshCounter = 0;
               // 双管齐下：从 TAB 内部数据移除（阻止它重新列出）+ 客户端标记为未列出（移除 Tab 显示但保留条目）
               xyz.ororigin.tianbot.utils.TabCompat.forceRemoveUuid(this.serverPlayer.getUUID());
               this.refreshUnlisted();
            }
         }

         if (this.chunkLoaderActive && this.spawnChunkPos != null && --this.loaderGraceTicks <= 0) {
            this.removeSpawnChunkTicket();
         }

         this.maybeAutoSave();
      } else {
         if (this.serverPlayer != null) {
            LOGGER.info("{}[BOT] bot dead or removed, logging out", this.serverPlayer.getPlainTextName());
         }

         this.logout();
      }
   }

   private void maybeAutoSave() {
      if (!this.visible) {
         long interval = autoSaveIntervalNanos;
         if (interval > 0L) {
            long now = System.nanoTime();
            if (this.lastSaveNanos < 0L) {
               this.lastSaveNanos = now + ThreadLocalRandom.current().nextLong(Math.min(interval, AUTO_SAVE_JITTER_NANOS));
            } else if (now - this.lastSaveNanos >= interval) {
               this.lastSaveNanos = now;
               if (this.savePlayerData()) {
                  LOGGER.debug("{}[BOT] auto-saved player data", this.serverPlayer.getPlainTextName());
               }
            }
         }
      }
   }

   public boolean savePlayerData() {
      ServerPlayer player = this.serverPlayer;
      if (player == null) {
         return false;
      } else if (!player.getBukkitEntity().isPersistent()) {
         return false;
      } else {
         this.minecraftServer.getPlayerList().playerIo.save(player);
         ServerStatsCounter stats = player.getStats();
         if (stats != null) {
            stats.save();
         }

         PlayerAdvancements advancements = player.getAdvancements();
         if (advancements != null) {
            advancements.save();
         }

         player.lastSave = System.nanoTime();
         this.lastSaveNanos = player.lastSave;
         return true;
      }
   }

   public boolean saveGhostDataOnDisable() {
      ServerPlayer player = this.serverPlayer;
      if (!this.visible && player != null && this.isSpawned()) {
         try {
            if (!this.savePlayerData()) {
               return false;
            } else {
               LOGGER.info("{}[BOT] ghost player data saved on plugin disable", player.getPlainTextName());
               return true;
            }
         } catch (Throwable var3) {
            LOGGER.warn("{}[BOT] failed to save ghost player data on plugin disable: {}", player.getPlainTextName(), var3.toString());
            return false;
         }
      } else {
         return false;
      }
   }

   private void removeSpawnChunkTicket() {
      if (this.spawnChunkPos != null) {
         try {
            this.serverPlayer
               .level()
               .moonrise$getChunkTaskScheduler()
               .chunkHolderManager
               .removeTicketAtLevel(TicketType.PLAYER_SPAWN, this.spawnChunkPos, 31, null);
         } finally {
            this.spawnChunkPos = null;
         }
      }
   }

   private void onTickRetired() {
      this.tickTask = null;
      if (this.spawnState != BotSpawnState.REMOVED) {
         this.logout();
      }

      this.spawnState = BotSpawnState.REMOVED;
   }

   public UUID getUUID(String name) {
      return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
   }

   @Override
   public String name() {
      return this.botName;
   }

   @Override
   public UUID uuid() {
      return this.getUUID(this.botName);
   }

   @Override
   public boolean isVisible() {
      return this.visible;
   }

   @Override
   public boolean isSpawned() {
      return this.spawnState == BotSpawnState.SPAWNED || this.spawnState == BotSpawnState.TICKING;
   }

   @Override
   public CompletableFuture<Void> attack() {
      return this.actions.addAction(AttackAction.once());
   }

   @Override
   public CompletableFuture<Void> attackContinuous() {
      return this.actions.addAction(AttackAction.continuous());
   }

   @Override
   public CompletableFuture<Void> attackInterval(int ticks) {
      return this.actions.addAction(AttackAction.interval(ticks));
   }

   @Override
   public CompletableFuture<Void> use() {
      return this.actions.addAction(UseAction.once());
   }

   @Override
   public CompletableFuture<Void> useContinuous() {
      return this.actions.addAction(UseAction.continuous());
   }

   @Override
   public CompletableFuture<Void> useInterval(int ticks) {
      return this.actions.addAction(UseAction.interval(ticks));
   }

   @Override
   public CompletableFuture<Void> dropItem() {
      return this.actions.addAction(DropAction.item());
   }

   @Override
   public CompletableFuture<Void> dropStack() {
      return this.actions.addAction(DropAction.stack());
   }

   @Override
   public CompletableFuture<Void> dropItemContinuous() {
      return this.actions.addAction(DropAction.itemContinuous());
   }

   @Override
   public CompletableFuture<Void> dropStackContinuous() {
      return this.actions.addAction(DropAction.stackContinuous());
   }

   @Override
   public CompletableFuture<Void> dropItemInterval(int ticks) {
      return this.actions.addAction(DropAction.itemInterval(ticks));
   }

   @Override
   public CompletableFuture<Void> dropStackInterval(int ticks) {
      return this.actions.addAction(DropAction.stackInterval(ticks));
   }

   @Override
   public CompletableFuture<Void> jump() {
      return this.actions.addAction(JumpAction.once());
   }

   @Override
   public CompletableFuture<Void> jumpContinuous() {
      return this.actions.addAction(JumpAction.continuous());
   }

   @Override
   public CompletableFuture<Void> jumpInterval(int ticks) {
      return this.actions.addAction(JumpAction.interval(ticks));
   }

   @Override
   public CompletableFuture<Void> swapHand() {
      return this.actions.addAction(SwapHandAction.once());
   }

   @Override
   public CompletableFuture<Void> swapHandContinuous() {
      return this.actions.addAction(SwapHandAction.continuous());
   }

   @Override
   public CompletableFuture<Void> swapHandInterval(int ticks) {
      return this.actions.addAction(SwapHandAction.interval(ticks));
   }

   @Override
   public CompletableFuture<Void> sneak() {
      return this.actions.addAction(SneakAction.once());
   }

   @Override
   public CompletableFuture<Void> unsneak() {
      return this.actions.addAction(UnSneakAction.once());
   }

   @Override
   public CompletableFuture<Void> sprint() {
      return this.actions.addAction(SprintAction.once());
   }

   @Override
   public CompletableFuture<Void> unsprint() {
      return this.actions.addAction(UnSprintAction.once());
   }

   @Override
   public CompletableFuture<Void> mount() {
      return this.actions.addAction(MountAction.rideable());
   }

   @Override
   public CompletableFuture<Void> mountAny() {
      return this.actions.addAction(MountAction.any());
   }

   @Override
   public CompletableFuture<Void> dismount() {
      return this.actions.addAction(DismountAction.once());
   }

   @Override
   public CompletableFuture<Void> lookNorth() {
      return this.actions.addAction(LookAction.north());
   }

   @Override
   public CompletableFuture<Void> lookSouth() {
      return this.actions.addAction(LookAction.south());
   }

   @Override
   public CompletableFuture<Void> lookEast() {
      return this.actions.addAction(LookAction.east());
   }

   @Override
   public CompletableFuture<Void> lookWest() {
      return this.actions.addAction(LookAction.west());
   }

   @Override
   public CompletableFuture<Void> lookUp() {
      return this.actions.addAction(LookAction.up());
   }

   @Override
   public CompletableFuture<Void> lookDown() {
      return this.actions.addAction(LookAction.down());
   }

   @Override
   public CompletableFuture<Void> lookAt(double x, double y, double z) {
      return this.actions.addAction(LookAction.lookAt(new Vec3(x, y, z)));
   }

   @Override
   public CompletableFuture<Void> look(float yaw, float pitch) {
      return this.actions.addAction(LookAction.rotation(yaw, pitch));
   }

   @Override
   public CompletableFuture<Void> turn(float deltaYaw, float deltaPitch) {
      return this.actions.addAction(LookAction.turn(deltaYaw, deltaPitch));
   }

   @Override
   public CompletableFuture<Void> moveForward() {
      return this.actions.addAction(MoveAction.forward());
   }

   @Override
   public CompletableFuture<Void> moveBackward() {
      return this.actions.addAction(MoveAction.backward());
   }

   @Override
   public CompletableFuture<Void> moveLeft() {
      return this.actions.addAction(MoveAction.left());
   }

   @Override
   public CompletableFuture<Void> moveRight() {
      return this.actions.addAction(MoveAction.right());
   }

   @Override
   public CompletableFuture<Void> moveVector(float forward, float strafing) {
      return this.actions.addAction(MoveAction.vector(forward, strafing));
   }

   @Override
   public CompletableFuture<Void> stopMoving() {
      return this.actions.addAction(MoveAction.stop());
   }

   @Override
   public CompletableFuture<Void> sleep(int ticks) {
      return this.actions.blockAddAction(WaitAction.of(ticks));
   }

   @Override
   public CompletableFuture<Void> stopActions() {
      return this.actions.terminate();
   }

   @Override
   public CompletableFuture<Void> stopCurrentActions() {
      return this.actions.stopCurrent();
   }

   @Override
   public CompletableFuture<Void> say(String content) {
      return this.actions.addAction(ChatAction.say(content));
   }

   @Override
   public CompletableFuture<Void> say(String content, @Nullable CommandSender feedbackTo) {
      return this.actions.addAction(ChatAction.say(content, this.feedbackSourceOf(feedbackTo)));
   }

   @Nullable
   private CommandSource feedbackSourceOf(@Nullable final CommandSender feedbackTo) {
      return feedbackTo == null ? null : new CommandSource() {
         {
            Objects.requireNonNull(Bot.this);
         }

         public void sendSystemMessage(Component message) {
            feedbackTo.sendMessage(PaperAdventure.asAdventure(message));
         }

         public boolean acceptsSuccess() {
            return true;
         }

         public boolean acceptsFailure() {
            return true;
         }

         public boolean shouldInformAdmins() {
            return true;
         }

         public CommandSender getBukkitSender(CommandSourceStack wrapper) {
            return (CommandSender)(wrapper.getEntity() != null ? wrapper.getEntity().getBukkitEntity() : feedbackTo);
         }
      };
   }

   @Override
   public CompletableFuture<Void> runScript(String json) {
      return ScriptParser.parseAndRun(this.actions, json);
   }

   public void logout() {
      this.logout(null);
   }

   public void logout(net.kyori.adventure.text.Component leaveMessage) {
      this.actions.terminate();
      if (this.serverPlayer == null) {
         this.spawnState = BotSpawnState.REMOVED;
         this.unregisterFromManager();
      } else if (this.spawnState != BotSpawnState.REMOVED) {
         ServerLevel level = this.serverPlayer.level();
         if (level == null) {
            this.spawnState = BotSpawnState.REMOVED;
            this.unregisterFromManager();
         } else {
            int chunkX = SectionPos.blockToSectionCoord(this.serverPlayer.getBlockX());
            int chunkZ = SectionPos.blockToSectionCoord(this.serverPlayer.getBlockZ());
            RegionizedServer.getInstance().taskQueue.queueOrExecuteTickTask(level, chunkX, chunkZ, () -> this.doLogout(leaveMessage));
         }
      }
   }

   private void doLogout(net.kyori.adventure.text.Component leaveMessage) {
      if (this.spawnState != BotSpawnState.REMOVED && this.serverPlayer != null) {
         ServerLevel level = this.serverPlayer.level();
         if (level != null && level.getCurrentWorldData() != null) {
            this.spawnState = BotSpawnState.REMOVED;
            PlayerList playerList = this.minecraftServer.getPlayerList();
            if (!this.worldAdded) {
               LOGGER.info("{}[BOT] logout while never added to world, lightweight cleanup", this.serverPlayer.getPlainTextName());
               this.cleanupAfterRemoval();
            } else {
               this.serverPlayer.disconnect();
               level.getCurrentWorldData().removeConnection(this.serverPlayer);
               net.kyori.adventure.text.Component quitMessage;
               if (this.serverPlayer.isRemoved()) {
                  quitMessage = this.softQuit(playerList, leaveMessage);
               } else {
                  quitMessage = leaveMessage == null ? playerList.remove(this.serverPlayer) : playerList.remove(this.serverPlayer, leaveMessage);
               }

               if (this.visible && quitMessage != null && !quitMessage.equals(net.kyori.adventure.text.Component.empty())) {
                  playerList.broadcastSystemMessage(PaperAdventure.asVanilla(quitMessage), false);
               }

               LOGGER.info("{}[BOT] logged out", this.serverPlayer.getPlainTextName());
               ((CraftServer)Bukkit.getServer()).getPluginManager().callEvent(new BotQuitEvent(this));
               this.cleanupAfterRemoval();
            }
         } else {
            LOGGER.info("{}[BOT] skip logout (server shutting down)", this.serverPlayer.getPlainTextName());
            if (!this.visible && this.savePlayerData()) {
               LOGGER.info("{}[BOT] player data saved before shutdown", this.serverPlayer.getPlainTextName());
            }

            this.spawnState = BotSpawnState.REMOVED;
         }
      }
   }

   private net.kyori.adventure.text.Component softQuit(PlayerList playerList, net.kyori.adventure.text.Component leaveMessage) {
      if (leaveMessage == null) {
         leaveMessage = net.kyori.adventure.text.Component.translatable(
            "multiplayer.player.left",
            NamedTextColor.YELLOW,
            new ComponentLike[]{net.kyori.adventure.text.Component.text(this.serverPlayer.getScoreboardName())}
         );
      }

      PlayerQuitEvent event = new PlayerQuitEvent(this.serverPlayer.getBukkitEntity(), leaveMessage, this.serverPlayer.quitReason);
      ((CraftServer)Bukkit.getServer()).getPluginManager().callEvent(event);
      this.serverPlayer.getBukkitEntity().disconnect();
      this.savePlayerData();
      playerList.getPlayers().remove(this.serverPlayer);
      playerList.getPlayersByUUID().remove(this.serverPlayer.getUUID());
      this.removeFromNameMap(playerList);
      ClientboundPlayerInfoRemovePacket packet = new ClientboundPlayerInfoRemovePacket(List.of(this.serverPlayer.getUUID()));

      for (ServerPlayer other : playerList.getPlayers()) {
         if (other.getBukkitEntity().canSee(this.serverPlayer.getBukkitEntity())) {
            other.connection.send(packet);
         }
      }

      return event.quitMessage();
   }

   private void removeFromNameMap(PlayerList playerList) {
      try {
         Field byName = PlayerList.class.getDeclaredField("playersByName");
         byName.setAccessible(true);
         Map<String, ServerPlayer> playersByName = (Map<String, ServerPlayer>)byName.get(playerList);
         playersByName.remove(this.serverPlayer.getScoreboardName().toLowerCase(Locale.ROOT));
      } catch (ReflectiveOperationException var4) {
      }
   }

   public CompletableFuture<Void> setVisible(boolean target) {
      CompletableFuture<Void> future = new CompletableFuture<>();
      if (target) {
         // 假人固定 Ghost，禁止出现在 Tab 列表。
         future.completeExceptionally(new IllegalStateException("假人始终以 Ghost 模式运行，不会显示在 Tab 列表"));
         return future;
      }

      if (this.serverPlayer == null || this.spawnState == BotSpawnState.REMOVED) {
         future.completeExceptionally(new IllegalStateException(Lang.get("error.not-spawned")));
         return future;
      } else if (this.visible == target) {
         future.complete(null);
         return future;
      } else {
         ServerLevel level = this.serverPlayer.level();
         if (level == null) {
            future.completeExceptionally(new IllegalStateException(Lang.get("error.world-unavailable")));
            return future;
         } else {
            int chunkX = SectionPos.blockToSectionCoord(this.serverPlayer.getBlockX());
            int chunkZ = SectionPos.blockToSectionCoord(this.serverPlayer.getBlockZ());
            RegionizedServer.getInstance().taskQueue.queueOrExecuteTickTask(level, chunkX, chunkZ, () -> {
               try {
                  if (target) {
                     this.setVisibleTrue();
                  } else {
                     this.setVisibleFalse();
                  }

                  future.complete(null);
               } catch (Throwable var4x) {
                  future.completeExceptionally(var4x);
               }
            });
            return future;
         }
      }
   }

   private void setVisibleTrue() {
      this.applyListingState(true);
      PlayerList playerList = this.minecraftServer.getPlayerList();
      if (!playerList.getPlayers().contains(this.serverPlayer)) {
         playerList.getPlayers().add(this.serverPlayer);
      }

      playerList.getPlayersByUUID().put(this.serverPlayer.getUUID(), this.serverPlayer);

      try {
         Field byName = PlayerList.class.getDeclaredField("playersByName");
         byName.setAccessible(true);
         Map<String, ServerPlayer> playersByName = (Map<String, ServerPlayer>)byName.get(playerList);
         playersByName.put(this.serverPlayer.getScoreboardName().toLowerCase(Locale.ROOT), this.serverPlayer);
      } catch (ReflectiveOperationException var5) {
         TianBotPlugin.instance.getLogger().severe(Lang.t("log.bot-name-register-failed-v2", "reason", var5));
      }

      ClientboundPlayerInfoUpdatePacket packet = ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(this.serverPlayer));

      for (ServerPlayer other : playerList.getPlayers()) {
         if (other != this.serverPlayer && other.getBukkitEntity().canSee(this.serverPlayer.getBukkitEntity())) {
            other.connection.send(packet);
         }
      }

      this.visible = true;
      LOGGER.info("{}[BOT] now visible (registered into PlayerList)", this.serverPlayer.getPlainTextName());
   }

   private void setVisibleFalse() {
      this.applyListingState(false);
      PlayerList playerList = this.minecraftServer.getPlayerList();
      playerList.getPlayers().remove(this.serverPlayer);
      playerList.getPlayersByUUID().remove(this.serverPlayer.getUUID());
      this.removeFromNameMap(playerList);
      ClientboundPlayerInfoRemovePacket packet = new ClientboundPlayerInfoRemovePacket(List.of(this.serverPlayer.getUUID()));

      for (ServerPlayer other : playerList.getPlayers()) {
         if (other.getBukkitEntity().canSee(this.serverPlayer.getBukkitEntity())) {
            other.connection.send(packet);
         }
      }

      this.visible = false;
      LOGGER.info("{}[BOT] now ghost (removed from PlayerList)", this.serverPlayer.getPlainTextName());
   }

   public void kick(Component reason, net.kyori.adventure.text.Component leaveMessage) {
      if (this.serverPlayer != null && this.spawnState != BotSpawnState.REMOVED) {
         this.serverPlayer.quitReason = QuitReason.KICKED;
         LOGGER.info("{}[BOT] kicking: {}", this.serverPlayer.getPlainTextName(), reason.getString());
         this.logout(leaveMessage);
      }
   }

   private void cleanupAfterRemoval() {
      this.actions.shutdown();
      if (this.tickTask != null) {
         this.tickTask.cancel();
         this.tickTask = null;
      }

      this.chunkLoaderActive = false;
      this.worldAdded = false;
      this.spawnState = BotSpawnState.REMOVED;
      this.removeSpawnChunkTicket();
      this.unregisterFromManager();
   }

   private void unregisterFromManager() {
      BotManager.unregister(this);
   }
}
