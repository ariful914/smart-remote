package com.example.smartremote.adshield;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.concurrent.TimeUnit;

/** Voluntary delay for the in-app removal action only. No background uninstall. */
final class RemovalWait {
    static final long DAY=TimeUnit.HOURS.toMillis(24);
    static final long IDLE=-1;
    private final SharedPreferences prefs;
    private final Context context;

    RemovalWait(Context context){
        this.context=context.getApplicationContext();
        prefs=this.context.getSharedPreferences("removal_wait",Context.MODE_PRIVATE);
    }

    private int boot(){
        return Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1);
    }

    void start(){
        if(prefs.contains("wall")) return;
        prefs.edit().putLong("wall",System.currentTimeMillis())
                .putLong("elapsed",SystemClock.elapsedRealtime()).putInt("boot",boot()).apply();
    }

    void cancel(){
        prefs.edit().clear().apply();
    }

    long remaining(){
        if(!prefs.contains("wall")) return IDLE;
        int current=boot();
        boolean sameBoot=current>=0 && current==prefs.getInt("boot",-1);
        return left(sameBoot,SystemClock.elapsedRealtime()-prefs.getLong("elapsed",0),
                System.currentTimeMillis()-prefs.getLong("wall",0));
    }

    // Elapsed time includes deep sleep. After reboot only the saved wall time is available.
    static long left(boolean sameBoot,long elapsed,long wall){
        long passed=sameBoot?elapsed:wall;
        return DAY-Math.min(DAY,Math.max(0,passed));
    }
}
