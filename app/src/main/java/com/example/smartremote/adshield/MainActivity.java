package com.example.smartremote.adshield;

import android.content.Intent;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.*;
import com.example.smartremote.R;

import com.example.smartremote.databinding.ActivityMainBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.text.DateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding ui;
    private ShieldModel model;
    private Repository r;
    private ScreenRows rows;
    private RemovalWait removal;
    private final Runnable refreshWait=()->{
        if(model.page==7) render();
    };
    private boolean navigating;
    private static final int[][] PAGES={{0},{1,4,6},{2,3,5},{7}};
    private static final String[] LABELS={"Home","Requests","Blocked","Allowed","Statistics","Lists","Apps","Settings"};
    private final androidx.activity.OnBackPressedCallback back=new androidx.activity.OnBackPressedCallback(false){
        @Override public void handleOnBackPressed(){navigate(0);}
    };
    private boolean focusAppsWhenLoaded;
    private int renderedPage=-1;

    private void focusFirstTvRow(){
        focusTvRowAfterLayout(0,true);
    }

    private void focusTvRowAfterLayout(int position,boolean fromMenu){
        int page=model.page;
        ui.list.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View view,int l,int t,int right,int bottom,
                                                 int oldL,int oldT,int oldRight,int oldBottom){
                ui.list.removeOnLayoutChangeListener(this);
                if(model.page!=page || ui.tvMenu==null) return;
                if(fromMenu && !ui.tvMenu.findViewWithTag(page).hasFocus()) return;
                if(!fromMenu && ui.tvMenu.hasFocus()) return;
                RecyclerView.ViewHolder target=ui.list.findViewHolderForAdapterPosition(position);
                if(target!=null) target.itemView.requestFocus();
            }
        });
        ui.list.scrollToPosition(position);
        ui.list.requestLayout();
    }

    // TV focus search can jump out of the list when the next row is not attached yet.
    private void moveAppFocus(int direction){
        View focused=ui.list.getFocusedChild();
        int current=focused==null?RecyclerView.NO_POSITION:ui.list.getChildAdapterPosition(focused);
        int next=current==RecyclerView.NO_POSITION?0:current+direction;
        if(next<0 || next>=rows.getItemCount()) return;
        RecyclerView.ViewHolder target=ui.list.findViewHolderForAdapterPosition(next);
        if(target==null || !target.itemView.requestFocus()) focusTvRowAfterLayout(next,false);
    }

    private void setupTvMenu(){
        for(int[] group:PAGES) for(int page:group){
            TextView item=(TextView)getLayoutInflater().inflate(R.layout.tv_menu_item,ui.tvMenu,false);
            item.setText(LABELS[page]);
            item.setTag(page);
            item.setOnClickListener(v->{
                if(page!=6 || model.page!=6) navigate(page);
                focusAppsWhenLoaded=page==6 && model.apps.getValue()==null;
                if(!focusAppsWhenLoaded) focusFirstTvRow();
            });
            ui.tvMenu.addView(item);
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(ui.tvMenu!=null && event.getAction()==KeyEvent.ACTION_DOWN){
            if(model.page==6 && ui.list.hasFocus()){
                int key=event.getKeyCode();
                if(key==KeyEvent.KEYCODE_DPAD_DOWN || key==KeyEvent.KEYCODE_DPAD_UP){
                    moveAppFocus(key==KeyEvent.KEYCODE_DPAD_DOWN?1:-1);
                    return true;
                }
            }
            if(event.getKeyCode()==KeyEvent.KEYCODE_DPAD_LEFT && ui.list.hasFocus()){
                return ui.tvMenu.findViewWithTag(model.page).requestFocus();
            }
            if(event.getKeyCode()==KeyEvent.KEYCODE_DPAD_RIGHT && ui.tvMenu.hasFocus()){
                return ui.tvMenu.getFocusedChild().performClick();
            }
        }
        return super.dispatchKeyEvent(event);
    }
    private void navigate(int page){
        focusAppsWhenLoaded=false;
        if(ui.tvMenu!=null){
            for(int i=0;i<ui.tvMenu.getChildCount();i++){
                View item=ui.tvMenu.getChildAt(i);
                item.setActivated(Integer.valueOf(page).equals(item.getTag()));
            }
            ui.tvMenu.findViewWithTag(page).requestFocus();
            ui.title.setText(page==0?"Smart Remote · Protection":LABELS[page]);
            ui.title.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_logo,0,0,0);
            showPage(page);
            return;
        }
        navigating=true;
        model.page=page;
        int group=0;
        for(int i=0;i<PAGES.length;i++) for(int p:PAGES[i]) if(page==p) group=i;
        ui.nav.setSelectedItemId(group+1);
        ui.title.setText(new String[]{"Protection","Activity","Filters","Settings"}[group]);
        ui.title.setCompoundDrawablesRelativeWithIntrinsicBounds(group==0?R.drawable.ic_logo:0,0,0,0);
        ui.tabs.removeAllTabs();
        ui.tabs.setVisibility(PAGES[group].length>1?View.VISIBLE:View.GONE);
        for(int p:PAGES[group]) ui.tabs.addTab(ui.tabs.newTab().setTag(p).setText(LABELS[p]),page==p);
        navigating=false;
        showPage(page);
    }
    private void showPage(int page){
        model.page=page;
        back.setEnabled(page!=0);
        if(page==6 && (ui.tvMenu==null || model.apps.getValue()==null)) model.loadApps();
        render();
        ui.list.scrollToPosition(0);
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putInt("page",model.page);
        super.onSaveInstanceState(out);
    }
    private final ActivityResultLauncher<Intent> vpn=registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),result->{
                if(result.getResultCode()==RESULT_OK) startVpn();
                else new MaterialAlertDialogBuilder(this)
                        .setTitle("Protection is off")
                        .setMessage("Android did not grant VPN access, so AdShield cannot filter DNS yet. Allow the Android VPN request to enable protection.")
                        .setPositiveButton("Try again",(dialog,which)->consent())
                        .setNegativeButton("Not now",null)
                        .show();
            });
    private final ActivityResultLauncher<String> notifications=registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),ok->{
                if(!ok) toast("Notifications disabled. You can enable them in app settings.");
                consent();
            });
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void startVpn(){
        try {
            if(VpnService.prepare(this)==null){
                ContextCompat.startForegroundService(this,new Intent(this,AdBlockVpnService.class)
                        .setAction(AdBlockVpnService.MANUAL_START));
                ThreatWorker.schedule(this,false);
            }
            else toast("VPN access required");
        } catch(RuntimeException e){toast("Could not start VPN");}
    }
    private void consent(){
        try {
            Intent request=VpnService.prepare(this);
            if(request==null) startVpn(); else vpn.launch(request);
        } catch(RuntimeException e){toast("VPN unavailable on this profile");}
    }
    private static final String FAMILY="AdShield filters known phishing, malware, ad and explicit-content domains across apps using system DNS. "+
            "CleanBrowsing Family restricts Google, Bing and YouTube and may block entire mixed-content sites like Reddit, "+
            "plus proxy and VPN sites. It cannot check individual posts, videos or messages. "+
            "Allowed Reddit domains can show adult posts. Threat and family rules apply to DNS aliases too. Protection stops when the VPN is off.";
    private void familyInfo(){
        new MaterialAlertDialogBuilder(this).setTitle("What gets filtered")
                .setMessage(FAMILY+"\n\nFacebook sponsored posts and YouTube video ads can share domains with regular content and may still appear. Excluded apps receive no filtering. Apps with private DNS or direct IP connections can bypass these rules.")
                .setPositiveButton("Done",null).show();
    }
    private static final String PRIVACY="AdShield uses the VPN slot to filter system DNS and may replace another VPN. "+
            "Uncached queries that pass local rules go to CleanBrowsing Family over unencrypted DNS. Allowed Reddit domains use CleanBrowsing Adult instead. Other traffic stays outside the tunnel. "+
            "Encrypted DNS and direct IP connections may bypass filtering. Domain logs and counts stay on this device. "+
            "Daily threat updates contact jsDelivr on unmetered networks. Optional ad lists use GitHub. Usage access is optional and only for local app reports.";
    private void backgroundSettings(){
        new MaterialAlertDialogBuilder(this).setTitle("Keep protection running")
                .setMessage("Protection keeps running when you leave AdShield or swipe it from Recents. "+
                        "For automatic startup after reboot, open Android VPN settings, select the gear next to Smart Remote and enable Always-on VPN.\n\n"+
                        "Leave Block connections without VPN off. AdShield only routes DNS, so blocking other connections can interrupt internet access.\n\n"+
                        "To disconnect an always-on VPN, turn it off in Android VPN settings.")
                .setPositiveButton("VPN settings",(d,i)->open(new Intent(Settings.ACTION_VPN_SETTINGS)))
                .setNegativeButton("Close",null).show();
    }
    private boolean canEditExclusions(){
        String status=AdBlockVpnService.state.getValue();
        if("Off".equals(status)||"VPN unavailable".equals(status)) return true;
        if(ui.tvMenu!=null){
            if(!AdBlockVpnService.lockdownActive()) return true;
            toast("Android blocks excluded apps in VPN lockdown mode. Check VPN settings.");
            return false;
        }
        toast("Turn off protection first. For Always-on VPN, check Android VPN settings.");
        return false;
    }
    private void editExclusion(String pkg,boolean skip){
        if(!canEditExclusions()) return;
        boolean pending=AdBlockVpnService.pendingExclusion(pkg,!skip);
        String reconnect=AdBlockVpnService.managedByAndroid() ?
                "Reconnect the always-on VPN in Android settings to apply." :
                "Stop and start protection on Home to apply.";
        new MaterialAlertDialogBuilder(this)
                .setTitle(skip?"Restore VPN protection?":"Exclude from VPN?")
                .setMessage(pkg+"\n\n"+(pending?reconnect+"\n\n":"")+
                        (skip?"Use VPN filtering for this app.":
                        "This app and any apps sharing its UID will lose all AdShield filtering and logging. "+
                        "Some banks still detect an active VPN. Android may block excluded apps in lockdown mode."))
                .setNegativeButton("Cancel",null)
                .setPositiveButton(skip?"Restore":"Exclude",(dialog,which)->{
                    if(!canEditExclusions()) return;
                    String key=AdBlockVpnService.EXCLUSIONS;
                    Set<String> packages=new HashSet<>(r.prefs.getStringSet(key,Collections.emptySet()));
                    if(skip) packages.remove(pkg); else packages.add(pkg);
                    r.prefs.edit().putStringSet(key,packages).apply();
                    if(AdBlockVpnService.pendingExclusion(pkg,!skip))
                        toast("Saved. "+reconnect);
                    render();
                }).show();
    }
    private void toggle(boolean active){
        if(active && AdBlockVpnService.managedByAndroid()){backgroundSettings();return;}
        if(active){AdBlockVpnService.stopProtection(this);return;}
        new MaterialAlertDialogBuilder(this).setTitle("Enable protection?")
                .setMessage(FAMILY+"\n\n"+PRIVACY+"\n\nHistory retention: "+r.prefs.getInt("days",7)+" days. Notifications show VPN status.")
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,i)->{
                    String permission="android.permission.POST_NOTIFICATIONS";
                    if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(permission)!=0 &&
                            (!r.prefs.getBoolean("asked",false)||shouldShowRequestPermissionRationale(permission))){
                        r.prefs.edit().putBoolean("asked",true).apply();
                        notifications.launch(permission);
                    } else consent();
                }).show();
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        android.view.LayoutInflater inflater=getLayoutInflater();
        int mode=getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_TYPE_MASK;
        if(mode!=android.content.res.Configuration.UI_MODE_TYPE_TELEVISION &&
                getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)){
            // Use the same TV detection as the receiver on boxes with a generic UI mode.
            android.content.res.Configuration override=new android.content.res.Configuration();
            override.uiMode=android.content.res.Configuration.UI_MODE_TYPE_TELEVISION;
            android.view.ContextThemeWrapper themed=new android.view.ContextThemeWrapper(this,R.style.Theme_AdSheild);
            themed.applyOverrideConfiguration(override);
            inflater=inflater.cloneInContext(themed);
        }
        ui=ActivityMainBinding.inflate(inflater);
        setContentView(ui.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(ui.getRoot(),(v,insets)->{
            androidx.core.graphics.Insets pad=insets.getInsets(WindowInsetsCompat.Type.systemBars()|
                    WindowInsetsCompat.Type.displayCutout()|WindowInsetsCompat.Type.ime());
            v.setPadding(pad.left,pad.top,pad.right,pad.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        model=new ViewModelProvider(this).get(ShieldModel.class);
        r=model.repo;
        removal=new RemovalWait(this);
        rows=new ScreenRows(this,ui.tvMenu!=null);
        ui.list.setItemAnimator(null);
        ui.list.setLayoutManager(new LinearLayoutManager(this));
        ui.list.setAdapter(rows);
        getOnBackPressedDispatcher().addCallback(this,back);
        if(ui.tvMenu!=null) setupTvMenu(); else setupPhoneMenu();
        observe(model.days,0,4);
        observe(model.recent,1);
        observe(model.blocked,0);
        observe(model.white,3);
        observe(model.custom,2);
        model.apps.observe(this,apps->{
            if(model.page!=6) return;
            render();
            if(focusAppsWhenLoaded){
                focusAppsWhenLoaded=false;
                if(ui.tvMenu!=null) focusFirstTvRow();
            }
        });
        observe(r.count,5);
        observe(r.threatStatus,0,5);
        observe(AdBlockVpnService.state,0,6,7);
        navigate(saved==null?model.page:saved.getInt("page",0));
        if(saved==null && ui.tvMenu==null && getIntent().getBooleanExtra("calls",false))
            SpamProtection.show(this);
    }
    private void setupPhoneMenu(){
        int[] icons={R.drawable.ic_home,R.drawable.ic_activity,R.drawable.ic_filters,R.drawable.ic_settings};
        String[] names={"Home","Activity","Filters","Settings"};
        for(int i=0;i<icons.length;i++) ui.nav.getMenu().add(0,i+1,i,names[i]).setIcon(icons[i]);
        ui.nav.setSaveEnabled(false);
        ui.nav.setOnItemSelectedListener(item->{
            if(!navigating) navigate(PAGES[item.getItemId()-1][0]);
            return true;
        });
        ui.tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener(){
            public void onTabSelected(TabLayout.Tab tab){
                if(!navigating) showPage((Integer)tab.getTag());
            }
            public void onTabUnselected(TabLayout.Tab tab){}
            public void onTabReselected(TabLayout.Tab tab){}
        });
    }
    private void observe(LiveData<?> source,int... pages){
        source.observe(this,value->{for(int page:pages) if(model.page==page) render();});
    }
    @Override protected void onResume(){
        super.onResume();
        reconcileAlwaysOnVpn();
        AdBlockVpnService.refreshPolicy();
        if(model.page==0 || model.page==7) render();
        if(model.page==6) model.loadApps();
    }
    private void reconcileAlwaysOnVpn(){
        if(Build.VERSION.SDK_INT<24) return;
        final String configured;
        try {
            configured=Settings.Secure.getString(getContentResolver(),"always_on_vpn_app");
        } catch(SecurityException e) {
            // Android 12+ restricts this hidden setting to system apps.
            // Android itself starts Always-on VPN services, so skip reconciliation here.
            android.util.Log.d("AdShield","Always-on VPN setting is not readable",e);
            return;
        }
        if(!getPackageName().equals(configured) || VpnService.prepare(this)!=null) return;
        String current=AdBlockVpnService.state.getValue();
        if(!"Off".equals(current) && !"VPN unavailable".equals(current)) return;
        try {
            // Android owns this service when Always-on is enabled. Starting it again
            // after returning from Settings is safe and refreshes stale process state.
            ContextCompat.startForegroundService(this,new Intent(this,AdBlockVpnService.class));
        } catch(RuntimeException e) {
            android.util.Log.w("AdShield","Could not reconcile Always-on VPN",e);
        }
    }
    private <T> List<T> values(LiveData<List<T>> source){
        return source.getValue()==null?Collections.emptyList():source.getValue();
    }
    private void header(String title,String action,Runnable run){
        rows.header(title,action,run);
    }
    private void logs(List<Store.Log> logs){
        for(Store.Log l:logs) rows.add(l.domain+"\n"+("THREAT_BLOCK".equals(l.outcome)?"Threat blocked":"DNS_BLOCK".equals(l.outcome)?"Blocked by DNS":
                "FAMILY_BLOCK".equals(l.outcome)?"Blocked by family rules":l.blocked?"Blocked":"NOT_FOUND".equals(l.outcome)?"No address":"ALLOWED".equals(l.outcome)?"Allowed":"DNS error")+"  ·  "+l.query_type+"  ·  "+l.response_time+
                " ms  ·  "+DateFormat.getDateTimeInstance(3,2).format(new Date(l.timestamp)),null);
        if(logs.isEmpty()) rows.add(model.page==0?"No recent blocks\nBlocked domains will appear here.":"No requests yet\nCheck protection and history settings.",null);
    }
    private void render(){
        ui.list.removeCallbacks(refreshWait);
        int previousCount=rows.getItemCount();
        rows.clear();
        switch(model.page){
            case 0:
                String status=AdBlockVpnService.state.getValue();
                boolean active="DNS error".equals(status)||"Protected".equals(status)||"Starting".equals(status);
                if(active && AdBlockVpnService.lockdownActive()){
                    rows.hero("Internet restricted",true,true,
                            ()->open(new Intent(Settings.ACTION_VPN_SETTINGS)));
                } else {
                    rows.hero(status,active,active && AdBlockVpnService.managedByAndroid(),()->toggle(active));
                }
                long total=0,blocked=0,allowed=0,errors=0;
                for(Store.Day d:values(model.days)){
                    total+=d.total_requests;
                    blocked+=d.blocked_requests;
                    allowed+=d.allowed_requests;
                    errors+=d.errors;
                }
                if (r.prefs.getBoolean(Repository.BLOCK_YOUTUBE, false))
                    rows.add("YouTube blocking is enabled\nChange in Lists to allow playback", () -> navigate(5));
                rows.add("Check a suspicious link\nScan the domain on this device",this::checkLink);
                rows.section("All time","Statistics",()->navigate(4));
                rows.metrics(total,blocked,allowed,errors);
                if(total>blocked+allowed+errors) rows.add((total-blocked-allowed-errors)+" unresolved requests",null);
                rows.section("Recent blocks","View activity",()->navigate(1));
                logs(values(model.blocked));
                break;
            case 1:
                header("Latest 200 DNS requests",null,null);
                logs(values(model.recent));
                break;
            case 2: case 3:
                boolean white=model.page==3;
                header((white?"Reddit domains use the Adult Filter when listed. Other exceptions apply to ad and custom rules only.":"Custom blocks only. See Lists for other rules.")+
                        " Subdomains included. Select a rule to remove.", "Add domain",()->addRule(white));
                for(String name:values(white?model.white:model.custom))
                    rows.add(name,()->new MaterialAlertDialogBuilder(this).setTitle("Remove "+name+"?")
                            .setPositiveButton("Remove",(d,i)->r.change(name,white,true)).setNegativeButton("Cancel",null).show());
                if(rows.size()==1) rows.add(white?"No exceptions yet":"No custom blocks yet",null);
                break;
            case 4:
                header("Daily DNS requests · local time",null,null);
                for(Store.Day d:values(model.days)) rows.add(d.date+"   ·   "+d.total_requests+" total\n"+
                        d.blocked_requests+" blocked    "+d.allowed_requests+" allowed    "+d.errors+" errors"+
                        (d.total_requests>d.blocked_requests+d.allowed_requests+d.errors?"    "+(d.total_requests-d.blocked_requests-d.allowed_requests-d.errors)+" unresolved":""),null);
                if(rows.size()==1) rows.add("No statistics yet",null);
                break;
            case 5:
                boolean enabled=r.prefs.getBoolean("updates",true);
                header((r.count.getValue()==null?"Loading rules…":r.count.getValue()+" ad and custom rules"),enabled?"Disable updates and remove feed":"Enable weekly StevenBlack updates",()->{
                    r.prefs.edit().putBoolean("updates",!enabled).apply();
                    Maintenance.schedule(this);
                    if(enabled) r.io.execute(()->{r.q.dropFeed();r.reload();});
                    render();
                });
                rows.add("Scam and malware list\n"+r.threatStatus.getValue()+"\nManage threat updates",this::threatInfo);
                rows.add("DNS protection · CleanBrowsing\nIncluded whenever protection is on",this::familyInfo);
                long last=r.prefs.getLong("updated",0);
                rows.add("StevenBlack unified hosts · GitHub\nAds, trackers and malware. Updates run while idle on unmetered networks. "+
                        "Last import: "+(last==0?"none":new Date(last)),null);
                boolean blockVideos = r.prefs.getBoolean(Repository.BLOCK_YOUTUBE, false);
                rows.add("Block all YouTube playback · " + (blockVideos ? "On" : "Off") +
                        "\nAlso affects shared video hosts. Tap to change.", () -> {
                    r.prefs.edit().putBoolean(Repository.BLOCK_YOUTUBE, !blockVideos).apply();
                    r.io.execute(r::reload);
                    render();
                });
                if (blockVideos) for (String s : Repository.youtube) rows.add(s, null);
                rows.add("Built-in domains · override with the whitelist",null);
                for(String s:Repository.starter) rows.add(s,null);
                break;
            case 6:
                boolean tv=ui.tvMenu!=null;
                if(!tv){
                    header("Visible apps · past day estimates where available. UID traffic can be shared. No ad attribution.",
                            "Manage usage access",()->open(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
                    rows.add("Banking apps and VPN exclusions\nTurn protection off on Home, select an app below, then enable protection again.",null);
                }else{
                    ui.title.setText("Apps · OK to change VPN filtering");
                    if(model.apps.getValue()==null) rows.add("Loading apps…",null);
                    else if(model.apps.getValue().isEmpty()) rows.add("No visible apps found",null);
                }
                Set<String> excluded=r.prefs.getStringSet(AdBlockVpnService.EXCLUSIONS,Collections.emptySet());
                for(ShieldModel.AppRow app:values(model.apps)){
                    boolean skip=excluded.contains(app.pkg);
                    String statusText=skip?"Excluded from VPN · ":"";
                    if(tv){
                        statusText=skip?"Excluded · ":"Included · ";
                        if(AdBlockVpnService.pendingExclusion(app.pkg,skip))
                            statusText="Pending restart · "+statusText;
                    }
                    rows.add(statusText+app.text,()->editExclusion(app.pkg,skip));
                }
                if(tv) rows.add("Manage usage access\nOptional usage and shared UID traffic estimates",
                        ()->open(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
                break;
            default:
                header("Local history · "+r.prefs.getInt("days",7)+" days","Change retention",()->new MaterialAlertDialogBuilder(this)
                        .setItems(new String[]{"Off","1 day","7 days","30 days"},(d,i)->{
                            r.prefs.edit().putInt("days",new int[]{0,1,7,30}[i]).apply();
                            r.io.execute(r::prune);
                            render();
                        }).show());
                if(ui.tvMenu==null && !getPackageManager().hasSystemFeature("android.software.leanback"))
                    rows.add("Spam call protection\nManage blocked numbers and carrier verification",()->SpamProtection.show(this));
                rows.add("What gets filtered\nDNS protection and its limits",this::familyInfo);
                rows.add("Background protection\n"+(AdBlockVpnService.lockdownActive()?
                        "Internet restricted · Check VPN settings":AdBlockVpnService.managedByAndroid()?
                        "Always-on VPN is active":"Manage automatic startup after reboot"),this::backgroundSettings);
                removalRow();
                rows.add("Clear history and daily totals",()->new MaterialAlertDialogBuilder(this).setTitle("Delete all DNS history and totals?")
                        .setPositiveButton("Delete",(d,i)->r.io.execute(()->{r.flush();r.q.prune(Long.MAX_VALUE);r.q.reset();}))
                        .setNegativeButton("Cancel",null).show());
                rows.add("Notification and app settings",()->open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:"+getPackageName()))));
                rows.add("Privacy and data use",()->new MaterialAlertDialogBuilder(this).setTitle("Privacy and data use")
                        .setMessage(PRIVACY+" Daily totals remain until cleared.").setPositiveButton("Done",null).show());
        }
        // A full invalidation detaches the focused TV row and sends focus back to Home.
        if(ui.tvMenu!=null && model.page==6 && renderedPage==6){
            int count=rows.getItemCount();
            rows.notifyItemRangeChanged(0,Math.min(previousCount,count));
            if(count>previousCount) rows.notifyItemRangeInserted(previousCount,count-previousCount);
            if(count<previousCount) rows.notifyItemRangeRemoved(count,previousCount-count);
        }else{
            rows.notifyDataSetChanged();
        }
        renderedPage=model.page;
    }
    @Override protected void onPause(){
        ui.list.removeCallbacks(refreshWait);
        super.onPause();
    }

    private static final String LIMIT="This wait applies only inside AdShield. Android Settings and the launcher can still uninstall the app immediately. Clearing app data resets the timer. Nothing is removed automatically.";

    private void removalRow(){
        long left=removal.remaining();
        String description;
        if(left==RemovalWait.IDLE) description="Start a voluntary 24-hour wait. Android can still uninstall immediately.";
        else if(left==0) description="Wait complete · Select to review removal";
        else {
            long minutes=(left+59999)/60000;
            description=String.format(Locale.getDefault(),"%d h %02d min remaining · Select to cancel",minutes/60,minutes%60);
            ui.list.postDelayed(refreshWait,(left-1)%60000+1);
        }
        rows.add("Uninstall Smart Remote\n"+description,this::reviewRemoval);
    }

    private void reviewRemoval(){
        long left=removal.remaining();
        MaterialAlertDialogBuilder dialog=new MaterialAlertDialogBuilder(this)
                .setNegativeButton("Close",null);
        if(left==RemovalWait.IDLE){
            dialog.setTitle("Start a 24-hour wait?")
                    .setMessage("After 24 hours, return here to confirm removal. You can cancel the request at any time.\n\n"+LIMIT)
                    .setPositiveButton("Start wait",(d,i)->{removal.start();render();});
        }else{
            dialog.setNeutralButton("Cancel request",(d,i)->{removal.cancel();render();});
            if(left>0){
                dialog.setTitle("Removal pending")
                        .setMessage("Return after "+DateFormat.getDateTimeInstance().format(
                                new Date(System.currentTimeMillis()+left))+".\n\n"+LIMIT);
            }else{
                dialog.setTitle("Uninstall Smart Remote?")
                        .setMessage("The 24-hour wait has ended. Android will ask you to confirm. Uninstalling removes the remote, saved TVs, call blocking and DNS protection on this device.")
                        .setPositiveButton("Continue",(d,i)->{
                            if(removal.remaining()==0)
                                open(new Intent(Intent.ACTION_DELETE,Uri.fromParts("package",getPackageName(),null)));
                            else render();
                        });
            }
        }
        dialog.show();
    }

    private void open(Intent intent){
        try{startActivity(intent);}catch(RuntimeException e){toast("Settings unavailable");}
    }
    private void threatInfo(){
        new MaterialAlertDialogBuilder(this).setTitle("Scam and malware list")
                .setMessage(r.threatStatus.getValue()+"\n\nHaGeZi TIF Mini (GPL-3.0) lists known phishing, scam and malware domains. "+
                        "Protection uses these rules before exceptions. The list updates daily on unmetered networks. "+
                        "Update now uses your current connection and enables daily updates. Recent copies are reused for eight hours. "+
                        "Downloads contact jsDelivr without sending your links or DNS history.\n\nDNS cannot detect every scam, scan apps or tell if a device was hacked.")
                .setPositiveButton("Update now",(dialog,which)->{
                    ThreatWorker.schedule(this,true);
                    toast("Threat update scheduled");
                }).setNegativeButton("Close",null).show();
    }

    private void checkLink(){
        EditText field=new EditText(this);
        field.setHint("https://example.com");
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI|
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setSaveEnabled(false);
        if(Build.VERSION.SDK_INT>=26){
            field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            field.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        }
        new MaterialAlertDialogBuilder(this).setTitle("Check a link")
                .setMessage("Only the domain is checked. AdShield won’t open, upload or save the link.\n\n"+r.threatStatus.getValue())
                .setView(field).setNegativeButton("Cancel",null)
                .setNeutralButton("Threat list",(d,i)->threatInfo())
                .setPositiveButton("Check",(d,i)->{
                    String result=LinkCheck.inspect(field.getText().toString(),r.threats);
                    field.getText().clear();
                    new MaterialAlertDialogBuilder(this).setTitle("Domain check").setMessage(result)
                            .setPositiveButton("Done",null).show();
                }).show();
    }

    private void addRule(boolean white){
        EditText field=new EditText(this);
        field.setHint("example.com");
        field.setSingleLine();
        new MaterialAlertDialogBuilder(this).setTitle(white?"Allow domain":"Block domain").setView(field)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,i)->{
                    String name=Repository.normalize(field.getText().toString());
                    if(name==null) toast("Enter a domain without a URL or path");
                    else if(white && (FamilyFilter.mandatory(name)||ThreatList.matches(r.threats,name))) toast("Protection rules cannot be overridden");
                    else r.change(name,white,false);
                }).show();
    }
}
