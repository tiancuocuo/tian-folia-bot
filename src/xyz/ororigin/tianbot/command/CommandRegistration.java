package xyz.ororigin.tianbot.command;

import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.plugin.configuration.PluginMeta;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import xyz.ororigin.tianbot.utils.Lang;

public final class CommandRegistration {
   private static final String PAPER_COMMANDS_CLASS = "io.papermc.paper.command.brigadier.PaperCommands";
   private static final String INVALID_FIELD = "invalid";
   private static final Class<?>[] REGISTER_SIGNATURE = new Class[]{PluginMeta.class, LiteralCommandNode.class, String.class, Collection.class};
   private final JavaPlugin plugin;
   private final Set<String> labels = new LinkedHashSet<>();
   private boolean registered;
   private String label = "";

   public CommandRegistration(JavaPlugin plugin) {
      this.plugin = plugin;
   }

   public boolean isRegistered() {
      return this.registered;
   }

   public boolean register(LiteralCommandNode<CommandSourceStack> node, String description, List<String> aliases) {
      if (this.registered) {
         return true;
      } else {
         this.label = node == null ? this.label : node.getLiteral();

         Collection<String> result;
         try {
            label52: {
               Object paperCommands = this.resolvePaperCommands();
               if (paperCommands == null) {
                  return false;
               }

               Method register = paperCommands.getClass().getMethod("register", REGISTER_SIGNATURE);
               if (withDispatcherAccess(paperCommands, () -> register.invoke(paperCommands, this.plugin.getPluginMeta(), node, description, aliases)) instanceof Collection<?> collection
                  && !collection.isEmpty()) {
                  result = new ArrayList<>(collection.size());

                  for (Object element : collection) {
                     result.add(String.valueOf(element));
                  }
                  break label52;
               }

               this.plugin
                  .getLogger()
                  .log(Level.WARNING, Lang.t("log.command-register-failed", "command", this.label, "reason", "dispatcher 未接受该命令（可能被同名命令占用）"));
               return false;
            }
         } catch (Throwable var11) {
            this.plugin.getLogger().log(Level.WARNING, Lang.t("log.command-register-failed", "command", this.label, "reason", unwrap(var11)), var11);
            return false;
         }

         this.labels.clear();
         this.labels.addAll(result);
         this.registered = true;
         this.refreshPlayerCommandTrees();
         return true;
      }
   }

   public void unregister() {
      if (this.registered) {
         this.registered = false;
         if (!this.labels.isEmpty()) {
            try {
               Object paperCommands = this.resolvePaperCommands();
               if (paperCommands != null) {
                  withDispatcherAccess(paperCommands, () -> {
                     Object dispatcher = paperCommands.getClass().getMethod("getDispatcher").invoke(paperCommands);
                     Object root = dispatcher.getClass().getMethod("getRoot").invoke(dispatcher);
                     Method removeCommand = root.getClass().getMethod("removeCommand", String.class);

                     for (String registeredLabel : this.labels) {
                        removeCommand.invoke(root, registeredLabel);
                     }

                     return null;
                  });
               }

               this.labels.clear();
               this.refreshPlayerCommandTrees();
            } catch (Throwable var2) {
               this.labels.clear();
               this.plugin.getLogger().log(Level.FINE, Lang.t("log.command-unregister-skipped", "command", this.label, "reason", var2));
            }
         }
      }
   }

   private Object resolvePaperCommands() {
      try {
         Class<?> type = Class.forName("io.papermc.paper.command.brigadier.PaperCommands");
         return type.getField("INSTANCE").get(null);
      } catch (Throwable var2) {
         this.plugin
            .getLogger()
            .log(
               Level.WARNING,
               Lang.t("log.command-register-failed", "command", this.label, "reason", "无法访问 io.papermc.paper.command.brigadier.PaperCommands: " + var2),
               var2
            );
         return null;
      }
   }

   private static <T> T withDispatcherAccess(Object paperCommands, CommandRegistration.DispatcherAction<T> action) throws Throwable {
      boolean restoreLock = isDispatcherLocked(paperCommands);
      invokeNoArg(paperCommands, "setValid");

      Object var3;
      try {
         var3 = action.run();
      } finally {
         if (restoreLock) {
            try {
               invokeNoArg(paperCommands, "invalidate");
            } catch (Throwable var10) {
            }
         }
      }

      return (T)var3;
   }

   private static boolean isDispatcherLocked(Object paperCommands) {
      try {
         Field field = paperCommands.getClass().getDeclaredField("invalid");
         field.setAccessible(true);
         return field.getBoolean(paperCommands);
      } catch (Throwable var2) {
         return false;
      }
   }

   private static void invokeNoArg(Object target, String methodName) throws Exception {
      target.getClass().getMethod(methodName).invoke(target);
   }

   private static Throwable unwrap(Throwable t) {
      return t instanceof InvocationTargetException && t.getCause() != null ? t.getCause() : t;
   }

   private void refreshPlayerCommandTrees() {
      if (this.plugin.isEnabled()) {
         for (Player player : Bukkit.getOnlinePlayers()) {
            try {
               player.getScheduler().run(this.plugin, task -> player.updateCommands(), null);
            } catch (Throwable var4) {
            }
         }
      }
   }

   @FunctionalInterface
   private interface DispatcherAction<T> {
      T run() throws Throwable;
   }
}
