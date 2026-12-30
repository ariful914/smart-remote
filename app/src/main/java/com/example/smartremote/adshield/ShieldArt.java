package com.example.smartremote.adshield;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Scales the status illustration independently of the surrounding text. */
final class ShieldArt extends View {
    private final boolean on;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shield=new Path();

    ShieldArt(Context context,boolean on){
        super(context);
        this.on=on;
        shield.moveTo(60,18);
        shield.lineTo(94,31);
        shield.lineTo(94,56);
        shield.quadTo(94,86,60,102);
        shield.quadTo(26,86,26,56);
        shield.lineTo(26,31);
        shield.close();
    }

    @Override protected void onDraw(Canvas canvas){
        canvas.scale(getWidth()/120f,getHeight()/120f);
        int accent=on?0xff006959:0xff53647c;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on?0xffb5e9d9:0xffdae3f3);
        canvas.drawCircle(60,60,52,paint);
        paint.setColor(accent);
        canvas.drawPath(shield,paint);
        canvas.save();
        canvas.clipPath(shield);
        paint.setColor(0x25ffffff);
        canvas.drawRect(60,0,120,120,paint);
        canvas.restore();
        paint.setColor(0xffffffff);
        paint.setStrokeWidth(7);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if(on){
            canvas.drawLine(44,57,55,68,paint);
            canvas.drawLine(55,68,77,45,paint);
        }else{
            canvas.drawLine(53,48,53,66,paint);
            canvas.drawLine(67,48,67,66,paint);
        }
        paint.setColor(accent);
        canvas.drawCircle(12,82,3,paint);
        canvas.drawCircle(104,96,2,paint);
        paint.setStrokeWidth(3);
        canvas.drawLine(97,13,109,13,paint);
        canvas.drawLine(103,7,103,19,paint);
        canvas.drawLine(11,29,19,29,paint);
        canvas.drawLine(15,25,15,33,paint);
    }
}
