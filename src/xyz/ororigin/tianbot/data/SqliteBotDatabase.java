package xyz.ororigin.tianbot.data;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

public class SqliteBotDatabase implements IBotDatabase {
   private static final String QUOTE = "`";
   private final String jdbcUrl;
   private final Executor executor;
   private final String insertSql;
   private final String upsertSql;
   private final String updateSql;
   private final String selectSql;
   private final String deleteSql;
   private final String upsertCustomSql;
   private final String selectCustomSql;
   private final String selectCustomByValueSql;
   private final String deleteCustomSql;
   private final String deleteAllCustomSql;

   public SqliteBotDatabase(Path dbPath, Executor executor) {
      this.jdbcUrl = "jdbc:sqlite:" + dbPath;
      this.executor = executor;
      String[] columns = BotPropertiesRowMapper.allColumnNames();
      int columnCount = columns.length;
      String columnList = Arrays.stream(columns).map(c -> "`" + c + "`").collect(Collectors.joining(", "));
      String placeholders = String.join(", ", Collections.nCopies(columnCount, "?"));
      String[] valueColumns = Arrays.copyOfRange(columns, 1, columnCount);
      String setClause = Arrays.stream(valueColumns).map(c -> "`" + c + "` = ?").collect(Collectors.joining(", "));
      String upsertClause = Arrays.stream(valueColumns).map(c -> "`" + c + "` = excluded.`" + c + "`").collect(Collectors.joining(", "));
      String keyColumn = "`" + BotPropertiesRowMapper.KEY_COLUMN + "`";
      String table = "`bot_properties`";
      this.insertSql = "INSERT OR IGNORE INTO " + table + " (" + columnList + ") VALUES (" + placeholders + ")";
      this.upsertSql = "INSERT INTO "
         + table
         + " ("
         + columnList
         + ") VALUES ("
         + placeholders
         + ") ON CONFLICT("
         + keyColumn
         + ") DO UPDATE SET "
         + upsertClause;
      this.updateSql = "UPDATE " + table + " SET " + setClause + " WHERE " + keyColumn + " = ?";
      this.selectSql = "SELECT * FROM " + table + " WHERE " + keyColumn + " = ?";
      this.deleteSql = "DELETE FROM " + table + " WHERE " + keyColumn + " = ?";
      String customTable = "`bot_custom_properties`";
      this.upsertCustomSql = "INSERT INTO "
         + customTable
         + " (`uuid`, `prop_key`, `prop_value`) VALUES (?, ?, ?) ON CONFLICT(`uuid`, `prop_key`) DO UPDATE SET `prop_value` = excluded.`prop_value`";
      this.selectCustomSql = "SELECT `prop_key`, `prop_value` FROM " + customTable + " WHERE `uuid` = ?";
      this.selectCustomByValueSql = "SELECT p.`bot_name` FROM "
         + customTable
         + " c JOIN `bot_properties` p ON p.`uuid` = c.`uuid` WHERE c.`prop_key` = ? AND c.`prop_value` = ?";
      this.deleteCustomSql = "DELETE FROM " + customTable + " WHERE `uuid` = ? AND `prop_key` = ?";
      this.deleteAllCustomSql = "DELETE FROM " + customTable + " WHERE `uuid` = ?";
   }

   @Override
   public CompletableFuture<Void> create(BotProperties botProperties) {
      return this.submit(conn -> {
         try (PreparedStatement ps = conn.prepareStatement(this.insertSql)) {
            BotPropertiesRowMapper.bindAll(ps, botProperties);
            ps.executeUpdate();
         }

         return null;
      });
   }

   @Override
   public CompletableFuture<Void> delete(UUID uuid) {
      return this.submit(conn -> {
         conn.setAutoCommit(false);

         try {
            try (PreparedStatement ps = conn.prepareStatement(this.deleteAllCustomSql)) {
               ps.setString(1, uuid.toString());
               ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(this.deleteSql)) {
               ps.setString(1, uuid.toString());
               ps.executeUpdate();
            }

            conn.commit();
         } catch (SQLException var17) {
            conn.rollback();
            throw var17;
         } finally {
            conn.setAutoCommit(true);
         }

         return null;
      });
   }

   @Override
   public CompletableFuture<Optional<BotProperties>> get(UUID uuid) {
      return this.submit(conn -> {
         Optional x2;
         try (PreparedStatement ps = conn.prepareStatement(this.selectSql)) {
            ps.setString(1, uuid.toString());

            try (ResultSet rs = ps.executeQuery()) {
               x2 = rs.next() ? Optional.of(BotPropertiesRowMapper.fromRow(rs)) : Optional.empty();
            }
         }

         return x2;
      });
   }

