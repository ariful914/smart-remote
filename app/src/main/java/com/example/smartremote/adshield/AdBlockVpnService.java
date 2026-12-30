package com.example.smartremote.adshield;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.Settings;
import android.system.OsConstants;
import android.util.LruCache;

import androidx.core.app.NotificationCompat;
import androidx.lifecycle.MutableLiveData;
import com.example.smartremote.R;
import com.example.smartremote.adshield.DomainRules.Decision;



import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class AdBlockVpnService extends VpnService {
    static final MutableLiveData<String> state=new MutableLiveData<>("Off");
    static final String MANUAL_START="com.arif.adsheild.START_PROTECTION";
    private static java.lang.ref.WeakReference<AdBlockVpnService> running=
            new java.lang.ref.WeakReference<>(null);
    private boolean systemStarted;

    // Called on the main thread when returning from Android VPN settings.
    static boolean lockdownActive(){
        AdBlockVpnService service=running.get();
        if(service==null || service.closed || Build.VERSION.SDK_INT<29) return false;
        try {return service.isLockdownEnabled();}
        catch(SecurityException ignored){return false;}
    }

    static boolean managedByAndroid(){
        AdBlockVpnService service=running.get();
        if(service==null || service.closed) return false;
        if(Build.VERSION.SDK_INT>=29){
            try {return service.isAlwaysOn();}
            catch(SecurityException ignored){ /* Fall back to the start source. */ }
        }
        return service.systemStarted;
    }

    private final ThreadPoolExecutor jobs=new ThreadPoolExecutor(8,8,0,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(128),new ThreadPoolExecutor.AbortPolicy());
    private volatile LruCache<String,Dns.Answer> cache=new LruCache<>(256);
    private final ConnectivityManager.NetworkCallback changes=new ConnectivityManager.NetworkCallback(){
        @Override public void onAvailable(Network n){cache=new LruCache<>(256);}
        @Override public void onLost(Network n){cache=new LruCache<>(256);}
    };
    private ParcelFileDescriptor tun;
    private FileOutputStream output;
    private Repository repo;
    private volatile boolean closed;
    private boolean failed,registered,starting;
    private boolean degraded;
    private int consecutiveFailures;
    static final String EXCLUSIONS="vpnExclusions";
    private final Set<String> activeExclusions=new java.util.HashSet<>();

    // Android captures per-app routing when the VPN interface is established.
    static boolean pendingExclusion(String pkg,boolean excluded){
        AdBlockVpnService service=running.get();
        return service!=null && !service.closed && service.tun!=null &&
                service.activeExclusions.contains(pkg)!=excluded;
    }
    private final Handler main=new Handler(Looper.getMainLooper());

    private boolean observingPolicy, warned;
    private final ContentObserver policyObserver=new ContentObserver(main){
        @Override public void onChange(boolean selfChange){refreshPolicy();}
    };

    private Notification protectionNotice(boolean blocked){
        Intent destination=new Intent(this,MainActivity.class);
        if(blocked){
            Intent settings=new Intent(Settings.ACTION_VPN_SETTINGS);
            if(settings.resolveActivity(getPackageManager())!=null) destination=settings;
        }
        PendingIntent open=PendingIntent.getActivity(this,blocked?1:0,destination,PendingIntent.FLAG_IMMUTABLE);
        String text=blocked?"Open AdShield’s VPN settings and turn off “Block connections without VPN”. Keep Always-on VPN on.":
                "Scam, malware and ad filtering";
        return new NotificationCompat.Builder(this,"dns").setSmallIcon(R.drawable.shield)
                .setContentTitle(blocked?"VPN settings may block internet access":"AdShield is active")
                .setContentText(text).setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true).build();
    }

    static void refreshPolicy(){
        AdBlockVpnService service=running.get();
        if(service==null || service.closed) return;
        boolean blocked=lockdownActive();
        if(service.warned==blocked) return;
        service.warned=blocked;
        service.getSystemService(NotificationManager.class).notify(11,service.protectionNotice(blocked));
        state.setValue(state.getValue());
    }

    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(closed || failed) return START_NOT_STICKY;
        if(intent!=null) systemStarted=!MANUAL_START.equals(intent.getAction());
        if(tun!=null || starting){
            refreshPolicy();
            return START_STICKY;
        }
        try {
            if(prepare(this)!=null) throw new SecurityException();
            if(Build.VERSION.SDK_INT>=26) getSystemService(NotificationManager.class)
                    .createNotificationChannel(new NotificationChannel("dns","DNS protection",NotificationManager.IMPORTANCE_LOW));
            running=new java.lang.ref.WeakReference<>(this);
            warned=lockdownActive();
            startForeground(11,protectionNotice(warned));
            if(Build.VERSION.SDK_INT>=29){
                // Treat the settings URI only as a change hint. The VPN API supplies the actual state.
                try {
                    getContentResolver().registerContentObserver(
                            Settings.Secure.getUriFor("always_on_vpn_lockdown"),false,policyObserver);
                    observingPolicy=true;
                } catch(SecurityException ignored){ /* Also refresh when AdShield resumes. */ }
            }
            repo=Repository.get(this);
            state.setValue("Starting");
            // Leave Android DNS in place until the initial rules are ready.
            starting=true;
            repo.io.execute(()->main.post(this::connect));
        } catch(Exception e){
            fail();
            return START_NOT_STICKY;
        }
        // A system restart can supply a null Intent. Recheck VPN consent every time.
        return START_STICKY;
    }
    private void connect(){
        if(closed || failed) return;
        try {
            if(prepare(this)!=null) throw new SecurityException();
            PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
            getSystemService(ConnectivityManager.class).registerNetworkCallback(new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(),changes);
            registered=true;
            Builder builder=new Builder().setSession("AdShield").setConfigureIntent(open).setBlocking(true)
                    .setMtu(4096).addAddress("10.112.0.1",32).addDnsServer("10.112.0.2")
                    .addRoute("10.112.0.2",32).allowFamily(OsConstants.AF_INET6);
            // Inherit the real network cost so Wi-Fi doesn't trigger mobile data limits.
            if(Build.VERSION.SDK_INT>=29) builder.setMetered(false);
            if(!lockdownActive()){
                for(String pkg:repo.prefs.getStringSet(EXCLUSIONS,Collections.emptySet())){
                    try {
                        builder.addDisallowedApplication(pkg);
                        activeExclusions.add(pkg);
                    }
                    catch(android.content.pm.PackageManager.NameNotFoundException ignored){
                        // The app may have been uninstalled since selection.
                    }
                }
            }
            tun=builder.establish();
            if(tun==null) throw new IOException();
            output=new FileOutputStream(tun.getFileDescriptor());
            FileInputStream input=new FileInputStream(tun.getFileDescriptor());
            new Thread(()->readPackets(input),"DNS reader").start();
        } catch(Exception e){fail();}
    }
    private void fail(){
        if(closed) return;
        failed=true;
        shutdown();
    }
    private void readPackets(FileInputStream input){
        main.post(()->{if(!closed) state.setValue("Protected");});
        byte[] buffer=new byte[4096];
        try {
            while(!closed){
                int length=input.read(buffer);
                if(length<0) break;
                try {
                    Packet p=new Packet(Arrays.copyOf(buffer,length));
                    if(p.tcp) tcp(p);
                    else submit(p,p.payload,null);
                } catch(IOException ignored){ /* Ignore unsupported packets. */ }
            }
        } catch(IOException ignored){}
        main.post(this::fail);
    }
    private synchronized void send(byte[] data){
        if(closed) return;
        try {output.write(data);} catch(IOException e){main.post(this::fail);}
    }
    private void submit(Packet p,byte[] data,Flow flow) throws IOException {
        Dns dns=new Dns(data);
        try {jobs.execute(()->respond(p,dns,flow,false));}
        catch(RejectedExecutionException e){respond(p,dns,flow,true);}
    }
    private void respond(Packet p,Dns dns,Flow flow,boolean overloaded){
        long start=SystemClock.elapsedRealtime();
        Store.Log row=new Store.Log();
        row.domain=dns.name;
        row.timestamp=System.currentTimeMillis();
        row.query_type=dns.type==1?"A":dns.type==28?"AAAA":String.valueOf(dns.type);
        DomainRules rules=repo.rules;
        Set<String> threats=repo.threats;
        Decision decision=rules.check(dns.name,threats);
        byte[] result;
        if(decision.blocked()){
            row.blocked=true;
            result=dns.error(3);
            row.outcome=decision.name();
        } else {
            try {
                if(overloaded) throw new IOException();
                boolean reddit=decision==Decision.REDDIT;
                DnsResponse response=dns.resolve(this,p.tcp,cache,reddit);
                // An update may have completed during the upstream exchange.
                DomainRules current=repo.rules;
                Set<String> latest=repo.threats;
                if(current!=rules || latest!=threats){
                    decision=current.check(dns.name,latest);
                    if(reddit && decision!=Decision.REDDIT && !decision.blocked())
                        throw new IOException("Resolver policy changed");
                }
                if(!decision.blocked()) decision=response.check(current,latest,decision);
                if(decision.blocked()){
                    row.blocked=true;
                    row.outcome=decision.name();
                    result=dns.error(3);
                } else {
                    result=response.data;
                    int code=result[3]&15;
                    row.outcome=code==0?"ALLOWED":code==3?"NOT_FOUND":"DNS_ERROR";
                }
            } catch(IOException | RuntimeException e){
                result=dns.error(2);
                row.outcome="DNS_ERROR";
            }
        }
        if(closed) return;
        row.response_time=SystemClock.elapsedRealtime()-start;
        if(!row.blocked) updateHealth("DNS_ERROR".equals(row.outcome));
        repo.record(row);
        if(flow==null) send(p.reply(result,0,0,0));
        else {
            byte[] framed=new byte[result.length+2];
            Dns.put(framed,0,result.length);
            System.arraycopy(result,0,framed,2,result.length);
            synchronized(flows){
                if(flows.get(p.port)!=flow) return;
                for(int i=0;i<framed.length;i+=512){
                    int end=Math.min(i+512,framed.length);
                    send(p.reply(Arrays.copyOfRange(framed,i,end),flow.server+i,flow.client,
                            end==framed.length?25:16));
                }
                flows.remove(p.port);
            }
        }
    }
    // Only wake the main thread when the displayed status actually changes.
    private synchronized void updateHealth(boolean failure){
        consecutiveFailures=failure?Math.min(3,consecutiveFailures+1):0;
        boolean error=consecutiveFailures==3;
        if(error==degraded) return;
        degraded=error;
        main.post(()->{
            if(!closed) state.setValue(error?"DNS error":"Protected");
        });
    }

    // A single length-prefixed DNS exchange per local TCP connection.
    static final class Flow {
        int server=ThreadLocalRandom.current().nextInt(),client;
        final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        boolean busy;
        long created=SystemClock.elapsedRealtime();
    }
    private final LruCache<Integer,Flow> flows=new LruCache<>(64);
    private void tcp(Packet p) throws IOException {
        synchronized(flows){
            if((p.flags&4)!=0){flows.remove(p.port);return;}
            if((p.flags&2)!=0){
                Flow f=new Flow();
                flows.put(p.port,f);
                f.client=p.seq+1;
                send(p.reply(new byte[0],f.server++,f.client,18));
                return;
            }
            Flow f=flows.get(p.port);
            if(f==null || f.busy || p.ack!=f.server || p.seq!=f.client ||
                    SystemClock.elapsedRealtime()-f.created>15000) return;
            if(p.payload.length==0 && (p.flags&1)==0) return;
            f.bytes.write(p.payload);
            f.client+=p.payload.length+(p.flags&1);
            send(p.reply(new byte[0],f.server,f.client,16));
            byte[] data=f.bytes.toByteArray();
            if(data.length>=2 && data.length>=Dns.word(data,0)+2){
                f.busy=true;
                submit(p,Arrays.copyOfRange(data,2,2+Dns.word(data,0)),f);
            }
        }
    }
    static void stopProtection(Context context){
        AdBlockVpnService service=running.get();
        if(service!=null) service.shutdown();
        else context.stopService(new Intent(context,AdBlockVpnService.class));
    }

    @Override public void onRevoke(){main.post(this::shutdown);}

    private void shutdown(){
        if(closed) return;
        // Android can keep the service bound while its tunnel is established.
        // Release the descriptor before waiting for onDestroy.
        release();
        stopSelf();
    }

    private void release(){
        if(closed) return;
        closed=true;
        if(running.get()==this) running.clear();
        if(observingPolicy) getContentResolver().unregisterContentObserver(policyObserver);
        if(registered) getSystemService(ConnectivityManager.class).unregisterNetworkCallback(changes);
        jobs.shutdownNow();
        if(tun!=null) try {tun.close();} catch(IOException ignored){}
        if(repo!=null) repo.io.execute(repo::flush);
        stopForeground(STOP_FOREGROUND_REMOVE);
        state.setValue(failed?"VPN unavailable":"Off");
    }
    @Override public void onDestroy(){
        release();
        super.onDestroy();
    }
}
