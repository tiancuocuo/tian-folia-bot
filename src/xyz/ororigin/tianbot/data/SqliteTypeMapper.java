package xyz.ororigin.tianbot.data;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.UUID;
import xyz.ororigin.tianbot.utils.Lang;

public final class SqliteTypeMapper {
   private SqliteTypeMapper() {
   }

   public static String toColumnName(String fieldName) {
      return fieldName.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
   }

   public static String toSqlType(Class<?> type) {
      if (type == String.class || type == UUID.class) {
         return "TEXT";
      } else if (type == byte.class
         || type == Byte.class
         || type == short.class
         || type == Short.class
         || type == int.class
         || type == Integer.class
         || type == long.class
         || type == Long.class
         || type == boolean.class
         || type == Boolean.class) {
         return "INTEGER";
      } else if (type != float.class && type != Float.class && type != double.class && type != Double.class) {
         throw new IllegalArgumentException(Lang.t("error.db-unsupported-field-type", "type", type.getName()));
      } else {
         return "REAL";
      }
   }

   public static boolean isSupportedType(Class<?> type) {
      return type == String.class
         || type == UUID.class
         || type == byte.class
         || type == Byte.class
         || type == short.class
         || type == Short.class
         || type == int.class
         || type == Integer.class
         || type == long.class
         || type == Long.class
         || type == boolean.class
         || type == Boolean.class
         || type == float.class
         || type == Float.class
         || type == double.class
         || type == Double.class;
   }

   public static Class<?> boxedType(Class<?> type) {
      if (!type.isPrimitive()) {
         return type;
      } else if (type == boolean.class) {
         return Boolean.class;
      } else if (type == byte.class) {
         return Byte.class;
      } else if (type == short.class) {
         return Short.class;
      } else if (type == int.class) {
         return Integer.class;
      } else if (type == long.class) {
         return Long.class;
      } else if (type == float.class) {
         return Float.class;
      } else {
         return type == double.class ? Double.class : type;
      }
   }

   public static Object readColumn(ResultSet rs, String columnName, Class<?> targetType) throws SQLException {
      if (targetType == String.class) {
         String value = rs.getString(columnName);
         return value != null ? value : "";
      } else if (targetType == UUID.class) {
         String value = rs.getString(columnName);
         return value != null ? UUID.fromString(value) : null;
      } else if (targetType == byte.class || targetType == Byte.class) {
         byte value = rs.getByte(columnName);
         return rs.wasNull() ? 0 : value;
      } else if (targetType == short.class || targetType == Short.class) {
         short value = rs.getShort(columnName);
         return rs.wasNull() ? 0 : value;
      } else if (targetType == int.class || targetType == Integer.class) {
         int value = rs.getInt(columnName);
         return rs.wasNull() ? 0 : value;
      } else if (targetType == long.class || targetType == Long.class) {
         long value = rs.getLong(columnName);
         return rs.wasNull() ? 0L : value;
      } else if (targetType == boolean.class || targetType == Boolean.class) {
         boolean value = rs.getBoolean(columnName);
         return rs.wasNull() ? false : value;
      } else if (targetType == float.class || targetType == Float.class) {
         float value = rs.getFloat(columnName);
         return rs.wasNull() ? 0.0F : value;
      } else if (targetType != double.class && targetType != Double.class) {
         throw new IllegalArgumentException(Lang.t("error.db-unsupported-field-type", "type", targetType.getName()));
      } else {
         double value = rs.getDouble(columnName);
         return rs.wasNull() ? 0.0 : value;
      }
   }

   public static void bindValue(PreparedStatement ps, int index, Class<?> fieldType, Object value) throws SQLException {
      if (value == null) {
         ps.setNull(index, 0);
      } else if (fieldType == UUID.class) {
         ps.setString(index, value.toString());
      } else if (fieldType != boolean.class && fieldType != Boolean.class) {
         ps.setObject(index, value);
      } else {
         ps.setInt(index, (Boolean)value ? 1 : 0);
      }
   }
}
