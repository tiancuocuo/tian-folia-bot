package xyz.ororigin.tianbot.utils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class Lang {
   public static final String FILE_NAME = "messages.yml";
   private static YamlConfiguration defaults;
   private static YamlConfiguration messages;

   private Lang() {
   }

   public static synchronized void init(JavaPlugin plugin) {
      plugin.saveResource("messages.yml", false);
      defaults = loadFromJar(plugin);
      messages = loadFromDisk(new File(plugin.getDataFolder(), "messages.yml"));
   }

   public static synchronized void reload(JavaPlugin plugin) {
      defaults = loadFromJar(plugin);
      messages = loadFromDisk(new File(plugin.getDataFolder(), "messages.yml"));
   }

   public static synchronized void reset() {
      defaults = null;
      messages = null;
   }

   public static String get(String key) {
      String template = resolve(key);
      return template != null ? template : key;
   }

   public static String t(String key, Object... keyValues) {
      String template = resolve(key);
      if (template == null) {
         return key;
      } else if (keyValues != null && keyValues.length != 0) {
         for (int i = 0; i + 1 < keyValues.length; i += 2) {
            String name = String.valueOf(keyValues[i]);
            String value = String.valueOf(keyValues[i + 1]);
            template = template.replace("{" + name + "}", value);
         }

         return template;
      } else {
         return template;
      }
   }

   private static String resolve(String key) {
      if (messages != null) {
         Object val = messages.get(key);
         if (val instanceof String) {
            return (String)val;
         }
      }

      if (defaults != null) {
         Object val = defaults.get(key);
         if (val instanceof String) {
            return (String)val;
         }
      }

      return null;
   }

   private static YamlConfiguration loadFromJar(JavaPlugin plugin) {
      try {
         YamlConfiguration var3;
         try (InputStream in = plugin.getResource("messages.yml")) {
            if (in == null) {
               return null;
            }

            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
               var3 = YamlConfiguration.loadConfiguration(reader);
            }
         }

         return var3;
      } catch (IOException var9) {
         return null;
      }
   }

   private static YamlConfiguration loadFromDisk(File file) {
      return file != null && file.isFile() ? YamlConfiguration.loadConfiguration(file) : null;
   }
}
