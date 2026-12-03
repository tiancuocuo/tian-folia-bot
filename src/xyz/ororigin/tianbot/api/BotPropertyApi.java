package xyz.ororigin.tianbot.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jetbrains.annotations.Nullable;

public interface BotPropertyApi {
   void register(BotProperty var1);

   void unregister(String var1);

   Optional<BotProperty> registered(String var1);

   Collection<BotProperty> registeredProperties();

   CompletableFuture<Optional<Object>> getProperty(UUID var1, String var2);

   CompletableFuture<Optional<Object>> getProperty(String var1, String var2);

   CompletableFuture<Map<String, Object>> getProperties(UUID var1);

   CompletableFuture<Map<String, Object>> getProperties(String var1);

   CompletableFuture<Void> setProperty(UUID var1, String var2, @Nullable Object var3);

   CompletableFuture<Void> setProperty(String var1, String var2, @Nullable Object var3);

   CompletableFuture<Void> setProperties(UUID var1, Map<String, Object> var2);

   CompletableFuture<Void> deleteProperty(UUID var1, String var2);

   CompletableFuture<Void> deleteProperty(String var1, String var2);

   CompletableFuture<List<String>> findPlayersByProperty(String var1, Object var2);
}
