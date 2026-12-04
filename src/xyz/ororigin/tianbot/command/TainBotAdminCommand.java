package xyz.ororigin.tianbot.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.FinePositionResolver;
import io.papermc.paper.command.brigadier.argument.resolvers.RotationResolver;
import io.papermc.paper.math.FinePosition;
import io.papermc.paper.math.Rotation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.io.File;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import xyz.ororigin.tianbot.TianBotPlugin;
import xyz.ororigin.tianbot.bot.Bot;
import xyz.ororigin.tianbot.bot.BotBilling;
import xyz.ororigin.tianbot.bot.BotManager;
import xyz.ororigin.tianbot.bot.BotSpawnState;
import xyz.ororigin.tianbot.bot.BotNamePrefix;
import xyz.ororigin.tianbot.bot.action.script.ScriptParseException;
import xyz.ororigin.tianbot.data.DatabaseManager;
import xyz.ororigin.tianbot.gui.BotManagerGui;
import xyz.ororigin.tianbot.utils.EconomyCompat;
import xyz.ororigin.tianbot.utils.Lang;

public final class TainBotAdminCommand {
   public static final String ROOT_LABEL = "player";
   public static final int MAX_BOTS_PER_PLAYER = 1;
   private static final Map<UUID, String> OWNER_BOTS = new ConcurrentHashMap<>();
    private static final Map<String, UUID> BOT_OWNERS = new ConcurrentHashMap<>();
   private static File ownerFile;
   private static boolean ownersLoaded;

   private static File ownerFile() {
      if (ownerFile == null) {
         File folder = TianBotPlugin.instance.getDataFolder();
         if (!folder.exists()) {
            folder.mkdirs();
         }

         ownerFile = new File(folder, "owners.yml");
      }

      return ownerFile;
   }

   private static synchronized void loadOwners() {
      if (ownersLoaded) {
         return;
      }

      ownersLoaded = true;

      try {
         File file = ownerFile();
         if (!file.exists()) {
            return;
         }

         YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
         if (yaml.getConfigurationSection("owners") == null) {
            return;
         }

         for (String key : yaml.getConfigurationSection("owners").getKeys(false)) {
            String botName = yaml.getString("owners." + key);
            if (botName != null && !botName.isEmpty()) {
               try {
                  UUID ownerId = UUID.fromString(key);
                  OWNER_BOTS.put(ownerId, botName);
                  BOT_OWNERS.put(botName, ownerId);
               } catch (IllegalArgumentException ignored) {
               }
            }
         }
      } catch (Throwable ignored) {
      }
   }

   private static synchronized void saveOwners() {
      try {
         YamlConfiguration yaml = new YamlConfiguration();
         yaml.createSection("owners");

         for (Map.Entry<UUID, String> entry : OWNER_BOTS.entrySet()) {
            yaml.set("owners." + entry.getKey(), entry.getValue());
         }

         yaml.save(ownerFile());
      } catch (Throwable ignored) {
      }
   }


   public static void setOwner(UUID ownerId, String botRealName) {
      String previous = OWNER_BOTS.put(ownerId, botRealName);
      if (previous != null) {
         BOT_OWNERS.remove(previous, ownerId);
      }

      BOT_OWNERS.put(botRealName, ownerId);
      saveOwners();
   }

   public static void clearOwner(String botRealName) {
      boolean changed = false;
      Iterator<Map.Entry<UUID, String>> iterator = OWNER_BOTS.entrySet().iterator();
      while (iterator.hasNext()) {
         Map.Entry<UUID, String> entry = iterator.next();
         if (entry.getValue().equals(botRealName)) {
            iterator.remove();
            BOT_OWNERS.remove(botRealName, entry.getKey());
            changed = true;
         }
      }

      if (changed) {
         saveOwners();
      }
   }

   public static UUID getOwnerOf(String botRealName) {
      return BOT_OWNERS.get(botRealName);
   }

   /** 供 GUI 读取的全部「已创建假人」档案：主人 UUID -> 假人真实名。 */
   public static Map<UUID, String> ownerSnapshot() {
      ensureOwnersLoaded();
      return Map.copyOf(OWNER_BOTS);
   }

   public static void ensureOwnersLoaded() {
      loadOwners();
   }

   /** 创建一个假人需要消耗的金币。 */
   public static double createCost() {
      return Math.max(0.0D, TianBotPlugin.instance.getConfig().getDouble("economy.create-cost", 100.0D));
   }

