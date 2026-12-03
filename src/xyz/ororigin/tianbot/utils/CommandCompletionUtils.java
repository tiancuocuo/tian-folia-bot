package xyz.ororigin.tianbot.utils;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.suggestion.Suggestion;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

public final class CommandCompletionUtils {
   private CommandCompletionUtils() {
   }

   public static CompletableFuture<List<String>> completeCommand(ServerPlayer player, String command) {
      if (player == null || player.isRemoved()) {
         return CompletableFuture.completedFuture(List.of());
      } else if (command != null && !command.isEmpty()) {
         try {
            CommandSourceStack source = player.createCommandSourceStack();
            ParseResults<CommandSourceStack> parse = player.level().getServer().getCommands().getDispatcher().parse(new StringReader(command), source);
            return player.level().getServer().getCommands().getDispatcher().getCompletionSuggestions(parse).thenApply(suggestions -> {
               List<String> result = new ArrayList<>(suggestions.getList().size());

               for (Suggestion s : suggestions.getList()) {
                  result.add(s.getText());
               }

               return result;
            });
         } catch (Throwable var4) {
            return CompletableFuture.completedFuture(List.of());
         }
      } else {
         return CompletableFuture.completedFuture(List.of());
      }
   }
}
