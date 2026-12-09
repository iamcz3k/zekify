package com.v3x.zekify;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.webkit.WebView;
import androidx.media3.ui.PlayerView;

public class FloatingPlayerService extends Service {
 private static volatile View pendingSurface;
 private static volatile Runnable closeAction;
 private static FloatingPlayerService instance;
 private WindowManager windowManager;
 private FrameLayout overlay;
 private WindowManager.LayoutParams params;
 private LinearLayout bar, controls;
 private int startX,startY;
 private float touchX,touchY;
 private boolean controlsVisible=true;
 private final Handler usageHandler=new Handler(Looper.getMainLooper());
 private final Runnable usageTicker=new Runnable(){public void run(){DataUsageTracker.sample(FloatingPlayerService.this);if(instance==FloatingPlayerService.this)usageHandler.postDelayed(this,10000L);}};

 public static void show(Context context,View surface,Runnable onClose){
  pendingSurface=surface;closeAction=onClose;
  Intent intent=new Intent(context,FloatingPlayerService.class);
  if(Build.VERSION.SDK_INT>=26)context.startForegroundService(intent);else context.startService(intent);
 }
 public static boolean isShowing(){return pendingSurface!=null;}
 public static void hideForReturn(){FloatingPlayerService current=instance;if(current!=null){current.removeOverlay(false);current.stopSelf();}}
 @Override public void onCreate(){
  super.onCreate();instance=this;windowManager=(WindowManager)getSystemService(WINDOW_SERVICE);usageHandler.post(usageTicker);
  if(Build.VERSION.SDK_INT>=26){NotificationChannel channel=new NotificationChannel("zekify_floating_player","Zekify TV floating player",NotificationManager.IMPORTANCE_LOW);channel.setDescription("Keeps your match playing while you use other apps");((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);}
  Intent open=new Intent(this,MainActivity.class);open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  PendingIntent pi=PendingIntent.getActivity(this,9031,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification notification;
  if(Build.VERSION.SDK_INT>=26)notification=new Notification.Builder(this,"zekify_floating_player").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Zekify TV is playing").setContentText("Tap to return to your match").setContentIntent(pi).setOngoing(true).build();
  else notification=new Notification.Builder(this).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Zekify TV is playing").setContentText("Tap to return to your match").setContentIntent(pi).setOngoing(true).build();
  startForeground(9031,notification);
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){attachOverlay();return START_NOT_STICKY;}
 private int dp(float value){return (int)(value*getResources().getDisplayMetrics().density+.5f);}
 private GradientDrawable panel(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));d.setStroke(dp(1),0x28ffffff);return d;}
 private TextView action(String title){TextView v=new TextView(this);v.setText(title);v.setTextColor(Color.WHITE);v.setTextSize(12);v.setTypeface(null,1);v.setGravity(Gravity.CENTER);v.setBackground(panel(0xff252525,14));v.setClickable(true);v.setFocusable(true);return v;}
 private void attachOverlay(){
  if(windowManager==null||pendingSurface==null||overlay!=null)return;
  overlay=new FrameLayout(this){
   private float downX,downY; private boolean dragged;
   @Override public boolean dispatchTouchEvent(MotionEvent event){
    if(event.getAction()==MotionEvent.ACTION_DOWN){downX=event.getRawX();downY=event.getRawY();touchX=downX;touchY=downY;startX=params==null?0:params.x;startY=params==null?0:params.y;dragged=false;}
    else if(event.getAction()==MotionEvent.ACTION_MOVE&&Math.hypot(event.getRawX()-downX,event.getRawY()-downY)>dp(8))dragged=true;
    boolean handled=super.dispatchTouchEvent(event);
    if(event.getAction()==MotionEvent.ACTION_UP&&!dragged)toggleControls();
    return handled;
   }
   @Override public boolean onInterceptTouchEvent(MotionEvent event){
    return event.getAction()==MotionEvent.ACTION_MOVE&&Math.hypot(event.getRawX()-downX,event.getRawY()-downY)>dp(8);
   }
   @Override public boolean onTouchEvent(MotionEvent event){
    if(event.getAction()==MotionEvent.ACTION_MOVE){params.x=clampX(startX+(int)(touchX-event.getRawX()));params.y=clampY(startY+(int)(event.getRawY()-touchY));try{windowManager.updateViewLayout(overlay,params);}catch(Exception ignored){}return true;}
    return true;
   }
  };
  overlay.setBackground(panel(Color.BLACK,24));overlay.setClipToOutline(true);overlay.setElevation(dp(14));
  LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackground(panel(0xff0d0d0d,24));overlay.addView(shell,new FrameLayout.LayoutParams(-1,-1));
  bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(13),dp(5),dp(9),dp(5));bar.setBackground(panel(0xff181818,22));shell.addView(bar,new LinearLayout.LayoutParams(-1,dp(42)));
  TextView title=new TextView(this);title.setText("ZEKIFY TV  ·  NOW PLAYING");title.setTextColor(Color.WHITE);title.setTextSize(10);title.setLetterSpacing(.08f);title.setTypeface(null,1);bar.addView(title,new LinearLayout.LayoutParams(0,-1,1));
  TextView close=action("×");bar.addView(close,new LinearLayout.LayoutParams(dp(34),dp(32)));close.setOnClickListener(v->{removeOverlay(true);stopSelf();});
  View surface=pendingSurface;if(surface.getParent() instanceof ViewGroup)((ViewGroup)surface.getParent()).removeView(surface);
  FrameLayout surfaceFrame=new FrameLayout(this);
  surfaceFrame.addView(surface,new FrameLayout.LayoutParams(-1,-1));
  TextView watermark=new TextView(this);watermark.setText("ZEKIFy");watermark.setTextColor(0x99FFFFFF);watermark.setTextSize(9f);watermark.setIncludeFontPadding(false);watermark.setTypeface(android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD));watermark.setShadowLayer(dp(2),0f,0f,0x99000000);watermark.setPadding(dp(1),dp(1),dp(1),dp(1));
  FrameLayout.LayoutParams watermarkParams=new FrameLayout.LayoutParams(-2,-2,Gravity.RIGHT|Gravity.BOTTOM);watermarkParams.rightMargin=dp(2);watermarkParams.bottomMargin=dp(2);
  if(surface instanceof androidx.media3.ui.PlayerView){((androidx.media3.ui.PlayerView)surface).getOverlayFrameLayout().addView(watermark,watermarkParams);}else{surfaceFrame.addView(watermark,watermarkParams);}
  shell.addView(surfaceFrame,new LinearLayout.LayoutParams(-1,0,1));
  controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER);controls.setPadding(dp(8),dp(6),dp(8),dp(6));controls.setBackground(panel(0xff181818,20));shell.addView(controls,new LinearLayout.LayoutParams(-1,dp(42)));
  TextView play=action("Play / Pause");controls.addView(play,new LinearLayout.LayoutParams(0,-1,1));play.setOnClickListener(v->togglePlayback(surface));
  TextView back=action("Return to Zekify TV");LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-1,1);bp.leftMargin=dp(7);controls.addView(back,bp);back.setOnClickListener(v->{Intent open=new Intent(this,MainActivity.class);open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);startActivity(open);});
  int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
  params=new WindowManager.LayoutParams(dp(304),dp(210),type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  params.gravity=Gravity.TOP|Gravity.RIGHT;params.x=dp(12);params.y=dp(110);
  try{windowManager.addView(overlay,params);}catch(Exception error){overlay=null;stopSelf();}
 }
 private int clampX(int x){android.util.DisplayMetrics m=new android.util.DisplayMetrics();windowManager.getDefaultDisplay().getMetrics(m);return Math.max(0,Math.min(Math.max(0,m.widthPixels-(overlay==null?0:overlay.getWidth())),x));}
 private int clampY(int y){android.util.DisplayMetrics m=new android.util.DisplayMetrics();windowManager.getDefaultDisplay().getMetrics(m);return Math.max(0,Math.min(Math.max(0,m.heightPixels-(overlay==null?0:overlay.getHeight())),y));}
 private void toggleControls(){if(controls==null||bar==null)return;controlsVisible=!controlsVisible;float alpha=controlsVisible?1f:0f;bar.animate().alpha(alpha).setDuration(150L).withEndAction(()->bar.setVisibility(controlsVisible?View.VISIBLE:View.GONE)).start();controls.animate().alpha(alpha).setDuration(150L).withEndAction(()->controls.setVisibility(controlsVisible?View.VISIBLE:View.GONE)).start();}
 private void togglePlayback(View surface){
  try{if(surface instanceof PlayerView){androidx.media3.common.Player player=((PlayerView)surface).getPlayer();if(player!=null){if(player.isPlaying())player.pause();else player.play();}}else if(surface instanceof WebView){((WebView)surface).evaluateJavascript("(function(){var v=document.querySelector('video');if(v){if(v.paused){var p=v.play();if(p&&p.catch)p.catch(function(){});}else v.pause();}})()",null);}}catch(Exception ignored){}
 }
 private void removeOverlay(boolean stopPlayback){
  FrameLayout current=overlay;if(current==null)return;
  View surface=pendingSurface;if(surface!=null&&surface.getParent() instanceof ViewGroup)((ViewGroup)surface.getParent()).removeView(surface);
  try{windowManager.removeView(current);}catch(Exception ignored){}
  overlay=null;bar=null;controls=null;
  if(stopPlayback){Runnable callback=closeAction;closeAction=null;if(callback!=null)try{callback.run();}catch(Exception ignored){}}
 }
 @Override public void onDestroy(){usageHandler.removeCallbacksAndMessages(null);removeOverlay(false);if(instance==this)instance=null;pendingSurface=null;closeAction=null;stopForeground(true);super.onDestroy();}
 @Override public android.os.IBinder onBind(Intent intent){return null;}
}