   private TainBotAdminCommand() {
   }

   public static LiteralCommandNode<CommandSourceStack> build() {
      LiteralArgumentBuilder<CommandSourceStack> root = (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                  "player"
               )
               .requires(source -> true))
            .then(
               ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("botlist").executes(TainBotAdminCommand::botList))
                     .then(Commands.literal("ghost").executes(context -> botList(context, true))))
                  .then(Commands.literal("visible").executes(context -> botList(context, false)))
            ))
         .then(
            ((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)((RequiredArgumentBuilder)Commands.argument(
                                                                              "player", BotNameArgumentType.botName()
                                                                           )
                                                                           .suggests(CommandSupport.suggestBots())
                                                                           .then(Commands.literal("stop").executes(TainBotAdminCommand::stop)))
                                                                        .then(Commands.literal("kill").executes(TainBotAdminCommand::kill)))
                                                                     .then(actionCommand("use", "action.use", Bot::use, Bot::useContinuous, Bot::useInterval)))
                                                                  .then(actionCommand("jump", "action.jump", Bot::jump, Bot::jumpContinuous, Bot::jumpInterval)))
                                                               .then(
                                                                  actionCommand(
                                                                     "attack", "action.attack", Bot::attack, Bot::attackContinuous, Bot::attackInterval
                                                                  )
                                                               ))
                                                            .then(
                                                               actionCommand(
                                                                  "drop", "action.drop", Bot::dropItem, Bot::dropItemContinuous, Bot::dropItemInterval
                                                               )
                                                            ))
                                                         .then(
                                                            actionCommand(
                                                               "dropStack",
                                                               "action.dropStack",
                                                               Bot::dropStack,
                                                               Bot::dropStackContinuous,
                                                               Bot::dropStackInterval
                                                            )
                                                         ))
                                                      .then(
                                                         actionCommand(
                                                            "swapHands", "action.swapHands", Bot::swapHand, Bot::swapHandContinuous, Bot::swapHandInterval
                                                         )
                                                      ))
                                                   .then(
                                                      ((LiteralArgumentBuilder)Commands.literal("mount").executes(manipulate("action.mount", Bot::mount)))
                                                         .then(Commands.literal("anything").executes(manipulate("action.mount-anything", Bot::mountAny)))
                                                   ))
                                                .then(Commands.literal("dismount").executes(manipulate("action.dismount", Bot::dismount))))
                                             .then(Commands.literal("sneak").executes(manipulate("action.sneak", Bot::sneak))))
                                          .then(Commands.literal("unsneak").executes(manipulate("action.unsneak", Bot::unsneak))))
                                       .then(Commands.literal("sprint").executes(manipulate("action.sprint", Bot::sprint))))
                                    .then(Commands.literal("unsprint").executes(manipulate("action.unsprint", Bot::unsprint))))
                                 .then(lookSubtree()))
                              .then(turnSubtree()))
                           .then(moveSubtree()))
                        .then(Commands.literal("ghostmode").then(Commands.argument("mode", BoolArgumentType.bool()).executes(TainBotAdminCommand::ghostMode))))
                     .then(Commands.literal("spawn").executes(TainBotAdminCommand::spawn)))
                  .then(Commands.literal("chat").then(Commands.argument("message", StringArgumentType.greedyString()).executes(TainBotAdminCommand::chat))))
               .then(Commands.literal("script").then(Commands.argument("script", StringArgumentType.greedyString()).executes(TainBotAdminCommand::script)))
         );
      root.then(
         Commands.literal("spawn")
            .then(Commands.argument("player", BotNameArgumentType.botName()).executes(TainBotAdminCommand::spawn))
      );
      root.then(Commands.literal("economy").executes(TainBotAdminCommand::economyStatus));
      root.executes(TainBotAdminCommand::openGui);
      root.then(Commands.literal("gui").executes(TainBotAdminCommand::openGui));
      loadOwners();
      LiteralCommandNode<CommandSourceStack> built = root.build();
      CommandNode<CommandSourceStack> botNode = built.getChild("player");
      if (botNode != null) {
         botNode.addChild(Commands.literal("tp").executes(TainBotAdminCommand::teleportToOwner).build());
      }

      return built;
   }

   private static int openGui(CommandContext<CommandSourceStack> context) {
       CommandSender sender = ((CommandSourceStack)context.getSource()).getSender();
       if (sender instanceof Player player) {
          BotManagerGui.open(player);
       } else {
          CommandSupport.failure(sender, "只有玩家可以打开假人管理界面");
       }

       return 1;
    }

    private static int economyStatus(CommandContext<CommandSourceStack> context) {
      CommandSender sender = ((CommandSourceStack)context.getSource()).getSender();
      boolean available = EconomyCompat.isAvailable();
      sender.sendPlainMessage("经济系统: " + (available
         ? "已接入 Vault，创建与在线会计费"
         : "未接入（当前不扣费），请确认已安装 Vault + 经济插件（如 CMI / Essentials）"));
      if (sender instanceof Player player) {
         sender.sendPlainMessage("你的余额: " + EconomyCompat.balance(player)
            + "，创建假人 " + (long)createCost() + " 金币；召唤时预扣 " + (long)BotBilling.hourlyCost()
            + " 金币，之后每小时预扣 " + (long)BotBilling.hourlyCost() + " 金币（下线不退）");
      } else {
         sender.sendPlainMessage("创建假人 " + (long)createCost() + " 金币；召唤时预扣 "
            + (long)BotBilling.hourlyCost() + " 金币，之后每小时预扣 "
            + (long)BotBilling.hourlyCost() + " 金币（下线不退）");
      }

      return 1;
   }

   private static int ghostMode(CommandContext<CommandSourceStack> context) {
      Bot bot = CommandSupport.resolveBot(context);
      if (bot == null) {
         return 0;
      } else {
         boolean ghost = BoolArgumentType.getBool(context, "mode");
         CommandSender sender = ((CommandSourceStack)context.getSource()).getSender();
         CommandSupport.respond(
            bot.setVisible(!ghost),
            sender,
            Lang.t("command.ghost.switched", "player", bot.name(), "mode", Lang.get(ghost ? "command.mode.ghost" : "command.mode.visible"))
         );
         return 1;
      }
   }

   private static int spawn(CommandContext<CommandSourceStack> context) {
      CommandSender sender = ((CommandSourceStack)context.getSource()).getSender();
      String displayName = StringArgumentType.getString(context, "player");
      if (!BotNamePrefix.isDisplayNameValid(displayName)) {
         CommandSupport.failure(sender, Lang.t("command.spawn.name-too-long", "max", BotNamePrefix.maxDisplayNameLength()));
         return 0;
      } else {
         String realName = BotNamePrefix.getBotRealName(displayName);
         Player owner = sender instanceof Player ? (Player)sender : null;
         if (owner != null) {
            String ownedName = OWNER_BOTS.get(owner.getUniqueId());
            if (ownedName != null) {
               Bot ownedBot = BotManager.getBot(ownedName).orElse(null);
               if (ownedBot != null && ownedBot.spawnState != BotSpawnState.NONE && ownedBot.spawnState != BotSpawnState.REMOVED) {
                  CommandSupport.failure(sender, Lang.t("command.spawn.limit-reached", "player", BotNamePrefix.getDisplayName(ownedName)));
                  return 0;
               }

               OWNER_BOTS.remove(owner.getUniqueId(), ownedName);
            }
         }

         Bot existing = BotManager.getBot(realName).orElse(null);
         if (existing != null && existing.isSpawned()) {
            CommandSupport.failure(sender, Lang.t("command.spawn.already-online", "player", displayName));
            return 0;
         } else {
            if (!DatabaseManager.isReady()) {
               CommandSupport.success(sender, Lang.get("command.spawn.db-unavailable"));
            }

            if (owner != null) {
               double cost = createCost();
               if (!EconomyCompat.charge(owner, cost)) {
                  CommandSupport.failure(sender, "金币不足，创建一个假人需要 " + (long)cost
                     + " 金币（当前余额 " + (long)EconomyCompat.balance(owner) + "）");
                  return 0;
               }

               setOwner(owner.getUniqueId(), realName);
            }

            TianBotPlugin.getApi().spawnBotAt(realName, owner == null ? null : owner.getLocation()).whenComplete((bot, throwable) -> {
               if (throwable != null) {
                  clearOwner(realName);
                  if (owner != null) {
                     EconomyCompat.deposit(owner, createCost());
                  }

                  CommandSupport.failure(sender, Lang.t("command.spawn.failed", "player", displayName, "reason", throwable.getMessage()));
               } else {
                  Bot spawned = BotManager.getBot(realName).orElse(null);
                  if (spawned != null && !BotBilling.chargeSpawn(spawned)) {
                     spawned.logout();
                     clearOwner(realName);
                     if (owner != null) {
                        EconomyCompat.deposit(owner, createCost());
                     }

                     CommandSupport.failure(sender, "余额不足支付首小时 " + (long)BotBilling.hourlyCost()
                        + " 金币，已取消召唤并退还创建费用");
                  } else {
                     if (spawned != null) {
                        BotBilling.markOnline(realName);
                     }

                     CommandSupport.success(sender, Lang.t("command.spawn.success", "player", displayName));
                  }
               }
            });
            return 1;
         }
      }
   }

   private static int chat(CommandContext<CommandSourceStack> context) {
      Bot bot = CommandSupport.resolveBot(context);
      if (bot == null) {
         return 0;
      } else {
         CommandSender sender = ((CommandSourceStack)context.getSource()).getSender();
         String content = StringArgumentType.getString(context, "message");
         CommandSupport.respond(bot.say(content, sender), sender, Lang.t("command.chat.output", "player", bot.name(), "message", content));
         return 1;
      }
   }

   private static int script(CommandContext<CommandSourceStack> context) {
      Bot bot = CommandSupport.resolveBot(context);
      if (bot == null) {
         return 0;
      } else {
         CommandSender sender = ((CommandSourceStack)context.getSource()).getSender();
         String json = StringArgumentType.getString(context, "script");

         try {
            CommandSupport.respond(bot.runScript(json), sender, Lang.t("command.script.started", "player", bot.name()));
         } catch (ScriptParseException var5) {
            CommandSupport.failure(sender, Lang.t("command.script.parse-failed", "reason", var5.getMessage()));
         }

         return 1;
      }
   }

   private static int stop(CommandContext<CommandSourceStack> context) {
      Bot bot = CommandSupport.resolveBot(context);
      if (bot == null) {
         return 0;
      } else {
         CommandSupport.respond(bot.stopActions(), ((CommandSourceStack)context.getSource()).getSender(), Lang.t("command.stop.done", "player", bot.name()));
         return 1;
      }
   }

   private static int kill(CommandContext<CommandSourceStack> context) {
      CommandSender sender = ((CommandSourceStack)context.getSource()).getSender();
      String displayName = StringArgumentType.getString(context, "player");
      if (CommandSupport.resolveBot(context) == null) {
         return 0;
      } else {
         String realName = BotNamePrefix.getBotRealName(displayName);
         CommandSupport.respond(TianBotPlugin.getApi().stopBot(realName), sender, Lang.t("command.kill.done", "player", displayName));
         clearOwner(realName);

         return 1;
      }
   }

   private static int teleportToOwner(CommandContext<CommandSourceStack> context) {
      Bot bot = CommandSupport.resolveBot(context);
      if (bot == null) {
         return 0;
      } else {
         CommandSender sender = ((CommandSourceStack)context.getSource()).getSender();
         String displayName = StringArgumentType.getString(context, "player");
         UUID ownerId = getOwnerOf(bot.name());
         if (ownerId == null) {
            CommandSupport.failure(sender, Lang.t("command.tp.no-owner", "player", displayName));
            return 0;
         } else {
            Player owner = Bukkit.getPlayer(ownerId);
            if (owner == null) {
               CommandSupport.failure(sender, Lang.t("command.tp.owner-offline", "player", displayName));
               return 0;
            } else if (bot.serverPlayer == null) {
               CommandSupport.failure(sender, Lang.get("error.not-spawned"));
               return 0;
            } else {
               Entity entity = bot.serverPlayer.getBukkitEntity();
               entity.teleportAsync(owner.getLocation()).whenComplete((result, throwable) -> {
                  if (throwable != null) {
                     CommandSupport.failure(sender, Lang.t("command.tp.failed", "player", displayName, "reason", throwable.getMessage()));
                  } else if (result == null || !result) {
                     CommandSupport.failure(sender, Lang.t("command.tp.failed", "player", displayName, "reason", "传送被拒绝"));
                  } else {
                     CommandSupport.success(sender, Lang.t("command.tp.success", "player", displayName));
                     Bukkit.getRegionScheduler().runDelayed(TianBotPlugin.instance, owner.getLocation(), task -> {
                        if (bot.tickTask == null && bot.isSpawned()) {
                           bot.spawnState = BotSpawnState.SPAWNED;
                           bot.start();
                        }
                     }, 2L);
                  }
               });
               return 1;
            }
         }
      }
   }

   private static int botList(CommandContext<CommandSourceStack> context) {
      return botList(context, null);
   }

   private static int botList(CommandContext<CommandSourceStack> context, Boolean visibilityFilter) {
      CommandSender sender = ((CommandSourceStack)context.getSource()).getSender();
      List<Bot> bots = new ArrayList<>(BotManager.bots());
      if (visibilityFilter != null) {
         bots.removeIf(botx -> botx.isVisible() != visibilityFilter);
      }

      bots.sort(Comparator.comparing(Bot::name, String.CASE_INSENSITIVE_ORDER));
      if (bots.isEmpty()) {
         CommandSupport.success(sender, Lang.get("command.botlist.empty"));
         return 1;
      } else {
         CommandSupport.success(sender, Lang.t("command.botlist.header", "count", bots.size()));

         for (Bot bot : bots) {
            CommandSupport.success(sender, describeBot(bot));
         }

         return 1;
      }
   }

   private static String describeBot(Bot bot) {
      String mode = Lang.get(bot.isVisible() ? "command.mode.visible" : "command.mode.ghost");
      String state = describeState(bot);
      if (bot.isSpawned() && bot.serverPlayer != null) {
         String world = bot.serverPlayer.level().dimension().identifier().toString();
         int x = bot.serverPlayer.getBlockX();
         int y = bot.serverPlayer.getBlockY();
         int z = bot.serverPlayer.getBlockZ();
         long onlineMillis = bot.spawnedAtMillis < 0L ? 0L : System.currentTimeMillis() - bot.spawnedAtMillis;
         return Lang.t(
            "command.botlist.entry",
            "name",
            BotNamePrefix.getDisplayName(bot.name()),
            "mode",
            mode,
            "state",
            state,
            "world",
            world,
            "x",
            x,
            "y",
            y,
            "z",
            z,
            "online",
            formatDuration(onlineMillis)
         );
      } else {
         return Lang.t("command.botlist.entry-basic", "name", BotNamePrefix.getDisplayName(bot.name()), "mode", mode, "state", state);
      }
   }

   private static String describeState(Bot bot) {
      if (bot.isSpawned()) {
         return Lang.get("command.botlist.state.spawned");
      } else {
         return switch (bot.spawnState) {
            case NONE -> Lang.get("command.botlist.state.not-spawned");
            case PREPARE, READY -> Lang.get("command.botlist.state.spawning");
            case REMOVED -> Lang.get("command.botlist.state.removed");
            default -> bot.spawnState.name();
         };
      }
   }

   private static String formatDuration(long millis) {
      long totalSeconds = Math.max(0L, millis / 1000L);
      long minutes = totalSeconds / 60L;
      long seconds = totalSeconds % 60L;
      return Lang.t("command.botlist.online-duration", "minutes", minutes, "seconds", seconds);
   }

   private static LiteralArgumentBuilder<CommandSourceStack> lookSubtree() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                 "look"
                              )
                              .then(Commands.literal("north").executes(manipulate("action.look-north", Bot::lookNorth))))
                           .then(Commands.literal("south").executes(manipulate("action.look-south", Bot::lookSouth))))
                        .then(Commands.literal("east").executes(manipulate("action.look-east", Bot::lookEast))))
                     .then(Commands.literal("west").executes(manipulate("action.look-west", Bot::lookWest))))
                  .then(Commands.literal("up").executes(manipulate("action.look-up", Bot::lookUp))))
               .then(Commands.literal("down").executes(manipulate("action.look-down", Bot::lookDown))))
            .then(
               Commands.literal("at")
                  .then(
                     Commands.argument("position", ArgumentTypes.finePosition())
                        .executes(
                           context -> {
                              Bot bot = CommandSupport.resolveBot(context);
                              if (bot == null) {
                                 return 0;
                              } else {
                                 FinePosition position = (FinePosition)((FinePositionResolver)context.getArgument("position", FinePositionResolver.class))
                                    .resolve((CommandSourceStack)context.getSource());
                                 CommandSupport.respond(
                                    bot.lookAt(position.x(), position.y(), position.z()),
                                    ((CommandSourceStack)context.getSource()).getSender(),
                                    Lang.t("command.action.added", "player", bot.name(), "action", Lang.get("action.look-at"))
                                 );
                                 return 1;
                              }
                           }
                        )
                  )
            ))
         .then(
            Commands.argument("direction", ArgumentTypes.rotation())
               .executes(
                  context -> {
                     Bot bot = CommandSupport.resolveBot(context);
                     if (bot == null) {
                        return 0;
                     } else {
                        Rotation rotation = (Rotation)((RotationResolver)context.getArgument("direction", RotationResolver.class))
                           .resolve((CommandSourceStack)context.getSource());
                        CommandSupport.respond(
                           bot.look(rotation.yaw(), rotation.pitch()),
                           ((CommandSourceStack)context.getSource()).getSender(),
                           Lang.t("command.action.added", "player", bot.name(), "action", Lang.get("action.look"))
                        );
                        return 1;
                     }
                  }
               )
         );
   }

   private static LiteralArgumentBuilder<CommandSourceStack> turnSubtree() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("turn")
                  .then(Commands.literal("left").executes(manipulate("action.turn-left", bot -> bot.turn(-90.0F, 0.0F)))))
               .then(Commands.literal("right").executes(manipulate("action.turn-right", bot -> bot.turn(90.0F, 0.0F)))))
            .then(Commands.literal("back").executes(manipulate("action.turn-back", bot -> bot.turn(180.0F, 0.0F)))))
         .then(
            Commands.argument("rotation", ArgumentTypes.rotation())
               .executes(
                  context -> {
                     Bot bot = CommandSupport.resolveBot(context);
                     if (bot == null) {
                        return 0;
                     } else {
                        Rotation rotation = (Rotation)((RotationResolver)context.getArgument("rotation", RotationResolver.class))
                           .resolve((CommandSourceStack)context.getSource());
                        CommandSupport.respond(
                           bot.turn(rotation.yaw(), rotation.pitch()),
                           ((CommandSourceStack)context.getSource()).getSender(),
                           Lang.t("command.action.added", "player", bot.name(), "action", Lang.get("action.turn"))
                        );
                        return 1;
                     }
                  }
               )
         );
   }

   private static LiteralArgumentBuilder<CommandSourceStack> moveSubtree() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                        "move"
                     )
                     .executes(manipulate("action.move-stop", Bot::stopMoving)))
                  .then(Commands.literal("forward").executes(manipulate("action.move-forward", Bot::moveForward))))
               .then(Commands.literal("backward").executes(manipulate("action.move-backward", Bot::moveBackward))))
            .then(Commands.literal("left").executes(manipulate("action.move-left", Bot::moveLeft))))
         .then(Commands.literal("right").executes(manipulate("action.move-right", Bot::moveRight)));
   }

   private static LiteralArgumentBuilder<CommandSourceStack> actionCommand(
      String literal,
      String display,
      Function<Bot, CompletableFuture<Void>> once,
      Function<Bot, CompletableFuture<Void>> continuous,
      TainBotAdminCommand.IntervalAction interval
   ) {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(literal)
                  .executes(manipulate(display, once)))
               .then(Commands.literal("once").executes(manipulate(display, once))))
            .then(Commands.literal("continuous").executes(manipulate(display, continuous))))
         .then(
            Commands.literal("interval")
               .then(
                  Commands.argument("ticks", IntegerArgumentType.integer(1))
                     .executes(
                        context -> {
                           Bot bot = CommandSupport.resolveBot(context);
                           if (bot == null) {
                              return 0;
                           } else {
                              int ticks = IntegerArgumentType.getInteger(context, "ticks");
                              CommandSupport.respond(
                                 interval.apply(bot, ticks),
                                 ((CommandSourceStack)context.getSource()).getSender(),
                                 Lang.t("command.action.added-interval", "player", bot.name(), "action", Lang.get(display), "ticks", ticks)
                              );
                              return 1;
                           }
                        }
                     )
               )
         );
   }

   private static Command<CommandSourceStack> manipulate(String display, Function<Bot, CompletableFuture<Void>> action) {
      return context -> {
         Bot bot = CommandSupport.resolveBot(context);
         if (bot == null) {
            return 0;
         } else {
            CommandSupport.respond(
               action.apply(bot),
               ((CommandSourceStack)context.getSource()).getSender(),
               Lang.t("command.action.added", "player", bot.name(), "action", Lang.get(display))
            );
            return 1;
         }
      };
   }

   @FunctionalInterface
   private interface IntervalAction {
      CompletableFuture<Void> apply(Bot var1, int var2);
   }
}
