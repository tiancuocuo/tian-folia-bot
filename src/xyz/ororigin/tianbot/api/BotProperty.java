package xyz.ororigin.tianbot.api;

import java.util.Locale;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;
import xyz.ororigin.tianbot.data.SqliteTypeMapper;
import xyz.ororigin.tianbot.utils.Lang;

public record BotProperty(String key, Class<?> type, @Nullable Object defaultValue) {
   private static final Pattern KEY_PATTERN = Pattern.compile("[a-z0-9_]+");

   public BotProperty(String key, Class<?> type, @Nullable Object defaultValue) {
      if (key != null && !key.isBlank()) {
         String normalized = key.trim().toLowerCase(Locale.ROOT);
         if (!KEY_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException(Lang.t("error.bp-key-invalid", "key", key));
         } else if (type != null && SqliteTypeMapper.isSupportedType(type)) {
            if (defaultValue != null && !SqliteTypeMapper.boxedType(type).isInstance(defaultValue)) {
               throw new IllegalArgumentException(
                  Lang.t("error.bp-default-mismatch", "key", normalized, "expected", type.getName(), "actual", defaultValue.getClass().getName())
               );
            } else {
               this.key = normalized;
               this.type = type;
               this.defaultValue = defaultValue;
            }
         } else {
            throw new IllegalArgumentException(Lang.t("error.bp-type-unsupported", "type", type != null ? type.getName() : "null"));
         }
      } else {
         throw new IllegalArgumentException(Lang.get("error.bp-key-blank"));
      }
   }

   public static BotProperty of(String key, Class<?> type) {
      return new BotProperty(key, type, null);
   }

   public static BotProperty of(String key, Class<?> type, @Nullable Object defaultValue) {
      return new BotProperty(key, type, defaultValue);
   }
}
