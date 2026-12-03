package xyz.ororigin.tianbot.data;

import java.util.UUID;
import xyz.ororigin.tianbot.utils.Lang;

public final class CustomPropertyCodec {
   private CustomPropertyCodec() {
   }

   public static String serialize(Class<?> type, Object value) {
      if (type == UUID.class) {
         return value.toString();
      } else if (type == boolean.class || type == Boolean.class) {
         return Boolean.toString((Boolean)value);
      } else {
         return type == String.class ? (String)value : String.valueOf(value);
      }
   }

   public static Object deserialize(Class<?> type, String text) {
      if (text == null) {
         return defaultValue(type);
      } else if (type == String.class) {
         return text;
      } else if (type == UUID.class) {
         return UUID.fromString(text);
      } else if (type == boolean.class || type == Boolean.class) {
         return Boolean.parseBoolean(text);
      } else if (type == byte.class || type == Byte.class) {
         return Byte.parseByte(text);
      } else if (type == short.class || type == Short.class) {
         return Short.parseShort(text);
      } else if (type == int.class || type == Integer.class) {
         return Integer.parseInt(text);
      } else if (type == long.class || type == Long.class) {
         return Long.parseLong(text);
      } else if (type == float.class || type == Float.class) {
         return Float.parseFloat(text);
      } else if (type != double.class && type != Double.class) {
         throw new IllegalArgumentException(Lang.t("error.bp-type-unsupported", "type", type.getName()));
      } else {
         return Double.parseDouble(text);
      }
   }

   public static void validateValue(Class<?> type, Object value) {
      if (value != null) {
         if (!SqliteTypeMapper.boxedType(type).isInstance(value)) {
            throw new IllegalArgumentException(Lang.t("error.bp-type-mismatch", "expected", type.getName(), "actual", value.getClass().getName()));
         }
      }
   }

   private static Object defaultValue(Class<?> type) {
      if (!type.isPrimitive()) {
         return null;
      } else if (type == boolean.class) {
         return false;
      } else if (type == byte.class) {
         return (byte)0;
      } else if (type == short.class) {
         return (short)0;
      } else if (type == int.class) {
         return 0;
      } else if (type == long.class) {
         return 0L;
      } else if (type == float.class) {
         return 0.0F;
      } else {
         return type == double.class ? 0.0 : null;
      }
   }
}
