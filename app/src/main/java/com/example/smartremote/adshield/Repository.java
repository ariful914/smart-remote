package com.example.smartremote.adshield;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.lifecycle.MutableLiveData;
import androidx.room.Room;

import java.net.IDN;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

final class Repository {
    private static Repository instance;
    static synchronized Repository get(Context context){
        if(instance==null) instance=new Repository(context.getApplicationContext());
        return instance;
    }
    static final List<String> starter=Arrays.asList("doubleclick.net","googlesyndication.com",
            "adservice.google.com","googleadservices.com","adnxs.com","adsrvr.org",
            "amazon-adsystem.com","ads.pubmatic.com","ads.yahoo.com","ads.mopub.com",
            "criteo.com","criteo.net","taboola.com","outbrain.com","mgid.com",
            "smartadserver.com","serving-sys.com","rubiconproject.com","openx.net",
            "casalemedia.com","pubmatic.com","indexww.com","sharethrough.com",
            "bidswitch.net","contextweb.com","media.net","inmobi.com","vungle.com",
            "chartboost.com","ironsrc.com","fyber.com",
            "unityads.unity3d.com","applovin.com","adcolony.com","adform.net","ads.twitter.com",
            "an.facebook.com","ads.facebook.com","ads.youtube.com");
    static final String BLOCK_YOUTUBE = "blockYouTube";
    static final List<String> youtube = Arrays.asList("youtube.com", "youtu.be", "youtube-nocookie.com",
            "youtubei.googleapis.com", "googlevideo.com");
    final ScheduledExecutorService io=Executors.newSingleThreadScheduledExecutor();
    final Store db;
    final Store.Queries q;
    final SharedPreferences prefs;
    final MutableLiveData<Integer> count=new MutableLiveData<>();
    volatile DomainRules rules=new DomainRules(new HashSet<>(starter),Collections.emptySet());
    private final List<Store.Log> pending=new ArrayList<>();
    final android.util.AtomicFile threatFile;
    final CountDownLatch threatReady=new CountDownLatch(1);
    volatile Set<String> threats=Collections.emptySet();
    final MutableLiveData<String> threatStatus=new MutableLiveData<>("Loading local list…");

    void publishThreats(boolean failed){
        String status=threats.isEmpty()?"Local list not downloaded":
                String.format(Locale.getDefault(),"%,d domains · %s",threats.size(),
                        java.text.DateFormat.getDateTimeInstance(3,3).format(new Date(threatFile.getBaseFile().lastModified())));
        threatStatus.postValue(failed?"Update failed · "+status:status);
    }

    private Repository(Context c){
        threatFile=new android.util.AtomicFile(new java.io.File(c.getNoBackupFilesDir(),"threat-domains"));
        prefs=c.getSharedPreferences("settings",0);
        // Preserve the full YouTube block on installations that already used AdShield.
        if (!prefs.contains(BLOCK_YOUTUBE))
            prefs.edit().putBoolean(BLOCK_YOUTUBE, prefs.contains("updates")).apply();
        // Enable maintained ad and malware domains on first launch; users can opt out in Lists.
        if(!prefs.contains("updates")) prefs.edit().putBoolean("updates",true).apply();
        db=Room.databaseBuilder(c,Store.class,"shield.db").build();
        q=db.queries();
        io.execute(()->{
            try(java.io.InputStream in=threatFile.openRead()){
                threats=ThreatList.parse(in);
                publishThreats(false);
            }catch(java.io.FileNotFoundException e){
                publishThreats(false);
            }catch(java.io.IOException e){
                publishThreats(true);
            }finally{
                threatReady.countDown();
            }
            if(!prefs.getBoolean("redditSeeded",false)){
                db.runInTransaction(()->{
                    for(String domain:FamilyFilter.reddit) q.allow(new Store.Allow(domain));
                });
                prefs.edit().putBoolean("redditSeeded",true).commit();
            }
            reload();
            prune();
        });
    }
    void reload(){
        Set<String> names=new HashSet<>(q.blocks());
        names.addAll(starter);
        if (prefs.getBoolean(BLOCK_YOUTUBE, false)) names.addAll(youtube);
        rules=new DomainRules(names,new HashSet<>(q.allows()));
        count.postValue(names.size());
    }
    static String normalize(String raw){
        String s=raw.trim().toLowerCase(Locale.ROOT);
        if(s.startsWith("*.")) s=s.substring(2);
        if(s.endsWith(".")) s=s.substring(0,s.length()-1);
        try {
            s=IDN.toASCII(s,IDN.USE_STD3_ASCII_RULES);
            if(s.length()<=253 && s.indexOf('.')>0 && !s.matches("[0-9.]+") && !s.endsWith(".")) return s;
        } catch(IllegalArgumentException ignored){}
        return null;
    }
    static boolean matches(Set<String> names,String domain){
        while(!names.contains(domain)){
            int dot=domain.indexOf('.');
            if(dot<0) return false;
            domain=domain.substring(dot+1);
        }
        return true;
    }

    void change(String domain,boolean white,boolean remove){
        io.execute(()->{
            if(white){
                if(remove) q.disallow(domain); else q.allow(new Store.Allow(domain));
            } else if(remove) q.unblock(domain);
            else q.add(Collections.singletonList(new Store.Block(domain,"Custom")));
            reload();
        });
    }
    void record(Store.Log row){
        io.execute(()->{
            pending.add(row);
            if(pending.size()==1) io.schedule(this::flush,1,TimeUnit.SECONDS);
            if(pending.size()>=100) flush();
        });
    }
    void flush(){
        if(pending.isEmpty()) return;
        SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        db.runInTransaction(()->{
            Map<String,Store.Day> days=new HashMap<>();
            for(Store.Log l:pending){
                String key=fmt.format(new Date(l.timestamp));
                Store.Day day=days.computeIfAbsent(key,k->{
                    Store.Day d=q.day(k);
                    if(d==null) d=new Store.Day();
                    d.date=k;
                    return d;
                });
                day.total_requests++;
                if(l.blocked) day.blocked_requests++;
                else if("ALLOWED".equals(l.outcome)) day.allowed_requests++;
                else if("DNS_ERROR".equals(l.outcome)) day.errors++;
            }
            for(Store.Day day:days.values()) q.save(day);
            if(prefs.getInt("days",7)>0) q.insert(pending);
        });
        pending.clear();
    }
    void prune(){
        q.prune(System.currentTimeMillis()-TimeUnit.DAYS.toMillis(prefs.getInt("days",7)));
    }
}
