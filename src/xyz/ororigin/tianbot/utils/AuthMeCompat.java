package xyz.ororigin.tianbot.utils;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;
import xyz.ororigin.tianbot.TianBotPlugin;

public final class AuthMeCompat {
   private static final String AUTHME_PLUGIN_NAME = "AuthMe";
   private static final String AUTHME_API_CLASS = "fr.xephi.authme.api.v3.AuthMeApi";
   private static final String AUTHME_PLAYER_CACHE_CLASS = "fr.xephi.authme.data.auth.PlayerCache";
   private static final String AUTHME_PLAYER_AUTH_CLASS = "fr.xephi.authme.data.auth.PlayerAuth";
   private static final String AUTHME_LOGIN_EVENT_CLASS = "fr.xephi.authme.events.LoginEvent";
   private static Method getInstanceMethod;
   private static Method isRegisteredMethod;
   private static Method forceLoginMethod;
   private static Method forceRegisterMethod;
   private static Field playerCacheField;
   private static Method playerCacheIsAuthenticated;
   private static Method playerCacheUpdatePlayer;
   private static Method playerAuthBuilder;
   private static Method playerAuthBuilderName;
   private static Method playerAuthBuilderRealName;
   private static Method playerAuthBuilderBuild;
   private static Constructor<?> loginEventConstructor;
   private static boolean available;
   private static boolean enabled;
   private static boolean autoRegister;
   private static String password;

   private AuthMeCompat() {
   }

   public static synchronized void reset() {
      getInstanceMethod = null;
      isRegisteredMethod = null;
      forceLoginMethod = null;
      forceRegisterMethod = null;
      playerCacheField = null;
      playerCacheIsAuthenticated = null;
      playerCacheUpdatePlayer = null;
      playerAuthBuilder = null;
      playerAuthBuilderName = null;
      playerAuthBuilderRealName = null;
      playerAuthBuilderBuild = null;
      loginEventConstructor = null;
      available = false;
      enabled = false;
      autoRegister = false;
      password = null;
   }

   public static void init(TianBotPlugin plugin) {
      enabled = plugin.getConfig().getBoolean("authme.enabled", true);
      autoRegister = plugin.getConfig().getBoolean("authme.auto-register", true);
      password = plugin.getConfig().getString("authme.password", "TianBot_AutoRegister");
      if (!enabled) {
         plugin.getLogger().info(Lang.get("log.authme-disabled"));
      } else {
         if (!detect()) {
            Bukkit.getGlobalRegionScheduler().runDelayed(plugin, t -> detect(), 40L);
         }
      }
   }

   public static boolean isAvailable() {
      return available;
   }

   public static boolean forceSkipLogin(Player player) {
      if (!enabled || player == null) {
         return false;
      } else if (!available && !detect()) {
         return false;
      } else {
         try {
            Object api = getInstanceMethod.invoke(null);
            if (api == null) {
               TianBotPlugin.instance.getLogger().warning(Lang.get("log.authme-api-null"));
               return false;
            } else {
               String name = player.getName();
               boolean registered = (Boolean)isRegisteredMethod.invoke(api, name);
               if (registered) {
                  forceLoginMethod.invoke(api, player);
                  TianBotPlugin.instance.getLogger().info(Lang.t("log.authme-force-login", "player", name));
               } else if (autoRegister) {
                  forceRegisterMethod.invoke(api, player, password, true);
                  TianBotPlugin.instance.getLogger().info(Lang.t("log.authme-auto-registered", "player", name));
               } else {
                  TianBotPlugin.instance.getLogger().warning(Lang.t("log.authme-not-registered", "player", name));
               }

               markAuthenticated(player);
               return true;
            }
         } catch (ReflectiveOperationException var4) {
            TianBotPlugin.instance.getLogger().log(Level.WARNING, Lang.t("log.authme-reflect-failed", "reason", var4.toString()), (Throwable)var4);
            return false;
         }
      }
   }

