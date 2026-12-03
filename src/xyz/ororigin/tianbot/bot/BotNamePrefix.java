package xyz.ororigin.tianbot.bot;

import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public final class BotNamePrefix {
   private static boolean initialized = false;
   private static String prefix = "";

   private BotNamePrefix() {
   }

   public static synchronized void init(JavaPlugin plugin) {
      String raw = plugin.getConfig().getString("bot.name-prefix");
      prefix = raw == null ? "" : raw;
      initialized = true;
   }

   public static synchronized void reset() {
      initialized = false;
      prefix = "";
   }

   @NotNull
   public static String prefix() {
      return prefix == null ? "" : prefix;
   }

   public static boolean enabled() {
      return initialized && prefix != null && !prefix.isEmpty();
   }

   @NotNull
   public static String getBotRealName(String displayName) {
      return prefix() + (displayName == null ? "" : displayName);
   }

   @NotNull
   public static String getDisplayName(String realName) {
      if (realName == null) {
         return "";
      } else {
         String p = prefix();
         return enabled() && !p.isEmpty() && realName.startsWith(p) ? realName.substring(p.length()) : realName;
      }
   }

   public static int maxDisplayNameLength() {
      int prefixLen = prefix().length();
      return Math.max(1, 16 - prefixLen);
   }

   public static boolean isDisplayNameValid(String displayName) {
      return displayName != null && !displayName.isEmpty() ? getBotRealName(displayName).length() <= 16 : false;
   }
}
