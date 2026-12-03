package xyz.ororigin.tianbot.bot.action;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 假人"持续动作"运行状态的只读快照。
 * 由 ActionHandler 在每次 tick 时根据真实运行中的动作刷新，
 * GUI 只负责读，不再自己记账，避免界面状态和实际行为脱节。
 */
public final class ActionState {
   public static final int ATTACK = 1;
   public static final int PLACE = 2;
   public static final int RIGHT = 4;

   private static final Map<String, Integer> FLAGS = new ConcurrentHashMap<>();

   private ActionState() {
   }

   public static int of(String botName) {
      Integer flags = botName == null ? null : FLAGS.get(botName);
      return flags == null ? 0 : flags;
   }

   public static boolean has(String botName, int flag) {
      return (of(botName) & flag) != 0;
   }

   public static void set(String botName, int flags) {
      if (botName == null) {
         return;
      }
      if (flags == 0) {
         FLAGS.remove(botName);
      } else {
         FLAGS.put(botName, flags);
      }
   }

   public static void clear(String botName) {
      if (botName != null) {
         FLAGS.remove(botName);
      }
   }
}
