package xyz.ororigin.tianbot.data;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface IBotDatabase {
   CompletableFuture<Void> create(BotProperties var1);

   CompletableFuture<Void> delete(UUID var1);

   CompletableFuture<Optional<BotProperties>> get(UUID var1);

   CompletableFuture<Void> modify(BotProperties var1);

   CompletableFuture<Void> setCustomProperty(UUID var1, String var2, String var3);

   CompletableFuture<Void> setCustomProperties(UUID var1, Map<String, String> var2);

   CompletableFuture<Map<String, String>> getCustomProperties(UUID var1);

   CompletableFuture<Void> deleteCustomProperty(UUID var1, String var2);

   CompletableFuture<Void> deleteCustomProperties(UUID var1);

   CompletableFuture<List<String>> findBotNamesByCustomProperty(String var1, String var2);
}
