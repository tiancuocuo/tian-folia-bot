package xyz.ororigin.tianbot.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import xyz.ororigin.tianbot.TianBotPlugin;
import xyz.ororigin.tianbot.api.BotProperty;
import xyz.ororigin.tianbot.api.BotPropertyApi;
import xyz.ororigin.tianbot.data.BotPropertyRegistry;
import xyz.ororigin.tianbot.data.CustomPropertyCodec;
import xyz.ororigin.tianbot.data.DatabaseManager;
import xyz.ororigin.tianbot.data.IBotDatabase;
import xyz.ororigin.tianbot.utils.Lang;

public class BotPropertyServiceImpl implements BotPropertyApi {
   private final BotPropertyRegistry registry = BotPropertyRegistry.getInstance();

   @Override
   public void register(BotProperty property) {
      this.registry.register(property);
      if (TianBotPlugin.instance != null) {
         TianBotPlugin.instance.getLogger().info(Lang.t("log.bp-registered", "key", property.key(), "type", property.type().getSimpleName()));
      }
   }

   @Override
   public void unregister(String key) {
      this.registry.unregister(key);
      if (TianBotPlugin.instance != null) {
         TianBotPlugin.instance.getLogger().info(Lang.t("log.bp-unregistered", "key", key));
      }
   }

   @Override
   public Optional<BotProperty> registered(String key) {
      return this.registry.registered(key);
   }

   @Override
   public Collection<BotProperty> registeredProperties() {
      return this.registry.registeredProperties();
   }

   @Override
   public CompletableFuture<Optional<Object>> getProperty(String name, String key) {
      return this.getProperty(uuidOf(name), key);
   }

   @Override
   public CompletableFuture<Optional<Object>> getProperty(UUID uuid, String key) {
      BotProperty property = this.requireRegistered(key);
      return this.getCustomValues(uuid).thenApply(values -> {
         String text = values.get(key);
         if (text != null) {
            return Optional.of(CustomPropertyCodec.deserialize(property.type(), text));
         } else {
            return property.defaultValue() != null ? Optional.of(property.defaultValue()) : Optional.empty();
         }
      });
   }

   @Override
   public CompletableFuture<Map<String, Object>> getProperties(String name) {
      return this.getProperties(uuidOf(name));
   }

   @Override
   public CompletableFuture<Map<String, Object>> getProperties(UUID uuid) {
      return this.getCustomValues(uuid).thenApply(values -> {
         Map<String, Object> result = new LinkedHashMap<>();
         List<BotProperty> sorted = new ArrayList<>(this.registry.registeredProperties());
         sorted.sort(Comparator.comparing(BotProperty::key));

         for (BotProperty p : sorted) {
            String text = values.get(p.key());
            if (text != null) {
               result.put(p.key(), CustomPropertyCodec.deserialize(p.type(), text));
            } else if (p.defaultValue() != null) {
               result.put(p.key(), p.defaultValue());
            }
         }

         return Collections.unmodifiableMap(result);
      });
   }

   @Override
   public CompletableFuture<Void> setProperty(String name, String key, Object value) {
      return this.setProperty(uuidOf(name), key, value);
   }

   @Override
   public CompletableFuture<Void> setProperty(UUID uuid, String key, Object value) {
      BotProperty property = this.requireRegistered(key);
      if (value == null) {
         return this.requireDb().deleteCustomProperty(uuid, key);
      } else {
         CustomPropertyCodec.validateValue(property.type(), value);
         return this.requireDb().setCustomProperty(uuid, key, CustomPropertyCodec.serialize(property.type(), value));
      }
   }

   @Override
   public CompletableFuture<Void> setProperties(UUID uuid, Map<String, Object> values) {
      Map<String, String> serialized = new HashMap<>();

      for (Entry<String, Object> e : values.entrySet()) {
         BotProperty property = this.requireRegistered(e.getKey());
         Object value = e.getValue();
         if (value == null) {
            serialized.put(property.key(), null);
         } else {
            CustomPropertyCodec.validateValue(property.type(), value);
            serialized.put(property.key(), CustomPropertyCodec.serialize(property.type(), value));
         }
      }

      return this.requireDb().setCustomProperties(uuid, serialized);
   }

   @Override
   public CompletableFuture<Void> deleteProperty(UUID uuid, String key) {
      this.requireRegistered(key);
      return this.requireDb().deleteCustomProperty(uuid, key);
   }

   @Override
   public CompletableFuture<Void> deleteProperty(String name, String key) {
      return this.deleteProperty(uuidOf(name), key);
   }

   @Override
   public CompletableFuture<List<String>> findPlayersByProperty(String key, Object value) {
      BotProperty property = this.requireRegistered(key);
      if (value == null) {
         return CompletableFuture.completedFuture(Collections.emptyList());
      } else {
         CustomPropertyCodec.validateValue(property.type(), value);
         String serialized = CustomPropertyCodec.serialize(property.type(), value);
         IBotDatabase db = DatabaseManager.getDatabase();
         return db == null
            ? CompletableFuture.completedFuture(Collections.emptyList())
            : db.findBotNamesByCustomProperty(key, serialized).thenApply(Collections::unmodifiableList);
      }
   }

   private BotProperty requireRegistered(String key) {
      return this.registry.registered(key).orElseThrow(() -> new IllegalArgumentException(Lang.t("error.bp-not-registered", "key", key)));
   }

   private IBotDatabase requireDb() {
      IBotDatabase db = DatabaseManager.getDatabase();
      if (db == null) {
         throw new IllegalStateException(Lang.get("error.db-unavailable"));
      } else {
         return db;
      }
   }

   private CompletableFuture<Map<String, String>> getCustomValues(UUID uuid) {
      IBotDatabase db = DatabaseManager.getDatabase();
      return db == null ? CompletableFuture.completedFuture(Collections.emptyMap()) : db.getCustomProperties(uuid);
   }

   private static UUID uuidOf(String name) {
      return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
   }
}