   @Override
   public CompletableFuture<Void> modify(BotProperties botProperties) {
      return this.submit(conn -> {
         try (PreparedStatement ps = conn.prepareStatement(this.upsertSql)) {
            BotPropertiesRowMapper.bindAll(ps, botProperties);
            ps.executeUpdate();
         }

         return null;
      });
   }

   public CompletableFuture<Void> updateOnly(BotProperties botProperties) {
      return this.submit(conn -> {
         try (PreparedStatement ps = conn.prepareStatement(this.updateSql)) {
            BotPropertiesRowMapper.bindUpdate(ps, botProperties);
            ps.executeUpdate();
         }

         return null;
      });
   }

   @Override
   public CompletableFuture<Void> setCustomProperty(UUID uuid, String key, String value) {
      return this.submit(conn -> {
         try (PreparedStatement ps = conn.prepareStatement(this.upsertCustomSql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, key);
            ps.setString(3, value);
            ps.executeUpdate();
         }

         return null;
      });
   }

   @Override
   public CompletableFuture<Void> setCustomProperties(UUID uuid, Map<String, String> values) {
      return values.isEmpty() ? CompletableFuture.completedFuture(null) : this.submit(conn -> {
         conn.setAutoCommit(false);

         try (PreparedStatement ps = conn.prepareStatement(this.upsertCustomSql)) {
            for (Entry<String, String> e : values.entrySet()) {
               ps.setString(1, uuid.toString());
               ps.setString(2, e.getKey());
               ps.setString(3, e.getValue());
               ps.executeUpdate();
            }

            conn.commit();
         } catch (SQLException var14) {
            conn.rollback();
            throw var14;
         } finally {
            conn.setAutoCommit(true);
         }

         return null;
      });
   }

   @Override
   public CompletableFuture<Map<String, String>> getCustomProperties(UUID uuid) {
      return this.submit(conn -> {
         Map<String, String> result = new HashMap<>();

         try (PreparedStatement ps = conn.prepareStatement(this.selectCustomSql)) {
            ps.setString(1, uuid.toString());

            try (ResultSet rs = ps.executeQuery()) {
               while (rs.next()) {
                  result.put(rs.getString("prop_key"), rs.getString("prop_value"));
               }
            }
         }

         return result;
      });
   }

   @Override
   public CompletableFuture<Void> deleteCustomProperty(UUID uuid, String key) {
      return this.submit(conn -> {
         try (PreparedStatement ps = conn.prepareStatement(this.deleteCustomSql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, key);
            ps.executeUpdate();
         }

         return null;
      });
   }

   @Override
   public CompletableFuture<Void> deleteCustomProperties(UUID uuid) {
      return this.submit(conn -> {
         try (PreparedStatement ps = conn.prepareStatement(this.deleteAllCustomSql)) {
            ps.setString(1, uuid.toString());
            ps.executeUpdate();
         }

         return null;
      });
   }

   @Override
   public CompletableFuture<List<String>> findBotNamesByCustomProperty(String key, String value) {
      return this.submit(conn -> {
         List<String> result = new ArrayList<>();

         try (PreparedStatement ps = conn.prepareStatement(this.selectCustomByValueSql)) {
            ps.setString(1, key);
            ps.setString(2, value);

            try (ResultSet rs = ps.executeQuery()) {
               while (rs.next()) {
                  result.add(rs.getString("bot_name"));
               }
            }
         }

         return Collections.unmodifiableList(result);
      });
   }

   private <T> CompletableFuture<T> submit(SqliteBotDatabase.SqlSupplier<T> supplier) {
      CompletableFuture<T> future = new CompletableFuture<>();

      try {
         this.executor.execute(() -> {
            try (Connection conn = this.openConnection()) {
               future.complete(supplier.apply(conn));
            } catch (Throwable var8) {
               future.completeExceptionally(var8);
            }
         });
      } catch (Throwable var4) {
         future.completeExceptionally(var4);
      }

      return future;
   }

   private Connection openConnection() throws SQLException {
      return DriverManager.getConnection(this.jdbcUrl);
   }

   @FunctionalInterface
   private interface SqlSupplier<T> {
      T apply(Connection var1) throws SQLException;
   }
}
