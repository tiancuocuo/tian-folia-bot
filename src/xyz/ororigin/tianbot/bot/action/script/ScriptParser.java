package xyz.ororigin.tianbot.bot.action.script;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import net.minecraft.world.phys.Vec3;
import xyz.ororigin.tianbot.bot.action.Action;
import xyz.ororigin.tianbot.bot.action.ActionHandler;
import xyz.ororigin.tianbot.bot.action.StopCurrentAction;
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

public final class ScriptParser {
   private ScriptParser() {
   }

   public static ScriptDefinition parse(String json, ActionHandler handler) {
      JsonObject root;
      try {
         root = JsonParser.parseString(json).getAsJsonObject();
      } catch (RuntimeException var9) {
         throw new ScriptParseException("无效的 script JSON: " + var9.getMessage(), var9);
      }

      long loops = root.has("loops") ? root.get("loops").getAsLong() : 1L;
      if (loops != 0L && loops >= -1L) {
         if (root.has("steps") && root.get("steps").isJsonArray()) {
            List<Action> steps = new ArrayList<>();

            for (JsonElement el : root.getAsJsonArray("steps")) {
               if (!el.isJsonObject()) {
                  throw new ScriptParseException("steps 元素必须是对象: " + el);
               }

               steps.add(parseStep(el.getAsJsonObject(), handler));
            }

            return new ScriptDefinition(loops, steps);
         } else {
            throw new ScriptParseException("缺少 steps 数组");
         }
      } else {
         throw new ScriptParseException("loops 必须 >= 1 或 -1(无限循环)，实际: " + loops);
      }
   }

   public static CompletableFuture<Void> parseAndRun(ActionHandler handler, String json) {
      ScriptDefinition def = parse(json, handler);
      return handler.addSequence(def.steps(), def.loops());
   }

   private static Action parseStep(JsonObject step, ActionHandler handler) {
      String name = requireString(step, "action");

      return (Action)(switch (name) {
         case "attack" -> parseToggleable(step, AttackAction::once, AttackAction::continuous, AttackAction::interval);
         case "use" -> parseToggleable(step, UseAction::once, UseAction::continuous, UseAction::interval);
         case "jump" -> parseToggleable(step, JumpAction::once, JumpAction::continuous, JumpAction::interval);
         case "swapHands" -> parseToggleable(step, SwapHandAction::once, SwapHandAction::continuous, SwapHandAction::interval);
         case "drop" -> parseToggleable(step, DropAction::item, DropAction::itemContinuous, DropAction::itemInterval);
         case "dropStack" -> parseToggleable(step, DropAction::stack, DropAction::stackContinuous, DropAction::stackInterval);
         case "wait" -> WaitAction.of(requireInt(step, "ticks"));
         case "move" -> parseMove(step);
         case "look" -> parseLook(step);
         case "turn" -> LookAction.turn(requireFloat(step, "yaw"), requireFloat(step, "pitch"));
         case "sneak" -> SneakAction.once();
         case "unsneak" -> UnSneakAction.once();
         case "sprint" -> SprintAction.once();
         case "unsprint" -> UnSprintAction.once();
         case "mount" -> step.has("any") && step.get("any").getAsBoolean() ? MountAction.any() : MountAction.rideable();
         case "dismount" -> DismountAction.once();
         case "say" -> ChatAction.say(requireString(step, "message"));
         case "stopCurrent" -> new StopCurrentAction(handler);
         default -> throw new ScriptParseException("未知 action: " + name);
      });
   }

   private static Action parseToggleable(JsonObject step, Supplier<Action> once, Supplier<Action> continuous, IntFunction<Action> interval) {
      String mode = step.has("mode") ? step.get("mode").getAsString() : "once";

      return switch (mode) {
         case "once" -> (Action)once.get();
         case "continuous" -> (Action)continuous.get();
         case "interval" -> (Action)interval.apply(requireInt(step, "ticks"));
         default -> throw new ScriptParseException("未知 mode: " + mode + "（应为 once/continuous/interval）");
      };
   }

   private static Action parseMove(JsonObject step) {
      if (step.has("dir")) {
         String var3 = step.get("dir").getAsString();

         return switch (var3) {
            case "forward" -> MoveAction.forward();
            case "backward" -> MoveAction.backward();
            case "left" -> MoveAction.left();
            case "right" -> MoveAction.right();
            case "stop" -> MoveAction.stop();
            default -> throw new ScriptParseException("未知 move dir: " + step.get("dir").getAsString());
         };
      } else {
         float forward = step.has("forward") ? step.get("forward").getAsFloat() : 0.0F;
         float strafe = step.has("strafe") ? step.get("strafe").getAsFloat() : 0.0F;
         return MoveAction.vector(forward, strafe);
      }
   }

   private static Action parseLook(JsonObject step) {
      if (step.has("target")) {
         String var3 = step.get("target").getAsString();

         return switch (var3) {
            case "north" -> LookAction.north();
            case "south" -> LookAction.south();
            case "east" -> LookAction.east();
            case "west" -> LookAction.west();
            case "up" -> LookAction.up();
            case "down" -> LookAction.down();
            default -> throw new ScriptParseException("未知 look target: " + step.get("target").getAsString());
         };
      } else if (step.has("at")) {
         if (!step.get("at").isJsonObject()) {
            throw new ScriptParseException("look at 必须是对象 {x,y,z}");
         } else {
            JsonObject at = step.getAsJsonObject("at");
            return LookAction.lookAt(new Vec3(requireDouble(at, "x"), requireDouble(at, "y"), requireDouble(at, "z")));
         }
      } else {
         return LookAction.rotation(requireFloat(step, "yaw"), requireFloat(step, "pitch"));
      }
   }

   private static String requireString(JsonObject obj, String key) {
      if (obj.has(key) && obj.get(key).isJsonPrimitive()) {
         return obj.get(key).getAsString();
      } else {
         throw new ScriptParseException("步骤缺少字符串字段: " + key);
      }
   }

   private static int requireInt(JsonObject obj, String key) {
      if (!obj.has(key)) {
         throw new ScriptParseException("步骤缺少整数字段: " + key);
      } else {
         try {
            return obj.get(key).getAsInt();
         } catch (RuntimeException var3) {
            throw new ScriptParseException("字段 " + key + " 不是有效整数: " + obj.get(key), var3);
         }
      }
   }

   private static float requireFloat(JsonObject obj, String key) {
      if (!obj.has(key)) {
         throw new ScriptParseException("步骤缺少数字字段: " + key);
      } else {
         try {
            return obj.get(key).getAsFloat();
         } catch (RuntimeException var3) {
            throw new ScriptParseException("字段 " + key + " 不是有效数字: " + obj.get(key), var3);
         }
      }
   }

   private static double requireDouble(JsonObject obj, String key) {
      if (!obj.has(key)) {
         throw new ScriptParseException("对象缺少数字字段: " + key);
      } else {
         try {
            return obj.get(key).getAsDouble();
         } catch (RuntimeException var3) {
            throw new ScriptParseException("字段 " + key + " 不是有效数字: " + obj.get(key), var3);
         }
      }
   }
}
