package com.example.smartremote.adshield;

import androidx.annotation.NonNull;
import androidx.room.InvalidationTracker;
import androidx.room.RoomOpenDelegate;
import androidx.room.migration.AutoMigrationSpec;
import androidx.room.migration.Migration;
import androidx.room.util.DBUtil;
import androidx.room.util.TableInfo;
import androidx.sqlite.SQLite;
import androidx.sqlite.SQLiteConnection;
import java.lang.Class;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.Generated;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation", "removal"})
public final class Store_Impl extends Store {
  private volatile Store.Queries _store;

  @Override
  @NonNull
  protected RoomOpenDelegate createOpenDelegate() {
    final RoomOpenDelegate _openDelegate = new RoomOpenDelegate(1, "5a667eacacc7f61c7c0896fe9e0438b5", "faf3cb1938043ae44a040155e7695bd7") {
      @Override
      public void createAllTables(@NonNull final SQLiteConnection connection) {
        SQLite.execSQL(connection, "CREATE TABLE IF NOT EXISTS `dns_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `domain` TEXT, `outcome` TEXT, `query_type` TEXT, `attributed_app_package` TEXT, `attribution_confidence` TEXT, `timestamp` INTEGER NOT NULL, `response_time` INTEGER NOT NULL, `blocked` INTEGER NOT NULL)");
        SQLite.execSQL(connection, "CREATE INDEX IF NOT EXISTS `index_dns_logs_timestamp` ON `dns_logs` (`timestamp`)");
        SQLite.execSQL(connection, "CREATE TABLE IF NOT EXISTS `blocked_domains` (`domain` TEXT NOT NULL, `source` TEXT NOT NULL, `added_at` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`domain`, `source`))");
        SQLite.execSQL(connection, "CREATE TABLE IF NOT EXISTS `allowed_domains` (`domain` TEXT NOT NULL, `added_at` INTEGER NOT NULL, PRIMARY KEY(`domain`))");
        SQLite.execSQL(connection, "CREATE TABLE IF NOT EXISTS `daily_stats` (`date` TEXT NOT NULL, `total_requests` INTEGER NOT NULL, `blocked_requests` INTEGER NOT NULL, `allowed_requests` INTEGER NOT NULL, `errors` INTEGER NOT NULL, PRIMARY KEY(`date`))");
        SQLite.execSQL(connection, "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)");
        SQLite.execSQL(connection, "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '5a667eacacc7f61c7c0896fe9e0438b5')");
      }

      @Override
      public void dropAllTables(@NonNull final SQLiteConnection connection) {
        SQLite.execSQL(connection, "DROP TABLE IF EXISTS `dns_logs`");
        SQLite.execSQL(connection, "DROP TABLE IF EXISTS `blocked_domains`");
        SQLite.execSQL(connection, "DROP TABLE IF EXISTS `allowed_domains`");
        SQLite.execSQL(connection, "DROP TABLE IF EXISTS `daily_stats`");
      }

      @Override
      public void onCreate(@NonNull final SQLiteConnection connection) {
      }

      @Override
      public void onOpen(@NonNull final SQLiteConnection connection) {
        internalInitInvalidationTracker(connection);
      }

      @Override
      public void onPreMigrate(@NonNull final SQLiteConnection connection) {
        DBUtil.dropFtsSyncTriggers(connection);
      }

      @Override
      public void onPostMigrate(@NonNull final SQLiteConnection connection) {
      }

      @Override
      @NonNull
      public RoomOpenDelegate.ValidationResult onValidateSchema(
          @NonNull final SQLiteConnection connection) {
        final Map<String, TableInfo.Column> _columnsDnsLogs = new HashMap<String, TableInfo.Column>(9);
        _columnsDnsLogs.put("id", new TableInfo.Column("id", "INTEGER", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDnsLogs.put("domain", new TableInfo.Column("domain", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDnsLogs.put("outcome", new TableInfo.Column("outcome", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDnsLogs.put("query_type", new TableInfo.Column("query_type", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDnsLogs.put("attributed_app_package", new TableInfo.Column("attributed_app_package", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDnsLogs.put("attribution_confidence", new TableInfo.Column("attribution_confidence", "TEXT", false, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDnsLogs.put("timestamp", new TableInfo.Column("timestamp", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDnsLogs.put("response_time", new TableInfo.Column("response_time", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDnsLogs.put("blocked", new TableInfo.Column("blocked", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final Set<TableInfo.ForeignKey> _foreignKeysDnsLogs = new HashSet<TableInfo.ForeignKey>(0);
        final Set<TableInfo.Index> _indicesDnsLogs = new HashSet<TableInfo.Index>(1);
        _indicesDnsLogs.add(new TableInfo.Index("index_dns_logs_timestamp", false, Arrays.asList("timestamp"), Arrays.asList("ASC")));
        final TableInfo _infoDnsLogs = new TableInfo("dns_logs", _columnsDnsLogs, _foreignKeysDnsLogs, _indicesDnsLogs);
        final TableInfo _existingDnsLogs = TableInfo.read(connection, "dns_logs");
        if (!_infoDnsLogs.equals(_existingDnsLogs)) {
          return new RoomOpenDelegate.ValidationResult(false, "dns_logs(com.example.smartremote.adshield.Store.Log).\n"
                  + " Expected:\n" + _infoDnsLogs + "\n"
                  + " Found:\n" + _existingDnsLogs);
        }
        final Map<String, TableInfo.Column> _columnsBlockedDomains = new HashMap<String, TableInfo.Column>(4);
        _columnsBlockedDomains.put("domain", new TableInfo.Column("domain", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsBlockedDomains.put("source", new TableInfo.Column("source", "TEXT", true, 2, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsBlockedDomains.put("added_at", new TableInfo.Column("added_at", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsBlockedDomains.put("enabled", new TableInfo.Column("enabled", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final Set<TableInfo.ForeignKey> _foreignKeysBlockedDomains = new HashSet<TableInfo.ForeignKey>(0);
        final Set<TableInfo.Index> _indicesBlockedDomains = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoBlockedDomains = new TableInfo("blocked_domains", _columnsBlockedDomains, _foreignKeysBlockedDomains, _indicesBlockedDomains);
        final TableInfo _existingBlockedDomains = TableInfo.read(connection, "blocked_domains");
        if (!_infoBlockedDomains.equals(_existingBlockedDomains)) {
          return new RoomOpenDelegate.ValidationResult(false, "blocked_domains(com.example.smartremote.adshield.Store.Block).\n"
                  + " Expected:\n" + _infoBlockedDomains + "\n"
                  + " Found:\n" + _existingBlockedDomains);
        }
        final Map<String, TableInfo.Column> _columnsAllowedDomains = new HashMap<String, TableInfo.Column>(2);
        _columnsAllowedDomains.put("domain", new TableInfo.Column("domain", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsAllowedDomains.put("added_at", new TableInfo.Column("added_at", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final Set<TableInfo.ForeignKey> _foreignKeysAllowedDomains = new HashSet<TableInfo.ForeignKey>(0);
        final Set<TableInfo.Index> _indicesAllowedDomains = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoAllowedDomains = new TableInfo("allowed_domains", _columnsAllowedDomains, _foreignKeysAllowedDomains, _indicesAllowedDomains);
        final TableInfo _existingAllowedDomains = TableInfo.read(connection, "allowed_domains");
        if (!_infoAllowedDomains.equals(_existingAllowedDomains)) {
          return new RoomOpenDelegate.ValidationResult(false, "allowed_domains(com.example.smartremote.adshield.Store.Allow).\n"
                  + " Expected:\n" + _infoAllowedDomains + "\n"
                  + " Found:\n" + _existingAllowedDomains);
        }
        final Map<String, TableInfo.Column> _columnsDailyStats = new HashMap<String, TableInfo.Column>(5);
        _columnsDailyStats.put("date", new TableInfo.Column("date", "TEXT", true, 1, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDailyStats.put("total_requests", new TableInfo.Column("total_requests", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDailyStats.put("blocked_requests", new TableInfo.Column("blocked_requests", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDailyStats.put("allowed_requests", new TableInfo.Column("allowed_requests", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        _columnsDailyStats.put("errors", new TableInfo.Column("errors", "INTEGER", true, 0, null, TableInfo.CREATED_FROM_ENTITY));
        final Set<TableInfo.ForeignKey> _foreignKeysDailyStats = new HashSet<TableInfo.ForeignKey>(0);
        final Set<TableInfo.Index> _indicesDailyStats = new HashSet<TableInfo.Index>(0);
        final TableInfo _infoDailyStats = new TableInfo("daily_stats", _columnsDailyStats, _foreignKeysDailyStats, _indicesDailyStats);
        final TableInfo _existingDailyStats = TableInfo.read(connection, "daily_stats");
        if (!_infoDailyStats.equals(_existingDailyStats)) {
          return new RoomOpenDelegate.ValidationResult(false, "daily_stats(com.example.smartremote.adshield.Store.Day).\n"
                  + " Expected:\n" + _infoDailyStats + "\n"
                  + " Found:\n" + _existingDailyStats);
        }
        return new RoomOpenDelegate.ValidationResult(true, null);
      }
    };
    return _openDelegate;
  }

  @Override
  @NonNull
  protected InvalidationTracker createInvalidationTracker() {
    final Map<String, String> _shadowTablesMap = new HashMap<String, String>(0);
    final Map<String, Set<String>> _viewTables = new HashMap<String, Set<String>>(0);
    return new InvalidationTracker(this, _shadowTablesMap, _viewTables, "dns_logs", "blocked_domains", "allowed_domains", "daily_stats");
  }

  @Override
  public void clearAllTables() {
    super.performClear(false, "dns_logs", "blocked_domains", "allowed_domains", "daily_stats");
  }

  @Override
  @NonNull
  protected Map<Class<?>, List<Class<?>>> getRequiredTypeConverters() {
    final Map<Class<?>, List<Class<?>>> _typeConvertersMap = new HashMap<Class<?>, List<Class<?>>>();
    _typeConvertersMap.put(Store.Queries.class, Store_Queries_Impl.getRequiredConverters());
    return _typeConvertersMap;
  }

  @Override
  @NonNull
  public Set<Class<? extends AutoMigrationSpec>> getRequiredAutoMigrationSpecs() {
    final Set<Class<? extends AutoMigrationSpec>> _autoMigrationSpecsSet = new HashSet<Class<? extends AutoMigrationSpec>>();
    return _autoMigrationSpecsSet;
  }

  @Override
  @NonNull
  public List<Migration> getAutoMigrations(
      @NonNull final Map<Class<? extends AutoMigrationSpec>, AutoMigrationSpec> autoMigrationSpecs) {
    final List<Migration> _autoMigrations = new ArrayList<Migration>();
    return _autoMigrations;
  }

  @Override
  public Store.Queries queries() {
    if (_store != null) {
      return _store;
    } else {
      synchronized(this) {
        if(_store == null) {
          _store = new Store_Queries_Impl(this);
        }
        return _store;
      }
    }
  }
}