   private static boolean detect() {
      if (available) {
         return true;
      } else {
         try {
            Plugin authMe = Bukkit.getPluginManager().getPlugin("AuthMe");
            if (authMe != null && authMe.isEnabled()) {
               Class<?> apiClass = Class.forName("fr.xephi.authme.api.v3.AuthMeApi");
               getInstanceMethod = apiClass.getMethod("getInstance");
               isRegisteredMethod = apiClass.getMethod("isRegistered", String.class);
               forceLoginMethod = apiClass.getMethod("forceLogin", Player.class);
               forceRegisterMethod = apiClass.getMethod("forceRegister", Player.class, String.class, boolean.class);
               available = true;
               probeSessionHooks();
               TianBotPlugin.instance.getLogger().info(Lang.get("log.authme-compat-enabled"));
               return true;
            } else {
               return false;
            }
         } catch (ReflectiveOperationException var2) {
            TianBotPlugin.instance.getLogger().log(Level.WARNING, Lang.t("log.authme-detect-failed", "reason", var2.toString()), (Throwable)var2);
            return false;
         }
      }
   }

   private static void probeSessionHooks() {
      try {
         Class<?> apiClass = Class.forName("fr.xephi.authme.api.v3.AuthMeApi");
         Class<?> playerCacheClass = Class.forName("fr.xephi.authme.data.auth.PlayerCache");
         Class<?> playerAuthClass = Class.forName("fr.xephi.authme.data.auth.PlayerAuth");
         Class<?> builderClass = Class.forName("fr.xephi.authme.data.auth.PlayerAuth$Builder");
         Class<?> loginEventClass = Class.forName("fr.xephi.authme.events.LoginEvent");
         playerCacheField = apiClass.getDeclaredField("playerCache");
         playerCacheField.setAccessible(true);
         playerCacheIsAuthenticated = playerCacheClass.getMethod("isAuthenticated", String.class);
         playerCacheUpdatePlayer = playerCacheClass.getMethod("updatePlayer", playerAuthClass);
         playerAuthBuilder = playerAuthClass.getMethod("builder");
         playerAuthBuilderName = builderClass.getMethod("name", String.class);
         playerAuthBuilderRealName = builderClass.getMethod("realName", String.class);
         playerAuthBuilderBuild = builderClass.getMethod("build");
         loginEventConstructor = loginEventClass.getConstructor(Player.class);
      } catch (ReflectiveOperationException var5) {
         TianBotPlugin.instance.getLogger().warning(Lang.t("log.authme-cache-probe-failed", "reason", var5.toString()));
      }
   }

   private static void markAuthenticated(Player player) {
      if (available && player != null && playerCacheField != null) {
         try {
            Object api = getInstanceMethod.invoke(null);
            if (api == null) {
               return;
            }

            Object playerCache = playerCacheField.get(api);
            if (playerCache == null) {
               return;
            }

            String name = player.getName();
            boolean authenticated = (Boolean)playerCacheIsAuthenticated.invoke(playerCache, name);
            if (authenticated) {
               return;
            }

            Object builder = playerAuthBuilder.invoke(null);
            builder = playerAuthBuilderName.invoke(builder, name);
            builder = playerAuthBuilderRealName.invoke(builder, name);
            Object auth = playerAuthBuilderBuild.invoke(builder);
            playerCacheUpdatePlayer.invoke(playerCache, auth);
            TianBotPlugin.instance.getLogger().info(Lang.t("log.authme-cache-marked", "player", name));
            fireLoginEvent(player);
         } catch (ReflectiveOperationException var7) {
            TianBotPlugin.instance.getLogger().log(Level.WARNING, Lang.t("log.authme-cache-mark-failed", "reason", var7.toString()), (Throwable)var7);
         }
      }
   }

   private static void fireLoginEvent(Player player) {
      if (loginEventConstructor != null) {
         try {
            Object event = loginEventConstructor.newInstance(player);
            Bukkit.getPluginManager().callEvent((Event)event);
         } catch (ReflectiveOperationException var2) {
            TianBotPlugin.instance.getLogger().warning(Lang.t("log.authme-login-event-failed", "reason", var2.toString()));
         }
      }
   }
}
