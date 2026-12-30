package com.example.smartremote.adshield;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.room.*;

import java.util.List;

@Database(entities={Store.Log.class, Store.Block.class, Store.Allow.class, Store.Day.class},
        version=1, exportSchema=false)
public abstract class Store extends RoomDatabase {
    @Entity(tableName="dns_logs", indices=@Index("timestamp"))
    public static class Log {
        @PrimaryKey(autoGenerate=true) public long id;
        public String domain, outcome, query_type, attributed_app_package;
        public String attribution_confidence="UNKNOWN";
        public long timestamp, response_time;
        public boolean blocked;
    }
    @Entity(tableName="blocked_domains", primaryKeys={"domain","source"})
    public static class Block {
        @NonNull public String domain, source;
        public long added_at=System.currentTimeMillis();
        public boolean enabled=true;
        public Block(@NonNull String domain,@NonNull String source){
            this.domain=domain;
            this.source=source;
        }
    }
    @Entity(tableName="allowed_domains")
    public static class Allow {
        @PrimaryKey @NonNull public String domain;
        public long added_at=System.currentTimeMillis();
        public Allow(@NonNull String domain){this.domain=domain;}
    }
    @Entity(tableName="daily_stats")
    public static class Day {
        @PrimaryKey @NonNull public String date="";
        public long total_requests, blocked_requests, allowed_requests, errors;
    }
    @Dao public interface Queries {
        @Insert void insert(List<Log> rows);
        @Insert(onConflict=OnConflictStrategy.REPLACE) void save(Day day);
        @Query("SELECT * FROM daily_stats WHERE date=:date") Day day(String date);
        @Query("SELECT * FROM daily_stats ORDER BY date DESC") LiveData<List<Day>> days();
        @Query("SELECT * FROM dns_logs ORDER BY id DESC LIMIT 200") LiveData<List<Log>> recent();
        @Query("SELECT * FROM dns_logs WHERE blocked ORDER BY id DESC LIMIT 6") LiveData<List<Log>> blocked();
        @Query("DELETE FROM dns_logs WHERE timestamp < :before") void prune(long before);
        @Query("DELETE FROM daily_stats") void reset();
        @Query("SELECT domain FROM blocked_domains WHERE enabled") List<String> blocks();
        @Query("SELECT domain FROM allowed_domains") List<String> allows();
        @Query("SELECT domain FROM blocked_domains WHERE source='Custom' ORDER BY domain") LiveData<List<String>> custom();
        @Query("SELECT domain FROM allowed_domains ORDER BY domain") LiveData<List<String>> whitelist();
        @Insert(onConflict=OnConflictStrategy.REPLACE) void add(List<Block> rows);
        @Insert(onConflict=OnConflictStrategy.REPLACE) void allow(Allow row);
        @Query("DELETE FROM blocked_domains WHERE source='StevenBlack'") void dropFeed();
        @Query("DELETE FROM blocked_domains WHERE source='Custom' AND domain=:name") void unblock(String name);
        @Query("DELETE FROM allowed_domains WHERE domain=:name") void disallow(String name);
    }
    public abstract Queries queries();
}