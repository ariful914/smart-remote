package com.example.smartremote.adshield;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.room.EntityInsertAdapter;
import androidx.room.RoomDatabase;
import androidx.room.util.DBUtil;
import androidx.room.util.SQLiteStatementUtil;
import androidx.sqlite.SQLiteStatement;
import java.lang.Class;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.processing.Generated;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation", "removal"})
public final class Store_Queries_Impl implements Store.Queries {
  private final RoomDatabase __db;

  private final EntityInsertAdapter<Store.Log> __insertAdapterOfLog;

  private final EntityInsertAdapter<Store.Day> __insertAdapterOfDay;

  private final EntityInsertAdapter<Store.Block> __insertAdapterOfBlock;

  private final EntityInsertAdapter<Store.Allow> __insertAdapterOfAllow;

  public Store_Queries_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertAdapterOfLog = new EntityInsertAdapter<Store.Log>() {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR ABORT INTO `dns_logs` (`id`,`domain`,`outcome`,`query_type`,`attributed_app_package`,`attribution_confidence`,`timestamp`,`response_time`,`blocked`) VALUES (nullif(?, 0),?,?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SQLiteStatement statement, final Store.Log entity) {
        statement.bindLong(1, entity.id);
        if (entity.domain == null) {
          statement.bindNull(2);
        } else {
          statement.bindText(2, entity.domain);
        }
        if (entity.outcome == null) {
          statement.bindNull(3);
        } else {
          statement.bindText(3, entity.outcome);
        }
        if (entity.query_type == null) {
          statement.bindNull(4);
        } else {
          statement.bindText(4, entity.query_type);
        }
        if (entity.attributed_app_package == null) {
          statement.bindNull(5);
        } else {
          statement.bindText(5, entity.attributed_app_package);
        }
        if (entity.attribution_confidence == null) {
          statement.bindNull(6);
        } else {
          statement.bindText(6, entity.attribution_confidence);
        }
        statement.bindLong(7, entity.timestamp);
        statement.bindLong(8, entity.response_time);
        final int _tmp = entity.blocked ? 1 : 0;
        statement.bindLong(9, _tmp);
      }
    };
    this.__insertAdapterOfDay = new EntityInsertAdapter<Store.Day>() {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `daily_stats` (`date`,`total_requests`,`blocked_requests`,`allowed_requests`,`errors`) VALUES (?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SQLiteStatement statement, final Store.Day entity) {
        if (entity.date == null) {
          statement.bindNull(1);
        } else {
          statement.bindText(1, entity.date);
        }
        statement.bindLong(2, entity.total_requests);
        statement.bindLong(3, entity.blocked_requests);
        statement.bindLong(4, entity.allowed_requests);
        statement.bindLong(5, entity.errors);
      }
    };
    this.__insertAdapterOfBlock = new EntityInsertAdapter<Store.Block>() {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `blocked_domains` (`domain`,`source`,`added_at`,`enabled`) VALUES (?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SQLiteStatement statement, final Store.Block entity) {
        if (entity.domain == null) {
          statement.bindNull(1);
        } else {
          statement.bindText(1, entity.domain);
        }
        if (entity.source == null) {
          statement.bindNull(2);
        } else {
          statement.bindText(2, entity.source);
        }
        statement.bindLong(3, entity.added_at);
        final int _tmp = entity.enabled ? 1 : 0;
        statement.bindLong(4, _tmp);
      }
    };
    this.__insertAdapterOfAllow = new EntityInsertAdapter<Store.Allow>() {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `allowed_domains` (`domain`,`added_at`) VALUES (?,?)";
      }

