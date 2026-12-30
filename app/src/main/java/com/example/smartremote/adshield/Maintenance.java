package com.example.smartremote.adshield;

import android.content.Context;

import androidx.work.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class Maintenance extends Worker {
    public Maintenance(Context context, WorkerParameters params){super(context,params);}
    static void schedule(Context c){
        WorkManager wm=WorkManager.getInstance(c);
        wm.enqueueUniquePeriodicWork("cleanup",ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(Maintenance.class,1,TimeUnit.DAYS).build());
        if(Repository.get(c).prefs.getBoolean("updates",true)){
            Data feed=new Data.Builder().putBoolean("feed",true).build();
            wm.enqueueUniquePeriodicWork("filters",ExistingPeriodicWorkPolicy.UPDATE,
                new PeriodicWorkRequest.Builder(Maintenance.class,7,TimeUnit.DAYS)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresDeviceIdle(true).build())
                .setInputData(feed).build());
            wm.enqueueUniqueWork("filters-now",ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(Maintenance.class)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(feed).build());
        }else{
            wm.cancelUniqueWork("filters");
            wm.cancelUniqueWork("filters-now");
        }
    }
    @Override public Result doWork(){
        Repository r=Repository.get(getApplicationContext());
        if(!getInputData().getBoolean("feed",false)){
            r.prune();
            return Result.success();
        }
        try {
            HttpURLConnection http=(HttpURLConnection)new URL(
                    "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts").openConnection();
            http.setConnectTimeout(15000);
            http.setReadTimeout(20000);
            http.setInstanceFollowRedirects(false);
            List<Store.Block> rows=new ArrayList<>();
            try(BufferedReader in=new BufferedReader(new InputStreamReader(http.getInputStream()))){
                if(http.getResponseCode()!=200) throw new IOException();
                String line;
                int size=0;
                while((line=in.readLine())!=null){
                    size+=line.length()+1;
                    if(size>24000000 || rows.size()>300000 || isStopped()) throw new IOException();
                    if(!line.startsWith("0.0.0.0 ")) continue;
                    String name=Repository.normalize(line.substring(8).trim().split("\\s+",2)[0]);
                    if(name!=null && !name.endsWith(".local")) rows.add(new Store.Block(name,"StevenBlack"));
                }
            } finally {http.disconnect();}
            if(rows.size()<10000) throw new IOException();
            r.io.submit(()->{
                if(!r.prefs.getBoolean("updates",true)) return;
                r.db.runInTransaction(()->{r.q.dropFeed(); r.q.add(rows);});
                r.reload();
                r.prefs.edit().putLong("updated",System.currentTimeMillis()).apply();
            }).get();
            return Result.success();
        } catch(Exception e){
            return getRunAttemptCount()<3 ? Result.retry() : Result.failure();
        }
    }
}
