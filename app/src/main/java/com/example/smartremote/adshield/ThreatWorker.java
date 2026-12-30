package com.example.smartremote.adshield;

import android.content.Context;
import android.util.AtomicFile;

import androidx.work.*;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public final class ThreatWorker extends Worker {
    public ThreatWorker(Context context,WorkerParameters params){super(context,params);}

    static void schedule(Context context,boolean now){
        WorkManager work=WorkManager.getInstance(context);
        Constraints wifi=new Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build();
        work.enqueueUniquePeriodicWork("threat-daily",ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(ThreatWorker.class,1,TimeUnit.DAYS)
                        .setConstraints(wifi).build());
        if(now){
            work.enqueueUniqueWork("threat-now",ExistingWorkPolicy.KEEP,
                    new OneTimeWorkRequest.Builder(ThreatWorker.class)
                            .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                            .build());
        }
    }

    @Override public Result doWork(){
        synchronized(ThreatWorker.class){
            Repository repo=Repository.get(getApplicationContext());
            try {
                repo.threatReady.await();
                long age=System.currentTimeMillis()-repo.threatFile.getBaseFile().lastModified();
                if(!repo.threats.isEmpty() && age>=0 && age<TimeUnit.HOURS.toMillis(8)){
                    repo.publishThreats(false);
                    return Result.success();
                }
                download(repo);
                return Result.success();
            }catch(InterruptedException e){
                Thread.currentThread().interrupt();
                return Result.retry();
            }catch(IOException | RuntimeException e){
                repo.publishThreats(true);
                return getRunAttemptCount()<3?Result.retry():Result.failure();
            }
        }
    }

    private void download(Repository repo) throws IOException {
        HttpURLConnection connection=(HttpURLConnection)new URL(ThreatList.URL).openConnection();
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(20000);
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        File temp=File.createTempFile("threats-", ".tmp",getApplicationContext().getCacheDir());
        try {
            if(connection.getResponseCode()!=200) throw new IOException("Feed unavailable");
            try(InputStream in=connection.getInputStream(); OutputStream out=new FileOutputStream(temp)){
                copy(in,out);
            }
            Set<String> checked;
            try(InputStream in=new FileInputStream(temp)){
                checked=ThreatList.parse(in);
            }
            AtomicFile file=repo.threatFile;
            FileOutputStream out=file.startWrite();
            try(InputStream in=new FileInputStream(temp)){
                copy(in,out);
            }catch(IOException | RuntimeException e){
                file.failWrite(out);
                throw e;
            }
            file.finishWrite(out);
            repo.threats=checked;
            repo.publishThreats(false);
        } finally {
            connection.disconnect();
            temp.delete();
        }
    }

    private void copy(InputStream in,OutputStream out) throws IOException {
        byte[] bytes=new byte[16384];
        int total=0,n;
        while((n=in.read(bytes))!=-1){
            total+=n;
            if(isStopped() || total>ThreatList.MAX_BYTES) throw new IOException("Canceled or too large");
            out.write(bytes,0,n);
        }
    }
}
