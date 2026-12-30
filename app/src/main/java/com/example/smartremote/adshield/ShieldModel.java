package com.example.smartremote.adshield;

import android.app.Application;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;

import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ShieldModel extends AndroidViewModel {
    final Repository repo;
    final LiveData<List<Store.Day>> days;
    final LiveData<List<Store.Log>> recent,blocked;
    final LiveData<List<String>> custom,white;
    static final class AppRow {
        final String pkg,text;
        AppRow(String pkg,String text){this.pkg=pkg;this.text=text;}
    }
    final MutableLiveData<List<AppRow>> apps=new MutableLiveData<>();
    final ExecutorService loader=Executors.newSingleThreadExecutor();
    int page;
    public ShieldModel(Application app){
        super(app);
        repo=Repository.get(app);
        days=repo.q.days();
        recent=repo.q.recent();
        blocked=repo.q.blocked();
        custom=repo.q.custom();
        white=repo.q.whitelist();
        Maintenance.schedule(app);
    }
    void loadApps(){
        loader.execute(()->{
            Application app=getApplication();
            PackageManager pm=app.getPackageManager();
            long end=System.currentTimeMillis(),start=end-86400000L;
            Map<Integer,Long> bytes=new HashMap<>();
            Map<String,UsageStats> usage=Collections.emptyMap();
            try {
                usage=app.getSystemService(UsageStatsManager.class).queryAndAggregateUsageStats(start,end);
                for(int type:new int[]{ConnectivityManager.TYPE_WIFI,ConnectivityManager.TYPE_MOBILE}){
                    try(NetworkStats stats=app.getSystemService(NetworkStatsManager.class)
                            .querySummary(type,null,start,end)){
                        NetworkStats.Bucket b=new NetworkStats.Bucket();
                        while(stats!=null && stats.getNextBucket(b))
                            bytes.merge(b.getUid(),b.getRxBytes()+b.getTxBytes(),Long::sum);
                    }
                }
            } catch(Exception ignored){ /* Usage access is optional. */ }
            List<AppRow> rows=new ArrayList<>();
            for(ApplicationInfo info:pm.getInstalledApplications(0)){
                UsageStats u=usage==null?null:usage.get(info.packageName);
                Long size=bytes.get(info.uid);
                rows.add(new AppRow(info.packageName,pm.getApplicationLabel(info)+"\n"+info.packageName+
                        (u==null?"":"\nForeground ~"+u.getTotalTimeInForeground()/60000+" min")+
                        (size==null?"":"   UID traffic "+android.text.format.Formatter.formatFileSize(app,size))));
            }
            Set<String> tvApps=new HashSet<>();
            if(pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
                    (app.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                            == Configuration.UI_MODE_TYPE_TELEVISION){
                Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
                for(ResolveInfo info:pm.queryIntentActivities(launcher,0))
                    tvApps.add(info.activityInfo.packageName);
            }
            rows.sort((a,b)->{
                int priority=Boolean.compare(tvApps.contains(b.pkg),tvApps.contains(a.pkg));
                return priority!=0?priority:a.text.compareToIgnoreCase(b.text);
            });
            apps.postValue(rows);
        });
    }
    @Override protected void onCleared(){loader.shutdownNow();}
}