      @Override
      protected void bind(@NonNull final SQLiteStatement statement, final Store.Allow entity) {
        if (entity.domain == null) {
          statement.bindNull(1);
        } else {
          statement.bindText(1, entity.domain);
        }
        statement.bindLong(2, entity.added_at);
      }
    };
  }

  @Override
  public void insert(final List<Store.Log> rows) {
    DBUtil.performBlocking(__db, false, true, (_connection) -> {
      __insertAdapterOfLog.insert(_connection, rows);
      return null;
    });
  }

  @Override
  public void save(final Store.Day day) {
    DBUtil.performBlocking(__db, false, true, (_connection) -> {
      __insertAdapterOfDay.insert(_connection, day);
      return null;
    });
  }

  @Override
  public void add(final List<Store.Block> rows) {
    DBUtil.performBlocking(__db, false, true, (_connection) -> {
      __insertAdapterOfBlock.insert(_connection, rows);
      return null;
    });
  }

  @Override
  public void allow(final Store.Allow row) {
    DBUtil.performBlocking(__db, false, true, (_connection) -> {
      __insertAdapterOfAllow.insert(_connection, row);
      return null;
    });
  }

  @Override
  public Store.Day day(final String date) {
    final String _sql = "SELECT * FROM daily_stats WHERE date=?";
    return DBUtil.performBlocking(__db, true, false, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        int _argIndex = 1;
        if (date == null) {
          _stmt.bindNull(_argIndex);
        } else {
          _stmt.bindText(_argIndex, date);
        }
        final int _columnIndexOfDate = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "date");
        final int _columnIndexOfTotalRequests = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "total_requests");
        final int _columnIndexOfBlockedRequests = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "blocked_requests");
        final int _columnIndexOfAllowedRequests = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "allowed_requests");
        final int _columnIndexOfErrors = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "errors");
        final Store.Day _result;
        if (_stmt.step()) {
          _result = new Store.Day();
          if (_stmt.isNull(_columnIndexOfDate)) {
            _result.date = null;
          } else {
            _result.date = _stmt.getText(_columnIndexOfDate);
          }
          _result.total_requests = _stmt.getLong(_columnIndexOfTotalRequests);
          _result.blocked_requests = _stmt.getLong(_columnIndexOfBlockedRequests);
          _result.allowed_requests = _stmt.getLong(_columnIndexOfAllowedRequests);
          _result.errors = _stmt.getLong(_columnIndexOfErrors);
        } else {
          _result = null;
        }
        return _result;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public LiveData<List<Store.Day>> days() {
    final String _sql = "SELECT * FROM daily_stats ORDER BY date DESC";
    return __db.getInvalidationTracker().createLiveData(new String[] {"daily_stats"}, false, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        final int _columnIndexOfDate = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "date");
        final int _columnIndexOfTotalRequests = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "total_requests");
        final int _columnIndexOfBlockedRequests = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "blocked_requests");
        final int _columnIndexOfAllowedRequests = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "allowed_requests");
        final int _columnIndexOfErrors = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "errors");
        final List<Store.Day> _result = new ArrayList<Store.Day>();
        while (_stmt.step()) {
          final Store.Day _item;
          _item = new Store.Day();
          if (_stmt.isNull(_columnIndexOfDate)) {
            _item.date = null;
          } else {
            _item.date = _stmt.getText(_columnIndexOfDate);
          }
          _item.total_requests = _stmt.getLong(_columnIndexOfTotalRequests);
          _item.blocked_requests = _stmt.getLong(_columnIndexOfBlockedRequests);
          _item.allowed_requests = _stmt.getLong(_columnIndexOfAllowedRequests);
          _item.errors = _stmt.getLong(_columnIndexOfErrors);
          _result.add(_item);
        }
        return _result;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public LiveData<List<Store.Log>> recent() {
    final String _sql = "SELECT * FROM dns_logs ORDER BY id DESC LIMIT 200";
    return __db.getInvalidationTracker().createLiveData(new String[] {"dns_logs"}, false, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        final int _columnIndexOfId = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "id");
        final int _columnIndexOfDomain = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "domain");
        final int _columnIndexOfOutcome = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "outcome");
        final int _columnIndexOfQueryType = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "query_type");
        final int _columnIndexOfAttributedAppPackage = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "attributed_app_package");
        final int _columnIndexOfAttributionConfidence = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "attribution_confidence");
        final int _columnIndexOfTimestamp = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "timestamp");
        final int _columnIndexOfResponseTime = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "response_time");
        final int _columnIndexOfBlocked = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "blocked");
        final List<Store.Log> _result = new ArrayList<Store.Log>();
        while (_stmt.step()) {
          final Store.Log _item;
          _item = new Store.Log();
          _item.id = _stmt.getLong(_columnIndexOfId);
          if (_stmt.isNull(_columnIndexOfDomain)) {
            _item.domain = null;
          } else {
            _item.domain = _stmt.getText(_columnIndexOfDomain);
          }
          if (_stmt.isNull(_columnIndexOfOutcome)) {
            _item.outcome = null;
          } else {
            _item.outcome = _stmt.getText(_columnIndexOfOutcome);
          }
          if (_stmt.isNull(_columnIndexOfQueryType)) {
            _item.query_type = null;
          } else {
            _item.query_type = _stmt.getText(_columnIndexOfQueryType);
          }
          if (_stmt.isNull(_columnIndexOfAttributedAppPackage)) {
            _item.attributed_app_package = null;
          } else {
            _item.attributed_app_package = _stmt.getText(_columnIndexOfAttributedAppPackage);
          }
          if (_stmt.isNull(_columnIndexOfAttributionConfidence)) {
            _item.attribution_confidence = null;
          } else {
            _item.attribution_confidence = _stmt.getText(_columnIndexOfAttributionConfidence);
          }
          _item.timestamp = _stmt.getLong(_columnIndexOfTimestamp);
          _item.response_time = _stmt.getLong(_columnIndexOfResponseTime);
          final int _tmp;
          _tmp = (int) (_stmt.getLong(_columnIndexOfBlocked));
          _item.blocked = _tmp != 0;
          _result.add(_item);
        }
        return _result;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public LiveData<List<Store.Log>> blocked() {
    final String _sql = "SELECT * FROM dns_logs WHERE blocked ORDER BY id DESC LIMIT 6";
    return __db.getInvalidationTracker().createLiveData(new String[] {"dns_logs"}, false, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        final int _columnIndexOfId = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "id");
        final int _columnIndexOfDomain = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "domain");
        final int _columnIndexOfOutcome = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "outcome");
        final int _columnIndexOfQueryType = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "query_type");
        final int _columnIndexOfAttributedAppPackage = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "attributed_app_package");
        final int _columnIndexOfAttributionConfidence = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "attribution_confidence");
        final int _columnIndexOfTimestamp = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "timestamp");
        final int _columnIndexOfResponseTime = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "response_time");
        final int _columnIndexOfBlocked = SQLiteStatementUtil.getColumnIndexOrThrow(_stmt, "blocked");
        final List<Store.Log> _result = new ArrayList<Store.Log>();
        while (_stmt.step()) {
          final Store.Log _item;
          _item = new Store.Log();
          _item.id = _stmt.getLong(_columnIndexOfId);
          if (_stmt.isNull(_columnIndexOfDomain)) {
            _item.domain = null;
          } else {
            _item.domain = _stmt.getText(_columnIndexOfDomain);
          }
          if (_stmt.isNull(_columnIndexOfOutcome)) {
            _item.outcome = null;
          } else {
            _item.outcome = _stmt.getText(_columnIndexOfOutcome);
          }
          if (_stmt.isNull(_columnIndexOfQueryType)) {
            _item.query_type = null;
          } else {
            _item.query_type = _stmt.getText(_columnIndexOfQueryType);
          }
          if (_stmt.isNull(_columnIndexOfAttributedAppPackage)) {
            _item.attributed_app_package = null;
          } else {
            _item.attributed_app_package = _stmt.getText(_columnIndexOfAttributedAppPackage);
          }
          if (_stmt.isNull(_columnIndexOfAttributionConfidence)) {
            _item.attribution_confidence = null;
          } else {
            _item.attribution_confidence = _stmt.getText(_columnIndexOfAttributionConfidence);
          }
          _item.timestamp = _stmt.getLong(_columnIndexOfTimestamp);
          _item.response_time = _stmt.getLong(_columnIndexOfResponseTime);
          final int _tmp;
          _tmp = (int) (_stmt.getLong(_columnIndexOfBlocked));
          _item.blocked = _tmp != 0;
          _result.add(_item);
        }
        return _result;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public List<String> blocks() {
    final String _sql = "SELECT domain FROM blocked_domains WHERE enabled";
    return DBUtil.performBlocking(__db, true, false, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        final List<String> _result = new ArrayList<String>();
        while (_stmt.step()) {
          final String _item;
          if (_stmt.isNull(0)) {
            _item = null;
          } else {
            _item = _stmt.getText(0);
          }
          _result.add(_item);
        }
        return _result;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public List<String> allows() {
    final String _sql = "SELECT domain FROM allowed_domains";
    return DBUtil.performBlocking(__db, true, false, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        final List<String> _result = new ArrayList<String>();
        while (_stmt.step()) {
          final String _item;
          if (_stmt.isNull(0)) {
            _item = null;
          } else {
            _item = _stmt.getText(0);
          }
          _result.add(_item);
        }
        return _result;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public LiveData<List<String>> custom() {
    final String _sql = "SELECT domain FROM blocked_domains WHERE source='Custom' ORDER BY domain";
    return __db.getInvalidationTracker().createLiveData(new String[] {"blocked_domains"}, false, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        final List<String> _result = new ArrayList<String>();
        while (_stmt.step()) {
          final String _item;
          if (_stmt.isNull(0)) {
            _item = null;
          } else {
            _item = _stmt.getText(0);
          }
          _result.add(_item);
        }
        return _result;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public LiveData<List<String>> whitelist() {
    final String _sql = "SELECT domain FROM allowed_domains ORDER BY domain";
    return __db.getInvalidationTracker().createLiveData(new String[] {"allowed_domains"}, false, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        final List<String> _result = new ArrayList<String>();
        while (_stmt.step()) {
          final String _item;
          if (_stmt.isNull(0)) {
            _item = null;
          } else {
            _item = _stmt.getText(0);
          }
          _result.add(_item);
        }
        return _result;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public void prune(final long before) {
    final String _sql = "DELETE FROM dns_logs WHERE timestamp < ?";
    DBUtil.performBlocking(__db, false, true, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        int _argIndex = 1;
        _stmt.bindLong(_argIndex, before);
        _stmt.step();
        return null;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public void reset() {
    final String _sql = "DELETE FROM daily_stats";
    DBUtil.performBlocking(__db, false, true, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        _stmt.step();
        return null;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public void dropFeed() {
    final String _sql = "DELETE FROM blocked_domains WHERE source='StevenBlack'";
    DBUtil.performBlocking(__db, false, true, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        _stmt.step();
        return null;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public void unblock(final String name) {
    final String _sql = "DELETE FROM blocked_domains WHERE source='Custom' AND domain=?";
    DBUtil.performBlocking(__db, false, true, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        int _argIndex = 1;
        if (name == null) {
          _stmt.bindNull(_argIndex);
        } else {
          _stmt.bindText(_argIndex, name);
        }
        _stmt.step();
        return null;
      } finally {
        _stmt.close();
      }
    });
  }

  @Override
  public void disallow(final String name) {
    final String _sql = "DELETE FROM allowed_domains WHERE domain=?";
    DBUtil.performBlocking(__db, false, true, (_connection) -> {
      final SQLiteStatement _stmt = _connection.prepare(_sql);
      try {
        int _argIndex = 1;
        if (name == null) {
          _stmt.bindNull(_argIndex);
        } else {
          _stmt.bindText(_argIndex, name);
        }
        _stmt.step();
        return null;
      } finally {
        _stmt.close();
      }
    });
  }

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }
}
