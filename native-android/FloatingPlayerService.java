package com.v3x.zekify;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.webkit.WebView;
import androidx.media3.ui.PlayerView;
import androidx.media3.common.Player;

public class FloatingPlayerService extends Service {
 private static volatile View pendingSurface;
 private static volatile Runnable closeAction;
 private static FloatingPlayerService instance;
 private WindowManager windowManager;
 private FrameLayout overlay;
 private WindowManager.LayoutParams params;
 private int startX,startY;
 private float touchX,touchY;
 private final Handler controlsHandler=new Handler(Looper.getMainLooper());
 private LinearLayout floatingControls;
 private ImageButton playPauseControl;
 private boolean controlsVisible=false;
 private boolean dragging=false;
 private float downRawX,downRawY;
 private static final int TOUCH_SLOP_DP=8;

 public static void show(Context context,View surface,Runnable onClose){
  pendingSurface=surface;closeAction=onClose;
  Intent intent=new Intent(context,FloatingPlayerService.class);
  if(Build.VERSION.SDK_INT>=26)context.startForegroundService(intent);else context.startService(intent);
 }
 public static boolean isShowing(){return pendingSurface!=null;}
 public static void hideForReturn(){FloatingPlayerService current=instance;if(current!=null){current.removeOverlay(false);current.stopSelf();}}
 @Override public void onCreate(){
  super.onCreate();instance=this;windowManager=(WindowManager)getSystemService(WINDOW_SERVICE);
  if(Build.VERSION.SDK_INT>=26){NotificationChannel channel=new NotificationChannel("zekify_floating_player","Zekify floating player",NotificationManager.IMPORTANCE_LOW);channel.setDescription("Keeps your match playing while you use other apps");((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);}
  Intent open=new Intent(this,MainActivity.class);open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  PendingIntent pi=PendingIntent.getActivity(this,9031,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification notification;
  if(Build.VERSION.SDK_INT>=26)notification=new Notification.Builder(this,"zekify_floating_player").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Zekify is playing").setContentText("Tap to return to your match").setContentIntent(pi).setOngoing(true).build();
  else notification=new Notification.Builder(this).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Zekify is playing").setContentText("Tap to return to your match").setContentIntent(pi).build();
  startForeground(9031,notification);
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){attachOverlay();return START_NOT_STICKY;}
 private int dp(float value){return (int)(value*getResources().getDisplayMetrics().density+.5f);}
 private GradientDrawable panel(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));d.setStroke(dp(1),0x28ffffff);return d;}
 private void attachOverlay(){
  if(windowManager==null||pendingSurface==null||overlay!=null)return;
  overlay=new FrameLayout(this);overlay.setBackground(panel(Color.BLACK,24));overlay.setClipToOutline(true);overlay.setElevation(dp(14));
  LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackground(panel(0xff0d0d0d,24));overlay.addView(shell,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(13),dp(5),dp(9),dp(5));bar.setBackground(panel(0xff181818,22));shell.addView(bar,new LinearLayout.LayoutParams(-1,dp(46)));
  LinearLayout titleGroup=new LinearLayout(this);titleGroup.setOrientation(LinearLayout.VERTICAL);titleGroup.setGravity(Gravity.CENTER_VERTICAL);bar.addView(titleGroup,new LinearLayout.LayoutParams(0,-1,1));
  TextView title=new TextView(this);title.setText("ZEKIFY");title.setTextColor(Color.WHITE);title.setTextSize(11);title.setLetterSpacing(.12f);title.setTypeface(null,1);titleGroup.addView(title);
  TextView subtitle=new TextView(this);subtitle.setText("NOW PLAYING");subtitle.setTextColor(Color.rgb(255,166,106));subtitle.setTextSize(8);subtitle.setLetterSpacing(.1f);subtitle.setTypeface(null,1);titleGroup.addView(subtitle);
  TextView close=new TextView(this);close.setText("×");close.setTextColor(Color.WHITE);close.setTextSize(21);close.setGravity(Gravity.CENTER);close.setBackground(panel(0xff303030,18));bar.addView(close,new LinearLayout.LayoutParams(dp(36),dp(36)));close.setOnClickListener(v->{removeOverlay(true);stopSelf();});
  bar.setOnTouchListener((v,event)->{switch(event.getAction()){case MotionEvent.ACTION_DOWN:touchX=event.getRawX();touchY=event.getRawY();startX=params.x;startY=params.y;return true;case MotionEvent.ACTION_MOVE:moveWindow(event.getRawX()-touchX,event.getRawY()-touchY);return true;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:return true;}return true;});
  View surface=pendingSurface;if(surface.getParent() instanceof ViewGroup)((ViewGroup)surface.getParent()).removeView(surface);
  FrameLayout videoHost=new FrameLayout(this);shell.addView(videoHost,new LinearLayout.LayoutParams(-1,0,1));
  videoHost.addView(surface,new FrameLayout.LayoutParams(-1,-1));
  View interactionLayer=new View(this);interactionLayer.setBackgroundColor(Color.TRANSPARENT);videoHost.addView(interactionLayer,new FrameLayout.LayoutParams(-1,-1));
  interactionLayer.setOnTouchListener((v,event)->{
   int action=event.getActionMasked();
   if(action==MotionEvent.ACTION_DOWN){downRawX=event.getRawX();downRawY=event.getRawY();touchX=downRawX;touchY=downRawY;startX=params==null?0:params.x;startY=params==null?0:params.y;dragging=false;forwardTouch(surface,event);return true;}
   if(action==MotionEvent.ACTION_MOVE){
    float dx=event.getRawX()-downRawX,dy=event.getRawY()-downRawY;
    if(!dragging&&Math.hypot(dx,dy)>dp(TOUCH_SLOP_DP)){dragging=true;MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);forwardTouch(surface,cancel);cancel.recycle();}
    if(dragging&&params!=null){android.util.DisplayMetrics dm=getResources().getDisplayMetrics();int maxX=Math.max(0,dm.widthPixels-params.width);int maxY=Math.max(0,dm.heightPixels-params.height);params.x=Math.max(0,Math.min(maxX,startX-(int)dx));params.y=Math.max(0,Math.min(maxY,startY+(int)dy));try{windowManager.updateViewLayout(overlay,params);}catch(Exception ignored){}}
    else forwardTouch(surface,event);
    return true;
   }
   if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){if(!dragging){forwardTouch(surface,event);showControls();}return true;}
   forwardTouch(surface,event);return true;
  });
  floatingControls=new LinearLayout(this);floatingControls.setGravity(Gravity.CENTER);floatingControls.setPadding(dp(10),dp(4),dp(10),dp(4));floatingControls.setBackground(panel(0xe6191919,18));floatingControls.setVisibility(View.GONE);
  playPauseControl=new ImageButton(this);playPauseControl.setBackgroundColor(Color.TRANSPARENT);playPauseControl.setImageResource(android.R.drawable.ic_media_pause);playPauseControl.setColorFilter(Color.WHITE);floatingControls.addView(playPauseControl,new LinearLayout.LayoutParams(dp(42),dp(40)));playPauseControl.setOnClickListener(v->toggleFloatingPlayback(surface));
  ImageButton full=new ImageButton(this);full.setBackgroundColor(Color.TRANSPARENT);full.setImageResource(android.R.drawable.ic_menu_view);full.setColorFilter(Color.WHITE);floatingControls.addView(full,new LinearLayout.LayoutParams(dp(42),dp(40)));full.setContentDescription("Return to Zekify");full.setOnClickListener(v->{removeOverlay(false);stopSelf();Intent i=new Intent(this,MainActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);startActivity(i);});
  ImageButton closeControl=new ImageButton(this);closeControl.setBackgroundColor(Color.TRANSPARENT);closeControl.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);closeControl.setColorFilter(Color.WHITE);floatingControls.addView(closeControl,new LinearLayout.LayoutParams(dp(42),dp(40)));closeControl.setContentDescription("Close floating player");closeControl.setOnClickListener(v->{removeOverlay(true);stopSelf();});
  FrameLayout.LayoutParams controlsParams=new FrameLayout.LayoutParams(-2,dp(48),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);controlsParams.bottomMargin=dp(8);videoHost.addView(floatingControls,controlsParams);
  
  int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
  params=new WindowManager.LayoutParams(dp(304),dp(210),type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  params.gravity=Gravity.TOP|Gravity.RIGHT;params.x=dp(12);params.y=dp(110);
  try{windowManager.addView(overlay,params);}catch(Exception error){overlay=null;stopSelf();}
 }
 private void forwardTouch(View surface,MotionEvent event){try{MotionEvent copy=MotionEvent.obtain(event);surface.dispatchTouchEvent(copy);copy.recycle();}catch(Exception ignored){}}
 private void moveWindow(float dx,float dy){if(params==null)return;android.util.DisplayMetrics dm=getResources().getDisplayMetrics();int maxX=Math.max(0,dm.widthPixels-params.width),maxY=Math.max(0,dm.heightPixels-params.height);params.x=Math.max(0,Math.min(maxX,startX-(int)dx));params.y=Math.max(0,Math.min(maxY,startY+(int)dy));try{windowManager.updateViewLayout(overlay,params);}catch(Exception ignored){}}
 private void showControls(){if(floatingControls==null)return;controlsVisible=true;floatingControls.setVisibility(View.VISIBLE);floatingControls.setAlpha(0f);floatingControls.animate().alpha(1f).setDuration(140L).start();updateFloatingPlayIcon();controlsHandler.removeCallbacks(hideControls);controlsHandler.postDelayed(hideControls,3500L);}
 private final Runnable hideControls=()->{if(floatingControls!=null){controlsVisible=false;floatingControls.animate().alpha(0f).setDuration(140L).withEndAction(()->{if(!controlsVisible&&floatingControls!=null)floatingControls.setVisibility(View.GONE);}).start();}};
 private void updateFloatingPlayIcon(){if(playPauseControl==null||pendingSurface==null)return;boolean playing=true;if(pendingSurface instanceof PlayerView){Player p=((PlayerView)pendingSurface).getPlayer();if(p!=null)playing=p.isPlaying();}playPauseControl.setImageResource(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play);}
 private void toggleFloatingPlayback(View surface){try{if(surface instanceof PlayerView){Player p=((PlayerView)surface).getPlayer();if(p!=null){if(p.isPlaying())p.pause();else p.play();}}else if(surface instanceof WebView){((WebView)surface).evaluateJavascript("(function(){var v=document.querySelector('video');if(v){if(v.paused)v.play();else v.pause();}})()",null);}updateFloatingPlayIcon();}catch(Exception ignored){}showControls();}
 private void removeOverlay(boolean stopPlayback){
  FrameLayout current=overlay;if(current==null)return;
  View surface=pendingSurface;
  if(surface!=null&&surface.getParent() instanceof ViewGroup)((ViewGroup)surface.getParent()).removeView(surface);
  try{windowManager.removeView(current);}catch(Exception ignored){}
  overlay=null;
  if(stopPlayback){Runnable callback=closeAction;closeAction=null;if(callback!=null)try{callback.run();}catch(Exception ignored){}}
 }
 @Override public void onDestroy(){controlsHandler.removeCallbacksAndMessages(null);removeOverlay(false);if(instance==this)instance=null;pendingSurface=null;closeAction=null;stopForeground(true);super.onDestroy();}
 @Override public android.os.IBinder onBind(Intent intent){return null;}
}
