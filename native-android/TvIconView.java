package com.v3x.zekify;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
/** Reusable orange outline TV glyph for IPTV category and channel fallbacks. */
public final class TvIconView extends View {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final Path path=new Path();
 public TvIconView(Context context){super(context);paint.setColor(0xffff6a00);paint.setStrokeWidth(2.1f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);setContentDescription("TV channel");}
 @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float side=Math.min(getWidth(),getHeight());if(side<=0)return;canvas.save();canvas.translate((getWidth()-side)/2f,(getHeight()-side)/2f);canvas.scale(side/28f,side/28f);paint.setStyle(Paint.Style.STROKE);canvas.drawRoundRect(4,9,24,22,3,3,paint);path.reset();path.moveTo(9,5);path.lineTo(14,9);path.lineTo(19,5);canvas.drawPath(path,paint);canvas.drawLine(11,25,17,25,paint);canvas.drawLine(14,22,14,25,paint);canvas.restore();}
}
