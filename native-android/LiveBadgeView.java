package com.v3x.zekify;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.LinearInterpolator;
/** Small reusable live indicator. Paints are retained; the animation only invalidates this view. */
public final class LiveBadgeView extends View {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final float density;
 private float phase=0f;
 private final ValueAnimator animator;
 public LiveBadgeView(Context context){super(context);density=getResources().getDisplayMetrics().density;paint.setColor(0xffff6a00);animator=ValueAnimator.ofFloat(0f,1f);animator.setDuration(1100L);animator.setRepeatCount(ValueAnimator.INFINITE);animator.setInterpolator(new LinearInterpolator());animator.addUpdateListener(a->{phase=(Float)a.getAnimatedValue();invalidate();});}
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();if(!animator.isStarted())animator.start();}
 @Override protected void onDetachedFromWindow(){animator.cancel();super.onDetachedFromWindow();}
 @Override protected void onDraw(Canvas c){super.onDraw(c);float r=3.5f*density,x=getWidth()/2f,y=getHeight()/2f;paint.setColor(0x55ff6a00);paint.setAlpha((int)(95*(1f-phase)));c.drawCircle(x,y,r+(7f*density*phase),paint);paint.setColor(0xffff6a00);paint.setAlpha(255);c.drawCircle(x,y,r,paint);}
}
