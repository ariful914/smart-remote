package com.example.smartremote.adshield;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import com.example.smartremote.R;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class ScreenRows extends RecyclerView.Adapter<ScreenRows.Holder> {
    private final int INK, MUTED, GREEN;
    private final Context context;
    private final List<Object> items=new ArrayList<>();

    private final boolean tv;
    ScreenRows(Context context,boolean tv){
        this.context=context;
        this.tv=tv;
        INK=context.getColor(R.color.shield_title);
        MUTED=context.getColor(R.color.shield_tab_text);
        GREEN=context.getColor(R.color.shield_accent);
    }
    private int dp(int value){return Math.round(value*context.getResources().getDisplayMetrics().density);}
    private GradientDrawable surface(int color,int radius){
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }
    private LinearLayout box(boolean horizontal){
        LinearLayout layout=new LinearLayout(context);
        layout.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }
    private TextView text(String label,int size,int color,boolean medium){
        TextView t=new TextView(context);
        t.setText(label);
        t.setTextSize(tv?Math.max(size,17):size);
        t.setTextColor(color);
        t.setTypeface(android.graphics.Typeface.create(medium?"sans-serif-medium":"sans-serif",android.graphics.Typeface.NORMAL));
        t.setLineSpacing(dp(2),1);
        return t;
    }
    private MaterialButton button(String label,Runnable run){
        MaterialButton b=new MaterialButton(context);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(v->run.run());
        b.setMinHeight(dp(48));
        if(tv) b.setTextSize(17);
        return b;
    }
    void clear(){items.clear();}
    int size(){return items.size();}
    void add(String label,Runnable click){items.add(new Entry(label,click));}
    void header(String label,String action,Runnable run){
        LinearLayout area=box(false);
        area.setPadding(dp(6),0,dp(6),dp(4));
        area.addView(text(label,15,MUTED,false));
        if(run!=null){
            MaterialButton b=button(action,run);
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2);
            params.topMargin=dp(10);
            area.addView(b,params);
            if(tv) area.setTag(b);
        }
        items.add(area);
    }
    void hero(String status,boolean active,boolean managed,Runnable toggle){
        boolean healthy="Protected".equals(status);
        boolean lockdown="Internet restricted".equals(status);
        boolean error=lockdown || "DNS error".equals(status)||"VPN unavailable".equals(status);
        LinearLayout area=box(true);
        area.setBackground(surface(error?context.getColor(R.color.shield_hero_error):healthy?context.getColor(R.color.shield_hero_on):context.getColor(R.color.shield_hero_off),28));
        area.setPadding(dp(20),dp(22),dp(14),dp(18));
        LinearLayout copy=box(false);
        copy.addView(text("Off".equals(status)?"Protection off":status,24,error?context.getColor(R.color.shield_error_text):INK,true));
        TextView message=text(lockdown?"Turn off “Block connections without VPN” for AdShield. Keep Always-on VPN enabled.":error?"Check your connection":healthy?"Scam and malware filtering":
                active?"Connecting…":"DNS filtering is off",14,MUTED,false);
        message.setPadding(0,dp(4),0,dp(12));
        copy.addView(message);
        MaterialButton b=button(managed?"VPN settings":active?"Stop protection":"Start protection",toggle);
        if(active){
            b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(context.getColor(R.color.shield_button_surface)));
            b.setTextColor(GREEN);
        }
        copy.addView(b,-2,-2);
        if(tv) area.setTag(b);
        area.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        int side=dp(context.getResources().getConfiguration().screenWidthDp<370?80:108);
        area.addView(new ShieldArt(context,healthy),side,side);
        items.add(area);
    }
    void section(String title,String link,Runnable run){
        LinearLayout line=box(true);
        line.setMinimumHeight(dp(52));
        line.setPadding(dp(4),dp(4),dp(4),0);
        line.addView(text(title,19,INK,true),new LinearLayout.LayoutParams(0,-2,1));
        TextView action=text(link,14,GREEN,true);
        action.setGravity(Gravity.CENTER);
        action.setMinHeight(dp(48));
        action.setPadding(dp(8),0,dp(4),0);
        action.setOnClickListener(v->run.run());
        line.addView(action);
        if(tv) line.setTag(action);
        items.add(line);
    }
    private LinearLayout metric(String label,String value,int icon,int bg,int tint){
        LinearLayout tile=box(false);
        tile.setBackground(surface(bg,22));
        tile.setPadding(dp(16),dp(14),dp(12),dp(16));
        TextView caption=text(label,14,tint,true);
        android.graphics.drawable.Drawable mark=java.util.Objects.requireNonNull(
                androidx.appcompat.content.res.AppCompatResources.getDrawable(context,icon)).mutate();
        mark.setTint(tint);
        mark.setBounds(0,0,dp(18),dp(18));
        caption.setCompoundDrawablesRelative(mark,null,null,null);
        caption.setCompoundDrawablePadding(dp(7));
        tile.addView(caption);
        TextView number=text(value,28,INK,true);
        number.setPadding(0,dp(7),0,0);
        number.setSingleLine();
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(number,12,28,1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        tile.addView(number,-1,dp(40));
        return tile;
    }
    private void metricRow(View... tiles){
        LinearLayout line=box(true);
        line.setBaselineAligned(false);
        for(View tile:tiles){
            if(line.getChildCount()>0) line.addView(new Space(context),dp(10),1);
            line.addView(tile,new LinearLayout.LayoutParams(0,-2,1));
        }
        items.add(line);
    }
    void metrics(long total,long denied,long allowed,long errors){
        Locale locale=Locale.getDefault();
        View requests=metric("Requests",String.format(locale,"%,d",total),R.drawable.ic_activity,context.getColor(R.color.shield_metric_requests),context.getColor(R.color.shield_metric_requests_text));
        View blocked=metric("Blocked",String.format(locale,"%,d",denied),R.drawable.ic_block,context.getColor(R.color.shield_metric_blocked),context.getColor(R.color.shield_metric_blocked_text));
        View passed=metric("Allowed",String.format(locale,"%,d",allowed),R.drawable.ic_check,context.getColor(R.color.shield_metric_allowed),context.getColor(R.color.shield_metric_allowed_text));
        View rate=metric("Block rate",String.format(locale,"%.1f%%",total==0?0:100.0*denied/total),R.drawable.ic_chart,context.getColor(R.color.shield_metric_rate),context.getColor(R.color.shield_metric_rate_text));
        if(tv && context.getResources().getConfiguration().screenWidthDp>=960){
            metricRow(requests,blocked,passed,rate);
        }else{
            metricRow(requests,blocked);
            metricRow(passed,rate);
        }
        if(errors>0) add(String.format(locale,"%,d DNS errors",errors),null);
    }

    private static final class Entry {
        final String label;
        final Runnable click;
        Entry(String label,Runnable click){this.label=label;this.click=click;}
    }
    static final class Holder extends RecyclerView.ViewHolder {
        Holder(View v){super(v);}
    }
    @Override public int getItemCount(){return items.size();}
    @Override public int getItemViewType(int pos){return items.get(pos) instanceof Entry?0:1;}
    @Override public @androidx.annotation.NonNull Holder onCreateViewHolder(@androidx.annotation.NonNull ViewGroup parent,int type){
        LinearLayout row=box(true);
        RecyclerView.LayoutParams params=new RecyclerView.LayoutParams(-1,-2);
        params.bottomMargin=dp(9);
        row.setLayoutParams(params);
        if(tv){
            // One focus stop per row, including long read-only lists.
            row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            row.setForeground(androidx.appcompat.content.res.AppCompatResources.getDrawable(context,R.drawable.tv_focus));
            row.setFocusable(true);
        }
        if(type==0){
            row.setPadding(dp(16),dp(15),dp(16),dp(15));
            row.setBackground(surface(context.getColor(R.color.shield_card),19));
            LinearLayout copy=box(false);
            copy.addView(text("",16,INK,true));
            TextView detail=text("",14,MUTED,false);
            detail.setPadding(0,dp(5),0,0);
            copy.addView(detail);
            row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
            row.addView(text("  ›",22,GREEN,false));
        }
        return new Holder(row);
    }
    @Override public void onBindViewHolder(@androidx.annotation.NonNull Holder h,int pos){
        LinearLayout row=(LinearLayout)h.itemView;
        if(tv && row.getParent() instanceof RecyclerView){
            int available=((RecyclerView)row.getParent()).getWidth();
            int inset=Math.max(0,(available-dp(960))/2);
            RecyclerView.LayoutParams rowParams=(RecyclerView.LayoutParams)row.getLayoutParams();
            if(rowParams.leftMargin!=inset || rowParams.rightMargin!=inset){
                rowParams.leftMargin=inset;
                rowParams.rightMargin=inset;
                row.setLayoutParams(rowParams);
            }
        }
        Object item=items.get(pos);
        if(item instanceof View){
            row.removeAllViews();
            View child=(View)item;
            if(child.getParent()!=null) ((ViewGroup)child.getParent()).removeView(child);
            if(tv){
                int width=row.getWidth()>0?Math.min(row.getWidth(),dp(960)):-1;
                LinearLayout.LayoutParams childParams=new LinearLayout.LayoutParams(width,-2);
                childParams.gravity=Gravity.CENTER_HORIZONTAL;
                row.addView(child,childParams);
            }else{
                row.addView(child,-1,-2);
            }
            if(tv){
                View action=(View)child.getTag();
                row.setOnClickListener(action==null?null:v->action.performClick());
                row.setClickable(action!=null);
            }
            return;
        }
        Entry entry=(Entry)item;
        String[] lines=entry.label.split("\n",2);
        LinearLayout copy=(LinearLayout)row.getChildAt(0);
        ((TextView)copy.getChildAt(0)).setText(lines[0]);
        TextView detail=(TextView)copy.getChildAt(1);
        detail.setVisibility(lines.length>1?View.VISIBLE:View.GONE);
        if(lines.length>1){
            detail.setText(lines[1]);
            detail.setTextColor(lines[1].startsWith("Blocked  ·")||lines[1].startsWith("Threat blocked")||lines[1].startsWith("Blocked by DNS")||lines[1].startsWith("DNS error")?
                    context.getColor(R.color.shield_error_text):lines[1].startsWith("Allowed")?GREEN:MUTED);
        }
        row.getChildAt(1).setVisibility(entry.click==null?View.GONE:View.VISIBLE);
        row.setOnClickListener(entry.click==null?null:v->entry.click.run());
        row.setClickable(entry.click!=null);
        row.setFocusable(tv || entry.click!=null);
    }
}
