package xyz.ororigin.tianbot.data;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import xyz.ororigin.tianbot.api.BotProperty;
import xyz.ororigin.tianbot.utils.Lang;

public final class BotPropertyRegistry {
   private static volatile BotPropertyRegistry INSTANCE = new BotPropertyRegistry();
   private static final Set<String> RESERVED_KEYS = Set.of("uuid", "bot_name", "name");
   private final Map<String, BotProperty> properties = new ConcurrentHashMap<>();

   private BotPropertyRegistry() {
   }

   public static BotPropertyRegistry getInstance() {
      return INSTANCE;
   }

   public static synchronized void reset() {
      INSTANCE = new BotPropertyRegistry();
   }

   public void register(BotProperty property) {
      if (property == null) {
         throw new IllegalArgumentException(Lang.get("error.bp-key-blank"));
      } else {
         String key = property.key();
         if (RESERVED_KEYS.contains(key)) {
            throw new IllegalArgumentException(Lang.t("error.bp-key-reserved", "key", key));
         } else if (this.properties.containsKey(key)) {
            throw new IllegalArgumentException(Lang.t("error.bp-key-duplicate", "key", key));
         } else if (!SqliteTypeMapper.isSupportedType(property.type())) {
            throw new IllegalArgumentException(Lang.t("error.bp-type-unsupported", "type", property.type().getName()));
         } else {
            this.properties.put(key, property);
         }
      }
   }

   public void unregister(String key) {
      this.properties.remove(key);
   }

   public Optional<BotProperty> registered(String key) {
      return Optional.ofNullable(this.properties.get(key));
   }

   public Collection<BotProperty> registeredProperties() {
      return Collections.unmodifiableCollection(this.properties.values());
   }

   public boolean isRegistered(String key) {
      return this.properties.containsKey(key);
   }

   public boolean isReserved(String key) {
      return RESERVED_KEYS.contains(key);
   }

   public void clear() {
      this.properties.clear();
   }
}
