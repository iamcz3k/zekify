package com.v3x.zekify;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.content.res.Configuration;
import android.util.Rational;
import android.net.ConnectivityManager;
import android.net.Network;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.util.LruCache;
import android.text.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.mediarouter.app.MediaRouteButton;
import com.google.android.gms.cast.MediaInfo;
import com.google.android.gms.cast.MediaMetadata;
import com.google.android.gms.cast.framework.CastButtonFactory;
import com.google.android.gms.cast.framework.CastContext;
import com.google.android.gms.cast.framework.CastSession;
import com.google.android.gms.cast.framework.SessionManagerListener;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;
import androidx.media3.exoplayer.hls.*;
import androidx.media3.ui.*;
import androidx.fragment.app.FragmentActivity;
import androidx.core.content.FileProvider;
import org.json.*;
import com.caverock.androidsvg.SVG;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends FragmentActivity {
 private static final String API="https://repo-seed-transplanter.lovable.app";
 private static final String UPDATES_API="https://zekify-updates-api.laczekstream.workers.dev";
 private final ExecutorService apiIo=Executors.newFixedThreadPool(2);
 private final ExecutorService dataUsageIo=Executors.newSingleThreadExecutor();
 private final Handler freezeWatchdogHandler=new Handler(Looper.getMainLooper());
 private final java.util.concurrent.atomic.AtomicLong freezeHeartbeat=new java.util.concurrent.atomic.AtomicLong(0L);
 private volatile boolean freezeWatchdogRunning=false;
 private Thread freezeWatchdogThread;
 private volatile long lastFreezeReportAt=0L;
 private final Handler inlineNetworkHandler=new Handler(Looper.getMainLooper());
 private final Runnable appDataUsageTicker=new Runnable(){public void run(){try{dataUsageIo.execute(()->DataUsageTracker.sample(MainActivity.this));}catch(java.util.concurrent.RejectedExecutionException ignored){}if(appForeground)inlineNetworkHandler.postDelayed(this,10000L);}};
 private ConnectivityManager connectivityManager;
 private volatile boolean internetReachable=false;
 private final java.util.concurrent.atomic.AtomicBoolean internetProbeInFlight=new java.util.concurrent.atomic.AtomicBoolean(false);
 private boolean appForeground=false;
 private Dialog offlineDialog;
 private final java.util.concurrent.ConcurrentHashMap<String,Long> lastKnownElapsed=new java.util.concurrent.ConcurrentHashMap<>(); private final java.util.concurrent.ConcurrentHashMap<String,Long> lastKnownElapsedAt=new java.util.concurrent.ConcurrentHashMap<>();
 private ConnectivityManager.NetworkCallback networkCallback;
 private final java.util.concurrent.atomic.AtomicBoolean matchesLoading=new java.util.concurrent.atomic.AtomicBoolean(false); private int backgroundSyncAttempts=0; private boolean startupSyncActive=false,startupMatchesReady=false,startupMatchesSucceeded=false,startupUpdateReady=false; private final Handler startupTimeoutHandler=new Handler(Looper.getMainLooper()); private Runnable startupTimeoutTask;
 private int logoTapCount=0; private long lastLogoTap=0;
 private int inlineLoadGeneration=0; private int inlineWebGeneration=0; private Runnable inlineWebTimeout;
 private int inlineRetryCount=0;
 private boolean inlinePlaybackRecoveryNeeded=false,inlineNetworkWasLost=false,miniUserPaused=false;
 private final ExecutorService imageIo=Executors.newFixedThreadPool(2);
 private final ExecutorService shareIo=Executors.newSingleThreadExecutor();
 private final LruCache<String,Bitmap> badgeCache=new LruCache<String,Bitmap>(8*1024*1024){@Override protected int sizeOf(String key,Bitmap value){return value==null?0:Math.max(1,value.getByteCount());}};
 private final LruCache<String,Bitmap> sportIconCache=new LruCache<>(24);
 private android.content.SharedPreferences appPrefs;
 private static final String REMINDER_IDS="scheduled_match_ids";
 private String pendingMatchId="";
 private final Set<String> badgeRequests=Collections.synchronizedSet(new HashSet<>());
 private final java.util.concurrent.ConcurrentHashMap<String,java.util.concurrent.CopyOnWriteArrayList<java.lang.ref.WeakReference<FrameLayout>>> badgeWaiters=new java.util.concurrent.ConcurrentHashMap<>();
 private final ArrayList<JSONObject> matches=new ArrayList<>();

 private LinearLayout root,content,leagueRow;
 private int systemBottomInset=0,systemTopInset=0;
 private FrameLayout motionHost;
 private ScrollView matchesScroll;
 private EditText search; private boolean homeSearchOpen=false;
 private String tab="live",league="All",query="",selectedSport="football";
 private TextView sportTitle; private LinearLayout sportRow; private TextView liveTabCount,upcomingTabCount; private int matchesGeneration=0; private String matchesError="";
 private JSONObject selected,detail; private boolean sourceChoicePending=false; private LinearLayout sourceList; private WebView matchPreview; private int selectedSourceIndex=0; private JSONArray selectedSources; private FrameLayout inlineFrame,inlineSurface; private PlayerView inlinePlayerView; private ExoPlayer inlinePlayer; private Player.Listener inlinePlayerListener; private DefaultTrackSelector inlineTrackSelector; private WebView inlineWebView; private TextView inlineStatus; private ProgressBar miniLoadingSpinner; private boolean miniStreamStarted=false; private LinearLayout inlineSources; private SeekBar miniSeek; private TextView miniTime; private NativeIcon miniPlayButton; private View miniDimOverlay; private LinearLayout miniTopControls,miniBottomControls; private ImageView miniMuteButton,miniLockButton; private FrameLayout miniUnlockControl; private TextView miniWatermark; private TextView miniCurrentTime,miniDurationTime; private boolean miniControlsVisible=false,miniUserSeeking=false; private final Handler miniControlsHandler=new Handler(Looper.getMainLooper()); private final Runnable hideMiniControlsTask=()->setMiniControlsVisible(false); private boolean miniMuted=false,miniLocked=false,miniDimmed=false,miniFill=true; private final Handler miniTimelineHandler=new Handler(Looper.getMainLooper()); private final Runnable miniTimelineTicker=new Runnable(){public void run(){updateMiniTimeline();if(inlinePlayer!=null&&miniSeek!=null)miniTimelineHandler.postDelayed(this,500L);}}; private boolean inlineLoading=false; private Dialog startupDialog; private boolean mainPipActive=false;
 private CastContext castContext; private CastSession castSession; private MediaRouteButton miniCastButton;
 private final SessionManagerListener<CastSession> castSessionListener=new SessionManagerListener<CastSession>(){
  @Override public void onSessionStarting(CastSession session){}
  @Override public void onSessionStarted(CastSession session,String sessionId){castSession=session;castCurrentInlineStream();}
  @Override public void onSessionStartFailed(CastSession session,int error){Toast.makeText(MainActivity.this,"Could not start casting.",Toast.LENGTH_SHORT).show();}
  @Override public void onSessionEnding(CastSession session){}
  @Override public void onSessionEnded(CastSession session,int error){castSession=null;}
  @Override public void onSessionResuming(CastSession session,String sessionId){}
  @Override public void onSessionResumed(CastSession session,boolean wasSuspended){castSession=session;castCurrentInlineStream();}
  @Override public void onSessionResumeFailed(CastSession session,int error){castSession=null;}
  @Override public void onSessionSuspended(CastSession session,int reason){}
 }; private Dialog updatesPromptDialog; private boolean updatesPromptQueued=false;
 private final int ORANGE=Color.rgb(251,122,72),BG=Color.rgb(9,14,23),PANEL=Color.rgb(14,23,38),MUTED=Color.rgb(130,146,168),TEXT_PRIMARY=Color.rgb(237,242,250),TEXT_SECONDARY=Color.rgb(178,192,210),CARD_TOP=Color.rgb(19,31,48),CARD_BOTTOM=Color.rgb(14,23,38),CARD_BORDER=Color.rgb(38,56,79),LIVE_RED=Color.rgb(229,61,74);
 private String destination="home",settingsReturnDestination="profile",detailTab="overview";
 private String matchReturnDestination="home";
 private View pendingMotionOrigin;
 private String pendingMotionKind="fade-through";
 private android.window.OnBackInvokedCallback predictiveBackCallback;
 @Override public void onCreate(Bundle b){
  androidx.core.splashscreen.SplashScreen splash=null;
  if(Build.VERSION.SDK_INT>=31){splash=androidx.core.splashscreen.SplashScreen.installSplashScreen(this);splash.setOnExitAnimationListener(provider->{View icon=provider.getView();icon.animate().alpha(0f).scaleX(1.16f).scaleY(1.16f).setDuration(220L).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).withEndAction(provider::remove).start();});}
  super.onCreate(b);
  androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
  ZekifyDndController.register(this);
  ZekifyDndController.recoverAfterProcessDeath(this);
  try{castContext=CastContext.getSharedInstance(this);castContext.getSessionManager().addSessionManagerListener(castSessionListener,CastSession.class);castSession=castContext.getSessionManager().getCurrentCastSession();}catch(Exception ignored){castContext=null;}
  if(Build.VERSION.SDK_INT>=33){predictiveBackCallback=this::handleBackNavigation;getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,predictiveBackCallback);}
  appPrefs=getSharedPreferences("zekify_cache",MODE_PRIVATE);prepareWhatsNewVersion();restoreCachedMatches(selectedSport);selectDefaultTabForMatches();if(!appPrefs.getBoolean("follows_removed_v381",false)){getSharedPreferences("zekify_favourites",MODE_PRIVATE).edit().clear().apply();appPrefs.edit().remove("followed_match_ids").putBoolean("follows_removed_v381",true).apply();}installCrashRecorder();startFreezeWatchdog();dataUsageIo.execute(this::recordPreviousAnrIfPresent);pendingMatchId=getIntent().getStringExtra("matchId")==null?"":getIntent().getStringExtra("matchId");configureTransparentSystemNavigation();createReminderChannel();LiveSourcePrefetch.schedule(this);home();applySettings();showStartupSplash();registerNetworkRecovery();verifyInternetAccess();
 }
 private void configureTransparentSystemNavigation(){
  Window window=getWindow();
  androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window,false);
  window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION|WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
  window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
  window.setStatusBarColor(Color.TRANSPARENT);
  window.setNavigationBarColor(Color.TRANSPARENT);
  if(Build.VERSION.SDK_INT>=29){window.setNavigationBarContrastEnforced(false);window.setStatusBarContrastEnforced(false);}
  if(Build.VERSION.SDK_INT>=28)window.setNavigationBarDividerColor(Color.TRANSPARENT);
  View decor=window.getDecorView();
  decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
  androidx.core.view.WindowInsetsControllerCompat controller=androidx.core.view.WindowCompat.getInsetsController(window,decor);
  if(controller!=null){controller.setAppearanceLightStatusBars(false);controller.setAppearanceLightNavigationBars(false);}
 }
 private void configureDialogEdgeToEdge(Window window){
  if(window==null)return;
  androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window,false);
  window.setStatusBarColor(Color.TRANSPARENT);window.setNavigationBarColor(Color.TRANSPARENT);
  if(Build.VERSION.SDK_INT>=29){window.setStatusBarContrastEnforced(false);window.setNavigationBarContrastEnforced(false);}
  View decor=window.getDecorView();
  decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
  androidx.core.view.WindowInsetsControllerCompat controller=androidx.core.view.WindowCompat.getInsetsController(window,decor);
  if(controller!=null){controller.setAppearanceLightStatusBars(false);controller.setAppearanceLightNavigationBars(false);}
 }
 private void applyStatusBarInset(View screen,int topDelta){if(screen==null||topDelta==0||!(screen instanceof ViewGroup))return;ViewGroup group=(ViewGroup)screen;if(group.getChildCount()==0)return;View header=group.getChildAt(0);header.setPadding(header.getPaddingLeft(),Math.max(0,header.getPaddingTop()+topDelta),header.getPaddingRight(),header.getPaddingBottom());}
 private void updateBottomNavigationInsets(View parent){
  if(parent==null)return;
  if("zekify-bottom-navigation".equals(parent.getTag())&&parent.getLayoutParams() instanceof FrameLayout.LayoutParams){
   FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)parent.getLayoutParams();
   int bottom=dp(8)+systemBottomInset;
   if(lp.bottomMargin!=bottom){lp.bottomMargin=bottom;parent.setLayoutParams(lp);}
  }
  if(parent instanceof ViewGroup){ViewGroup group=(ViewGroup)parent;for(int i=0;i<group.getChildCount();i++)updateBottomNavigationInsets(group.getChildAt(i));}
 }
 private void installCrashRecorder(){Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();Thread.setDefaultUncaughtExceptionHandler((thread,error)->{try{StringWriter trace=new StringWriter();error.printStackTrace(new PrintWriter(trace));recordBug("APP_CRASH",error,trace.toString());appPrefs.edit().putString("last_uncaught_error",trace.toString()).putLong("last_uncaught_error_at",System.currentTimeMillis()).apply();}catch(Exception ignored){}if(previous!=null)previous.uncaughtException(thread,error);else{android.os.Process.killProcess(android.os.Process.myPid());System.exit(10);}});}
 private void startFreezeWatchdog(){
  if(freezeWatchdogRunning)return;
  freezeWatchdogRunning=true;
  freezeWatchdogThread=new Thread(()->{
   while(freezeWatchdogRunning&&!Thread.currentThread().isInterrupted()){
    long heartbeat=freezeHeartbeat.get();
    freezeWatchdogHandler.post(()->freezeHeartbeat.incrementAndGet());
    try{Thread.sleep(5500L);}catch(InterruptedException stop){Thread.currentThread().interrupt();break;}
    if(!freezeWatchdogRunning)break;
    if(freezeHeartbeat.get()==heartbeat){
     long now=System.currentTimeMillis();
     if(now-lastFreezeReportAt>=30000L){
      lastFreezeReportAt=now;
      Thread mainThread=Looper.getMainLooper().getThread();
      StringBuilder trace=new StringBuilder("Main thread did not process a heartbeat for at least 5.5 seconds.\n");
      trace.append("Screen: ").append(destination).append("\n");
      for(StackTraceElement frame:mainThread.getStackTrace())trace.append(" at ").append(frame).append("\n");
      recordBug("APP_FREEZE",new RuntimeException("App UI thread unresponsive for at least 5.5 seconds"),trace.toString());
     }
    }
   }
  },"Zekify TV-FreezeWatchdog");
  freezeWatchdogThread.setDaemon(true);
  freezeWatchdogThread.start();
 }
 private void stopFreezeWatchdog(){
  freezeWatchdogRunning=false;
  if(freezeWatchdogThread!=null){freezeWatchdogThread.interrupt();freezeWatchdogThread=null;}
 }
 private void recordPreviousAnrIfPresent(){
  if(Build.VERSION.SDK_INT<30||appPrefs==null)return;
  try{
   android.app.ActivityManager manager=(android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);
   if(manager==null)return;
   java.util.List<android.app.ApplicationExitInfo> exits=manager.getHistoricalProcessExitReasons(getPackageName(),0,8);
   for(android.app.ApplicationExitInfo exit:exits){
    if(exit.getReason()!=android.app.ApplicationExitInfo.REASON_ANR)continue;
    long timestamp=exit.getTimestamp();
    if(timestamp<=appPrefs.getLong("last_historical_anr_at",0L))break;
    StringBuilder detail=new StringBuilder("Android recorded an application-not-responding exit.\nReason: ").append(exit.getDescription()).append("\nProcess: ").append(exit.getProcessName()).append("\nTimestamp: ").append(timestamp);
    if(Build.VERSION.SDK_INT>=30){
     try(java.io.InputStream trace=exit.getTraceInputStream()){
      if(trace!=null){ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int count;while((count=trace.read(buffer))!=-1){if(bytes.size()+count>65536)break;bytes.write(buffer,0,count);}String nativeTrace=bytes.toString("UTF-8");if(!nativeTrace.isEmpty())detail.append("\nANR trace:\n").append(nativeTrace);}
     }catch(Exception traceError){detail.append("\nANR trace unavailable: ").append(traceError.getClass().getSimpleName());}
    }
    recordBug("APP_ANR",new RuntimeException("Android reported that Zekify TV stopped responding"),detail.toString());
    appPrefs.edit().putLong("last_historical_anr_at",timestamp).apply();
    break;
   }
  }catch(Exception ignored){}
 }

 private boolean hasInternetConnection(){try{if(connectivityManager==null)connectivityManager=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);if(connectivityManager==null)return false;Network active=connectivityManager.getActiveNetwork();if(active==null)return false;android.net.NetworkCapabilities caps=connectivityManager.getNetworkCapabilities(active);return caps!=null&&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);}catch(Exception ignored){return false;}}
 private void verifyInternetAccess(){
  if(!hasInternetConnection()){internetReachable=false;showOfflineGate();return;}
  internetReachable=true;hideOfflineGate();
  if(matches.isEmpty()||setting("auto_refresh",true))load();
 }
 private void showOfflineGate(){
  if(isFinishing()||isDestroyed()||(offlineDialog!=null&&offlineDialog.isShowing()))return;
  if(startupDialog!=null&&startupDialog.isShowing()){startupDialog.dismiss();startupDialog=null;}
  offlineDialog=new Dialog(this);offlineDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  FrameLayout page=new FrameLayout(this);GradientDrawable offlineBackdrop=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff25202b,0xff111722,0xff080a0f});offlineBackdrop.setGradientType(GradientDrawable.RADIAL_GRADIENT);offlineBackdrop.setGradientCenter(.5f,.35f);offlineBackdrop.setGradientRadius(dp(620));page.setBackground(offlineBackdrop);View offlineGlow=new View(this);GradientDrawable offlineGlowDrawable=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0x35ff7a24,0x00ff7a24});offlineGlowDrawable.setGradientType(GradientDrawable.RADIAL_GRADIENT);offlineGlowDrawable.setGradientCenter(.5f,.5f);offlineGlowDrawable.setGradientRadius(dp(210));FrameLayout.LayoutParams glowP=new FrameLayout.LayoutParams(dp(360),dp(360),Gravity.TOP|Gravity.CENTER_HORIZONTAL);glowP.topMargin=dp(45);page.addView(offlineGlow,glowP);
  LinearLayout body=col();body.setGravity(Gravity.CENTER);pad(body,24,26,24,26);GradientDrawable offlinePanel=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xee202632,0xf20f131b});offlinePanel.setCornerRadius(dp(26));offlinePanel.setStroke(dp(1),0x33ffffff);body.setBackground(offlinePanel);
  FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);page.addView(body,bp);
  ImageView offlineArt=new ImageView(this);int offlineArtId=getResources().getIdentifier("zekify_illustration_offline","drawable",getPackageName());if(offlineArtId!=0)offlineArt.setImageResource(offlineArtId);else offlineArt.setImageDrawable(null);offlineArt.setScaleType(ImageView.ScaleType.FIT_CENTER);body.addView(offlineArt,new LinearLayout.LayoutParams(dp(144),dp(144)));android.animation.ObjectAnimator pulse=android.animation.ObjectAnimator.ofFloat(offlineArt,"scaleX",.97f,1.03f);android.animation.ObjectAnimator pulseY=android.animation.ObjectAnimator.ofFloat(offlineArt,"scaleY",.97f,1.03f);android.animation.AnimatorSet offlineMotion=new android.animation.AnimatorSet();offlineMotion.playTogether(pulse,pulseY);offlineMotion.setDuration(1700L);offlineMotion.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);pulseY.setRepeatCount(android.animation.ValueAnimator.INFINITE);pulseY.setRepeatMode(android.animation.ValueAnimator.REVERSE);offlineMotion.start();
  TextView brand=txt("ZEKIFY TV",20,Color.WHITE,true);brand.setLetterSpacing(.18f);brand.setGravity(Gravity.CENTER);LinearLayout.LayoutParams brandP=new LinearLayout.LayoutParams(-1,-2);brandP.topMargin=dp(17);body.addView(brand,brandP);
  TextView title=txt("You're offline",19,Color.WHITE,true);title.setGravity(Gravity.CENTER);LinearLayout.LayoutParams titleP=new LinearLayout.LayoutParams(-1,-2);titleP.topMargin=dp(34);body.addView(title,titleP);
  TextView note=txt("Connect to Wi-Fi or mobile data to continue. Zekify TV will unlock automatically once your connection is back.",12,MUTED,false);note.setGravity(Gravity.CENTER);LinearLayout.LayoutParams noteP=new LinearLayout.LayoutParams(-1,-2);noteP.topMargin=dp(9);body.addView(note,noteP);
  TextView refresh=txt("Refresh connection",13,Color.WHITE,true);refresh.setGravity(Gravity.CENTER);refresh.setBackground(solarEmber(14));LinearLayout.LayoutParams refreshP=new LinearLayout.LayoutParams(-1,dp(50));refreshP.topMargin=dp(26);body.addView(refresh,refreshP);refresh.setOnClickListener(v->{if(hasInternetConnection()){offlineDialog.dismiss();offlineDialog=null;internetReachable=true;showStartupSplash();load();}else Toast.makeText(this,"Still offline. Check your connection.",Toast.LENGTH_SHORT).show();});
  TextView wifi=txt("Open Wi-Fi settings",12,Color.WHITE,true);wifi.setGravity(Gravity.CENTER);GradientDrawable wifiSurface=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff242a36,0xff151a23});wifiSurface.setCornerRadius(dp(14));wifiSurface.setStroke(dp(1),0x26ffffff);wifi.setBackground(wifiSurface);LinearLayout.LayoutParams wifiP=new LinearLayout.LayoutParams(-1,dp(46));wifiP.topMargin=dp(9);body.addView(wifi,wifiP);wifi.setOnClickListener(v->{try{startActivity(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS));}catch(Exception e){startActivity(new Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS));}});
  TextView data=txt("Open mobile data settings",12,Color.WHITE,true);data.setGravity(Gravity.CENTER);data.setBackground(ripple(PANEL,14));LinearLayout.LayoutParams dataP=new LinearLayout.LayoutParams(-1,dp(46));dataP.topMargin=dp(8);body.addView(data,dataP);data.setOnClickListener(v->openMobileDataSettings());
  offlineDialog.setContentView(page);offlineDialog.setCancelable(false);offlineDialog.setOnDismissListener(dialog->offlineMotion.cancel());offlineDialog.show();Window w=offlineDialog.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(-1,-1);configureDialogEdgeToEdge(w);}
 }
 private void openMobileDataSettings(){String[] actions={"android.settings.DATA_USAGE_SETTINGS","android.settings.WIRELESS_SETTINGS","android.settings.SETTINGS"};for(String action:actions){try{Intent intent=new Intent(action);intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(intent);return;}catch(Exception ignored){}}Toast.makeText(this,"Open Android Settings to enable mobile data.",Toast.LENGTH_LONG).show();}
 private void hideOfflineGate(){if(offlineDialog!=null&&offlineDialog.isShowing()){offlineDialog.dismiss();offlineDialog=null;}}
 private void showStartupSplash(){
  if(startupTimeoutTask!=null)startupTimeoutHandler.removeCallbacks(startupTimeoutTask);
  if(startupDialog!=null&&startupDialog.isShowing())startupDialog.dismiss();
  startupSyncActive=true;startupMatchesReady=false;startupMatchesSucceeded=false;startupUpdateReady=false;
  startupDialog=new Dialog(this);startupDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);FrameLayout splash=new FrameLayout(this);GradientDrawable splashBackdrop=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff131722,BG,0xff090a0d});splashBackdrop.setGradientType(GradientDrawable.RADIAL_GRADIENT);splashBackdrop.setGradientCenter(.5f,.43f);splashBackdrop.setGradientRadius(dp(560));splash.setBackground(splashBackdrop);
  View logoGlow=new View(this);GradientDrawable glowDrawable=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0x29ff6a00,0x00ff6a00});glowDrawable.setGradientType(GradientDrawable.RADIAL_GRADIENT);glowDrawable.setGradientCenter(.5f,.5f);glowDrawable.setGradientRadius(dp(145));logoGlow.setBackground(glowDrawable);FrameLayout.LayoutParams glowParams=new FrameLayout.LayoutParams(dp(280),dp(280),Gravity.CENTER);glowParams.bottomMargin=dp(38);splash.addView(logoGlow,glowParams);LinearLayout center=col();center.setGravity(Gravity.CENTER);FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);splash.addView(center,cp);
  TextView versionLabel;try{String installedVersion=getPackageManager().getPackageInfo(getPackageName(),0).versionName;versionLabel=txt("v"+installedVersion,10,0xff515866,false);}catch(Exception ignored){versionLabel=txt("",10,0xff515866,false);}versionLabel.setGravity(Gravity.CENTER);FrameLayout.LayoutParams versionParams=new FrameLayout.LayoutParams(-1,dp(24),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);versionParams.bottomMargin=dp(22);splash.addView(versionLabel,versionParams);
  center.addView(new Ball(this,true,setting("reduce_motion",false)),new LinearLayout.LayoutParams(dp(78),dp(78)));TextView brand=txt("ZEKIFY TV",20,Color.WHITE,true);brand.setLetterSpacing(.18f);brand.setGravity(Gravity.CENTER);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);bp.topMargin=dp(18);center.addView(brand,bp);
  LinearLayout loadingDots=row();loadingDots.setGravity(Gravity.CENTER);LinearLayout.LayoutParams dotsP=new LinearLayout.LayoutParams(-2,-2);dotsP.topMargin=dp(26);center.addView(loadingDots,dotsP);for(int i=0;i<3;i++){View dot=new View(this);android.graphics.drawable.GradientDrawable dotBg=new android.graphics.drawable.GradientDrawable();dotBg.setColor(ORANGE);dotBg.setCornerRadius(dp(20));dot.setBackground(solarEmber(20));LinearLayout.LayoutParams dotP=new LinearLayout.LayoutParams(dp(7),dp(7));dotP.leftMargin=dp(4);dotP.rightMargin=dp(4);loadingDots.addView(dot,dotP);android.animation.ObjectAnimator alpha=android.animation.ObjectAnimator.ofFloat(dot,"alpha",0.35f,1f);android.animation.ObjectAnimator scale=android.animation.ObjectAnimator.ofFloat(dot,"scaleX",0.75f,1.25f);android.animation.ObjectAnimator scaleY=android.animation.ObjectAnimator.ofFloat(dot,"scaleY",0.75f,1.25f);for(android.animation.ObjectAnimator animator:new android.animation.ObjectAnimator[]{alpha,scale,scaleY}){animator.setDuration(620L);animator.setStartDelay(i*150L);animator.setRepeatCount(android.animation.ValueAnimator.INFINITE);animator.setRepeatMode(android.animation.ValueAnimator.REVERSE);animator.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());animator.start();}}
  startupDialog.setContentView(splash);startupDialog.setCancelable(false);startupDialog.show();Window w=startupDialog.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(-1,-1);configureDialogEdgeToEdge(w);}
  startupTimeoutTask=()->{if(!startupSyncActive)return;if(startupMatchesSucceeded){startupUpdateReady=true;maybeFinishStartupSync();return;}matchesGeneration++;matchesLoading.set(false);startupMatchesReady=true;startupMatchesSucceeded=false;startupUpdateReady=true;startupSyncActive=false;hideStartupSplash();internetReachable=false;showOfflineGate();};
  startupTimeoutHandler.postDelayed(startupTimeoutTask,120000L);
  checkForUpdates(false);
 }
 private void maybeFinishStartupSync(){if(!startupSyncActive||!startupMatchesReady||!startupUpdateReady)return;startupSyncActive=false;if(startupTimeoutTask!=null)startupTimeoutHandler.removeCallbacks(startupTimeoutTask);hideStartupSplash();if(!startupMatchesSucceeded){internetReachable=false;showOfflineGate();return;}openPendingMatchIfAvailable();queueWhatsNewDialog();}
 private void hideStartupSplash(){startupSyncActive=false;if(startupTimeoutTask!=null)startupTimeoutHandler.removeCallbacks(startupTimeoutTask);if(startupDialog!=null&&startupDialog.isShowing()){startupDialog.dismiss();startupDialog=null;}}

 private String installedVersionName(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){return "";}}
 private void prepareWhatsNewVersion(){
  String current=installedVersionName();if(current.isEmpty()||appPrefs==null)return;
  String previous=appPrefs.getString("app_last_opened_version","");
  if((!previous.isEmpty()&&!previous.equals(current))||(previous.isEmpty()&&!appPrefs.getAll().isEmpty()))appPrefs.edit().putString("whats_new_pending_version",current).apply();
  appPrefs.edit().putString("app_last_opened_version",current).apply();
 }
 private void queueWhatsNewDialog(){
  if(appPrefs==null)return;String pending=appPrefs.getString("whats_new_pending_version","");
  if(pending.isEmpty()||pending.equals(appPrefs.getString("whats_new_shown_version","")))return;
  new Handler(Looper.getMainLooper()).postDelayed(()->{if(!isFinishing()&&!isDestroyed()&&!startupSyncActive&&(offlineDialog==null||!offlineDialog.isShowing()))showWhatsNewDialog(pending);},650L);
 }
 private void showWhatsNewDialog(String version){
  if(appPrefs==null||version==null||version.isEmpty())return;
  Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout panel=col();panel.setBackground(sheetSurface(20));pad(panel,20,20,20,18);
  TextView eyebrow=txt("RELEASE NOTES",10,ORANGE,true);eyebrow.setLetterSpacing(.12f);panel.addView(eyebrow);
  TextView title=txt("What's new in "+version,21,Color.WHITE,true);LinearLayout.LayoutParams titleP=new LinearLayout.LayoutParams(-1,-2);titleP.topMargin=dp(5);panel.addView(title,titleP);
  TextView intro=txt("A summary of the changes in this release.",12,TEXT_SECONDARY,false);LinearLayout.LayoutParams introP=new LinearLayout.LayoutParams(-1,-2);introP.topMargin=dp(5);panel.addView(intro,introP);
  View divider=new View(this);divider.setBackgroundColor(0x28ffffff);LinearLayout.LayoutParams dividerP=new LinearLayout.LayoutParams(-1,dp(1));dividerP.topMargin=dp(16);dividerP.bottomMargin=dp(12);panel.addView(divider,dividerP);
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);LinearLayout changes=col();scroll.addView(changes);LinearLayout.LayoutParams scrollP=new LinearLayout.LayoutParams(-1,0,1);panel.addView(scroll,scrollP);
  addWhatsNewSection(changes,"ADDED");
  addWhatsNewBullet(changes,"New Zekify navy app branding, including the launcher icon and splash artwork.");
  addWhatsNewBullet(changes,"A version-specific release notes screen.");
  addWhatsNewSection(changes,"FIXED");
  addWhatsNewBullet(changes,"Resume controls can restart playback after a stream error.");
  addWhatsNewBullet(changes,"Mute state stays consistent when moving between the mini-player and fullscreen player.");
  addWhatsNewSection(changes,"IMPROVED");
  addWhatsNewBullet(changes,"Streams automatically retry when a validated internet connection returns, without switching sources.");
  addWhatsNewBullet(changes,"Startup waits for fresh match data and checks for app updates before opening Home.");
  addWhatsNewBullet(changes,"Screen transitions and edge-to-edge system-bar handling.");
  addWhatsNewBullet(changes,"Match cards use clearer spacing and more readable team details.");
  TextView done=txt("✓  Got it",13,Color.WHITE,true);done.setGravity(Gravity.CENTER);done.setBackground(solarEmber(14));LinearLayout.LayoutParams doneP=new LinearLayout.LayoutParams(-1,dp(48));doneP.topMargin=dp(16);panel.addView(done,doneP);
  Runnable dismiss=()->{appPrefs.edit().putString("whats_new_shown_version",version).remove("whats_new_pending_version").apply();dialog.dismiss();};
  done.setOnClickListener(v->dismiss.run());dialog.setCancelable(true);dialog.setCanceledOnTouchOutside(false);dialog.setOnDismissListener(d->appPrefs.edit().putString("whats_new_shown_version",version).remove("whats_new_pending_version").apply());
  dialogWindow(dialog,panel,.92f,.86f);
 }
 private void addWhatsNewSection(LinearLayout parent,String heading){
  TextView label=txt(heading,10,ORANGE,true);label.setLetterSpacing(.12f);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(heading.equals("ADDED")?2:16);lp.bottomMargin=dp(5);parent.addView(label,lp);
 }
 private void addWhatsNewBullet(LinearLayout parent,String description){
  TextView item=txt("•  "+description,12,TEXT_SECONDARY,false);item.setLineSpacing(dp(3),1f);item.setGravity(Gravity.TOP|Gravity.LEFT);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(7);parent.addView(item,lp);
 }
 private void queueUpdatesPrompt(){
  if(updatesPromptQueued||appPrefs==null||appPrefs.getBoolean("updates_prompt_seen",false)||!appPrefs.getString("updates_email","").isEmpty())return;
  updatesPromptQueued=true;
  new Handler(Looper.getMainLooper()).postDelayed(()->{if(!isFinishing()&&!isDestroyed())showUpdatesPrompt();},4200L);
 }
 private JSONObject requestUpdatesApi(String path,JSONObject body)throws Exception{
  HttpURLConnection connection=null;
  try{
   URL url=new URL(UPDATES_API+path);connection=(HttpURLConnection)url.openConnection();
   connection.setConnectTimeout(10000);connection.setReadTimeout(10000);connection.setUseCaches(false);
   if(body!=null){connection.setRequestMethod("POST");connection.setDoOutput(true);connection.setRequestProperty("Content-Type","application/json; charset=utf-8");byte[] bytes=body.toString().getBytes("UTF-8");connection.setFixedLengthStreamingMode(bytes.length);try(OutputStream output=connection.getOutputStream()){output.write(bytes);}}
   else connection.setRequestMethod("GET");
   int status=connection.getResponseCode();InputStream stream=status>=200&&status<300?connection.getInputStream():connection.getErrorStream();
   ByteArrayOutputStream output=new ByteArrayOutputStream();if(stream!=null){try(InputStream input=stream){byte[] buffer=new byte[4096];int count;while((count=input.read(buffer))!=-1)output.write(buffer,0,count);}}
   JSONObject result=new JSONObject(output.toString("UTF-8"));
   if(status<200||status>=300||!result.optBoolean("success",false))throw new IOException(result.optString("message","Email service is temporarily unavailable."));
   return result;
  }finally{if(connection!=null)connection.disconnect();}
 }
 private void showUpdatesPrompt(){
  if(isFinishing()||isDestroyed()||appPrefs.getBoolean("updates_prompt_seen",false)||!appPrefs.getString("updates_email","").isEmpty())return;
  if(updatesPromptDialog!=null&&updatesPromptDialog.isShowing())return;
  Dialog d=new Dialog(this);updatesPromptDialog=d;d.setOnCancelListener(cancelled->appPrefs.edit().putBoolean("updates_prompt_seen",true).apply());
  LinearLayout panel=col();panel.setBackground(shape(0xff101010,22));pad(panel,20,20,20,18);
  LinearLayout head=row();head.addView(new Ball(this),new LinearLayout.LayoutParams(dp(34),dp(34)));LinearLayout words=col();LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,-2,1);wp.leftMargin=dp(10);head.addView(words,wp);words.addView(txt("ZEKIFY TV UPDATES",10,Color.WHITE,true));words.addView(txt("Stay in the loop.",21,Color.WHITE,true));NativeIcon close=new NativeIcon(this,"close",MUTED);head.addView(close,new LinearLayout.LayoutParams(dp(34),dp(34)));close.setOnClickListener(v->{appPrefs.edit().putBoolean("updates_prompt_seen",true).apply();d.dismiss();});panel.addView(head);
  TextView intro=txt("Get app releases, changelogs and important service announcements straight to your inbox.",11,MUTED,false);LinearLayout.LayoutParams introP=new LinearLayout.LayoutParams(-1,-2);introP.topMargin=dp(12);panel.addView(intro,introP);
  TextView label=txt("EMAIL ADDRESS",10,Color.WHITE,true);LinearLayout.LayoutParams labelP=new LinearLayout.LayoutParams(-1,-2);labelP.topMargin=dp(18);labelP.bottomMargin=dp(7);panel.addView(label,labelP);
  EditText email=new EditText(this);email.setSingleLine(true);email.setTextSize(13);email.setTextColor(Color.WHITE);email.setHintTextColor(MUTED);email.setHint("you@example.com");email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);email.setBackground(shape(PANEL,12));pad(email,13,0,13,0);panel.addView(email,new LinearLayout.LayoutParams(-1,dp(48)));
  TextView privacy=txt("Only Zekify TV updates and service notices. No marketing spam. Unsubscribe anytime.",9,MUTED,false);LinearLayout.LayoutParams privacyP=new LinearLayout.LayoutParams(-1,-2);privacyP.topMargin=dp(10);panel.addView(privacy,privacyP);
  TextView status=txt("",10,0xffff8f86,false);LinearLayout.LayoutParams statusP=new LinearLayout.LayoutParams(-1,-2);statusP.topMargin=dp(8);panel.addView(status,statusP);
  Button subscribe=btn("Done · Subscribe",true);LinearLayout.LayoutParams subscribeP=new LinearLayout.LayoutParams(-1,dp(46));subscribeP.topMargin=dp(16);panel.addView(subscribe,subscribeP);subscribe.setOnClickListener(v->submitUpdatesSubscription(email,d,status));
  Button later=btn("Maybe later",false);LinearLayout.LayoutParams laterP=new LinearLayout.LayoutParams(-1,dp(42));laterP.topMargin=dp(8);panel.addView(later,laterP);later.setOnClickListener(v->{appPrefs.edit().putBoolean("updates_prompt_seen",true).apply();d.dismiss();});
  dialogWindow(d,panel,.92f,.68f);
 }
 private void submitUpdatesSubscription(EditText input,Dialog dialog,TextView status){
  String email=input.getText().toString().trim().toLowerCase(Locale.ROOT);
  if(!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()){status.setTextColor(0xffff8f86);status.setText("Enter a valid email address.");return;}
  String oldEmail=appPrefs.getString("updates_email","");status.setTextColor(MUTED);status.setText("Subscribing…");
  JSONObject body=new JSONObject();try{body.put("email",email);body.put("oldEmail",oldEmail.equals(email)?"":oldEmail);body.put("consent",true);}catch(JSONException ignored){}
  apiIo.execute(()->{try{requestUpdatesApi("/subscribe",body);runOnUiThread(()->{appPrefs.edit().putString("updates_email",email).putBoolean("updates_prompt_seen",true).apply();status.setTextColor(0xff9be1b0);status.setText("You're subscribed to Zekify TV updates.");if(dialog!=null&&dialog.isShowing())dialog.dismiss();Toast.makeText(this,"You're subscribed to Zekify TV updates.",Toast.LENGTH_LONG).show();});}catch(Exception error){runOnUiThread(()->{if(status!=null){status.setTextColor(0xffff8f86);status.setText(error.getMessage()==null?"Subscription failed. Try again.":error.getMessage());}});}});
 }
 private void checkUpdatesStatus(String email,TextView status){
  if(email==null||email.isEmpty()){status.setText("Not subscribed yet.");return;}
  status.setText("Checking subscription…");
  apiIo.execute(()->{try{JSONObject result=requestUpdatesApi("/status?email="+java.net.URLEncoder.encode(email,"UTF-8"),null);boolean active=result.optBoolean("subscribed",false);runOnUiThread(()->{if(status!=null)status.setText(active?"Subscribed · "+email:"Not subscribed · "+email);});}catch(Exception error){runOnUiThread(()->{if(status!=null)status.setText("Could not check subscription status. Open again when connected.");});}});
 }
 private void unsubscribeUpdates(String email,Dialog dialog,TextView status){
  if(email==null||email.isEmpty())return;status.setText("Unsubscribing…");JSONObject body=new JSONObject();try{body.put("email",email);}catch(JSONException ignored){}
  apiIo.execute(()->{try{requestUpdatesApi("/unsubscribe",body);runOnUiThread(()->{appPrefs.edit().remove("updates_email").apply();if(status!=null)status.setText("You are unsubscribed from Zekify TV updates.");Toast.makeText(this,"Unsubscribed from Zekify TV updates.",Toast.LENGTH_LONG).show();if(dialog!=null&&dialog.isShowing())dialog.dismiss();});}catch(Exception error){runOnUiThread(()->{if(status!=null)status.setText(error.getMessage()==null?"Could not unsubscribe. Try again.":error.getMessage());});}});
 }
 private void showUpdatesProfile(){
  Dialog d=new Dialog(this);String saved=appPrefs.getString("updates_email","");LinearLayout panel=col();panel.setBackground(shape(0xff101010,22));pad(panel,20,18,20,18);
  LinearLayout head=row();head.addView(txt("UPDATES & ANNOUNCEMENTS",14,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));NativeIcon close=new NativeIcon(this,"close",MUTED);head.addView(close,new LinearLayout.LayoutParams(dp(34),dp(34)));close.setOnClickListener(v->d.dismiss());panel.addView(head);
  TextView intro=txt("Manage the email address used for Zekify TV releases, changelogs and important service notices.",10,MUTED,false);LinearLayout.LayoutParams introP=new LinearLayout.LayoutParams(-1,-2);introP.topMargin=dp(7);panel.addView(intro,introP);
  TextView status=txt(saved.isEmpty()?"Not subscribed yet.":"Checking subscription…",10,Color.WHITE,true);LinearLayout.LayoutParams statusP=new LinearLayout.LayoutParams(-1,-2);statusP.topMargin=dp(14);panel.addView(status,statusP);
  TextView label=txt("EMAIL ADDRESS",10,Color.WHITE,true);LinearLayout.LayoutParams labelP=new LinearLayout.LayoutParams(-1,-2);labelP.topMargin=dp(16);labelP.bottomMargin=dp(7);panel.addView(label,labelP);
  EditText email=new EditText(this);email.setSingleLine(true);email.setTextSize(13);email.setTextColor(Color.WHITE);email.setHintTextColor(MUTED);email.setHint("you@example.com");email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);email.setBackground(shape(PANEL,12));pad(email,13,0,13,0);email.setText(saved);panel.addView(email,new LinearLayout.LayoutParams(-1,dp(48)));
  Button save=btn(saved.isEmpty()?"Subscribe to updates":"Save email & subscription",true);LinearLayout.LayoutParams saveP=new LinearLayout.LayoutParams(-1,dp(46));saveP.topMargin=dp(14);panel.addView(save,saveP);save.setOnClickListener(v->submitUpdatesSubscription(email,d,status));
  if(!saved.isEmpty()){Button unsubscribe=btn("Unsubscribe",false);LinearLayout.LayoutParams unP=new LinearLayout.LayoutParams(-1,dp(42));unP.topMargin=dp(8);panel.addView(unsubscribe,unP);unsubscribe.setOnClickListener(v->unsubscribeUpdates(saved,d,status));}
  TextView privacy=txt("Your email is used only for Zekify TV updates. You can unsubscribe here at any time.",9,MUTED,false);LinearLayout.LayoutParams privacyP=new LinearLayout.LayoutParams(-1,-2);privacyP.topMargin=dp(12);panel.addView(privacy,privacyP);
  dialogWindow(d,panel,.92f,.72f);checkUpdatesStatus(saved,status);
 }

 private GradientDrawable shape(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(Math.max(r,14)));d.setStroke(dp(1),Color.argb(c==Color.TRANSPARENT?12:28,255,255,255));return d;}
 private Drawable ripple(int c,int r){return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x26ffffff),shape(c,r),null);}
 private GradientDrawable solarEmber(int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{Color.rgb(255,94,0),Color.rgb(255,145,0)});d.setCornerRadius(dp(radius));return d;}
  private Drawable headerSurface(){GradientDrawable d=new GradientDrawable();d.setColor(PANEL);return d;}
 private GradientDrawable chipSurface(boolean active){GradientDrawable d=new GradientDrawable();d.setColor(active?0x2EFB7A48:0xFF111F31);d.setCornerRadius(dp(18));d.setStroke(dp(1),active?0x66FB7A48:0xFF26384F);return d;}
 private Drawable statusTabSurface(boolean active){GradientDrawable d=new GradientDrawable();d.setColor(active?0x2EFB7A48:0xFF111F31);d.setCornerRadius(dp(22));d.setStroke(dp(1),active?0x66FB7A48:0xFF26384F);return d;}
 private Drawable badgeWellSurface(){GradientDrawable d=new GradientDrawable();d.setColor(0xFF14243A);d.setCornerRadius(dp(10));d.setStroke(dp(1),0xFF26384F);return d;}
 private Drawable matchCardSurface(boolean live){GradientDrawable d=new GradientDrawable();d.setColor(0xFF172234);d.setCornerRadius(dp(16));d.setStroke(dp(1),0xFFB65A38);return d;}
 private final class AnimatedMatchCardLayout extends LinearLayout{
  private final Paint fillPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint borderPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint glowPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF cardRect=new RectF();
  private final Matrix gradientMatrix=new Matrix();
  private Shader borderGradient;
  private android.animation.ValueAnimator borderAnimator;
  private float gradientPhase=0f;
  private final float cornerRadius;
  private final float borderWidth=dp(1)*1.35f;
  AnimatedMatchCardLayout(Context context){this(context,0xFF131F30,dp(18));}
  AnimatedMatchCardLayout(Context context,int surfaceColor,float radiusPx){
   super(context);cornerRadius=radiusPx;setOrientation(VERTICAL);setWillNotDraw(false);
   fillPaint.setStyle(Paint.Style.FILL);fillPaint.setColor(surfaceColor);
   borderPaint.setStyle(Paint.Style.STROKE);borderPaint.setStrokeWidth(borderWidth);borderPaint.setStrokeCap(Paint.Cap.ROUND);
   glowPaint.setStyle(Paint.Style.STROKE);glowPaint.setStrokeWidth(dp(1)*3.2f);glowPaint.setStrokeCap(Paint.Cap.ROUND);glowPaint.setAlpha(72);
  }
  @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
   super.onSizeChanged(w,h,oldw,oldh);
   if(w>0&&h>0)borderGradient=new SweepGradient(w/2f,h/2f,
     new int[]{0x88FB7A48,0xCCFB7A48,0xFFFF9A62,0xCCFB7A48,0x88C65D36,0x88FB7A48},
     new float[]{0f,.18f,.36f,.54f,.78f,1f});
  }
  @Override protected void onDraw(Canvas canvas){
   super.onDraw(canvas);
   float half=borderWidth/2f;
   cardRect.set(half,half,Math.max(half,getWidth()-half),Math.max(half,getHeight()-half));
   canvas.drawRoundRect(cardRect,cornerRadius,cornerRadius,fillPaint);
   borderPaint.setShader(null);
   borderPaint.setColor(0x665A392F);
   canvas.drawRoundRect(cardRect,cornerRadius,cornerRadius,borderPaint);
   if(borderGradient!=null){
    gradientMatrix.setRotate(gradientPhase,getWidth()/2f,getHeight()/2f);
    borderGradient.setLocalMatrix(gradientMatrix);
    glowPaint.setShader(borderGradient);
    borderPaint.setShader(borderGradient);
    canvas.drawRoundRect(cardRect,cornerRadius,cornerRadius,glowPaint);
    canvas.drawRoundRect(cardRect,cornerRadius,cornerRadius,borderPaint);
   }
  }
  private void startBorderAnimation(){
   if(borderAnimator!=null&&borderAnimator.isRunning())return;
   borderAnimator=android.animation.ValueAnimator.ofFloat(0f,360f);
   borderAnimator.setDuration(14000L);
   borderAnimator.setRepeatCount(android.animation.ValueAnimator.INFINITE);
   borderAnimator.setInterpolator(new android.view.animation.LinearInterpolator());
   borderAnimator.addUpdateListener(a->{gradientPhase=(Float)a.getAnimatedValue();invalidate();});
   borderAnimator.start();
  }
  @Override protected void onAttachedToWindow(){super.onAttachedToWindow();startBorderAnimation();}
  @Override protected void onDetachedFromWindow(){if(borderAnimator!=null){borderAnimator.cancel();borderAnimator=null;}super.onDetachedFromWindow();}
 }
 private GradientDrawable sheetSurface(int radius){GradientDrawable d=new GradientDrawable();d.setColor(0xFF111F31);d.setCornerRadius(dp(radius));d.setStroke(dp(1),0xFF26384F);return d;}
 private GradientDrawable subtleSurface(int radius){GradientDrawable d=new GradientDrawable();d.setColor(0xFF101B2A);d.setCornerRadius(dp(radius));d.setStroke(dp(1),0xFF21334A);return d;}
 private TextView txt(String s,int z,int c,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(z);t.setTextColor(c);t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));t.setIncludeFontPadding(true);t.setTextIsSelectable(false);return t;}
 private LinearLayout row(){LinearLayout x=new LinearLayout(this);x.setGravity(Gravity.CENTER_VERTICAL);return x;}
 private LinearLayout col(){LinearLayout x=new LinearLayout(this);x.setOrientation(1);return x;}
 private void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
 private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 private void safeScrollAdd(ScrollView scroll,View child){if(scroll==null||child==null)return;if(child.getParent() instanceof ViewGroup)((ViewGroup)child.getParent()).removeView(child);scroll.removeAllViews();scroll.addView(child,new ScrollView.LayoutParams(-1,-2));}
 private Button btn(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setTextSize(12);b.setAllCaps(false);b.setTextColor(Color.WHITE);b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setBackground(primary?solarEmber(20):ripple(0xff14171f,20));b.setMinHeight(dp(46));b.setPadding(dp(16),0,dp(16),0);b.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN)v.animate().scaleX(.97f).scaleY(.97f).setDuration(75).start();else if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL)v.animate().scaleX(1f).scaleY(1f).setDuration(130).setInterpolator(new android.view.animation.OvershootInterpolator(1.15f)).start();return false;});return b;}
 private void setAnimatedScreen(View screen){
  if(screen==null)return;
  pendingMotionOrigin=null;
  pendingMotionKind="fade-through";
  boolean reduce=setting("reduce_motion",false);
  if(getWindow()!=null)getWindow().setBackgroundDrawable(new ColorDrawable(BG));
  if(motionHost==null){
   ViewGroup contentRoot=findViewById(android.R.id.content);
   View first=contentRoot!=null&&contentRoot.getChildCount()>0?contentRoot.getChildAt(0):null;
   motionHost=new FrameLayout(this);motionHost.setBackgroundColor(BG);motionHost.setClipChildren(true);motionHost.setClipToPadding(true);
   if(first!=null){contentRoot.removeView(first);if(first.getParent() instanceof ViewGroup)((ViewGroup)first.getParent()).removeView(first);motionHost.addView(first,new FrameLayout.LayoutParams(-1,-1));}
   setContentView(motionHost);
   androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(motionHost,(v,insets)->{androidx.core.graphics.Insets status=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars());androidx.core.graphics.Insets navigation=insets.getInsetsIgnoringVisibility(androidx.core.view.WindowInsetsCompat.Type.navigationBars());int topDelta=status.top-systemTopInset;systemTopInset=status.top;systemBottomInset=navigation.bottom;if(topDelta!=0&&v instanceof ViewGroup&&((ViewGroup)v).getChildCount()>0)applyStatusBarInset(((ViewGroup)v).getChildAt(((ViewGroup)v).getChildCount()-1),topDelta);v.setPadding(v.getPaddingLeft(),0,v.getPaddingRight(),0);updateBottomNavigationInsets(v);return insets;});
   androidx.core.view.ViewCompat.requestApplyInsets(motionHost);
  }
  for(int i=motionHost.getChildCount()-2;i>=0;i--){
   View stale=motionHost.getChildAt(i);
   stale.animate().setListener(null);stale.animate().cancel();
   motionHost.removeViewAt(i);
   stale.setAlpha(1f);
  }
  View outgoing=motionHost.getChildCount()>0?motionHost.getChildAt(0):null;
  if(outgoing==screen)return;
  if(outgoing!=null){outgoing.animate().setListener(null);outgoing.animate().cancel();outgoing.setAlpha(1f);}
  if(screen.getParent() instanceof ViewGroup)((ViewGroup)screen.getParent()).removeView(screen);
  screen.setBackgroundColor(BG);applyStatusBarInset(screen,systemTopInset);
  boolean animate=outgoing!=null&&!reduce;
  long duration=animate?240L:100L;
  screen.setAlpha(animate ? 0.18f : 1f);
  motionHost.addView(screen,new FrameLayout.LayoutParams(-1,-1));
  androidx.core.view.ViewCompat.requestApplyInsets(motionHost);updateBottomNavigationInsets(motionHost);
  if(outgoing==null)return;
  if(!animate){motionHost.removeView(outgoing);return;}
  android.view.animation.Interpolator easing=new android.view.animation.PathInterpolator(.2f,0f,0f,1f);
  outgoing.animate().alpha(0f).setDuration(duration).setInterpolator(easing).withEndAction(()->{if(outgoing.getParent()==motionHost)motionHost.removeView(outgoing);outgoing.setAlpha(1f);}).start();
  screen.animate().alpha(1f).setDuration(duration).setInterpolator(easing).start();
 }
 private void home(){
  destination="home";
  root=col();root.setBackgroundColor(BG);
  LinearLayout header=row();pad(header,14,7,14,7);header.setGravity(Gravity.CENTER_VERTICAL);header.setBackground(headerSurface());
  if(homeSearchOpen){
   LinearLayout searchField=row();searchField.setGravity(Gravity.CENTER_VERTICAL);searchField.setBackground(subtleSurface(15));pad(searchField,11,0,8,0);
   NativeIcon searchGlyph=new NativeIcon(this,"search",TEXT_SECONDARY);searchGlyph.setClickable(false);searchGlyph.setFocusable(false);searchField.addView(searchGlyph,new LinearLayout.LayoutParams(dp(20),dp(20)));
   search=new EditText(this);search.setSingleLine(true);search.setTextSize(14);search.setTextColor(TEXT_PRIMARY);search.setHintTextColor(MUTED);search.setHint("Search matches, teams or leagues");search.setBackgroundColor(Color.TRANSPARENT);search.setIncludeFontPadding(false);search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);pad(search,10,0,4,0);searchField.addView(search,new LinearLayout.LayoutParams(0,dp(46),1));search.setText(query);search.setSelection(search.length());
   NativeIcon cancelSearch=new NativeIcon(this,"cancel",TEXT_SECONDARY);cancelSearch.setContentDescription("Clear and close search");searchField.addView(cancelSearch,new LinearLayout.LayoutParams(dp(30),dp(34)));cancelSearch.setOnClickListener(v->{query="";homeSearchOpen=false;search=null;((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);home();render();});
   header.addView(searchField,new LinearLayout.LayoutParams(0,dp(46),1));
   search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){query=s.toString().trim().toLowerCase(Locale.ROOT);render();if(matchesScroll!=null)matchesScroll.post(()->matchesScroll.smoothScrollTo(0,0));}public void afterTextChanged(Editable e){}});
   search.post(()->{if(search!=null&&search.getWindowToken()!=null){search.requestFocus();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(search,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);}});
  }else{
   LinearLayout brand=row();brand.setGravity(Gravity.CENTER_VERTICAL);brand.addView(new Ball(this),new LinearLayout.LayoutParams(dp(34),dp(34)));brand.setOnClickListener(v->{long now=SystemClock.elapsedRealtime();if(now-lastLogoTap>1100)logoTapCount=0;lastLogoTap=now;if(++logoTapCount>=3){logoTapCount=0;new AlertDialog.Builder(this).setTitle("Secret game unlocked").setMessage("Step into the arena. Take down your rival and survive the rounds.").setNegativeButton("Not now",null).setPositiveButton("Play",(d,w)->launchShootingGame()).show();}});
   LinearLayout brandWords=col();TextView name=txt("ZEKIFY TV",18,TEXT_PRIMARY,true);name.setLetterSpacing(.075f);name.setIncludeFontPadding(false);brandWords.addView(name);
   LinearLayout.LayoutParams brandWordsP=new LinearLayout.LayoutParams(-2,-2);brandWordsP.leftMargin=dp(10);brand.addView(brandWords,brandWordsP);
   header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
   NativeIcon searchAction=new NativeIcon(this,"search",TEXT_PRIMARY);searchAction.setContentDescription("Search matches");LinearLayout.LayoutParams searchActionP=new LinearLayout.LayoutParams(dp(34),dp(38));searchActionP.leftMargin=dp(6);header.addView(searchAction,searchActionP);searchAction.setOnClickListener(v->{homeSearchOpen=true;home();});
  }
  NativeIcon menuAction=new NativeIcon(this,"menu",TEXT_PRIMARY);menuAction.setContentDescription("Open menu");LinearLayout.LayoutParams menuP=new LinearLayout.LayoutParams(dp(34),dp(38));menuP.leftMargin=dp(6);header.addView(menuAction,menuP);menuAction.setOnClickListener(v->showDestination("profile"));
  root.addView(header);
  // A single matte control surface keeps sport filters and match-state tabs visually connected.
  LinearLayout controlsPanel=col();
  controlsPanel.setBackground(sheetSurface(18));
  pad(controlsPanel,8,8,8,8);
  LinearLayout sportsWrap=col();
  HorizontalScrollView sportsScroll=new HorizontalScrollView(this);sportsScroll.setHorizontalScrollBarEnabled(false);sportsScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);sportsScroll.setClipToPadding(false);
  sportRow=row();sportRow.setGravity(Gravity.CENTER_VERTICAL);
  LinearLayout.LayoutParams srp=new LinearLayout.LayoutParams(-1,dp(38));sportsWrap.addView(sportsScroll,srp);sportsScroll.addView(sportRow);controlsPanel.addView(sportsWrap);renderSports();
  LinearLayout tabs=row();tabs.setGravity(Gravity.CENTER_VERTICAL);tabs.setBackgroundColor(Color.TRANSPARENT);pad(tabs,0,0,0,0);
  LinearLayout live=buildMatchStatusTab("live","broadcast",tab.equals("live"));LinearLayout upcoming=buildMatchStatusTab("upcoming","calendar",tab.equals("upcoming"));
  LinearLayout.LayoutParams liveP=new LinearLayout.LayoutParams(0,dp(38),1);liveP.rightMargin=dp(6);tabs.addView(live,liveP);
  LinearLayout.LayoutParams upcomingP=new LinearLayout.LayoutParams(0,dp(38),1);upcomingP.leftMargin=dp(6);tabs.addView(upcoming,upcomingP);
  live.setOnClickListener(v->{if(!tab.equals("live")){tab="live";home();render();}});upcoming.setOnClickListener(v->{if(!tab.equals("upcoming")){tab="upcoming";home();render();}});
  updateMatchTabCounts();
  LinearLayout.LayoutParams tabsP=new LinearLayout.LayoutParams(-1,dp(42));tabsP.topMargin=dp(7);controlsPanel.addView(tabs,tabsP);
  LinearLayout.LayoutParams controlsP=new LinearLayout.LayoutParams(-1,-2);controlsP.leftMargin=dp(12);controlsP.rightMargin=dp(12);controlsP.topMargin=dp(7);controlsP.bottomMargin=dp(7);root.addView(controlsPanel,controlsP);
  leagueRow=null;
  ScrollView sc=new ScrollView(this);matchesScroll=sc;sc.setFillViewport(true);sc.setVerticalScrollBarEnabled(false);
  content=col();pad(content,18,5,18,136);content.setClipToPadding(false);safeScrollAdd(sc,content);
  sc.setClipToPadding(false);sc.setVerticalFadingEdgeEnabled(false);
  FrameLayout homeContentHost=new FrameLayout(this);root.addView(homeContentHost,new LinearLayout.LayoutParams(-1,0,1));
  homeContentHost.addView(sc,new FrameLayout.LayoutParams(-1,-1));
  FrameLayout.LayoutParams navP=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);navP.setMargins(dp(14),dp(5),dp(14),dp(8)+systemBottomInset);View homeNav=buildBottomNavigation("home");homeContentHost.addView(homeNav,navP);final int[] lastNavScrollY={0};final boolean[] navHidden={false};sc.setOnScrollChangeListener((View v,int sx,int sy,int oldSx,int oldSy)->{loadVisibleBadges();int delta=sy-lastNavScrollY[0];if(sy<=dp(4)){if(navHidden[0]){navHidden[0]=false;homeNav.setVisibility(View.VISIBLE);homeNav.animate().cancel();homeNav.animate().translationY(0f).alpha(1f).setDuration(190L).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();}}else if(delta>dp(6)&&!navHidden[0]){navHidden[0]=true;homeNav.animate().cancel();homeNav.animate().translationY(homeNav.getHeight()+dp(24)).alpha(0f).setDuration(190L).setInterpolator(new android.view.animation.PathInterpolator(.4f,0f,1f,1f)).withEndAction(()->{if(navHidden[0])homeNav.setVisibility(View.INVISIBLE);}).start();}else if(delta< -dp(6)&&navHidden[0]){navHidden[0]=false;homeNav.setVisibility(View.VISIBLE);homeNav.animate().cancel();homeNav.animate().translationY(0f).alpha(1f).setDuration(190L).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();}lastNavScrollY[0]=sy;});
  setAnimatedScreen(root);
  renderLeagues();
 }
 private LinearLayout buildMatchStatusTab(String status,String icon,boolean active){
  LinearLayout tabView=row();tabView.setGravity(Gravity.CENTER);tabView.setBackground(statusTabSurface(active));pad(tabView,8,0,8,0);
  NativeIcon glyph=new NativeIcon(this,icon,active&&"live".equals(status)?ORANGE:TEXT_SECONDARY);
  glyph.setIconColor(active&&"live".equals(status)?ORANGE:TEXT_SECONDARY);
  glyph.setClickable(false);glyph.setFocusable(false);
  glyph.setContentDescription("live".equals(status)?"Live broadcast":"Upcoming calendar");
  LinearLayout.LayoutParams glyphP=new LinearLayout.LayoutParams(dp(18),dp(18));tabView.addView(glyph,glyphP);
  TextView label=txt("live".equals(status)?"Live":"Upcoming",12,active?TEXT_PRIMARY:TEXT_SECONDARY,true);LinearLayout.LayoutParams labelP=new LinearLayout.LayoutParams(-2,-2);labelP.leftMargin=dp(6);tabView.addView(label,labelP);
  TextView count=txt("0",10,active?Color.WHITE:0xffd0d5df,true);count.setGravity(Gravity.CENTER);count.setBackground(shape(active?0x2EFB7A48:0xFF17283D,12));pad(count,7,3,7,3);LinearLayout.LayoutParams countP=new LinearLayout.LayoutParams(-2,dp(22));countP.leftMargin=dp(7);tabView.addView(count,countP);
  if("live".equals(status))liveTabCount=count;else upcomingTabCount=count;
  return tabView;
 }
 private void updateMatchTabCounts(){
  int live=0,upcoming=0;
  for(JSONObject item:matches){if(item==null)continue;if(isLiveMatch(item))live++;else if(!isFinishedMatch(item))upcoming++;}
  if(liveTabCount!=null)liveTabCount.setText(String.valueOf(live));
  if(upcomingTabCount!=null)upcomingTabCount.setText(String.valueOf(upcoming));
 }
 private View buildBottomNavigation(String active){
  AnimatedMatchCardLayout bar=new AnimatedMatchCardLayout(this,0xFF29394C,dp(22));bar.setTag("zekify-bottom-navigation");bar.setClipToPadding(false);bar.setClipChildren(false);
  bar.setElevation(dp(5));pad(bar,dp(4),dp(3),dp(4),dp(3));
  LinearLayout items=row();items.setGravity(Gravity.CENTER);bar.addView(items,new LinearLayout.LayoutParams(-1,dp(48)));
  String[][] destinations={{"home","Home","home"},{"schedule","Schedule","calendar"},{"livescore","LiveScore","activity"}};
  for(String[] item:destinations){
   boolean selectedTab=item[0].equals(active);
   LinearLayout cell=row();cell.setGravity(Gravity.CENTER);cell.setOrientation(LinearLayout.HORIZONTAL);
   if(selectedTab){GradientDrawable selectedSurface=new GradientDrawable();selectedSurface.setColor(0xFF172538);selectedSurface.setCornerRadius(dp(18));cell.setBackground(selectedSurface);}
   else cell.setBackgroundColor(Color.TRANSPARENT);
   pad(cell,selectedTab?dp(11):dp(5),dp(2),selectedTab?dp(11):dp(5),dp(2));
   if("livescore".equals(item[0])){
    ImageView liveMark=new ImageView(this);liveMark.setScaleType(ImageView.ScaleType.FIT_CENTER);liveMark.setBackground(shape(0xFFFF6B00,5));liveMark.setPadding(dp(2),dp(2),dp(2),dp(2));cell.addView(liveMark,new LinearLayout.LayoutParams(dp(22),dp(22)));loadLiveScoreMark(liveMark);
   }else{
    NativeIcon glyph=new NativeIcon(this,item[2],Color.WHITE);glyph.setIconColor(Color.WHITE);glyph.setClickable(false);glyph.setFocusable(false);cell.addView(glyph,new LinearLayout.LayoutParams(dp(18),dp(18)));
   }
   if(selectedTab){TextView label=txt(item[1],10,Color.WHITE,true);label.setGravity(Gravity.CENTER_VERTICAL);label.setIncludeFontPadding(false);label.setMaxLines(1);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.leftMargin=dp(6);cell.addView(label,lp);}
   LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(40),selectedTab?1.35f:1f);cp.setMargins(dp(2),0,dp(2),0);items.addView(cell,cp);
   cell.setOnClickListener(v->{if("livescore".equals(item[0]))startActivity(new Intent(this,LiveScoreActivity.class));else showDestination(item[0]);});
  }
  return bar;
 }
  private void loadLiveScoreMark(ImageView target){
  final String address="https://upload.wikimedia.org/wikipedia/commons/c/cc/Logo_Live_Score.png";target.setTag(address);
  imageIo.execute(()->{Bitmap bitmap=null;HttpURLConnection connection=null;try{connection=(HttpURLConnection)new URL(address).openConnection();connection.setConnectTimeout(8000);connection.setReadTimeout(10000);connection.setInstanceFollowRedirects(true);connection.setRequestProperty("User-Agent","Mozilla/5.0 Zekify-TV/3.9.1");connection.setRequestProperty("Accept","image/png,image/*;q=0.9,*/*;q=0.8");try(InputStream input=connection.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){byte[] chunk=new byte[4096];int count,total=0;while((count=input.read(chunk))!=-1){total+=count;if(total>2*1024*1024)throw new IOException("LiveScore icon image too large");bytes.write(chunk,0,count);}bitmap=decodeBadgeBytes(bytes.toByteArray());}}catch(Exception error){android.util.Log.w("Zekify TV","LiveScore logo download failed",error);}finally{if(connection!=null)connection.disconnect();}Bitmap result=bitmap;if(result!=null&&!isFinishing())runOnUiThread(()->{if(address.equals(target.getTag())){target.setImageBitmap(result);target.setBackgroundColor(Color.TRANSPARENT);target.setPadding(0,0,0,0);target.clearColorFilter();}});});
 }
 private void showDestination(String target){
  if(target==null)return;
  pendingMotionKind=("settings".equals(target)||"profile".equals(target)||"schedule".equals(target))?"shared-y":"fade-through";
  if(!"home".equals(target)&&selected!=null){stopInlinePlayback(false);selected=null;detail=null;selectedSources=null;}
  destination=target;
  if("home".equals(target)){home();renderLeagues();render();return;}
  root=col();root.setBackgroundColor(BG);
  LinearLayout header=row();pad(header,20,17,18,13);header.setBackground(headerSurface());
  if("settings".equals(target)){
   NativeIcon back=new NativeIcon(this,"back",Color.WHITE);header.addView(back,new LinearLayout.LayoutParams(dp(34),dp(34)));back.setOnClickListener(v->showDestination(settingsReturnDestination));
  }else{
   NativeIcon glyph=new NativeIcon(this,"profile".equals(target)?"user":"discover".equals(target)?"compass":"calendar",ORANGE);header.addView(glyph,new LinearLayout.LayoutParams(dp(30),dp(30)));
  }
  LinearLayout words=col();LinearLayout.LayoutParams wordsP=new LinearLayout.LayoutParams(0,-2,1);wordsP.leftMargin=dp(12);header.addView(words,wordsP);
  String title="discover".equals(target)?"Discover":"schedule".equals(target)?"Your schedule":"profile".equals(target)?"Your space":"Settings";
  words.addView(txt(title,22,Color.WHITE,true));words.addView(txt("discover".equals(target)?"Find matches, teams and competitions":"schedule".equals(target)?"Your saved match reminders":"profile".equals(target)?"Preferences and app tools":"Make Zekify TV work your way",10,MUTED,false));
  root.addView(header);View headerDivider=new View(this);headerDivider.setBackgroundColor(0x0fffffff);root.addView(headerDivider,new LinearLayout.LayoutParams(-1,dp(1)));
  FrameLayout destinationContentHost=new FrameLayout(this);root.addView(destinationContentHost,new LinearLayout.LayoutParams(-1,0,1));
  FrameLayout page=new FrameLayout(this);destinationContentHost.addView(page,new FrameLayout.LayoutParams(-1,-1));
  FrameLayout.LayoutParams navP=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);navP.setMargins(dp(14),dp(5),dp(14),dp(8)+systemBottomInset);View destinationNav=buildBottomNavigation("settings".equals(target)?"profile":target);destinationNav.setTag("destination-bottom-nav");destinationContentHost.addView(destinationNav,navP);
  setAnimatedScreen(root);
  if("discover".equals(target))renderDiscoverPage(page);
  else if("schedule".equals(target))renderSchedulePage(page);
  else if("profile".equals(target))renderProfilePage(page);
  else if("settings".equals(target))renderSettingsPage(page);
 }
  private void renderDiscoverPage(FrameLayout page){
  LinearLayout wrap=col();pad(wrap,18,4,18,14);page.addView(wrap,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout field=row();field.setGravity(Gravity.CENTER_VERTICAL);field.setBackground(subtleSurface(15));pad(field,13,0,12,0);field.addView(new NativeIcon(this,"search",0xffa6a6a6),new LinearLayout.LayoutParams(dp(19),dp(19)));
  EditText input=new EditText(this);input.setSingleLine(true);input.setTextSize(14);input.setTextColor(Color.WHITE);input.setHintTextColor(0xff858585);input.setHint("Search teams, matches or leagues");input.setBackgroundColor(Color.TRANSPARENT);input.setText(query);input.setIncludeFontPadding(false);pad(input,11,0,8,0);field.addView(input,new LinearLayout.LayoutParams(0,dp(48),1));wrap.addView(field);
    HorizontalScrollView sports=new HorizontalScrollView(this);sports.setHorizontalScrollBarEnabled(false);LinearLayout chips=row();LinearLayout.LayoutParams sportsP=new LinearLayout.LayoutParams(-1,dp(48));sportsP.topMargin=dp(8);wrap.addView(sports,sportsP);sports.addView(chips);
  for(String[] sport:SPORTS){final String sportKey=sport[0];boolean active=selectedSport.equals(sportKey);LinearLayout chip=row();chip.setGravity(Gravity.CENTER_VERTICAL);chip.setBackground(chipSurface(active));pad(chip,11,0,13,0);ImageView icon=new ImageView(this);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);chip.addView(icon,new LinearLayout.LayoutParams(dp(20),dp(20)));loadSportIcon(icon,sportKey);TextView name=txt(sport[1],11,active?Color.WHITE:MUTED,true);LinearLayout.LayoutParams nameP=new LinearLayout.LayoutParams(-2,-2);nameP.leftMargin=dp(7);chip.addView(name,nameP);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,dp(38));cp.rightMargin=dp(8);chips.addView(chip,cp);chip.setOnClickListener(v->{selectSport(sportKey);showDestination("discover");});}
  TextView resultsTitle=txt("MATCH RESULTS",10,Color.WHITE,true);LinearLayout.LayoutParams rt=new LinearLayout.LayoutParams(-1,-2);rt.topMargin=dp(20);wrap.addView(resultsTitle,rt);
  ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);content=col();pad(content,0,10,0,18);safeScrollAdd(scroll,content);wrap.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));matchesScroll=scroll;
  View nav=((ViewGroup)page.getParent()).findViewWithTag("destination-bottom-nav");
  if(nav!=null){
   final int[] lastScrollY={0};final boolean[] hidden={false};
   scroll.setOnScrollChangeListener((View v,int sx,int sy,int oldSx,int oldSy)->{
    int delta=sy-lastScrollY[0];
    if(sy<=dp(4)&&hidden[0]){
     hidden[0]=false;nav.setVisibility(View.VISIBLE);nav.animate().cancel();
     nav.animate().translationY(0f).alpha(1f).setDuration(190L).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
    }else if(delta>dp(6)&&!hidden[0]){
     hidden[0]=true;nav.animate().cancel();
     nav.animate().translationY(nav.getHeight()+dp(24)).alpha(0f).setDuration(190L).setInterpolator(new android.view.animation.PathInterpolator(.4f,0f,1f,1f)).withEndAction(()->{if(hidden[0])nav.setVisibility(View.INVISIBLE);}).start();
    }else if(delta< -dp(6)&&hidden[0]){
     hidden[0]=false;nav.setVisibility(View.VISIBLE);nav.animate().cancel();
     nav.animate().translationY(0f).alpha(1f).setDuration(190L).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
    }
    lastScrollY[0]=sy;
   });
  }
  Runnable refresh=()->{query=input.getText().toString().trim().toLowerCase(Locale.ROOT);refreshDiscoverResults();};
  input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){refresh.run();}public void afterTextChanged(Editable e){}});refresh.run();
 }
 private void refreshDiscoverResults(){
  if(!"discover".equals(destination)||content==null)return;
  content.removeAllViews();int n=0;
  for(JSONObject match:matches){if(match==null)continue;String hay=(matchTitle(match)+" "+leagueName(match)+" "+team(match,"home")+" "+team(match,"away")).toLowerCase(Locale.ROOT);if(query.isEmpty()||hay.contains(query)){content.addView(matchCard(match));if(++n>=60)break;}}
  if(n==0){
   LinearLayout empty=col();empty.setGravity(Gravity.CENTER_HORIZONTAL);empty.setBackground(subtleSurface(22));pad(empty,18,24,18,24);LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,-2);ep.topMargin=dp(8);content.addView(empty,ep);
   if(matches.isEmpty()&&matchesLoading.get()){content.removeView(empty);addMatchSkeletons();}
   else{TextView title=txt(matchesError.isEmpty()?"No "+sportLabel().toLowerCase(Locale.ROOT)+" matches found":"Could not load "+sportLabel().toLowerCase(Locale.ROOT)+" matches",14,Color.WHITE,true);title.setGravity(Gravity.CENTER);empty.addView(title);TextView note=txt(matchesError.isEmpty()?(query.isEmpty()?"There are no available events right now.":"Try another team or competition."):matchesError,11,MUTED,false);note.setGravity(Gravity.CENTER);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=dp(7);empty.addView(note,np);TextView retry=txt("Refresh matches",12,Color.WHITE,true);retry.setGravity(Gravity.CENTER);retry.setBackground(chipSurface(true));pad(retry,16,12,16,12);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-2,-2);rp.topMargin=dp(16);empty.addView(retry,rp);retry.setOnClickListener(v->load());}
  }
  if(matchesScroll!=null)matchesScroll.post(this::loadVisibleBadges);
 }
 private void renderSchedulePage(FrameLayout page){
  LinearLayout wrap=col();pad(wrap,18,5,18,18);page.addView(wrap,new FrameLayout.LayoutParams(-1,-1));pruneStartedScheduledMatches();
  TextView heading=txt("UPCOMING REMINDERS",10,Color.WHITE,true);wrap.addView(heading);
  ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);LinearLayout list=col();LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,0,1);sp.topMargin=dp(10);wrap.addView(scroll,sp);safeScrollAdd(scroll,list);
  Set<String> ids=getScheduledIds();JSONObject records=getScheduledRecords();int count=0;
  for(JSONObject current:matches){String id=current.optString("id");if(ids.contains(id))try{records.put(id,current);}catch(Exception ignored){}}
  for(String id:new HashSet<>(ids)){JSONObject match=records.optJSONObject(id);if(match==null||matchHasStarted(match))continue;list.addView(matchCard(match));count++;}
  if(count==0){LinearLayout empty=col();empty.setGravity(Gravity.CENTER);empty.setBackground(subtleSurface(24));pad(empty,22,28,22,28);LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,-2);ep.topMargin=dp(12);list.addView(empty,ep);empty.addView(new NativeIcon(this,"calendar",ORANGE),new LinearLayout.LayoutParams(dp(34),dp(34)));TextView title=txt("Nothing scheduled yet",16,Color.WHITE,true);title.setGravity(Gravity.CENTER);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,-2);tp.topMargin=dp(12);empty.addView(title,tp);TextView note=txt("Tap the reminder bell on an upcoming match to keep it here.",11,MUTED,false);note.setGravity(Gravity.CENTER);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=dp(5);empty.addView(note,np);}
 }
 private void renderProfilePage(FrameLayout page){
  LinearLayout wrap=col();pad(wrap,18,4,18,18);
  ScrollView profileScroll=new ScrollView(this);profileScroll.setFillViewport(true);profileScroll.setVerticalScrollBarEnabled(false);profileScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);profileScroll.setClipToPadding(false);profileScroll.setPadding(0,0,0,dp(96)+systemBottomInset);safeScrollAdd(profileScroll,wrap);page.addView(profileScroll,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout identity=row();identity.setBackground(sheetSurface(24));pad(identity,18,18,18,18);wrap.addView(identity);
  identity.addView(new Ball(this),new LinearLayout.LayoutParams(dp(48),dp(48)));LinearLayout idWords=col();LinearLayout.LayoutParams idp=new LinearLayout.LayoutParams(0,-2,1);idp.leftMargin=dp(14);identity.addView(idWords,idp);idWords.addView(txt("ZEKIFY TV",18,Color.WHITE,true));
  TextView section=txt("PREFERENCES",10,Color.WHITE,true);LinearLayout.LayoutParams sectionP=new LinearLayout.LayoutParams(-1,-2);sectionP.topMargin=dp(22);sectionP.bottomMargin=dp(8);wrap.addView(section,sectionP);
  wrap.addView(profileAction("Settings","Appearance, playback, data and app preferences","settings",()->{settingsReturnDestination="profile";showDestination("settings");}));
  wrap.addView(profileAction("Scheduled matches","Your saved kickoff reminders","calendar",()->showDestination("schedule")));
  wrap.addView(profileToggleAction("Floating player","Keep watching in a movable overlay","floating_player",false));
  TextView tools=txt("APP TOOLS",10,Color.WHITE,true);LinearLayout.LayoutParams toolsP=new LinearLayout.LayoutParams(-1,-2);toolsP.topMargin=dp(22);toolsP.bottomMargin=dp(8);wrap.addView(tools,toolsP);
  wrap.addView(profileAction("LiveScore","Fixtures, live scores and match centre","calendar",()->startActivity(new Intent(this,LiveScoreActivity.class))));
  wrap.addView(profileAction("Network speed test","Measure ping, jitter, download and upload","activity",this::showSpeedTest));
  wrap.addView(profileAction("Data Usage","Track Zekify TV Wi-Fi and mobile data consumption","chart",this::showDataUsage));
  wrap.addView(profileAction("Bug reports","View and share saved error reports","bug",this::showBugReports));
  wrap.addView(profileAction("Share Zekify TV","Share the installed Zekify TV app APK","share",this::shareInstalledApk));
  wrap.addView(profileAction("Update Logs","Browse every published Zekify TV version","activity",()->startActivity(new Intent(this,UpdateHistoryActivity.class))));
  wrap.addView(profileAction("Telegram Bot","@laczeksports_live_bot","telegram",()->openExternal("https://t.me/laczeksports_live_bot")));
  wrap.addView(profileAction("Check for updates","Check for the latest Zekify TV version","refresh",()->checkForUpdates(true)));
  TextView connect=txt("CONNECT",10,Color.WHITE,true);LinearLayout.LayoutParams connectP=new LinearLayout.LayoutParams(-1,-2);connectP.topMargin=dp(22);connectP.bottomMargin=dp(8);wrap.addView(connect,connectP);
  wrap.addView(profileAction("Website","Visit zekify.cc.cd","globe",()->openExternal("https://zekify.cc.cd")));
  wrap.addView(profileAction("X / Twitter","@zekifyTv","x",()->openExternal("https://x.com/zekifyTv")));
  wrap.addView(profileAction("Instagram","@iamczek","instagram",()->openExternal("https://www.instagram.com/iamczek")));
  wrap.addView(profileAction("TikTok","@iamczek","tiktok",()->openExternal("https://www.tiktok.com/@iamczek")));
  wrap.addView(profileAction("Email","laczekrsa@proton.me","mail",()->{try{Intent email=new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:laczekrsa@proton.me"));email.putExtra(Intent.EXTRA_SUBJECT,"Hello LaCzek");startActivity(email);}catch(Exception ignored){Toast.makeText(this,"No email app is available.",Toast.LENGTH_SHORT).show();}}));
 }
 private View profileAction(String title,String subtitle,String icon,Runnable action){
  LinearLayout card=row();card.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x22ffffff),subtleSurface(20),null));pad(card,15,14,14,14);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);card.setLayoutParams(p);
  View glyph;if("x".equals(icon)||"tiktok".equals(icon)||"globe".equals(icon)){ImageView brand=new ImageView(this);String drawableName="globe".equals(icon)?"website":icon;int brandId=getResources().getIdentifier("zekify_ic_"+drawableName,"drawable",getPackageName());if(brandId!=0)brand.setImageResource(brandId);brand.setColorFilter("globe".equals(icon)?ORANGE:Color.WHITE);brand.setScaleType(ImageView.ScaleType.FIT_CENTER);if("tiktok".equals(icon)){brand.setPadding(dp(1),dp(1),dp(1),dp(1));}brand.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN)v.animate().scaleX(.92f).scaleY(.92f).setDuration(90L).start();else if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL)v.animate().scaleX(1f).scaleY(1f).setDuration(150L).start();return false;});glyph=brand;}else{NativeIcon nativeGlyph=new NativeIcon(this,icon,ORANGE);nativeGlyph.setClickable(false);glyph=nativeGlyph;}card.addView(glyph,new LinearLayout.LayoutParams(dp(24),dp(24)));
  LinearLayout words=col();LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,-2,1);wp.leftMargin=dp(13);card.addView(words,wp);words.addView(txt(title,13,Color.WHITE,true));TextView sub=txt(subtitle,10,MUTED,false);LinearLayout.LayoutParams subp=new LinearLayout.LayoutParams(-1,-2);subp.topMargin=dp(3);words.addView(sub,subp);
  NativeIcon next=new NativeIcon(this,"next",MUTED);next.setClickable(false);card.addView(next,new LinearLayout.LayoutParams(dp(18),dp(18)));card.setOnClickListener(v->action.run());return card;
 }
 private View profileToggleAction(String title,String subtitle,String key,boolean fallback){
  LinearLayout card=row();card.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x22ffffff),subtleSurface(20),null));pad(card,15,13,14,13);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);card.setLayoutParams(p);
  NativeIcon glyph=new NativeIcon(this,"play",ORANGE);glyph.setClickable(false);card.addView(glyph,new LinearLayout.LayoutParams(dp(24),dp(24)));
  LinearLayout words=col();LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,-2,1);wp.leftMargin=dp(13);card.addView(words,wp);words.addView(txt(title,12,Color.WHITE,true));TextView sub=txt(subtitle,10,MUTED,false);LinearLayout.LayoutParams subp=new LinearLayout.LayoutParams(-1,-2);subp.topMargin=dp(3);words.addView(sub,subp);
  Switch toggle=new Switch(this);tintSwitch(toggle);toggle.setChecked(setting(key,fallback));card.addView(toggle);
  toggle.setOnCheckedChangeListener((button,enabled)->{if(enabled&&Build.VERSION.SDK_INT>=23&&!android.provider.Settings.canDrawOverlays(this)){appPrefs.edit().putBoolean("setting_"+key,false).apply();button.setChecked(false);Toast.makeText(this,"Allow display over other apps to use the floating player.",Toast.LENGTH_LONG).show();try{Intent permission=new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()));startActivity(permission);}catch(Exception ignored){}return;}appPrefs.edit().putBoolean("setting_"+key,enabled).apply();});
  return card;
 }
 private void renderSettingsPage(FrameLayout page){
  LinearLayout wrap=col();pad(wrap,18,4,18,18);page.addView(wrap,new FrameLayout.LayoutParams(-1,-1));
  ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);LinearLayout list=col();scroll.addView(list);wrap.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
  String[][] groups={{"APPEARANCE","compact_cards","Compact match cards","Use tighter match cards"},{"APPEARANCE","show_badges","Team badges","Show club and event badges"},{"EXPERIENCE","haptics","Haptic feedback","Light feedback on supported controls"},{"EXPERIENCE","reduce_motion","Reduce motion","Use fewer screen animations"},{"PLAYBACK","keep_awake","Keep screen awake","Prevent screen timeout while Zekify TV is open"},{"PLAYBACK","floating_player","Floating player","Allow the player to appear over other apps"},{"PLAYBACK","auto_reconnect","Auto reconnect","Retry a stream after network returns"},{"APP","confirm_exit","Confirm exit","Ask before leaving the app"},{"DATA","data_saver","Reduce badge memory","Keep cached team badges lightweight"},{"NOTIFICATIONS","kickoff_alert","Kickoff alerts","Include kickoff-time notifications"},{"DATA","auto_refresh","Refresh on network return","Reload matches after internet reconnects"}};
  String last="";for(String[] item:groups){if(!last.equals(item[0])){TextView heading=txt(item[0],10,Color.WHITE,true);heading.setLetterSpacing(.1f);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.topMargin=dp(16);hp.bottomMargin=dp(8);list.addView(heading,hp);last=item[0];}
   LinearLayout row=row();row.setBackground(sheetSurface(18));pad(row,15,13,14,13);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.bottomMargin=dp(7);list.addView(row,rp);LinearLayout words=col();row.addView(words,new LinearLayout.LayoutParams(0,-2,1));words.addView(txt(item[2],12,Color.WHITE,true));TextView sub=txt(item[3],9,MUTED,false);LinearLayout.LayoutParams subp=new LinearLayout.LayoutParams(-1,-2);subp.topMargin=dp(3);words.addView(sub,subp);Switch toggle=new Switch(this);tintSwitch(toggle);toggle.setChecked(appPrefs.getBoolean("setting_"+item[1],item[1].equals("compact_cards")||item[1].equals("show_badges")||item[1].equals("haptics")||item[1].equals("keep_awake")||item[1].equals("auto_reconnect")||item[1].equals("auto_refresh")||item[1].equals("kickoff_alert")));row.addView(toggle);toggle.setOnCheckedChangeListener((button,checked)->{appPrefs.edit().putBoolean("setting_"+item[1],checked).apply();applySettings();});
  }
  TextView cacheTitle=txt("STORAGE",10,Color.WHITE,true);LinearLayout.LayoutParams ctp=new LinearLayout.LayoutParams(-1,-2);ctp.topMargin=dp(18);ctp.bottomMargin=dp(8);list.addView(cacheTitle,ctp);
  list.addView(profileAction("Clear temporary cache","Saved reminders and settings will be kept","close",()->new AlertDialog.Builder(this).setTitle("Clear temporary cache?").setMessage("Saved reminders, settings and bug logs will not be deleted.").setNegativeButton("Cancel",null).setPositiveButton("Clear cache",(d,w)->clearTemporaryCache()).show()));
 }
 private void menu(){showDestination("profile");}
 private View menuActionRow(String title,String subtitle,String icon,Runnable action){LinearLayout item=col();item.setBackground(shape(0xff171717,18));pad(item,16,15,15,15);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);item.setLayoutParams(p);LinearLayout top=row();NativeIcon glyph=new NativeIcon(this,icon,ORANGE);top.addView(glyph,new LinearLayout.LayoutParams(dp(22),dp(22)));TextView name=txt(title,13,Color.WHITE,true);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,-2,1);np.leftMargin=dp(12);top.addView(name,np);top.addView(new NativeIcon(this,"next",MUTED),new LinearLayout.LayoutParams(dp(18),dp(18)));item.addView(top);TextView desc=txt(subtitle,10,MUTED,false);LinearLayout.LayoutParams dp0=new LinearLayout.LayoutParams(-1,-2);dp0.topMargin=dp(5);dp0.leftMargin=dp(34);item.addView(desc,dp0);item.setOnClickListener(v->action.run());return item;}
  private void recordBug(String source,Throwable error,String suppliedTrace){try{if(appPrefs==null)return;StringWriter sw=new StringWriter();if(suppliedTrace!=null)sw.append(suppliedTrace);else if(error!=null)error.printStackTrace(new PrintWriter(sw));String type=error==null?"Error":error.getClass().getSimpleName();String message=error==null?"Unknown error":String.valueOf(error.getMessage());String code="ZEK-"+Long.toString(System.currentTimeMillis(),36).toUpperCase(Locale.ROOT)+"-"+Integer.toHexString((source+type+message).hashCode()).toUpperCase(Locale.ROOT);JSONArray logs=new JSONArray();try{logs=new JSONArray(appPrefs.getString("bug_logs","[]"));}catch(Exception ignored){}JSONObject entry=new JSONObject();entry.put("code",code);entry.put("source",source);entry.put("type",type);entry.put("message",message);entry.put("time",System.currentTimeMillis());entry.put("details",sw.toString());logs.put(entry);while(logs.length()>50){JSONArray trimmed=new JSONArray();for(int i=1;i<logs.length();i++)trimmed.put(logs.get(i));logs=trimmed;}appPrefs.edit().putString("bug_logs",logs.toString()).apply();}catch(Exception ignored){}}
  private JSONArray getBugLogs(){try{return new JSONArray(appPrefs.getString("bug_logs","[]"));}catch(Exception ignored){return new JSONArray();}}
  private String bugText(JSONObject item){return "ZEKIFY TV BUG REPORT\\nCode: "+item.optString("code")+"\\nArea: "+item.optString("source")+"\\nType: "+item.optString("type")+"\\nMessage: "+item.optString("message")+"\\nTime: "+new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.getDefault()).format(new java.util.Date(item.optLong("time")))+"\\n\\n"+item.optString("details");}
  private void reportBug(JSONObject item){String body=bugText(item)+"\\n\\nPlease describe what you were doing when this happened:";try{Intent email=new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:laczekrsa@proton.me"));email.putExtra(Intent.EXTRA_SUBJECT,"Zekify TV bug report · "+item.optString("code"));email.putExtra(Intent.EXTRA_TEXT,body);startActivity(Intent.createChooser(email,"Send bug report"));}catch(Exception e){Toast.makeText(this,"No email app is available. Copy the report instead.",Toast.LENGTH_LONG).show();copyBug(bugText(item));}}
  private void copyBug(String value){android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText("Zekify TV bug report",value));Toast.makeText(this,"Bug report copied.",Toast.LENGTH_SHORT).show();}}
  private void showBugReports(){Dialog d=new Dialog(this);LinearLayout panel=col();panel.setBackground(shape(0xff101010,20));pad(panel,18,16,18,16);LinearLayout head=row();head.addView(txt("BUG REPORTS",15,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));NativeIcon close=new NativeIcon(this,"close",Color.WHITE);head.addView(close,new LinearLayout.LayoutParams(dp(34),dp(34)));close.setOnClickListener(v->d.dismiss());panel.addView(head);TextView note=txt("Saved locally on this device. Reports are only sent when you choose Report.",10,MUTED,false);LinearLayout.LayoutParams noteP=new LinearLayout.LayoutParams(-1,-2);noteP.topMargin=dp(5);panel.addView(note,noteP);ScrollView scroll=new ScrollView(this);LinearLayout list=col();LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,0,1);sp.topMargin=dp(12);panel.addView(scroll,sp);scroll.addView(list);JSONArray logs=getBugLogs();for(int i=logs.length()-1;i>=0;i--){JSONObject entry=logs.optJSONObject(i);if(entry==null)continue;LinearLayout card=col();card.setBackground(shape(PANEL,13));pad(card,12,12,12,12);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.bottomMargin=dp(8);list.addView(card,cp);card.addView(txt(entry.optString("code"),12,Color.WHITE,true));card.addView(txt(entry.optString("source")+" · "+entry.optString("type"),10,Color.WHITE,true));TextView loggedAt=txt(new java.text.SimpleDateFormat("EEE, d MMM yyyy · HH:mm:ss",Locale.getDefault()).format(new Date(entry.optLong("time"))),10,0xff9b9b9b,false);LinearLayout.LayoutParams loggedAtP=new LinearLayout.LayoutParams(-1,-2);loggedAtP.topMargin=dp(3);card.addView(loggedAt,loggedAtP);TextView message=txt(entry.optString("message"),11,MUTED,false);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=dp(4);card.addView(message,mp);LinearLayout actions=row();LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,-2);ap.topMargin=dp(9);card.addView(actions,ap);Button copy=btn("Copy code",false),full=btn("Copy log",false),send=btn("Report",true);actions.addView(copy,new LinearLayout.LayoutParams(0,dp(38),1));actions.addView(full,new LinearLayout.LayoutParams(0,dp(38),1));actions.addView(send,new LinearLayout.LayoutParams(0,dp(38),1));copy.setOnClickListener(v->copyBug(entry.optString("code")));full.setOnClickListener(v->copyBug(bugText(entry)));send.setOnClickListener(v->reportBug(entry));}if(logs.length()==0){TextView empty=txt("No errors have been logged. If something breaks, Zekify TV will save its error code here.",12,MUTED,false);pad(empty,8,24,8,24);list.addView(empty);}dialogWindow(d,panel,.92f,.78f);}
  private void dialogWindow(Dialog d,View contentView,float width,float height){if(contentView instanceof LinearLayout)((LinearLayout)contentView).setBackground(sheetSurface(22));d.setContentView(contentView);d.show();Window w=d.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setWindowAnimations(android.R.style.Animation_Dialog);w.setLayout((int)(getResources().getDisplayMetrics().widthPixels*width),(int)(getResources().getDisplayMetrics().heightPixels*height));}}
  private void clearTemporaryCache(){try{File dir=getCacheDir();File[] files=dir.listFiles();if(files!=null)for(File f:files)deleteRecursively(f);synchronized(badgeCache){badgeCache.evictAll();}appPrefs.edit().remove("matches_json").remove("matches_cached_at").apply();Toast.makeText(this,"Temporary cache cleared. Saved reminders and settings were kept.",Toast.LENGTH_LONG).show();if(matches.isEmpty())load();}catch(Exception e){recordBug("CACHE_CLEAR",e,null);Toast.makeText(this,"Could not clear all cache files.",Toast.LENGTH_LONG).show();}}
  private void deleteRecursively(File f){if(f==null||!f.exists())return;if(f.isDirectory()){File[] children=f.listFiles();if(children!=null)for(File child:children)deleteRecursively(child);}if(!f.delete())f.deleteOnExit();}
  private void showSettings(){settingsReturnDestination="profile";showDestination("settings");}
  private void tintSwitch(Switch toggle){int[][] states=new int[][]{new int[]{android.R.attr.state_checked},new int[]{-android.R.attr.state_checked}};int[] thumb=new int[]{ORANGE,0xff777777};int[] track=new int[]{0x99ff8a3d,0x66777777};android.content.res.ColorStateList thumbColors=new android.content.res.ColorStateList(states,thumb);android.content.res.ColorStateList trackColors=new android.content.res.ColorStateList(states,track);toggle.setThumbTintList(thumbColors);toggle.setTrackTintList(trackColors);}
  private boolean setting(String key,boolean fallback){return appPrefs.getBoolean("setting_"+key,fallback);}
  private void applySettings(){if(setting("keep_awake",true))getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(root!=null)root.setHapticFeedbackEnabled(setting("haptics",true));}
  private void shareInstalledApk(){
  Toast.makeText(this,"Preparing the latest Zekify TV APK…",Toast.LENGTH_SHORT).show();
  shareIo.execute(()->{
   HttpURLConnection connection=null;
   try{
    File dir=new File(getCacheDir(),"shared");if(!dir.exists()&&!dir.mkdirs())throw new IOException("Cannot create APK share folder");
    File apk=new File(dir,"Zekify TV-latest.apk");File temporary=new File(dir,"Zekify TV-latest.apk.part");boolean downloaded=false;
    try{
     connection=(HttpURLConnection)new URL("https://api.github.com/repos/iamcz3k/zekify/releases/latest").openConnection();
     connection.setConnectTimeout(10000);connection.setReadTimeout(15000);connection.setRequestProperty("Accept","application/vnd.github+json");connection.setRequestProperty("User-Agent","Zekify TV-Android");
     if(connection.getResponseCode()!=200)throw new IOException("Latest release lookup failed");
     JSONObject release;try(InputStream in=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);release=new JSONObject(out.toString("UTF-8"));}
     String version=release.optString("tag_name","latest").replaceAll("[^A-Za-z0-9._-]","");JSONArray assets=release.optJSONArray("assets");String downloadUrl="";
     if(assets!=null)for(int i=0;i<assets.length();i++){JSONObject asset=assets.optJSONObject(i);if(asset==null)continue;if(asset.optString("name","").toLowerCase(Locale.ROOT).endsWith(".apk")){downloadUrl=asset.optString("browser_download_url","");if(!downloadUrl.isEmpty())break;}}
     if(downloadUrl.isEmpty())throw new IOException("Latest release has no APK asset");
     connection.disconnect();connection=null;connection=(HttpURLConnection)new URL(downloadUrl).openConnection();connection.setConnectTimeout(15000);connection.setReadTimeout(45000);connection.setInstanceFollowRedirects(true);connection.setRequestProperty("User-Agent","Zekify TV-Android");
     if(connection.getResponseCode()!=200)throw new IOException("Latest APK download failed");
     try(InputStream in=connection.getInputStream();OutputStream out=new FileOutputStream(temporary)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
     if(!temporary.isFile()||temporary.length()<1024*1024)throw new IOException("Downloaded APK is incomplete");
     if(apk.exists())apk.delete();if(!temporary.renameTo(apk))throw new IOException("Could not finalize downloaded APK");apk.setReadable(true,false);downloaded=true;appPrefs.edit().putString("last_shared_apk_version",version).apply();
    }catch(Exception releaseError){
     if(temporary.exists())temporary.delete();File installed=new File(getApplicationInfo().sourceDir);
     if(!installed.isFile()||installed.length()<1024*1024)throw releaseError;
     if(apk.exists())apk.delete();try(InputStream in=new FileInputStream(installed);OutputStream out=new FileOutputStream(apk)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}apk.setReadable(true,false);
    }finally{if(connection!=null)connection.disconnect();}
    if(!apk.isFile()||apk.length()<1024*1024)throw new IOException("APK file is empty");
    Uri uri=FileProvider.getUriForFile(this,getPackageName()+".fileprovider",apk);
    Intent send=new Intent(Intent.ACTION_SEND);send.setType("application/vnd.android.package-archive");send.putExtra(Intent.EXTRA_STREAM,uri);send.setClipData(ClipData.newUri(getContentResolver(),"Zekify TV APK",uri));send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    final String label=downloaded?"Latest release APK ready to share.":"Latest release unavailable. Shared the installed APK instead.";
    runOnUiThread(()->{Toast.makeText(this,label,Toast.LENGTH_SHORT).show();try{startActivity(Intent.createChooser(send,"Share Zekify TV APK"));}catch(Exception e){Toast.makeText(this,"No app can share APK files on this device.",Toast.LENGTH_LONG).show();}});
   }catch(Exception e){runOnUiThread(()->Toast.makeText(this,"Could not prepare the APK: "+(e.getMessage()==null?"unknown error":e.getMessage()),Toast.LENGTH_LONG).show());}
  });
 }
 private View socialRow(String icon,String label,String value,String url,Dialog dialog){
  LinearLayout item=row();item.setBackground(shape(0xff191919,14));pad(item,13,11,13,11);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(62));p.bottomMargin=dp(8);item.setLayoutParams(p);
  NativeIcon mark=new NativeIcon(this,icon,Color.WHITE);item.addView(mark,new LinearLayout.LayoutParams(dp(25),dp(25)));LinearLayout words=col();LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,-2,1);wp.leftMargin=dp(13);item.addView(words,wp);words.addView(txt(label,13,Color.WHITE,true));TextView val=txt(value,10,MUTED,false);LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,-2);vp.topMargin=dp(3);words.addView(val,vp);NativeIcon arrow=new NativeIcon(this,"next",ORANGE);item.addView(arrow,new LinearLayout.LayoutParams(dp(19),dp(19)));
  item.setOnClickListener(v->{try{Intent i=url.startsWith("mailto:")?new Intent(Intent.ACTION_SENDTO,Uri.parse(url)):new Intent(Intent.ACTION_VIEW,Uri.parse(url));startActivity(i);}catch(Exception ignored){} });return item;
 }
 private JSONObject request(String path)throws Exception{
  Exception last=null;
  for(int attempt=0;attempt<2;attempt++){
   HttpURLConnection connection=null;
   try{
    connection=(HttpURLConnection)new URL(API+path).openConnection();
    connection.setConnectTimeout(8000);connection.setReadTimeout(12000);connection.setUseCaches(false);
    connection.setRequestProperty("Accept","application/json");
    int code=connection.getResponseCode();
    InputStream stream=code>=400?connection.getErrorStream():connection.getInputStream();
    ByteArrayOutputStream output=new ByteArrayOutputStream();
    if(stream!=null){try(InputStream in=stream){byte[] buffer=new byte[8192];int count;while((count=in.read(buffer))!=-1)output.write(buffer,0,count);}}
    if(code>=500||code==429){last=new IOException("Temporary service error "+code);if(attempt==0){try{Thread.sleep(350);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw interrupted;}continue;}throw last;}
    if(code>=400)throw new IOException("Service error "+code);
    return new JSONObject(output.toString("UTF-8"));
   }catch(IOException e){last=e;if(e instanceof UnknownHostException){throw e;}if(attempt==0&&!(e.getMessage()!=null&&e.getMessage().startsWith("Service error "))){try{Thread.sleep(350);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw interrupted;}}else throw e;}
   finally{if(connection!=null)connection.disconnect();}
  }
  throw last==null?new IOException("Request failed"):last;
 }
 private void load(){
  final String sport=selectedSport;
  if(!hasInternetConnection()){
   internetReachable=false;matchesLoading.set(false);matchesError="";
   if(matches.isEmpty())restoreCachedMatches(sport);
   if(startupSyncActive){startupMatchesReady=true;startupMatchesSucceeded=false;maybeFinishStartupSync();}
   if(matches.isEmpty())showOfflineGate();
   else{selectDefaultTabForMatches();renderLeagues();if("discover".equals(destination))refreshDiscoverResults();else render();}
   return;
  }
  internetReachable=true;
  final int generation=++matchesGeneration;
  if(matches.isEmpty())restoreCachedMatches(sport);
  matchesLoading.set(true);matchesError="";
  if("home".equals(destination))render();else if("discover".equals(destination))refreshDiscoverResults();
  apiIo.execute(()->{
   try{
    JSONObject p=request("/api/public/football-streams?mode=matches&sport="+URLEncoder.encode(sport,"UTF-8"));
    JSONArray a=p.optJSONArray("data");
    if(a==null){
     JSONObject nested=p.optJSONObject("data");
     if(nested!=null){a=nested.optJSONArray("matches");if(a==null)a=nested.optJSONArray("events");if(a==null)a=nested.optJSONArray("fixtures");if(a==null)a=nested.optJSONArray("results");}
     if(a==null)a=p.optJSONArray("matches");if(a==null)a=p.optJSONArray("events");if(a==null)a=p.optJSONArray("fixtures");if(a==null)a=p.optJSONArray("results");
     if(a==null){JSONObject payload=p.optJSONObject("payload");if(payload!=null){a=payload.optJSONArray("matches");if(a==null)a=payload.optJSONArray("events");if(a==null)a=payload.optJSONArray("fixtures");if(a==null)a=payload.optJSONArray("results");}}
    }
    if(a==null)throw new IOException(firstNonEmpty(p,"message","error","detail").isEmpty()?"No match list was returned for "+sport:firstNonEmpty(p,"message","error","detail"));
    if(p.has("success")&&!p.optBoolean("success")&&!p.optBoolean("ok"))throw new IOException(firstNonEmpty(p,"message","error","detail").isEmpty()?"The sports feed returned an unsuccessful response":firstNonEmpty(p,"message","error","detail"));
    ArrayList<JSONObject> fresh=new ArrayList<>();
    for(int i=0;i<a.length();i++){JSONObject item=a.optJSONObject(i);if(item!=null)fresh.add(item);}
    // Empty results are valid: this sport may simply have no fixtures right now.
    JSONArray persisted=new JSONArray();for(JSONObject item:fresh)persisted.put(item);
    appPrefs.edit().putString("matches_json_"+sport.toLowerCase(Locale.ROOT),persisted.toString()).putLong("matches_cached_at_"+sport,System.currentTimeMillis()).apply();
    backgroundSyncAttempts=0;
    runOnUiThread(()->{
     if(generation!=matchesGeneration||!sport.equals(selectedSport)||isFinishing()||isDestroyed())return;
     matchesLoading.set(false);matchesError="";internetReachable=true;
     matches.clear();matches.addAll(fresh);
     selectDefaultTabForMatches();renderLeagues();
     if("discover".equals(destination))refreshDiscoverResults();else render();
     startupMatchesReady=true;startupMatchesSucceeded=true;maybeFinishStartupSync();if(!startupSyncActive)openPendingMatchIfAvailable();
    });
   }catch(Exception error){
    recordBug("MATCH_LOAD_"+sport,error,null);
    String failure=error.getMessage()==null?"The latest matches could not be loaded":error.getMessage();
    runOnUiThread(()->{
     if(generation!=matchesGeneration||!sport.equals(selectedSport)||isFinishing()||isDestroyed())return;
     matchesLoading.set(false);
     if(matches.isEmpty())restoreCachedMatches(sport);
     matchesError=matches.isEmpty()?failure:"";
     internetReachable=hasInternetConnection();
     boolean startupAttempt=startupSyncActive;startupMatchesReady=true;startupMatchesSucceeded=false;maybeFinishStartupSync();
     if("discover".equals(destination))refreshDiscoverResults();else render();
     if(startupAttempt||matches.isEmpty()&&!internetReachable)showOfflineGate();else hideOfflineGate();
     if(!matches.isEmpty()&&appForeground)Toast.makeText(this,"Showing saved "+sport+" matches while refreshing.",Toast.LENGTH_SHORT).show();
     if(backgroundSyncAttempts<3&&appForeground&&hasInternetConnection()){
      int retryDelay=15000*(++backgroundSyncAttempts);
      inlineNetworkHandler.postDelayed(()->{if(!isFinishing()&&!isDestroyed()&&appForeground&&sport.equals(selectedSport)&&hasInternetConnection())load();},retryDelay);
     }
    });
   }
  });
 }
 private static final String[][] SPORTS={
  {"football","Football"},{"basketball","Basketball"},{"tennis","Tennis"},{"cricket","Cricket"},
  {"rugby","Rugby"},{"motor-sports","Motorsport"},{"hockey","Hockey"},{"volleyball","Volleyball"},
  {"baseball","Baseball"},{"american-football","Am. Football"},{"badminton","Badminton"},{"fight","Fighting"},
  {"cycling","Cycling"},{"handball","Handball"},{"australian-football","Aussie Rules"}
 };
 private String sportLabel(){for(String[] sport:SPORTS)if(sport[0].equals(selectedSport))return sport[1].toUpperCase(Locale.ROOT);return "SPORTS";}
 private String sportAsset(String key){switch(key){
  case "football":return "football";case "motor-sports":return "motor-sports";case "rugby":return "rugby";
  case "american-football":return "american-football";case "australian-football":return "australian-football";
  case "cricket":return "cricket";case "hockey":return "hockey";case "badminton":return "badminton";
  case "baseball":return "baseball";case "volleyball":return "volleyball";case "fight":return "fight";
  case "cycling":return "cycling";case "handball":return "handball";case "basketball":return "basketball";
  case "tennis":return "tennis";default:return "football";
 }}
 private void applySportIcon(ImageView target,Bitmap bitmap,String key){if(target==null||bitmap==null||!key.equals(target.getTag()))return;target.setImageBitmap(bitmap);}
 private void loadSportIcon(ImageView target,String key){
  if(target==null)return;target.setTag(key);Bitmap cached;synchronized(sportIconCache){cached=sportIconCache.get(key);}
  if(cached!=null){applySportIcon(target,cached,key);return;}
  imageIo.execute(()->{Bitmap bitmap=null;try(InputStream input=getAssets().open("sports/"+sportAsset(key)+".svg")){
    SVG svg=SVG.getFromInputStream(input);svg.setDocumentWidth(96f);svg.setDocumentHeight(96f);
    bitmap=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);svg.renderToCanvas(canvas);
    synchronized(sportIconCache){sportIconCache.put(key,bitmap);}
  }catch(Exception error){android.util.Log.w("Zekify TV","Sport icon unavailable: "+key,error);}
  final Bitmap result=bitmap;if(result!=null&&!isFinishing())runOnUiThread(()->{if(key.equals(target.getTag()))applySportIcon(target,result,key);});
  });
 }
 private String sportGlyph(String key){switch(key){
  case "football":return "⚽";case "basketball":return "🏀";case "tennis":return "🎾";case "baseball":return "⚾";
  case "cricket":return "🏏";case "motor-sports":return "🏎";case "rugby":return "🏉";case "american-football":return "🏈";
  case "australian-football":return "🏉";case "hockey":return "🏒";case "badminton":return "🏸";case "volleyball":return "🏐";
  case "fight":return "🥊";case "cycling":return "🚴";case "handball":return "🤾";default:return "🏆";
 }}
 private void renderSports(){
  if(sportRow==null)return;sportRow.removeAllViews();
  for(String[] sport:SPORTS){
   final String key=sport[0],label=sport[1];boolean active=key.equals(selectedSport);
   LinearLayout chip=row();chip.setGravity(Gravity.CENTER_VERTICAL);chip.setBackground(chipSurface(active));pad(chip,10,0,11,0);
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(34));p.rightMargin=dp(7);sportRow.addView(chip,p);
   FrameLayout iconFrame=new FrameLayout(this);iconFrame.setBackgroundColor(Color.TRANSPARENT);iconFrame.setClipToOutline(false);pad(iconFrame,1,1,1,1);
   chip.addView(iconFrame,new LinearLayout.LayoutParams(dp(20),dp(20)));
   ImageView sportImage=new ImageView(this);sportImage.setScaleType(ImageView.ScaleType.FIT_CENTER);iconFrame.addView(sportImage,new FrameLayout.LayoutParams(-1,-1));loadSportIcon(sportImage,key);
   TextView title=txt(label,12,active?TEXT_PRIMARY:TEXT_SECONDARY,active);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-2,-2);tp.leftMargin=dp(7);chip.addView(title,tp);
   chip.setContentDescription(label);chip.setOnClickListener(v->{v.animate().scaleX(.97f).scaleY(.97f).setDuration(75).withEndAction(()->v.animate().scaleX(1f).scaleY(1f).setDuration(130).start()).start();selectSport(key);});
  }
 }
  private void selectSport(String sport){
  if(sport==null||sport.equals(selectedSport))return;
  selectedSport=sport;matchesGeneration++;matchesLoading.set(false);matchesError="";query="";league="All";selected=null;detail=null;selectedSources=null;
  matches.clear();restoreCachedMatches(sport);selectDefaultTabForMatches();
  if(sportTitle!=null)sportTitle.setText(sportLabel());renderSports();renderLeagues();if("discover".equals(destination))refreshDiscoverResults();else render();
  if(content!=null){content.animate().cancel();content.setAlpha(1f);}
  if(matches.isEmpty()||fixtureCacheIsStale(sport))load();
 }
 private boolean fixtureCacheIsStale(String sport){
  if(appPrefs==null||sport==null||sport.trim().isEmpty())return true;
  long cachedAt=appPrefs.getLong("matches_cached_at_"+sport.toLowerCase(Locale.ROOT),0L);
  return cachedAt<=0L||System.currentTimeMillis()-cachedAt>120000L;
 }
 private boolean restoreCachedMatches(String sport){
  if(appPrefs==null||sport==null||sport.trim().isEmpty())return false;
  String normalized=sport.toLowerCase(Locale.ROOT),key="matches_json_"+normalized,stampKey="matches_cached_at_"+normalized;
  long cachedAt=appPrefs.getLong(stampKey,0L);
  if(cachedAt<=0L||System.currentTimeMillis()-cachedAt>120000L){appPrefs.edit().remove(key).remove(stampKey).apply();return false;}
  try{String raw=appPrefs.getString(key,null);if(raw==null||raw.isEmpty())return false;JSONArray saved=new JSONArray(raw);if(saved.length()==0)return false;matches.clear();for(int i=0;i<saved.length();i++){JSONObject item=saved.optJSONObject(i);if(item!=null)matches.add(item);}return !matches.isEmpty();}catch(Exception error){android.util.Log.w("Zekify TV","Could not restore cached fixtures for "+sport,error);appPrefs.edit().remove(key).remove(stampKey).apply();return false;}
 }
 private String firstNonEmpty(JSONObject source,String... keys){if(source==null)return "";for(String key:keys){String value=source.optString(key,"").trim();if(!value.isEmpty()&&!"null".equalsIgnoreCase(value))return value;}return "";}
 private String team(JSONObject m,String side){if(m==null)return "";JSONObject teams=m.optJSONObject("teams"),t=teams==null?null:teams.optJSONObject(side);if(t==null)t=m.optJSONObject(side);if(t==null)t=m.optJSONObject(side+"Team");if(t==null)t=m.optJSONObject(side.toLowerCase(Locale.ROOT)+"_team");String name=t==null?"":firstNonEmpty(t,"name","teamName","team_name","displayName");return name.equalsIgnoreCase("null")?"":name;}
 private boolean hasTeamPair(JSONObject m){return !team(m,"home").isEmpty()&&!team(m,"away").isEmpty();}
 private boolean eventStyle(JSONObject m){String category=m==null?"":m.optString("category","");return category.equals("cycling")||category.equals("motor-sports")||category.equals("golf")||category.equals("darts")||!hasTeamPair(m);}
 private String matchTitle(JSONObject m){String title=firstNonEmpty(m,"eventName","title","name");if(!title.isEmpty())return title.replaceAll("(?i)\\s+vs\\.?\\s+"," • ");String h=team(m,"home"),a=team(m,"away");return !h.isEmpty()&&!a.isEmpty()?h+" • "+a:leagueName(m);}
 private String normalizeBadgeUrl(String value){if(value==null)return "";String u=value.trim();if(u.isEmpty()||"null".equalsIgnoreCase(u))return "";if(u.startsWith("//"))return "https:"+u;if(u.startsWith("data:image/"))return u;try{if(u.startsWith("/"))return new URL(new URL(API),u).toString();if(!u.matches("(?i)^https?://.*"))return "";return new URL(u).toString();}catch(Exception ignored){return "";}}
 private String badgeFromObject(JSONObject object,String... keys){if(object==null)return "";for(String key:keys){Object raw=object.opt(key);if(raw instanceof String){String value=normalizeBadgeUrl((String)raw);if(!value.isEmpty())return value;}else if(raw instanceof JSONObject){JSONObject nested=(JSONObject)raw;String value=normalizeBadgeUrl(firstNonEmpty(nested,"url","src","image","imageUrl","image_url","logo","logoUrl","logo_url","badge","badgeUrl","badge_url","crest","crestUrl","crest_url","thumbnail","icon","href","original","large","medium"));if(!value.isEmpty())return value;}}return "";}
 private String eventBadgeUrl(JSONObject m){String value=badgeFromObject(m,"eventBadge","event_badge","eventLogo","event_logo","leagueLogo","league_logo","leagueBadge","league_badge","poster","posterUrl","image","imageUrl","logo","badge");if(!value.isEmpty())return value;JSONObject event=m==null?null:m.optJSONObject("event"),competition=m==null?null:m.optJSONObject("competition"),leagueObject=m==null?null:m.optJSONObject("leagueData"),tournament=m==null?null:m.optJSONObject("tournament");value=badgeFromObject(event,"badge","logo","image","poster","thumbnail");if(!value.isEmpty())return value;value=badgeFromObject(competition,"badge","logo","image","poster","thumbnail");if(!value.isEmpty())return value;value=badgeFromObject(leagueObject,"badge","logo","image","poster");if(!value.isEmpty())return value;return badgeFromObject(tournament,"badge","logo","image","poster");}
 private String leagueName(JSONObject m){String s=firstNonEmpty(m,"league","competitionName","competition_name","tournamentName","tournament_name");JSONObject c=m==null?null:m.optJSONObject("competition");if(s.isEmpty())s=firstNonEmpty(c,"name","title","displayName");if(s.isEmpty()){JSONObject l=m==null?null:m.optJSONObject("leagueData");s=firstNonEmpty(l,"name","title","displayName","league");}return s.trim().isEmpty()?"Other competitions":s.trim();}
 private void renderLeagues(){
  if(leagueRow==null)return;leagueRow.removeAllViews();LinkedHashSet<String> ls=new LinkedHashSet<>();ls.add("All");for(JSONObject m:matches)ls.add(leagueName(m));
  for(String value:ls){final String item=value;boolean active=item.equals(league);TextView chip=txt(item,9,active?Color.WHITE:0xffb7b7b7,true);chip.setGravity(Gravity.CENTER);chip.setBackground(chipSurface(active));pad(chip,13,0,13,0);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(34));p.rightMargin=dp(7);leagueRow.addView(chip,p);chip.setOnClickListener(v->{league=item;renderLeagues();render();});}
 }
  private boolean isTvProductFlavor(){
   String flavor=BuildConfig.FLAVOR==null?"":BuildConfig.FLAVOR.toLowerCase(Locale.ROOT);
   return flavor.equals("tv")||flavor.equals("firetv");
  }
  private void applyTvRemoteFocus(View node,java.util.ArrayList<View> focusTargets){
   if(node==null||node.getVisibility()!=View.VISIBLE)return;
   if(node.isClickable()&&node.getWidth()>0&&node.getHeight()>0){
    node.setFocusable(true);node.setFocusableInTouchMode(false);focusTargets.add(node);
    if(Build.VERSION.SDK_INT>=23){
     android.graphics.drawable.GradientDrawable focused=new android.graphics.drawable.GradientDrawable();
     focused.setColor(Color.TRANSPARENT);focused.setCornerRadius(dp(10));focused.setStroke(dp(2),0xfffb7a48);
     android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
     states.addState(new int[]{android.R.attr.state_focused},focused);
     states.addState(new int[]{},new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
     node.setForeground(states);
    }
   }
   if(node instanceof ViewGroup){ViewGroup group=(ViewGroup)node;for(int i=0;i<group.getChildCount();i++)applyTvRemoteFocus(group.getChildAt(i),focusTargets);}
  }
  private void scheduleTvRemoteFocus(){
   if(!isTvProductFlavor())return;
   getWindow().getDecorView().postDelayed(()->{
    if(isFinishing()||isDestroyed())return;
    java.util.ArrayList<View> targets=new java.util.ArrayList<>();
    applyTvRemoteFocus(getWindow().getDecorView(),targets);
    if(getCurrentFocus()==null&&!targets.isEmpty())targets.get(0).requestFocus();
   },90L);
  }
  private void render(){
   try{renderContent();scheduleTvRemoteFocus();}
   catch(RuntimeException error){
    if(appPrefs!=null){StringWriter trace=new StringWriter();error.printStackTrace(new PrintWriter(trace));appPrefs.edit().putString("last_render_error",trace.toString()).putLong("last_render_error_at",System.currentTimeMillis()).apply();recordBug("MATCH_RENDER",error,trace.toString());}
    if(selected!=null){LinearLayout failed=col();failed.setGravity(Gravity.CENTER);failed.setBackgroundColor(BG);pad(failed,24,24,24,24);TextView title=txt("Match details could not be displayed",16,Color.WHITE,true);title.setGravity(Gravity.CENTER);failed.addView(title);TextView reason=txt(error.getClass().getSimpleName()+": "+String.valueOf(error.getMessage()),10,MUTED,false);reason.setGravity(Gravity.CENTER);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(8);failed.addView(reason,rp);Button retry=btn("Reload match",true);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(46));bp.topMargin=dp(18);failed.addView(retry,bp);retry.setOnClickListener(v->retrySelectedMatch());Button back=btn("Back to matches",false);LinearLayout.LayoutParams backP=new LinearLayout.LayoutParams(-1,dp(44));backP.topMargin=dp(8);failed.addView(back,backP);back.setOnClickListener(v->returnHomeFromMiniPlayer());root=failed;setAnimatedScreen(failed);}
    else if(content!=null){content.removeAllViews();TextView failed=txt("Match list could not be displayed. Tap to reload.",13,MUTED,false);pad(failed,12,28,12,28);failed.setOnClickListener(v->load());content.addView(failed);}
    android.util.Log.e("Zekify TV","Match rendering failed",error);
   }
  }
  private String[] matchStatusValues(JSONObject match){
   if(match==null)return new String[0];
   String[] keys={"status","statusShort","status_short","matchStatus","match_status","state","phase","period"};
   ArrayList<String> values=new ArrayList<>();
   for(String key:keys){Object raw=match.opt(key);if(raw instanceof JSONObject){JSONObject nested=(JSONObject)raw;String value=firstNonEmpty(nested,"short","code","name","description","status");if(!value.isEmpty())values.add(value);}else if(raw!=null&&!JSONObject.NULL.equals(raw)){String value=String.valueOf(raw).trim();if(!value.isEmpty()&&!"null".equalsIgnoreCase(value))values.add(value);}}
   return values.toArray(new String[0]);
  }
  private boolean isFinishedMatch(JSONObject match){
   if(match==null)return false;
   for(String raw:matchStatusValues(match)){String value=raw.trim().toLowerCase(Locale.ROOT).replace('_',' ').replace('-',' ');if(value.equals("ft")||value.equals("aet")||value.equals("pen")||value.equals("finished")||value.equals("ended")||value.equals("full time")||value.equals("complete")||value.equals("completed")||value.equals("final")||value.equals("final/ot")||value.equals("cancelled")||value.equals("canceled")||value.equals("abandoned")||value.equals("walkover"))return true;}
   return false;
  }
  private boolean isLiveMatch(JSONObject match){
   if(match==null||isFinishedMatch(match))return false;
   String[] values=matchStatusValues(match);
   for(String raw:values){String value=raw.trim().toLowerCase(Locale.ROOT).replace('_',' ').replace('-',' ');if(value.equals("ns")||value.equals("not started")||value.equals("scheduled")||value.equals("upcoming")||value.equals("postponed")||value.equals("delayed")||value.equals("tbd")||value.equals("cancelled")||value.equals("canceled"))return false;}
   for(String key:new String[]{"isLive","is_live","live","inPlay","in_play"}){Object raw=match.opt(key);if(Boolean.TRUE.equals(raw)||"true".equalsIgnoreCase(String.valueOf(raw)))return true;}
   for(String raw:values){String value=raw.trim().toLowerCase(Locale.ROOT).replace('_',' ').replace('-',' ');
    if(value.equals("live")||value.equals("in play")||value.equals("inplay")||value.equals("in progress")||value.equals("live now")||value.equals("playing")||value.equals("ongoing")||value.equals("started")||value.equals("1h")||value.equals("2h")||value.equals("ht")||value.equals("half time")||value.equals("1st half")||value.equals("2nd half")||value.equals("q1")||value.equals("q2")||value.equals("q3")||value.equals("q4")||value.equals("1q")||value.equals("2q")||value.equals("3q")||value.equals("4q")||value.equals("break")||value.equals("innings break")||value.equals("1st innings")||value.equals("2nd innings")||value.equals("3rd innings")||value.equals("4th innings")||value.matches("set [1-5]")||value.matches("period [1-9]")||value.matches("quarter [1-9]"))return true;
   }
   return false;
  }
  private void selectDefaultTabForMatches(){
   boolean hasLive=false;
   for(JSONObject match:matches){if(match!=null&&!isFinishedMatch(match)&&isLiveMatch(match)){hasLive=true;break;}}
   String preferred=hasLive?"live":"upcoming";
   boolean changed=!preferred.equals(tab);
   tab=preferred;
   if(changed&&root!=null&&selected==null&&"home".equals(destination))home();
  }
  private View skeletonBlock(int widthDp,int heightDp,int radiusDp){View block=new View(this);block.setBackground(shape(0xff292929,radiusDp));block.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp),dp(heightDp)));return block;}
  private void addMatchSkeletons(){for(int i=0;i<5;i++){LinearLayout card=col();card.setBackground(shape(0xff111111,16));pad(card,12,10,12,10);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.bottomMargin=dp(8);content.addView(card,cp);LinearLayout meta=row();meta.setGravity(Gravity.CENTER_VERTICAL);meta.addView(skeletonBlock(96,7,8));View spacer=new View(this);meta.addView(spacer,new LinearLayout.LayoutParams(0,1,1));meta.addView(skeletonBlock(38,14,12));card.addView(meta);LinearLayout teams=row();teams.setGravity(Gravity.CENTER_VERTICAL);teams.setBaselineAligned(false);pad(teams,0,7,0,6);teams.addView(skeletonBlock(32,32,16));LinearLayout left=col();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(6);left.addView(skeletonBlock(88,10,8));left.addView(skeletonBlock(54,7,8),new LinearLayout.LayoutParams(dp(54),dp(7)));teams.addView(left,lp);LinearLayout centre=col();centre.setGravity(Gravity.CENTER);centre.addView(skeletonBlock(36,10,8));LinearLayout.LayoutParams centreP=new LinearLayout.LayoutParams(dp(54),dp(36));teams.addView(centre,centreP);LinearLayout right=col();right.setGravity(Gravity.RIGHT);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,-2,1);right.addView(skeletonBlock(84,10,8));right.addView(skeletonBlock(50,7,8),new LinearLayout.LayoutParams(dp(50),dp(7)));teams.addView(right,rp);teams.addView(skeletonBlock(32,32,16));card.addView(teams);LinearLayout footer=row();footer.setGravity(Gravity.CENTER);footer.addView(skeletonBlock(68,6,8));LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,-2);fp.topMargin=dp(2);card.addView(footer,fp);android.animation.ObjectAnimator shimmer=android.animation.ObjectAnimator.ofFloat(card,"alpha",0.62f,1f);shimmer.setDuration(900L);shimmer.setStartDelay(i*110L);shimmer.setRepeatCount(android.animation.ValueAnimator.INFINITE);shimmer.setRepeatMode(android.animation.ValueAnimator.REVERSE);shimmer.start();}}
  private void renderContent(){
   if(selected!=null&&!sourceChoicePending){renderMatchScreen();return;}
   if(!"home".equals(destination))return;
   updateMatchTabCounts();
   pruneStartedScheduledMatches();if(content==null)return;content.removeAllViews();
   if(matches.isEmpty()&&(startupSyncActive&&!startupMatchesReady||matchesLoading.get())){addMatchSkeletons();return;}
   int available=0;for(JSONObject m:matches){if(m!=null&&isLiveMatch(m))available++;}
   ArrayList<JSONObject> visibleMatches=new ArrayList<>();
   for(JSONObject match:matches){if(match==null)continue;try{
    String status=isLiveMatch(match)?"live":(isFinishedMatch(match)?"finished":"upcoming");
    if(query.isEmpty()&&!homeSearchOpen&&(!status.equals(tab)||(!league.equals("All")&&!league.equals(leagueName(match)))))continue;
    String hay=(match.optString("title")+" "+matchTitle(match)+" "+leagueName(match)+" "+team(match,"home")+" "+team(match,"away")).toLowerCase(Locale.ROOT);
    if(!hay.contains(query))continue;visibleMatches.add(match);
   }catch(RuntimeException cardError){android.util.Log.w("Zekify TV","Skipped malformed match card",cardError);}}
   if("live".equals(tab))sortMatchesByPriority(visibleMatches);
   int shown=0;for(JSONObject match:visibleMatches){if(shown>=48)break;content.addView(matchCard(match));shown++;}
   if(shown==0){if(matches.isEmpty()&&matchesLoading.get()){addMatchSkeletons();}else{LinearLayout empty=col();empty.setGravity(Gravity.CENTER);empty.setBackground(shape(0xff151515,24));pad(empty,20,26,20,26);LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,-2);ep.topMargin=dp(8);content.addView(empty,ep);TextView title=txt(query.isEmpty()?(tab.equals("live")?"No live matches right now":"No upcoming matches found"):"No matches found",15,Color.WHITE,true);title.setGravity(Gravity.CENTER);empty.addView(title);TextView note=txt(query.isEmpty()?(tab.equals("live")?"When a match goes live, it will appear here.":"Try another competition or sport."):"Try another team, league or search term.",11,MUTED,false);note.setGravity(Gravity.CENTER);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=dp(6);empty.addView(note,np);}}
   if(matchesScroll!=null)matchesScroll.postDelayed(this::loadVisibleBadges,80L);
  }
   private void renderMatchScreen(){pendingMotionKind="match-open";
    LinearLayout screen=col();screen.setBackgroundColor(BG);
    View miniPlayer=buildInlinePlayer();screen.addView(miniPlayer,new LinearLayout.LayoutParams(-1,-2));

    ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);scroll.setClipToPadding(false);scroll.setClipChildren(false);scroll.setPadding(0,0,0,Math.max(0,systemBottomInset));
    LinearLayout scrollContent=col();pad(scrollContent,16,14,16,28);
    TextView sourceHeading=txt("AVAILABLE SOURCES",10,Color.WHITE,true);sourceHeading.setLetterSpacing(.1f);scrollContent.addView(sourceHeading);
    HorizontalScrollView sourceScroll=new HorizontalScrollView(this);sourceScroll.setHorizontalScrollBarEnabled(false);sourceScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
    inlineSources=row();pad(inlineSources,0,9,0,8);sourceScroll.addView(inlineSources);LinearLayout.LayoutParams sourceParams=new LinearLayout.LayoutParams(-1,-2);sourceParams.bottomMargin=dp(12);scrollContent.addView(sourceScroll,sourceParams);
    renderMiniSources();
    TextView recommendations=txt("MORE TO WATCH",10,Color.WHITE,true);LinearLayout.LayoutParams recP=new LinearLayout.LayoutParams(-1,-2);recP.topMargin=dp(4);recP.bottomMargin=dp(8);scrollContent.addView(recommendations,recP);
    ArrayList<JSONObject> liveRecommendations=new ArrayList<>(),upcomingRecommendations=new ArrayList<>();
    long now=System.currentTimeMillis();
    for(JSONObject item:matches){
     if(item==null||item.optString("id").equals(selected.optString("id")))continue;
     if(isLiveMatch(item))liveRecommendations.add(item);
     else if(!isFinishedMatch(item)){long kickoff=item.optLong("date",0L);if(kickoff<=0L||kickoff>now)upcomingRecommendations.add(item);}
    }
    sortMatchesByPriority(liveRecommendations);
    Collections.sort(upcomingRecommendations,(a,b)->{long da=a.optLong("date",Long.MAX_VALUE),db=b.optLong("date",Long.MAX_VALUE);if(da<=0L)da=Long.MAX_VALUE;if(db<=0L)db=Long.MAX_VALUE;return Long.compare(da,db);});
    ArrayList<JSONObject> recommendationsList=new ArrayList<>(12);
    for(JSONObject item:liveRecommendations){if(recommendationsList.size()>=12)break;recommendationsList.add(item);}
    for(JSONObject item:upcomingRecommendations){if(recommendationsList.size()>=12)break;recommendationsList.add(item);}
    int shown=0;for(JSONObject item:recommendationsList){View recommendedCard=matchCard(item,popularScore(item)>0);scrollContent.addView(recommendedCard);loadBadgesIn(recommendedCard);shown++;}
    if(shown==0){TextView empty=txt("No other matches available yet.",11,MUTED,false);pad(empty,8,16,8,16);scrollContent.addView(empty);}
    safeScrollAdd(scroll,scrollContent);screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    root=screen;setAnimatedScreen(screen);
   }
 
 private void configureTeamName(TextView name){
   name.setSingleLine(true);
   name.setMaxLines(1);
   name.setEllipsize(TextUtils.TruncateAt.MARQUEE);
   name.setMarqueeRepeatLimit(-1);
   name.setHorizontallyScrolling(true);
   name.setHorizontalFadingEdgeEnabled(true);
   name.setFadingEdgeLength(dp(10));
   name.setFocusable(false);
   name.setSelected(true);
   name.setIncludeFontPadding(false);
   androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
     name,9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP
   );
  }
  private View matchCard(JSONObject m){return matchCard(m,false);}
 private View matchCard(JSONObject m,boolean featured){
  android.util.DisplayMetrics cardMetrics=getResources().getDisplayMetrics();
  float cardWidthDp=cardMetrics.widthPixels/Math.max(1f,cardMetrics.density);
  int teamBadgeSize=cardWidthDp<360f?25:27;
  int centreWidth=cardWidthDp<360f?48:54;
  boolean live=isLiveMatch(m),finished=isFinishedMatch(m),upcoming=!live&&!finished;

  AnimatedMatchCardLayout card=new AnimatedMatchCardLayout(this,0xFF172234,dp(16));card.setOrientation(LinearLayout.VERTICAL);
  card.setElevation(0f);
  pad(card,9,5,9,5);
  LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);
  cp.bottomMargin=dp(5);
  card.setLayoutParams(cp);

  // Competition title is deliberately centered, matching the original match-card hierarchy.
  FrameLayout meta=new FrameLayout(this);
  meta.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(16)));
  TextView leagueLabel=txt(leagueName(m).toUpperCase(Locale.ROOT),11,TEXT_PRIMARY,true);
  configureTeamName(leagueLabel);
  leagueLabel.setGravity(Gravity.CENTER);
  leagueLabel.setSingleLine(true);
  leagueLabel.setEllipsize(TextUtils.TruncateAt.END);
  leagueLabel.setLetterSpacing(.01f);
  FrameLayout.LayoutParams leagueP=new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER);
  meta.addView(leagueLabel,leagueP);
  if(upcoming){
   NativeIcon bell=new NativeIcon(this,isMatchScheduled(m)?"bell-on":"bell",isMatchScheduled(m)?ORANGE:MUTED);
   bell.setContentDescription(isMatchScheduled(m)?"Remove match reminder":"Notify me about this match");
   FrameLayout.LayoutParams bellP=new FrameLayout.LayoutParams(dp(20),dp(20),Gravity.END|Gravity.CENTER_VERTICAL);
   meta.addView(bell,bellP);
   bell.setOnClickListener(v->{toggleMatchReminder(m);bell.setIconColor(isMatchScheduled(m)?ORANGE:MUTED);});
  }
  card.addView(meta);

  if(!eventStyle(m)){
   LinearLayout teams=row();
   teams.setGravity(Gravity.CENTER_VERTICAL);
   teams.setBaselineAligned(false);
   pad(teams,0,3,0,2);
   View homeBadge=teamBadge(m,"home");
   teams.addView(homeBadge,new LinearLayout.LayoutParams(dp(teamBadgeSize),dp(teamBadgeSize)));
   TextView home=txt(team(m,"home"),11,TEXT_PRIMARY,true);
   configureTeamName(home);
   home.setSingleLine(true);
   home.setMaxLines(1);
   home.setIncludeFontPadding(false);
   home.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
   LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,dp(30),1f);
   hp.leftMargin=dp(7);
   teams.addView(home,hp);

   LinearLayout centre=col();
   centre.setGravity(Gravity.CENTER);
   centre.setClipChildren(false);
   centre.setClipToPadding(false);
   LinearLayout.LayoutParams centreP=new LinearLayout.LayoutParams(dp(centreWidth),dp(34));
   teams.addView(centre,centreP);
   if(live){
    LinearLayout liveStatus=col();liveStatus.setGravity(Gravity.CENTER);liveStatus.setClipChildren(false);liveStatus.setClipToPadding(false);
    NativeIcon broadcast=new NativeIcon(this,"broadcast",LIVE_RED);broadcast.setClickable(false);broadcast.setFocusable(false);broadcast.setContentDescription("Live broadcast");
    liveStatus.addView(broadcast,new LinearLayout.LayoutParams(dp(14),dp(14)));
    animateLiveBroadcast(broadcast);
    TextView centreLabel=txt("LIVE",8,LIVE_RED,true);centreLabel.setGravity(Gravity.CENTER);centreLabel.setSingleLine(true);centreLabel.setIncludeFontPadding(false);
    LinearLayout.LayoutParams liveTextP=new LinearLayout.LayoutParams(-2,-2);liveStatus.addView(centreLabel,liveTextP);
    LinearLayout.LayoutParams liveLabelP=new LinearLayout.LayoutParams(-1,-2);liveLabelP.topMargin=dp(2);centre.addView(liveStatus,liveLabelP);
   }else{
    long kickoff=m.optLong("date",0L);
    String time=kickoff>0?new java.text.SimpleDateFormat("h:mm a",Locale.getDefault()).format(new Date(kickoff)):"TBC";
    String date=kickoff>0?new java.text.SimpleDateFormat("dd/MM/yyyy",Locale.getDefault()).format(new Date(kickoff)):"DATE TBC";
    TextView centreLabel=txt(finished?"FT":time,10,finished?MUTED:TEXT_PRIMARY,true);
    centreLabel.setGravity(Gravity.CENTER);
    centreLabel.setSingleLine(true);
    centre.addView(centreLabel);
    if(upcoming){
     TextView matchDate=txt(date,9,TEXT_SECONDARY,false);
     matchDate.setGravity(Gravity.CENTER);
     LinearLayout.LayoutParams dateP=new LinearLayout.LayoutParams(-1,-2);
     dateP.topMargin=dp(2);
     centre.addView(matchDate,dateP);
    }
   }
   TextView away=txt(team(m,"away"),11,TEXT_PRIMARY,true);
   configureTeamName(away);
   away.setSingleLine(true);
   away.setMaxLines(1);
   away.setIncludeFontPadding(false);
   away.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
   LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,dp(30),1f);
   ap.rightMargin=dp(7);
   teams.addView(away,ap);
   View awayBadge=teamBadge(m,"away");
   teams.addView(awayBadge,new LinearLayout.LayoutParams(dp(teamBadgeSize),dp(teamBadgeSize)));
   card.addView(teams);
  }else{
   LinearLayout event=row();
   event.setGravity(Gravity.CENTER_VERTICAL);
   pad(event,0,5,0,4);
   LinearLayout eventText=col();
   LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(0,-2,1f);
   ep.leftMargin=dp(2);
   event.addView(eventText,ep);
   TextView eventName=txt(matchTitle(m),12,TEXT_PRIMARY,true);
   configureTeamName(eventName);
   eventName.setMaxLines(2);
   eventName.setEllipsize(TextUtils.TruncateAt.END);
   eventText.addView(eventName);
   String sub=firstNonEmpty(m,"eventSubtitle","league","category");
   if(!sub.isEmpty()){
    TextView subtitle=txt(sub,8,MUTED,false);
    subtitle.setSingleLine(true);
    subtitle.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams subp=new LinearLayout.LayoutParams(-1,-2);
    subp.topMargin=dp(3);
    eventText.addView(subtitle,subp);
   }
   card.addView(event);
  }

  // Match clock / countdown stays centered along the bottom; no redundant "LIVE NOW" label.
  FrameLayout footer=new FrameLayout(this);
  LinearLayout.LayoutParams footerP=new LinearLayout.LayoutParams(-1,dp(20));
  footerP.topMargin=dp(1);
  card.addView(footer,footerP);
  TextView timer=txt(finished?"FT":live?("football".equals(selectedSport)?matchElapsed(m):"LIVE"):m.optLong("date",0L)>0L?timerText(m.optLong("date",0L),false):"Kickoff TBC",9,TEXT_PRIMARY,true);
  timer.setGravity(Gravity.CENTER);
  timer.setSingleLine(true);
  timer.setBackground(subtleSurface(12));
  pad(timer,9,3,9,3);
  FrameLayout.LayoutParams timerP=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER);
  footer.addView(timer,timerP);
  bindCompactStatus(timer,m,live,finished);

  card.setOnClickListener(v->{if(setting("haptics",true))v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);pendingMotionOrigin=card;pendingMotionKind="container";selectMatch(m);});
  if(!setting("reduce_motion",false)){
   card.setAlpha(.94f);
   card.animate().alpha(1f).setDuration(180L).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
  }
  return card;
 }

 private void animateLiveBroadcast(View icon){
  if(icon==null)return;
  icon.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
   private android.animation.ObjectAnimator pulse;
   private void startPulse(){
    if(pulse!=null)pulse.cancel();
    android.animation.PropertyValuesHolder scaleX=android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,1f,1.08f,1f);
    android.animation.PropertyValuesHolder scaleY=android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,1f,1.08f,1f);
    android.animation.PropertyValuesHolder alpha=android.animation.PropertyValuesHolder.ofFloat(View.ALPHA,1f,.82f,1f);
    pulse=android.animation.ObjectAnimator.ofPropertyValuesHolder(icon,scaleX,scaleY,alpha);
    pulse.setDuration(1750L);pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);pulse.setRepeatMode(android.animation.ValueAnimator.RESTART);
    pulse.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());pulse.start();
   }
   @Override public void onViewAttachedToWindow(View view){startPulse();}
   @Override public void onViewDetachedFromWindow(View view){if(pulse!=null){pulse.cancel();pulse=null;}view.setScaleX(1f);view.setScaleY(1f);view.setAlpha(1f);}
  });
 }
 private long liveStartMillis(JSONObject match){
   if(match==null)return 0L;
   String[] keys={"actualStart","actual_start","startedAt","started_at","startTime","start_time","liveStartedAt","live_started_at","periodStart","period_start","elapsedStart","elapsed_start"};
   for(String key:keys){Object value=match.opt(key);if(value==null||JSONObject.NULL.equals(value))continue;
    if(value instanceof Number){long n=((Number)value).longValue();if(n>0)return n<100000000000L?n*1000L:n;}
    String raw=String.valueOf(value).trim();if(raw.isEmpty())continue;
    try{long n=Long.parseLong(raw);if(n>0)return n<100000000000L?n*1000L:n;}catch(Exception ignored){}
    try{return java.time.Instant.parse(raw).toEpochMilli();}catch(Exception ignored){}
    try{return new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss",Locale.US).parse(raw).getTime();}catch(Exception ignored){}
   }
   long kickoff=match.optLong("date",0L);
   if(kickoff>0L){if(kickoff<100000000000L)kickoff*=1000L;if(kickoff<=System.currentTimeMillis())return kickoff;}
   return 0L;
  }
  private long liveElapsedSeconds(JSONObject match){
   long start=liveStartMillis(match);if(start>0&&start<=System.currentTimeMillis())return Math.max(0L,(System.currentTimeMillis()-start)/1000L);
   String[] keys={"elapsedSeconds","elapsed_seconds","elapsedTime","elapsed_time","elapsedMinutes","elapsed_minutes","minute","minutes","elapsed","timeElapsed","time_elapsed","clock","timer"};
   for(String key:keys){Object value=match.opt(key);if(value==null||JSONObject.NULL.equals(value))continue;
    if(value instanceof JSONObject){JSONObject clock=(JSONObject)value;long minute=clock.optLong("elapsed",clock.optLong("minute",-1L));long extra=clock.optLong("extra",clock.optLong("added",-1L));if(minute>=0L)return Math.max(0L,minute+(extra>0?extra:0L))*60L;continue;}
    String raw=String.valueOf(value).trim().replace("'","").replace("′","").replace("’","");if(raw.isEmpty())continue;
    try{if(raw.matches("\\d{1,3}:\\d{2}")){String[] parts=raw.split(":");return Long.parseLong(parts[0])*60L+Long.parseLong(parts[1]);}}catch(Exception ignored){}
    try{if(raw.matches("\\d{1,3}\\+\\d{1,2}")){String[] parts=raw.split("\\+");return (Long.parseLong(parts[0])+Long.parseLong(parts[1]))*60L;}}catch(Exception ignored){}
    try{long n=Long.parseLong(raw.replaceAll("[^0-9]",""));if(n>0){if(key.toLowerCase(Locale.ROOT).contains("second"))return n;return n*60L;}}catch(Exception ignored){}
   }return 0L;
  }
  private String matchElapsed(JSONObject m){
   String id=m.optString("id",String.valueOf(m.optLong("date",0)));long now=System.currentTimeMillis();long reported=liveElapsedSeconds(m);Long previous=lastKnownElapsed.get(id),previousAt=lastKnownElapsedAt.get(id);long sec;
   if(reported>0L){if(previous!=null&&previousAt!=null&&reported<=previous){long delta=Math.max(1L,(now-previousAt)/1000L);sec=previous+delta;}else sec=reported;lastKnownElapsed.put(id,sec);lastKnownElapsedAt.put(id,now);}
   else if(previous!=null){sec=previous;if(previousAt!=null&&now>previousAt)sec+=Math.max(1L,(now-previousAt)/1000L);lastKnownElapsed.put(id,sec);lastKnownElapsedAt.put(id,now);}
   else return "Live";
   long hours=sec/3600,minutes=(sec%3600)/60,seconds=sec%60;
   return hours>0?String.format(Locale.getDefault(),"%d:%02d:%02d",hours,minutes,seconds):String.format(Locale.getDefault(),"%02d:%02d",minutes,seconds);
  }
  private void bindCompactStatus(TextView view,JSONObject match,boolean live,boolean finished){
   if(finished)return;
   Runnable tick=new Runnable(){public void run(){if(view.getWindowToken()==null)return;if(appForeground)view.setText(live?matchElapsed(match):timerText(match.optLong("date",0),false));view.postDelayed(this,1000L);}};
   view.setTag(tick);view.post(tick);
  }
  private TextView marqueeTeamName(String value){TextView t=txt(value,12,Color.WHITE,true);t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.MARQUEE);t.setMarqueeRepeatLimit(-1);t.setSelected(true);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
 private void launchShootingGame(){
  Dialog game=new Dialog(this,android.R.style.Theme_Black_NoTitleBar_Fullscreen);FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.rgb(7,9,15));FightingGameView play=new FightingGameView(this);frame.addView(play,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);pad(top,12,12,12,12);NativeIcon back=new NativeIcon(this,"back",Color.WHITE);back.setBackground(shape(0xff20232d,30));back.setContentDescription("Back to Home");top.addView(back,new LinearLayout.LayoutParams(dp(46),dp(46)));back.setOnClickListener(v->{game.dismiss();homeAndRender();});TextView title=txt("ZEKIFY TV FIGHT CLUB",12,Color.WHITE,true);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,-2,1);tp.leftMargin=dp(12);top.addView(title,tp);frame.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
  game.setContentView(frame);game.setCancelable(false);game.show();Window w=game.getWindow();if(w!=null){w.setLayout(-1,-1);w.setStatusBarColor(BG);w.setNavigationBarColor(BG);}
 }
 private static class FightingGameView extends View{
  private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final Handler handler=new Handler(Looper.getMainLooper());private long last=SystemClock.uptimeMillis();private float playerX,enemyX,playerHp=100,enemyHp=100,playerAttack=0,enemyAttack=0,hitFlash=0;private int score=0,round=1;private boolean blocking=false,gameOver=false;private String result="";private float density;private final Random random=new Random();
  private float d(float v){return v*density;}
  FightingGameView(Context c){super(c);density=getResources().getDisplayMetrics().density;setLayerType(View.LAYER_TYPE_SOFTWARE,null);setFocusable(true);}
  private void attack(boolean kick){if(gameOver)return;playerAttack=kick?0.34f:0.22f;blocking=false;float reach=kick?d(235):d(175);if(Math.abs(enemyX-playerX)<reach&&random.nextFloat()>(blocking?.45f:.18f)){enemyHp=Math.max(0,enemyHp-(kick?13:8));hitFlash=.18f;if(enemyHp<=0){score+=100;gameOver=true;result="KNOCKOUT";}}}
  @Override public boolean onTouchEvent(MotionEvent e){float x=e.getX(),y=e.getY(),w=getWidth(),h=getHeight();if(e.getAction()==MotionEvent.ACTION_DOWN||e.getAction()==MotionEvent.ACTION_MOVE){if(gameOver){if(e.getAction()==MotionEvent.ACTION_DOWN){if(enemyHp<=0){round++;enemyHp=100;playerHp=Math.min(100,playerHp+25);gameOver=false;result="";}else{enemyHp=100;playerHp=100;gameOver=false;result="";}}invalidate();return true;}if(y>h-d(118)){if(x<w*.24f)playerX=Math.max(d(65),playerX-d(22));else if(x<w*.46f)playerX=Math.min(w-d(65),playerX+d(22));else if(x<w*.66f)attack(false);else if(x<w*.84f)attack(true);else blocking=true;}else if(e.getAction()==MotionEvent.ACTION_DOWN){if(x<w*.42f)playerX=Math.max(d(65),playerX-d(35));else attack(x>w*.72f);}invalidate();return true;}if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL){blocking=false;invalidate();return true;}return true;}
  private void text(Canvas c,String s,float x,float y,float size,int color,boolean bold){p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextSize(d(size));p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));c.drawText(s,x,y,p);}
  private void fighter(Canvas c,float x,float floor,boolean enemy,float phase,boolean attacking,boolean guard){
   c.save();c.translate(x,floor);if(enemy)c.scale(-1,1);float sway=(float)Math.sin(phase*5)*d(3),step=(float)Math.sin(phase*7)*d(10);int skin=enemy?0xffb77c5d:0xffd39a75,shirt=enemy?0xff8b2635:0xffe45b24,shorts=enemy?0xff262d43:0xff20252f,glove=enemy?0xffd84a4a:0xffff8a3d;
   p.setColor(0x55000000);c.drawOval(-d(43),-d(5),d(43),d(9),p);
   p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(d(13));p.setColor(shorts);c.drawLine(-d(10),-d(42),-d(16)+step,-d(8),p);c.drawLine(d(10),-d(42),d(18)-step,-d(8),p);p.setStrokeWidth(d(7));p.setColor(0xff17191f);c.drawLine(-d(16)+step,-d(8),-d(27)+step,-d(4),p);c.drawLine(d(18)-step,-d(8),d(29)-step,-d(4),p);
   p.setColor(shirt);p.setStyle(Paint.Style.FILL);Path torso=new Path();torso.moveTo(-d(20),-d(105)+sway);torso.quadTo(0,-d(116)+sway,d(20),-d(105)+sway);torso.lineTo(d(16),-d(42));torso.quadTo(0,-d(34),-d(16),-d(42));torso.close();c.drawPath(torso,p);
   p.setColor(skin);c.drawCircle(0,-d(126)+sway,d(17),p);p.setColor(enemy?0xff24202a:0xff17191e);c.drawArc(-d(18),-d(145)+sway,d(18),-d(117)+sway,180,180,true,p);
   p.setStrokeWidth(d(11));p.setColor(skin);float rearX=guard?-d(25):d(20),rearY=guard?-d(85):-d(69);c.drawLine(-d(14),-d(96)+sway,rearX,rearY,p);c.drawLine(d(14),-d(96)+sway,attacking?d(48):d(30),attacking?-d(108):-d(76),p);
   p.setColor(glove);c.drawCircle(rearX,rearY,d(11),p);c.drawCircle(attacking?d(52):d(34),attacking?-d(110):-d(77),d(12),p);
   p.setColor(0x66ffffff);p.setStrokeWidth(d(2));c.drawLine(-d(10),-d(101),d(7),-d(99),p);c.restore();
  }
  @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;long now=SystemClock.uptimeMillis();float dt=Math.min(.05f,(now-last)/1000f);last=now;float floor=h*.72f;if(playerX==0){playerX=w*.29f;enemyX=w*.70f;}
   p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(0,0,0,h,0xff101a2d,0xff39212b,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);
   p.setColor(0xff18263a);for(int i=0;i<7;i++){float bx=w*i/6f;p.setAlpha(90);c.drawRect(bx-d(2),h*.13f,bx+d(2),floor-d(35),p);p.setAlpha(255);}
   p.setColor(0xff263447);c.drawRect(0,floor-d(90),w,floor,p);p.setColor(0xff475569);for(int i=0;i<12;i++){float x=w*i/11f;c.drawCircle(x,floor-d(72)-(i%3)*d(5),d(8),p);c.drawRect(x-d(10),floor-d(64),x+d(10),floor-d(22),p);}
   p.setColor(0xffd2a46f);p.setStrokeWidth(d(3));c.drawLine(0,floor-d(5),w,floor-d(5),p);c.drawLine(0,floor+d(4),w,floor+d(4),p);p.setColor(0xff121821);c.drawRect(0,floor,w,h,p);p.setColor(0xff6b3c36);p.setStrokeWidth(d(2));for(int i=0;i<8;i++)c.drawLine(w*i/7f,floor,w*.5f+(w*i/7f-w*.5f)*.75f,h,p);
   if(!gameOver){float dir=Math.signum(playerX-enemyX);if(Math.abs(playerX-enemyX)<d(155)){enemyAttack=Math.max(0,enemyAttack-dt);if(enemyAttack==0&&random.nextFloat()<.035f){enemyAttack=.25f;if(!blocking){playerHp=Math.max(0,playerHp-5);hitFlash=.15f;if(playerHp<=0){gameOver=true;result="DEFEATED";}}}}else enemyX+=dir*d(36)*dt;playerAttack=Math.max(0,playerAttack-dt);hitFlash=Math.max(0,hitFlash-dt);enemyAttack=Math.max(0,enemyAttack-dt);}
   fighter(c,playerX,floor,false,now/1000f,playerAttack>0,blocking);fighter(c,enemyX,floor,true,now/1000f,enemyAttack>0,false);
   p.setColor(0xff202633);c.drawRoundRect(d(18),d(20),w*.46f,d(43),d(8),d(8),p);p.setColor(0xffed5c37);c.drawRoundRect(d(18),d(20),d(18)+(w*.44f)*(playerHp/100f),d(43),d(8),d(8),p);c.drawRoundRect(w*.54f,d(20),w-d(18),d(43),d(8),d(8),p);p.setColor(0xffc83c4b);c.drawRoundRect(w*.54f,d(20),w*.54f+(w*.44f)*(enemyHp/100f),d(43),d(8),d(8),p);
   text(c,"YOU",d(20),d(62),10,Color.WHITE,true);text(c,"RIVAL",w-d(62),d(62),10,Color.WHITE,true);text(c,"ROUND "+round+"  ·  KOs "+score/100,w*.5f-d(50),d(62),10,0xffffc18e,true);
   float bw=w/5f;String[] labels={"◀","▶","PUNCH","KICK","BLOCK"};for(int i=0;i<5;i++){float left=i*bw+d(4);p.setColor(i<2?0xff202b3a:0xff3a2023);c.drawRoundRect(left,h-d(100),left+bw-d(8),h-d(18),d(12),d(12),p);text(c,labels[i],left+d(8),h-d(55),i<2?17:10,Color.WHITE,true);}
   if(hitFlash>0){p.setColor(0x33ffffff);c.drawRect(0,0,w,h,p);}
   if(gameOver){p.setColor(0xcc05070d);c.drawRect(0,0,w,h,p);text(c,result,w*.5f-d(result.length()*7),h*.42f,30,Color.WHITE,true);text(c,enemyHp<=0?"Tap to fight next round":"Tap to rematch",w*.5f-d(75),h*.49f,13,0xffffa56f,true);}
   if(!gameOver)postInvalidateDelayed(16);
  }
 }

 private FrameLayout eventBadge(JSONObject m){
  FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.TRANSPARENT);frame.setClipToOutline(false);
  ImageView fallback=new ImageView(this);setZekifyBadgeFallback(fallback);frame.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
  JSONObject competition=m==null?null:m.optJSONObject("competition");if(competition==null&&m!=null)competition=m.optJSONObject("leagueData");if(competition==null&&m!=null)competition=m.optJSONObject("tournament");
  String competitionName=firstNonEmpty(competition,"name","title","displayName","league");if(competitionName.isEmpty())competitionName=m==null?"":leagueName(m);
  final String resolvedCompetitionName=competitionName;if(!resolvedCompetitionName.isEmpty()){final JSONObject selectedCompetition=competition==null?new JSONObject():competition;try{if(!selectedCompetition.has("name"))selectedCompetition.put("name",resolvedCompetitionName);if(!selectedCompetition.has("id")){String cid=firstNonEmpty(m,"competitionId","competition_id","leagueId","league_id");if(!cid.isEmpty())selectedCompetition.put("id",cid);}}catch(Exception ignored){}frame.setContentDescription("Open "+resolvedCompetitionName+" competition");frame.setClickable(true);frame.setFocusable(true);frame.setOnClickListener(v->{Intent profile=new Intent(this,FootballEntityActivity.class);profile.putExtra("entity_type","competition");profile.putExtra("entity_name",resolvedCompetitionName);profile.putExtra("entity_json",selectedCompetition.toString());profile.putExtra("sport",selectedSport);startActivity(profile);overridePendingTransition(android.R.anim.fade_in,android.R.anim.fade_out);});}
  String url=eventBadgeUrl(m);if(url.isEmpty())url=TeamBadgeCatalog.resolveBundledCompetitionBadge(this,competition);if(url.isEmpty()||!setting("show_badges",true))return frame;frame.setTag(url);Bitmap cached;synchronized(badgeCache){cached=badgeCache.get(url);}if(cached!=null)showBadge(frame,cached,url);return frame;
 }
 private void setZekifyBadgeFallback(ImageView image){
  if(image==null)return;
  image.setScaleType(ImageView.ScaleType.FIT_CENTER);
  image.setAdjustViewBounds(true);
  image.setPadding(0,0,0,0);
  image.setBackgroundColor(Color.TRANSPARENT);
  int logoId=R.drawable.zekify_splash_logo;
  if(logoId!=0){try{image.setImageResource(logoId);return;}catch(Exception ignored){}}
  try(InputStream input=getAssets().open("zekify_tv_logo.webp")){
   Bitmap logo=BitmapFactory.decodeStream(input);
   if(logo!=null){image.setImageBitmap(logo);return;}
  }catch(Exception error){android.util.Log.w("Zekify TV","Could not load bundled logo fallback",error);}
  image.setImageResource(android.R.drawable.sym_def_app_icon);
 }
 private Drawable teamBadgeCircleSurface(){
  GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);circle.setColor(0xff151515);circle.setStroke(dp(1),0x26ffffff);return circle;
 }
 private View teamBadge(JSONObject m,String side){
  FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.TRANSPARENT);frame.setClipToOutline(false);frame.setElevation(0f);
  String name=team(m,side);ImageView fallback=new ImageView(this);setZekifyBadgeFallback(fallback);fallback.setContentDescription("Zekify TV logo placeholder");frame.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
  JSONObject teams=m.optJSONObject("teams"),teamData=teams==null?null:teams.optJSONObject(side);if(teamData==null)teamData=m.optJSONObject(side);if(teamData==null)teamData=m.optJSONObject(side+"Team");if(teamData==null)teamData=m.optJSONObject(side.toLowerCase(Locale.ROOT)+"_team");String url=TeamBadgeCatalog.resolveBundledTeamBadge(this,teamData);if(url.isEmpty())url=badgeFromObject(teamData,"badge","badgeUrl","badge_url","logo","logoUrl","logo_url","image","imageUrl","image_url","crest","crestUrl","crest_url","teamBadge","team_badge","teamLogo","team_logo","icon","thumbnail","flag");if(url.isEmpty()&&teamData!=null){for(String nestedKey:new String[]{"team","club","participant","competitor","country","area","home","away"}){url=badgeFromObject(teamData.optJSONObject(nestedKey),"badge","badgeUrl","logo","logoUrl","image","imageUrl","crest","crestUrl","flag","flagUrl","icon","thumbnail");if(!url.isEmpty())break;}}if(url.isEmpty()){JSONObject event=m.optJSONObject("event");if(event!=null){JSONObject participants=event.optJSONObject("participants");JSONObject providerSide=participants==null?null:participants.optJSONObject(side);url=badgeFromObject(providerSide,"badge","logo","image","crest","flag","thumbnail");}}
  frame.setContentDescription(name.isEmpty()?"Team badge":name);frame.setClickable(false);frame.setFocusable(false);
  if(url.isEmpty()||!setting("show_badges",true))return frame;frame.setTag(url);Bitmap cached;synchronized(badgeCache){cached=badgeCache.get(url);}if(cached!=null)showBadge(frame,cached,url);return frame;
 }
 private void loadVisibleBadges(){
  ScrollView scroll=matchesScroll;if(scroll==null||content==null||scroll.getHeight()<=0)return;
  int top=scroll.getScrollY(),bottom=top+scroll.getHeight();
  for(int i=0;i<content.getChildCount();i++){View card=content.getChildAt(i);if(card.getBottom()>top&&card.getTop()<bottom)loadBadgesIn(card);}
 }
 private void loadBadgesIn(View view){
  if(view instanceof FrameLayout){Object tag=view.getTag();if(tag instanceof String){String url=(String)tag;if(url.startsWith("http")||url.startsWith("data:image/")||url.startsWith("asset://"))requestBadge((FrameLayout)view,url);}}
  if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++)loadBadgesIn(group.getChildAt(i));}
 }
 private Bitmap decodeBadgeBytes(byte[] bytes){
  if(bytes==null||bytes.length==0)return null;
  try{
   BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
   if(bounds.outWidth>0&&bounds.outHeight>0){
    final int maxDimension=512;int sample=1;
    while((bounds.outWidth/sample)>maxDimension||(bounds.outHeight/sample)>maxDimension){if(sample>=(1<<29))return null;sample*=2;}
    BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=sample;options.inPreferredConfig=Bitmap.Config.ARGB_8888;
    Bitmap decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
    if(decoded!=null){int width=decoded.getWidth(),height=decoded.getHeight();float scale=Math.min(1f,Math.min(maxDimension/(float)width,maxDimension/(float)height));if(scale<1f){Bitmap scaled=Bitmap.createScaledBitmap(decoded,Math.max(1,Math.round(width*scale)),Math.max(1,Math.round(height*scale)),true);if(scaled!=decoded)decoded.recycle();decoded=scaled;}return decoded;}
   }
  }catch(OutOfMemoryError memoryError){android.util.Log.w("Zekify TV","Rejected oversized badge bitmap",memoryError);return null;}catch(Exception ignored){}
  try(InputStream input=new ByteArrayInputStream(bytes)){
   SVG svg=SVG.getFromInputStream(input);android.graphics.Picture picture=svg.renderToPicture();int sourceWidth=picture.getWidth(),sourceHeight=picture.getHeight();if(sourceWidth<=0||sourceHeight<=0)return null;
   float scale=Math.min(1f,Math.min(512f/sourceWidth,512f/sourceHeight));int width=Math.max(1,Math.round(sourceWidth*scale)),height=Math.max(1,Math.round(sourceHeight*scale));
   Bitmap rendered=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);new Canvas(rendered).drawPicture(picture,new Rect(0,0,width,height));return rendered;
  }catch(OutOfMemoryError memoryError){android.util.Log.w("Zekify TV","Rejected oversized SVG badge",memoryError);return null;}catch(Exception ignored){return null;}
 }
 private void requestBadge(FrameLayout frame,String badgeUrl){
  if(frame==null||!badgeUrl.equals(frame.getTag()))return;
  Bitmap cached;synchronized(badgeCache){cached=badgeCache.get(badgeUrl);}
  if(cached!=null){showBadge(frame,cached,badgeUrl);return;}
  badgeWaiters.computeIfAbsent(badgeUrl,k->new java.util.concurrent.CopyOnWriteArrayList<>()).add(new java.lang.ref.WeakReference<>(frame));
  if(!badgeRequests.add(badgeUrl))return;
  imageIo.execute(()->{
   Bitmap bitmap=null;HttpURLConnection connection=null;
   File badgeFile=null;
   try{
    File badgeDir=getDir("badges",MODE_PRIVATE);
    badgeFile=new File(badgeDir,Integer.toHexString(badgeUrl.hashCode())+".img");
    if(!badgeUrl.startsWith("data:image/")&&badgeFile.exists()){
     try(InputStream in=new FileInputStream(badgeFile);ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
      byte[] chunk=new byte[8192];int n;while((n=in.read(chunk))!=-1)bytes.write(chunk,0,n);
      bitmap=decodeBadgeBytes(bytes.toByteArray());
     }catch(Exception ignored){bitmap=null;}
     if(bitmap==null)badgeFile.delete();
    }
    if(bitmap==null&&badgeUrl.startsWith("data:image/")){
     int comma=badgeUrl.indexOf(',');
     if(comma>0)bitmap=decodeBadgeBytes(android.util.Base64.decode(badgeUrl.substring(comma+1),android.util.Base64.DEFAULT));
    }
    if(bitmap==null&&badgeUrl.startsWith("asset://")){
     String assetPath=badgeUrl.substring("asset://".length());
     try(InputStream input=getAssets().open(assetPath);ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
      byte[] chunk=new byte[8192];int n;while((n=input.read(chunk))!=-1)bytes.write(chunk,0,n);
      bitmap=decodeBadgeBytes(bytes.toByteArray());
     }catch(Exception ignored){bitmap=null;}
    }
    if(bitmap==null&&!badgeUrl.startsWith("data:image/")&&!badgeUrl.startsWith("asset://")){
     for(int attempt=0;attempt<3&&bitmap==null;attempt++){
      try{
       connection=(HttpURLConnection)new URL(badgeUrl).openConnection();
       connection.setConnectTimeout(8000);connection.setReadTimeout(10000);
       connection.setInstanceFollowRedirects(true);connection.setUseCaches(false);
       connection.setRequestMethod("GET");
       connection.setRequestProperty("User-Agent","Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36 Zekify-TV/3.8.3");
       connection.setRequestProperty("Accept","image/avif,image/webp,image/apng,image/svg+xml,image/png,image/jpeg,image/*,*/*;q=0.8");
       connection.setRequestProperty("Cache-Control","no-cache");
       int code=connection.getResponseCode();
       if(code>=200&&code<300){
        try(InputStream input=connection.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
         byte[] chunk=new byte[8192];int n,total=0;
         while((n=input.read(chunk))!=-1){total+=n;if(total>5*1024*1024)throw new IOException("Badge image too large");bytes.write(chunk,0,n);}
         bitmap=decodeBadgeBytes(bytes.toByteArray());
        }
       }
      }catch(Exception retryError){
       android.util.Log.w("Zekify TV","Badge attempt "+(attempt+1)+" failed: "+badgeUrl,retryError);
      }finally{if(connection!=null){connection.disconnect();connection=null;}}
      if(bitmap==null&&attempt<2)try{Thread.sleep(450L*(attempt+1));}catch(InterruptedException interrupted){Thread.currentThread().interrupt();break;}
     }
    }
    if(bitmap!=null){
     if(setting("data_saver",false)){Bitmap scaled=Bitmap.createScaledBitmap(bitmap,48,48,true);if(scaled!=bitmap)bitmap=scaled;}
     synchronized(badgeCache){badgeCache.put(badgeUrl,bitmap);}
     if(!badgeUrl.startsWith("data:image/")&&badgeFile!=null)try(FileOutputStream out=new FileOutputStream(badgeFile,false)){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}
    }
   }catch(Exception error){android.util.Log.w("Zekify TV","Badge load failed: "+badgeUrl,error);}
   finally{if(connection!=null)connection.disconnect();badgeRequests.remove(badgeUrl);}
   final Bitmap result=bitmap;
   java.util.List<java.lang.ref.WeakReference<FrameLayout>> waiting=badgeWaiters.remove(badgeUrl);
   if(result!=null&&waiting!=null&&!isFinishing())runOnUiThread(()->{
    for(java.lang.ref.WeakReference<FrameLayout> ref:waiting){FrameLayout target=ref.get();if(target!=null&&badgeUrl.equals(target.getTag()))showBadge(target,result,badgeUrl);}
   });
  });
 }
 private void showBadge(FrameLayout frame,Bitmap bitmap,String expectedUrl){
  if(bitmap==null||frame==null||!expectedUrl.equals(frame.getTag()))return;
  ImageView image=new ImageView(this);image.setImageBitmap(bitmap);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setAdjustViewBounds(true);image.setPadding(0,0,0,0);image.setBackgroundColor(Color.TRANSPARENT);image.setAlpha(0f);
  View placeholder=frame.getChildCount()>0?frame.getChildAt(0):null;frame.addView(image,new FrameLayout.LayoutParams(-1,-1));frame.setBackgroundColor(Color.TRANSPARENT);frame.setClipToOutline(false);image.animate().alpha(1f).setDuration(180L).withEndAction(()->{if(placeholder!=null&&placeholder.getParent()==frame)frame.removeView(placeholder);}).start();
 }
 private String date(long v){if(v<=0)return "Kickoff TBC";return new java.text.SimpleDateFormat("EEE, d MMM · HH:mm",Locale.getDefault()).format(new Date(v));}
 private String timerText(long kickoff,boolean live){if(kickoff<=0L)return live?"Live":"Kickoff TBC";long now=System.currentTimeMillis();long diff=live?Math.max(0,now-kickoff):kickoff-now;if(!live&&diff<=0L)return "Starting soon";long sec=Math.max(0L,diff/1000L);long days=sec/86400;long hours=(sec%86400)/3600;long mins=(sec%3600)/60;long seconds=sec%60;String value=String.format(Locale.getDefault(),"%02d:%02d:%02d",hours,mins,seconds);return live?"LIVE · "+(days>0?days+"d ":"")+value:(days>0?days+"d ":"")+value;}
 private void bindMatchTimer(TextView view,long kickoff,boolean live){Runnable tick=new Runnable(){public void run(){if(isFinishing()||view.getWindowToken()==null)return;if(hasInternetConnection()&&appForeground)view.setText(timerText(kickoff,live));view.postDelayed(this,1000);}};view.setTag(tick);view.post(tick);}
 private String sourceCacheKey(String sport,String matchId){return "live_sources_v1_"+sport+"_"+android.util.Base64.encodeToString(matchId.getBytes(java.nio.charset.StandardCharsets.UTF_8),android.util.Base64.NO_WRAP|android.util.Base64.URL_SAFE);}
 private void refreshMatchSourcesQuietly(JSONObject match,String sport,boolean startIfNeeded){
  if(match==null)return;final String matchId=match.optString("id");final String cacheKey=sourceCacheKey(sport,matchId);final long now=System.currentTimeMillis();
  JSONArray cached=null;try{String raw=appPrefs.getString(cacheKey,null);if(raw!=null)cached=new JSONArray(raw);}catch(Exception ignored){}
  boolean hasCached=cached!=null&&cached.length()>0;boolean stale=now-appPrefs.getLong(cacheKey+"_at",0L)>600000L;
  if(hasCached){selectedSources=cached;inlineLoading=false;selectedSourceIndex=Math.min(preferredSourceIndex(cached,match),Math.max(0,cached.length()-1));renderMiniSources();if(startIfNeeded&&inlinePlayer==null&&inlineWebView==null)openSelectedMatchSources();}
  else inlineLoading=true;
  if(hasCached&&!stale)return;
  apiIo.execute(()->{try{
   JSONObject p=request("/api/public/football-streams?mode=detail&sport="+URLEncoder.encode(sport,"UTF-8")+"&id="+URLEncoder.encode(matchId,"UTF-8"));
   JSONObject d=p.optJSONObject("data");JSONArray src=d==null?null:d.optJSONArray("sources");
   if(src==null||src.length()==0)throw new IOException("No stream sources were returned");
   appPrefs.edit().putString(cacheKey,src.toString()).putLong(cacheKey+"_at",System.currentTimeMillis()).apply();
   runOnUiThread(()->{if(selected==null||!selected.optString("id").equals(matchId)||!selectedSport.equals(sport))return;boolean hadSources=selectedSources!=null&&selectedSources.length()>0;detail=d;selectedSources=src;inlineLoading=false;if(startIfNeeded&&!hadSources&&inlinePlayer==null&&inlineWebView==null)openSelectedMatchSources();else renderMiniSources();});
  }catch(Exception e){runOnUiThread(()->{if(selected!=null&&selected.optString("id").equals(matchId)&&selectedSport.equals(sport)){inlineLoading=false;renderMiniSources();if(!hasCached)Toast.makeText(this,"Could not load stream sources. Check your connection and retry.",Toast.LENGTH_LONG).show();}});}});
 }
 private String sourcePreferenceKey(JSONObject match){return "preferred_source_"+selectedSport+"_"+match.optString("id","");}
 private int preferredSourceIndex(JSONArray list,JSONObject match){if(list==null||match==null)return 0;String saved=appPrefs.getString(sourcePreferenceKey(match),"");for(int i=0;i<list.length();i++){JSONObject s=list.optJSONObject(i);if(s!=null&&!saved.isEmpty()&&saved.equals(s.optString("source","")))return i;}return 0;}
 private void rememberSelectedSource(int index){if(selected==null||selectedSources==null||index<0||index>=selectedSources.length())return;JSONObject s=selectedSources.optJSONObject(index);if(s!=null)appPrefs.edit().putString(sourcePreferenceKey(selected),s.optString("source","")).apply();}
 private void showMatchSourcePicker(){
  if(selectedSources==null||selectedSources.length()<=1){startInlineSource(0);return;}
  Dialog dialog=new Dialog(this);AnimatedMatchCardLayout shell=new AnimatedMatchCardLayout(this,0xFF0E1726,dp(24));pad(shell,18,17,18,15);
  LinearLayout logo=new LinearLayout(this);logo.setGravity(Gravity.CENTER);logo.setBackground(shape(0xFF14243A,16));logo.addView(new Ball(this),new LinearLayout.LayoutParams(dp(42),dp(42)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(54),dp(54));lp.gravity=Gravity.CENTER;lp.bottomMargin=dp(11);shell.addView(logo,lp);
  TextView title=txt("Multiple links available",18,Color.WHITE,true);title.setGravity(Gravity.CENTER);shell.addView(title);
  TextView subtitle=txt("Choose your preferred stream",12,TEXT_SECONDARY,false);subtitle.setGravity(Gravity.CENTER);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(5);shell.addView(subtitle,sp);
  View accent=new View(this);accent.setBackground(shape(ORANGE,4));LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(dp(48),dp(3));ap.gravity=Gravity.CENTER;ap.topMargin=dp(12);ap.bottomMargin=dp(13);shell.addView(accent,ap);
  ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);LinearLayout list=col();scroll.addView(list);shell.addView(scroll,new LinearLayout.LayoutParams(-1,dp(Math.min(390,Math.max(116,selectedSources.length()*62)))));
  for(int i=0;i<selectedSources.length();i++){JSONObject s=selectedSources.optJSONObject(i);if(s==null)continue;final int ix=i;LinearLayout item=row();item.setGravity(Gravity.CENTER_VERTICAL);item.setBackground(ripple(0xFF17283D,15));pad(item,11,9,11,9);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,dp(54));ip.bottomMargin=dp(6);list.addView(item,ip);
   FrameLayout icon=new FrameLayout(this);icon.setBackground(shape(0xFF14243A,50));icon.addView(new Ball(this),new FrameLayout.LayoutParams(dp(30),dp(30),Gravity.CENTER));item.addView(icon,new LinearLayout.LayoutParams(dp(34),dp(34)));
   LinearLayout words=col();LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,-2,1);wp.leftMargin=dp(11);item.addView(words,wp);words.addView(txt(s.optString("source","Source "+(i+1)),13,Color.WHITE,true));
   String meta=s.optString("language","");if(s.optBoolean("hd"))meta+=(meta.isEmpty()?"":" · ")+"HD";if(!meta.isEmpty())words.addView(txt(meta,10,MUTED,false));
   if(s.optBoolean("hd")){TextView hd=txt("HD",9,ORANGE,true);hd.setGravity(Gravity.CENTER);hd.setBackground(shape(0xff2a1a10,18));pad(hd,8,4,8,4);item.addView(hd);}
   NativeIcon next=new NativeIcon(this,"next",0xff888888);next.setClickable(false);item.addView(next,new LinearLayout.LayoutParams(dp(20),dp(20)));
   item.setOnClickListener(v->{selectedSourceIndex=ix;rememberSelectedSource(ix);dialog.dismiss();renderAndStartInlineSource(ix);});
  }
  TextView cancel=txt("×   Cancel",13,Color.WHITE,true);cancel.setGravity(Gravity.CENTER);cancel.setBackground(ripple(0xff171717,15));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(46));cp.topMargin=dp(9);shell.addView(cancel,cp);cancel.setOnClickListener(v->{dialog.dismiss();sourceChoicePending=false;selected=null;detail=null;selectedSources=null;stopInlinePlayback(false);render();});
  dialog.setContentView(shell);dialog.setOnCancelListener(d->{sourceChoicePending=false;selected=null;detail=null;selectedSources=null;stopInlinePlayback(false);render();});dialog.show();Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(36),dp(520)),-2);}
 }
 private void renderAndStartInlineSource(int index){final JSONObject match=selected;final JSONArray sources=selectedSources;if(match==null||sources==null||index<0||index>=sources.length())return;sourceChoicePending=false;render();inlineNetworkHandler.postDelayed(()->{if(!isFinishing()&&!isDestroyed()&&selected==match&&selectedSources==sources)startInlineSource(index);},120L);}
 private void openSelectedMatchSources(){if(selectedSources==null||selectedSources.length()==0)return;selectedSourceIndex=preferredSourceIndex(selectedSources,selected);if(selectedSources.length()>1){sourceChoicePending=true;showMatchSourcePicker();}else{rememberSelectedSource(0);renderAndStartInlineSource(0);}}
 private void selectMatch(JSONObject m){
  if((startupDialog!=null&&startupDialog.isShowing())||(offlineDialog!=null&&offlineDialog.isShowing()))return;
  if(m==null)return;if(selected!=null&&selected.optString("id").equals(m.optString("id")))return;
  if(selected==null)matchReturnDestination=destination;if(pendingMotionOrigin==null)pendingMotionKind="shared-x";
  stopInlinePlayback(true);selected=m;detail=null;selectedSources=null;selectedSourceIndex=0;detailTab="overview";String cachedSourceJson=appPrefs.getString(sourceCacheKey(selectedSport,m.optString("id")),null);try{if(cachedSourceJson!=null)selectedSources=new JSONArray(cachedSourceJson);}catch(Exception ignored){selectedSources=null;}inlineLoading=selectedSources==null||selectedSources.length()==0;sourceChoicePending=true;render();
  refreshMatchSourcesQuietly(m,selectedSport,true);
 }
 private void retrySelectedMatch(){JSONObject current=selected;if(current==null){load();return;}selected=null;selectMatch(current);}
 private View buildInlinePlayer(){
   LinearLayout shell=col();shell.setBackgroundColor(BG);
   inlineFrame=new FrameLayout(this);inlineFrame.setBackgroundColor(BG);
   int width=(int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density);
   int videoHeight=Math.max(dp(230),Math.round(width*9f/16f));
   shell.addView(inlineFrame,new LinearLayout.LayoutParams(-1,videoHeight));
   inlineSurface=new FrameLayout(this);inlineSurface.setBackgroundColor(BG);inlineFrame.addView(inlineSurface,new FrameLayout.LayoutParams(-1,-1));
   if(inlinePlayerView==null){inlinePlayerView=new PlayerView(this);inlinePlayerView.setUseController(false);inlinePlayerView.setResizeMode(miniFill?AspectRatioFrameLayout.RESIZE_MODE_FILL:AspectRatioFrameLayout.RESIZE_MODE_FIT);}
   if(inlinePlayerView.getParent()!=null)((ViewGroup)inlinePlayerView.getParent()).removeView(inlinePlayerView);
   if(inlineWebView!=null&&inlineWebView.getParent()!=null)((ViewGroup)inlineWebView.getParent()).removeView(inlineWebView);
   if(inlinePlayer!=null){inlinePlayerView.setPlayer(inlinePlayer);inlinePlayerView.setVisibility(View.VISIBLE);inlineSurface.addView(inlinePlayerView,new FrameLayout.LayoutParams(-1,-1));inlinePlayerView.setOnTouchListener(new MiniGestureSurface(true));}
   else if(inlineWebView!=null&&inlineWebView.getVisibility()==View.VISIBLE){inlineSurface.addView(inlineWebView,new FrameLayout.LayoutParams(-1,-1));inlineWebView.setOnTouchListener(new MiniGestureSurface(false));}
   miniDimOverlay=new View(this);miniDimOverlay.setBackgroundColor(Color.BLACK);miniDimOverlay.setAlpha(0f);miniDimOverlay.setClickable(false);inlineFrame.addView(miniDimOverlay,new FrameLayout.LayoutParams(-1,-1));
   miniTopControls=row();miniTopControls.setGravity(Gravity.CENTER_VERTICAL);miniTopControls.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xd9090a0d,0x00090a0d}));pad(miniTopControls,8,8,8,18);miniTopControls.setClickable(false);
   FrameLayout backHolder=miniPlayerIconHolder("back");LinearLayout.LayoutParams backP=new LinearLayout.LayoutParams(dp(40),dp(46));miniTopControls.addView(backHolder,backP);backHolder.setContentDescription("Back to Home");backHolder.setOnClickListener(v->returnHomeFromMiniPlayer());
   TextView title=txt(matchTitle(selected),12,Color.WHITE,true);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);LinearLayout.LayoutParams titleP=new LinearLayout.LayoutParams(0,-2,1);titleP.leftMargin=dp(8);miniTopControls.addView(title,titleP);
   miniLockButton=miniPlayerGlyph("lock");FrameLayout lockHolder=miniPlayerIconHolder(miniLockButton);miniTopControls.addView(lockHolder,new LinearLayout.LayoutParams(dp(40),dp(46)));lockHolder.setContentDescription("Lock player controls");lockHolder.setOnClickListener(v->{miniLocked=true;updateMiniLockState();launchFullscreen(true);});
   try{miniCastButton=new MediaRouteButton(this);miniCastButton.setBackgroundColor(Color.TRANSPARENT);configureCastButton(miniCastButton);miniTopControls.addView(miniCastButton,new LinearLayout.LayoutParams(dp(42),dp(46)));}catch(Exception ignored){miniCastButton=null;}
   inlineFrame.addView(miniTopControls,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
   miniLoadingSpinner=new ProgressBar(this);miniLoadingSpinner.setIndeterminate(true);if(android.os.Build.VERSION.SDK_INT>=21)miniLoadingSpinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ORANGE));miniLoadingSpinner.setVisibility(View.VISIBLE);inlineFrame.addView(miniLoadingSpinner,new FrameLayout.LayoutParams(dp(42),dp(42),Gravity.CENTER));inlineStatus=txt("",11,Color.WHITE,true);inlineStatus.setGravity(Gravity.CENTER);inlineStatus.setBackground(shape(0x99000000,18));pad(inlineStatus,14,9,14,9);inlineStatus.setVisibility(View.GONE);inlineStatus.setClickable(false);inlineFrame.addView(inlineStatus,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
   miniBottomControls=col();miniBottomControls.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xd9090a0d,0x00090a0d}));pad(miniBottomControls,13,24,13,8);miniBottomControls.setClickable(false);
   LinearLayout labels=row();labels.setGravity(Gravity.CENTER_VERTICAL);
   miniCurrentTime=txt("",11,Color.WHITE,true);labels.addView(miniCurrentTime,new LinearLayout.LayoutParams(0,-2,1));
   miniDurationTime=txt("",11,0xffcccccc,false);labels.addView(miniDurationTime);miniBottomControls.addView(labels);
   LinearLayout timeline=row();timeline.setGravity(Gravity.CENTER_VERTICAL);
   miniSeek=new SeekBar(this);miniSeek.setMax(1000);miniSeek.setPadding(0,0,0,0);miniSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffff8a3d));miniSeek.setSecondaryProgressTintList(android.content.res.ColorStateList.valueOf(0xffd0d0d0));miniSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));miniSeek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff858585));miniSeek.setSplitTrack(false);GradientDrawable miniThumb=new GradientDrawable();miniThumb.setShape(GradientDrawable.OVAL);miniThumb.setColor(Color.WHITE);miniThumb.setStroke(dp(2),0xffff8a3d);miniThumb.setSize(dp(16),dp(16));miniSeek.setThumb(miniThumb);miniSeek.setThumbOffset(dp(8));miniSeek.setElevation(dp(3));miniSeek.setMinimumHeight(dp(28));timeline.addView(miniSeek,new LinearLayout.LayoutParams(0,dp(28),1));
   miniSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar bar,int value,boolean fromUser){if(fromUser&&inlinePlayer!=null){long duration=inlinePlayer.getDuration();if(duration>0&&duration!=androidx.media3.common.C.TIME_UNSET)miniCurrentTime.setText(formatMiniTime(duration*value/1000L));}}public void onStartTrackingTouch(SeekBar bar){miniUserSeeking=true;showMiniControls();}public void onStopTrackingTouch(SeekBar bar){miniUserSeeking=false;if(inlinePlayer!=null&&inlinePlayer.isCurrentMediaItemSeekable()){long duration=inlinePlayer.getDuration();if(duration>0&&duration!=androidx.media3.common.C.TIME_UNSET)inlinePlayer.seekTo(Math.max(0L,Math.min(duration,duration*bar.getProgress()/1000L)));}updateMiniTimeline();scheduleMiniControlsHide();}});
   NativeIcon full=new NativeIcon(this,"fullscreen",Color.WHITE);full.setContentDescription("Enter fullscreen");FrameLayout fullHolder=miniIconHolder(full);LinearLayout.LayoutParams fullP=new LinearLayout.LayoutParams(dp(30),dp(30));fullP.leftMargin=dp(5);timeline.addView(fullHolder,fullP);fullHolder.setOnClickListener(v->launchFullscreen());miniBottomControls.addView(timeline);
   LinearLayout playback=row();playback.setGravity(Gravity.CENTER_VERTICAL);
   miniMuteButton=miniPlayerGlyph(miniMuted?"volume_off":"volume_up");FrameLayout volumeHolder=miniPlayerIconHolder(miniMuteButton);playback.addView(volumeHolder,new LinearLayout.LayoutParams(dp(34),dp(34)));volumeHolder.setContentDescription("Mute or unmute sound");volumeHolder.setOnClickListener(v->{miniMuted=!miniMuted;if(inlinePlayer!=null)inlinePlayer.setVolume(miniMuted?0f:1f);if(inlineWebView!=null)inlineWebView.evaluateJavascript("(function(){document.querySelectorAll('video,audio').forEach(v=>v.muted="+miniMuted+");})()",null);miniMuteButton.setImageResource(miniDrawable(miniMuted?"volume_off":"volume_up"));scheduleMiniControlsHide();});
   ImageView miniRewind=miniPlayerGlyph("rewind");FrameLayout rewindHolder=miniPlayerIconHolder(miniRewind);playback.addView(rewindHolder,new LinearLayout.LayoutParams(dp(38),dp(38)));rewindHolder.setContentDescription("Rewind 10 seconds");rewindHolder.setOnClickListener(v->{seekMiniBy(-10000L);scheduleMiniControlsHide();});
   miniPlayButton=new NativeIcon(this,inlinePlayer!=null&&inlinePlayer.isPlaying()?"pause":"play",Color.WHITE);miniPlayButton.setContentDescription("Play or pause");FrameLayout playHolder=miniIconHolder(miniPlayButton);playback.addView(playHolder,new LinearLayout.LayoutParams(dp(42),dp(42)));playHolder.setOnClickListener(v->{toggleMiniPlayback();scheduleMiniControlsHide();});
   ImageView miniForward=miniPlayerGlyph("forward");FrameLayout forwardHolder=miniPlayerIconHolder(miniForward);playback.addView(forwardHolder,new LinearLayout.LayoutParams(dp(38),dp(38)));forwardHolder.setContentDescription("Forward 10 seconds");forwardHolder.setOnClickListener(v->{seekMiniBy(10000L);scheduleMiniControlsHide();});
   miniBottomControls.addView(playback);inlineFrame.addView(miniBottomControls,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
   miniUnlockControl=new FrameLayout(this);miniUnlockControl.setBackground(shape(0xdfffffff,22));miniUnlockControl.setElevation(dp(7));miniUnlockControl.setClickable(true);LinearLayout unlockContent=row();unlockContent.setGravity(Gravity.CENTER);pad(unlockContent,14,0,14,0);ImageView unlockGlyph=miniPlayerGlyph("unlock");unlockGlyph.setColorFilter(0xff171717);unlockContent.addView(unlockGlyph,new LinearLayout.LayoutParams(dp(19),dp(19)));TextView unlockLabel=txt("Tap to unlock",12,0xff171717,true);LinearLayout.LayoutParams unlockLabelP=new LinearLayout.LayoutParams(-2,-2);unlockLabelP.leftMargin=dp(7);unlockContent.addView(unlockLabel,unlockLabelP);miniUnlockControl.addView(unlockContent,new FrameLayout.LayoutParams(-2,-1,Gravity.CENTER));miniUnlockControl.setVisibility(View.GONE);miniUnlockControl.setOnClickListener(v->{miniLocked=false;updateMiniLockState();});inlineFrame.addView(miniUnlockControl,new FrameLayout.LayoutParams(-2,dp(44),Gravity.CENTER));
   miniWatermark=txt("ZEKIFy",12,0xB3E0E0E0,true);miniWatermark.setClickable(false);miniWatermark.setFocusable(false);miniWatermark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);miniWatermark.setShadowLayer(dp(2),0f,0f,0x99000000);FrameLayout.LayoutParams miniWatermarkParams=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);miniWatermarkParams.rightMargin=dp(10);miniWatermarkParams.bottomMargin=dp(10);inlineFrame.addView(miniWatermark,miniWatermarkParams);miniWatermark.bringToFront();
   inlinePlayerView.setOnTouchListener(new MiniGestureSurface(true));if(inlineWebView!=null)inlineWebView.setOnTouchListener(new MiniGestureSurface(false));
   miniTimelineHandler.removeCallbacks(miniTimelineTicker);if(inlinePlayer!=null)miniTimelineHandler.post(miniTimelineTicker);else miniSeek.setEnabled(false);
   miniStreamStarted=inlinePlayer!=null&&(inlinePlayer.isPlaying()||inlinePlayer.getPlaybackState()==Player.STATE_READY);setMiniStreamStarted(miniStreamStarted);return shell;
  }
  private int miniDrawable(String name){return getResources().getIdentifier("zekify_ic_"+name,"drawable",getPackageName());}
  private void configureCastButton(MediaRouteButton button){CastButtonFactory.setUpMediaRouteButton(this,button);android.graphics.drawable.Drawable indicator=getDrawable(R.drawable.zekify_ic_cast);if(indicator!=null){indicator=indicator.mutate();if(Build.VERSION.SDK_INT>=21)indicator.setTint(Color.WHITE);button.setRemoteIndicatorDrawable(indicator);}}
  private ImageView miniPlayerGlyph(String name){ImageView glyph=new ImageView(this);int id=miniDrawable(name);if(id!=0)glyph.setImageResource(id);glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);return glyph;}
  private FrameLayout miniPlayerIconHolder(String name){FrameLayout holder=new FrameLayout(this);holder.setBackgroundColor(Color.TRANSPARENT);holder.setElevation(0f);ImageView glyph=miniPlayerGlyph(name);glyph.setBackgroundColor(Color.TRANSPARENT);holder.addView(glyph,new FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER));animateMiniPress(holder);return holder;}
  private FrameLayout miniPlayerIconHolder(ImageView glyph){FrameLayout holder=new FrameLayout(this);holder.setBackgroundColor(Color.TRANSPARENT);holder.setElevation(0f);glyph.setBackgroundColor(Color.TRANSPARENT);holder.addView(glyph,new FrameLayout.LayoutParams(dp(23),dp(23),Gravity.CENTER));animateMiniPress(holder);return holder;}
  private FrameLayout miniIconHolder(NativeIcon icon){FrameLayout holder=new FrameLayout(this);holder.setBackgroundColor(Color.TRANSPARENT);holder.setElevation(0f);icon.setClickable(false);icon.setBackgroundColor(Color.TRANSPARENT);holder.addView(icon,new FrameLayout.LayoutParams(dp(18),dp(18),Gravity.CENTER));animateMiniPress(holder);return holder;}
  private void animateMiniPress(View v){v.setOnTouchListener((view,event)->{if(event.getAction()==MotionEvent.ACTION_DOWN){view.animate().cancel();view.animate().scaleX(.88f).scaleY(.88f).alpha(.78f).setDuration(90L).start();}else if(event.getAction()==MotionEvent.ACTION_UP||event.getAction()==MotionEvent.ACTION_CANCEL){view.animate().cancel();view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(150L).setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();}return false;});}
  private void renderMiniSources(){
   if(inlineSources==null)return;inlineSources.removeAllViews();
   if(selectedSources==null||selectedSources.length()==0){inlineSources.addView(txt(inlineLoading?"Fetching sources…":"No sources available",11,MUTED,false));return;}
   for(int i=0;i<selectedSources.length();i++){JSONObject source=selectedSources.optJSONObject(i);if(source==null)continue;final int ix=i;boolean active=i==selectedSourceIndex;TextView chip=txt(source.optString("source","Source "+(i+1)).replaceAll("(?i)fctv33","Zekify TV"),11,Color.WHITE,true);chip.setGravity(Gravity.CENTER);android.graphics.drawable.GradientDrawable sourceGlass=new android.graphics.drawable.GradientDrawable();sourceGlass.setColor(active?0xff2e160d:0xb31a1a1a);sourceGlass.setCornerRadius(dp(18));sourceGlass.setStroke(dp(1),active?0xffff6a00:0x33ffffff);chip.setBackground(sourceGlass);pad(chip,15,0,15,0);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,dp(40));cp.rightMargin=dp(8);inlineSources.addView(chip,cp);chip.setOnClickListener(v->{selectedSourceIndex=ix;startInlineSource(ix);});}
  }
  private void castCurrentInlineStream(){if(castSession==null||selectedSources==null||selectedSourceIndex<0||selectedSourceIndex>=selectedSources.length())return;JSONObject source=selectedSources.optJSONObject(selectedSourceIndex);if(source==null)return;String url=firstNonEmpty(source,"streamUrl","mediaUrl","url","embedUrl");if(url.startsWith("/"))url=API+url;if(url.isEmpty()||!directInline(source,url)){Toast.makeText(this,"Casting requires a direct video stream. This provider only exposes an embedded player.",Toast.LENGTH_LONG).show();return;}JSONObject headers=source.optJSONObject("headers");if((headers!=null&&headers.length()>0)||!firstNonEmpty(source,"referer","referrer","origin").isEmpty()){Toast.makeText(this,"This stream requires provider-specific headers and cannot be sent to a Cast receiver.",Toast.LENGTH_LONG).show();return;}String lower=url.toLowerCase(Locale.ROOT);String contentType=lower.contains(".m3u8")?"application/x-mpegURL":lower.contains(".mpd")?"application/dash+xml":lower.matches("(?s).*\\.(mp4|m4v|mov|webm)(?:[?#].*)?$")?"video/mp4":"application/octet-stream";MediaMetadata metadata=new MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE);metadata.putString(MediaMetadata.KEY_TITLE,matchTitle(selected));MediaInfo media=new MediaInfo.Builder(url).setStreamType(MediaInfo.STREAM_TYPE_LIVE).setContentType(contentType).setMetadata(metadata).build();RemoteMediaClient remote=castSession.getRemoteMediaClient();if(remote==null){Toast.makeText(this,"The Cast receiver is not ready yet.",Toast.LENGTH_SHORT).show();return;}if(inlinePlayer!=null)inlinePlayer.pause();if(inlineWebView!=null)inlineWebView.evaluateJavascript("(function(){document.querySelectorAll('video').forEach(v=>v.pause());})()",null);remote.load(media,true,0);Toast.makeText(this,"Sending stream to Cast device…",Toast.LENGTH_SHORT).show();}
  private void seekMiniBy(long delta){if(inlinePlayer!=null){if(!inlinePlayer.isCurrentMediaItemSeekable()){Toast.makeText(this,"This live stream does not support seeking.",Toast.LENGTH_SHORT).show();return;}inlinePlayer.seekTo(Math.max(0,inlinePlayer.getCurrentPosition()+delta));return;}if(inlineWebView!=null)inlineWebView.evaluateJavascript("(function(){var v=document.querySelector('video');if(v&&isFinite(v.duration)){v.currentTime=Math.max(0,Math.min(v.duration,v.currentTime+"+(delta/1000.0)+"));}})()",null);}
  private void showMiniQualityPicker(){if(inlinePlayer==null||inlineTrackSelector==null){Toast.makeText(this,"This provider controls stream quality.",Toast.LENGTH_LONG).show();return;}androidx.media3.exoplayer.trackselection.MappingTrackSelector.MappedTrackInfo info=inlineTrackSelector.getCurrentMappedTrackInfo();if(info==null){Toast.makeText(this,"This stream has not exposed selectable quality levels.",Toast.LENGTH_LONG).show();return;}ArrayList<androidx.media3.common.TrackSelectionOverride> overrides=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();labels.add("Auto");for(int r=0;r<info.getRendererCount();r++){if(info.getRendererType(r)!=androidx.media3.common.C.TRACK_TYPE_VIDEO)continue;androidx.media3.exoplayer.source.TrackGroupArray groups=info.getTrackGroups(r);for(int g=0;g<groups.length;g++){androidx.media3.common.TrackGroup group=groups.get(g);HashSet<String> seen=new HashSet<>();for(int t=0;t<group.length;t++){androidx.media3.common.Format format=group.getFormat(t);if(format.height<=0)continue;String key=format.width+"x"+format.height+"@"+format.bitrate;if(!seen.add(key))continue;String label=(format.width>0?format.width+" × ":"")+format.height+"p";if(format.bitrate>0)label+=", "+String.format(Locale.ROOT,"%.2f Mbps",format.bitrate/1000000f);labels.add(label);overrides.add(new androidx.media3.common.TrackSelectionOverride(group,t));}}}if(labels.size()==1){Toast.makeText(this,"Only one quality is available for this stream.",Toast.LENGTH_LONG).show();return;}new AlertDialog.Builder(this).setTitle("Stream quality").setItems(labels.toArray(new String[0]),(dialog,which)->{if(which==0)inlineTrackSelector.setParameters(inlineTrackSelector.buildUponParameters().clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_VIDEO).build());else inlineTrackSelector.setParameters(inlineTrackSelector.buildUponParameters().setOverrideForType(overrides.get(which-1)).build());}).setNegativeButton("Cancel",null).show();}
  private void toggleMiniPlayback(){
   if(inlinePlayer!=null){if(inlinePlayer.isPlaying()){miniUserPaused=true;inlinePlayer.pause();}else{miniUserPaused=false;if(inlinePlaybackRecoveryNeeded||inlinePlayer.getPlaybackState()==Player.STATE_IDLE){inlinePlaybackRecoveryNeeded=false;inlinePlayer.prepare();}inlinePlayer.play();}updateMiniPlayPauseIcon();return;}
   if(inlineWebView!=null)inlineWebView.evaluateJavascript("(function(){var v=document.querySelector('video');if(v){if(v.paused){var p=v.play();if(p&&p.catch)p.catch(function(){});return 'play';}v.pause();return 'pause';}return 'none';})()",value->{boolean playRequested="\"play\"".equals(value);boolean pauseRequested="\"pause\"".equals(value);if(playRequested)miniUserPaused=false;else if(pauseRequested)miniUserPaused=true;if(miniPlayButton!=null)miniPlayButton.setName(playRequested?"pause":"play");if(playRequested&&inlineNetworkWasLost&&inlineWebView!=null){inlineWebView.reload();inlineNetworkWasLost=false;}});
  }
  private void scheduleInlinePlaybackRecovery(int generation){
   inlineNetworkHandler.postDelayed(()->{
    if(generation!=inlineLoadGeneration||isFinishing()||isDestroyed()||miniUserPaused)return;
    if(!hasInternetConnection()){scheduleInlinePlaybackRecovery(generation);return;}
    try{
     if(inlinePlayer!=null&&(inlinePlaybackRecoveryNeeded||inlinePlayer.getPlaybackState()==Player.STATE_IDLE)){
      inlinePlaybackRecoveryNeeded=false;inlinePlayer.prepare();inlinePlayer.play();
     }else if(inlinePlayer!=null&&!inlinePlayer.isPlaying()&&inlinePlayer.getPlaybackState()==Player.STATE_READY){inlinePlayer.play();}
     else if(inlineWebView!=null&&inlineWebView.getVisibility()==View.VISIBLE&&inlineNetworkWasLost){inlineWebView.reload();inlineNetworkWasLost=false;}
    }catch(RuntimeException error){inlinePlaybackRecoveryNeeded=true;scheduleInlinePlaybackRecovery(generation);}
   },3500L);
  }
  private void updateMiniPlayPauseIcon(){if(miniPlayButton==null)return;if(inlinePlayer!=null){miniPlayButton.setName(inlinePlayer.isPlaying()?"pause":"play");return;}if(inlineWebView!=null&&inlineWebView.getVisibility()==View.VISIBLE){inlineWebView.evaluateJavascript("(function(){var v=document.querySelector('video');return !!v&&!v.paused;})()",value->{if(miniPlayButton!=null)miniPlayButton.setName("true".equals(value)?"pause":"play");});}else miniPlayButton.setName("play");}
  private void setMiniStreamStarted(boolean started){miniStreamStarted=started;if(selected!=null){final String usageId=selected.optString("id"),usageTitle=matchTitle(selected);try{if(started)dataUsageIo.execute(()->DataUsageTracker.startSession(MainActivity.this,usageId,usageTitle));else dataUsageIo.execute(()->DataUsageTracker.stopSession(MainActivity.this));}catch(java.util.concurrent.RejectedExecutionException ignored){}}if(miniLoadingSpinner!=null){miniLoadingSpinner.animate().cancel();if(started){miniLoadingSpinner.animate().alpha(0f).setDuration(140L).withEndAction(()->{if(miniLoadingSpinner!=null&&miniStreamStarted)miniLoadingSpinner.setVisibility(View.GONE);}).start();}else{miniLoadingSpinner.setVisibility(View.VISIBLE);miniLoadingSpinner.setAlpha(0f);miniLoadingSpinner.animate().alpha(1f).setDuration(180L).start();}}if(inlineStatus!=null&&inlineStatus.getText().length()==0)inlineStatus.setVisibility(View.GONE);if(started){miniControlsHandler.removeCallbacks(hideMiniControlsTask);setMiniControlsVisible(false);}else{miniControlsHandler.removeCallbacks(hideMiniControlsTask);setMiniControlsVisible(false);}}
  private void showMiniControls(){if(miniStreamStarted)setMiniControlsVisible(true);}
  private void scheduleMiniControlsHide(){miniControlsHandler.removeCallbacks(hideMiniControlsTask);if(!miniLocked&&miniControlsVisible)miniControlsHandler.postDelayed(hideMiniControlsTask,5000L);}
  private void setMiniControlsVisible(boolean visible){if(visible&&!miniStreamStarted)return;if(miniLocked&&visible)return;miniControlsVisible=visible;if(visible)updateMiniPlayPauseIcon();View[] controls={miniTopControls,miniBottomControls};for(View view:controls){if(view==null)continue;view.animate().cancel();if(visible){view.setVisibility(View.VISIBLE);view.setAlpha(0f);view.bringToFront();view.animate().alpha(1f).setDuration(140L).start();}else{view.animate().alpha(0f).setDuration(110L).withEndAction(()->{if(!miniControlsVisible)view.setVisibility(View.GONE);}).start();}}if(miniDimOverlay!=null){miniDimOverlay.animate().cancel();miniDimOverlay.animate().alpha(visible?0.22f:0f).setDuration(140L).start();}if(inlineStatus!=null&&inlineStatus.getVisibility()==View.VISIBLE)inlineStatus.bringToFront();if(miniUnlockControl!=null)miniUnlockControl.bringToFront();if(miniWatermark!=null)miniWatermark.bringToFront();if(visible)scheduleMiniControlsHide();else miniControlsHandler.removeCallbacks(hideMiniControlsTask);}
  private void updateMiniLockState(){if(miniLockButton!=null)miniLockButton.setImageResource(miniDrawable(miniLocked?"unlock":"lock"));if(miniLocked){miniControlsHandler.removeCallbacks(hideMiniControlsTask);setMiniControlsVisible(false);if(miniUnlockControl!=null)miniUnlockControl.setVisibility(View.VISIBLE);}else{if(miniUnlockControl!=null)miniUnlockControl.setVisibility(View.GONE);setMiniControlsVisible(true);}}
  private class MiniGestureSurface implements View.OnTouchListener{
   private final boolean direct;private float downX,downY,lastY,volumeRemainder;private long lastTap;private boolean moved;
   MiniGestureSurface(boolean direct){this.direct=direct;}
   @Override public boolean onTouch(View view,MotionEvent event){
    if(miniLocked){if(event.getAction()==MotionEvent.ACTION_UP&&miniUnlockControl!=null){miniUnlockControl.setVisibility(View.VISIBLE);miniUnlockControl.bringToFront();}return direct;}
    float x=event.getX(),y=event.getY();
    if(event.getAction()==MotionEvent.ACTION_DOWN){downX=x;downY=y;lastY=y;volumeRemainder=0;moved=false;return direct;}
    if(event.getAction()==MotionEvent.ACTION_MOVE){float dx=x-downX,dy=y-downY;if(Math.abs(dx)>dp(18)||Math.abs(dy)>dp(18))moved=true;if(moved&&Math.abs(dy)>Math.abs(dx)){float delta=(lastY-y)/Math.max(1,view.getHeight());if(downX<view.getWidth()/2f){WindowManager.LayoutParams lp=getWindow().getAttributes();float current=lp.screenBrightness<0?0.5f:lp.screenBrightness;float next=Math.max(0.02f,Math.min(1f,current+delta));lp.screenBrightness=next;getWindow().setAttributes(lp);}else{android.media.AudioManager audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);if(audio!=null){int max=audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC),current=audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);volumeRemainder+=delta*Math.max(1,max);int steps=Math.round(volumeRemainder);if(steps!=0){audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,Math.max(0,Math.min(max,current+steps)),0);volumeRemainder-=steps;}}}}lastY=y;return direct||moved;}
    if(event.getAction()==MotionEvent.ACTION_UP&&!moved){lastTap=System.currentTimeMillis();if(miniControlsVisible)setMiniControlsVisible(false);else showMiniControls();return direct;}
    return direct;
   }
  }
  private void updateMiniTimeline(){
   if(miniSeek==null)return;
   if(inlinePlayer==null){miniSeek.setEnabled(false);miniSeek.setProgress(0);miniSeek.setSecondaryProgress(0);if(miniCurrentTime!=null)miniCurrentTime.setText("");if(miniDurationTime!=null)miniDurationTime.setText("");return;}
   long duration=inlinePlayer.getDuration(),position=inlinePlayer.getCurrentPosition();
   if(duration>0&&duration!=androidx.media3.common.C.TIME_UNSET){miniSeek.setEnabled(inlinePlayer.isCurrentMediaItemSeekable());if(!miniUserSeeking)miniSeek.setProgress((int)Math.max(0,Math.min(1000,position*1000L/duration)));long buffered=inlinePlayer.getBufferedPosition();miniSeek.setSecondaryProgress((int)Math.max(0,Math.min(1000,buffered*1000L/duration)));if(miniCurrentTime!=null&&!miniUserSeeking)miniCurrentTime.setText(formatMiniTime(position));if(miniDurationTime!=null)miniDurationTime.setText(formatMiniTime(duration));}
   else{miniSeek.setEnabled(false);miniSeek.setProgress(0);miniSeek.setSecondaryProgress(0);if(miniCurrentTime!=null)miniCurrentTime.setText("");if(miniDurationTime!=null)miniDurationTime.setText("");}
   if(miniPlayButton!=null)miniPlayButton.setName(inlinePlayer.isPlaying()?"pause":"play");
  }
  private String formatMiniTime(long ms){long sec=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60);}
 private void ensureInlineWebView(){
  if(inlineWebView!=null)return;
  inlineWebView=new WebView(this);inlineWebView.setBackgroundColor(Color.BLACK);
  inlineWebView.getSettings().setJavaScriptEnabled(true);inlineWebView.getSettings().setDomStorageEnabled(true);
  inlineWebView.getSettings().setMediaPlaybackRequiresUserGesture(false);inlineWebView.setLongClickable(false);
  inlineWebView.setOnLongClickListener(v->true);
  inlineWebView.addJavascriptInterface(new Object(){@android.webkit.JavascriptInterface public void onStarted(){runOnUiThread(()->{if(inlineWebGeneration==inlineLoadGeneration){setMiniStreamStarted(true);if(miniPlayButton!=null)miniPlayButton.setName("pause");if(inlineStatus!=null)inlineStatus.setVisibility(View.GONE);}});}@android.webkit.JavascriptInterface public void onPaused(){runOnUiThread(()->{if(inlineWebGeneration==inlineLoadGeneration&&miniPlayButton!=null)miniPlayButton.setName("play");});}},"ZekifyMiniBridge");
  inlineWebView.setWebViewClient(new WebViewClient(){
   @Override public void onPageStarted(WebView view,String url,Bitmap favicon){
    if(url==null||"about:blank".equals(url)||!url.equals(view.getUrl()))return;
    final int generation=inlineLoadGeneration;inlineWebGeneration=generation;
    if(inlineStatus!=null)inlineStatus.setVisibility(View.GONE);if(miniLoadingSpinner!=null)miniLoadingSpinner.setVisibility(View.VISIBLE);setMiniStreamStarted(false);
    if(inlineWebTimeout!=null)inlineNetworkHandler.removeCallbacks(inlineWebTimeout);
    inlineWebTimeout=()->{if(generation==inlineLoadGeneration&&inlineWebGeneration==generation){if(!tryNextInlineSource(generation)&&inlineStatus!=null){inlineStatus.setText("Source timed out. No other source is available.");inlineStatus.setVisibility(View.VISIBLE);if(miniLoadingSpinner!=null)miniLoadingSpinner.setVisibility(View.GONE);}}};
    inlineNetworkHandler.postDelayed(inlineWebTimeout,25000L);
   }
   @Override public void onPageFinished(WebView view,String url){
    if(url==null||"about:blank".equals(url)||!url.equals(view.getUrl())||inlineWebGeneration!=inlineLoadGeneration)return;
    if(inlineWebTimeout!=null)inlineNetworkHandler.removeCallbacks(inlineWebTimeout);
    if(inlineStatus!=null)inlineStatus.setVisibility(View.GONE);if(miniLoadingSpinner!=null)miniLoadingSpinner.setVisibility(View.VISIBLE);
    view.evaluateJavascript("(function(){if(window.__zekifyMiniWatch)return;window.__zekifyMiniWatch=true;function bind(){try{var vs=document.querySelectorAll('video');for(var i=0;i<vs.length;i++){var v=vs[i];if(!v.__zekifyStateBound){v.__zekifyStateBound=true;v.addEventListener('play',function(){ZekifyMiniBridge.onStarted();});v.addEventListener('playing',function(){ZekifyMiniBridge.onStarted();});v.addEventListener('pause',function(){ZekifyMiniBridge.onPaused();});}if(!v.paused&&v.readyState>=3)ZekifyMiniBridge.onStarted();}}catch(e){}}document.addEventListener('loadedmetadata',bind,true);document.addEventListener('play',bind,true);setInterval(bind,700);bind();})()",null);
   }
   @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error){
    if(request.isForMainFrame()&&request.getUrl()!=null&&request.getUrl().toString().equals(view.getUrl())&&inlineWebGeneration==inlineLoadGeneration){
     if(inlineWebTimeout!=null)inlineNetworkHandler.removeCallbacks(inlineWebTimeout);
     if(!tryNextInlineSource(inlineLoadGeneration)){if(inlineStatus!=null){inlineStatus.setText("Source failed. No other source is available.");inlineStatus.setVisibility(View.VISIBLE);}if(miniLoadingSpinner!=null)miniLoadingSpinner.setVisibility(View.GONE);}
    }
   }
   @Override public boolean onRenderProcessGone(WebView view,android.webkit.RenderProcessGoneDetail detail){
    if(view.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)view.getParent()).removeView(view);
    view.destroy();if(inlineWebView==view)inlineWebView=null;
    inlineLoadGeneration++;inlineWebGeneration=inlineLoadGeneration;
    if(inlineWebTimeout!=null)inlineNetworkHandler.removeCallbacks(inlineWebTimeout);
    if(inlineStatus!=null){inlineStatus.setText("Stream player stopped. Choose another source.");inlineStatus.setVisibility(View.VISIBLE);}if(miniLoadingSpinner!=null)miniLoadingSpinner.setVisibility(View.GONE);
    return true;
   }
  });
 }
 private boolean isFctvHlsRelay(String url){try{Uri uri=Uri.parse(url);String path=uri.getPath();return path!=null&&path.equals("/api/public/fctv-hls")&&!uri.getQueryParameter("slot").isEmpty();}catch(Exception ignored){return false;}}
 private boolean directInline(JSONObject s,String url){String type=firstNonEmpty(s,"type","format","mimeType").toLowerCase(Locale.ROOT);String u=url.toLowerCase(Locale.ROOT);return isFctvHlsRelay(url)||type.contains("hls")||type.contains("mpegurl")||type.contains("mp4")||u.matches("(?s).*\\.(m3u8|mp4|m4v|webm)(?:[?#].*)?$");}
 private void startInlineSource(int index){
  if(Looper.myLooper()!=Looper.getMainLooper()){inlineNetworkHandler.post(()->startInlineSource(index));return;}
  if(isFinishing()||isDestroyed()||selectedSources==null||index<0||index>=selectedSources.length())return;
  if(inlineFrame==null||inlineSurface==null||inlinePlayerView==null){
   render();
   inlineNetworkHandler.postDelayed(()->{if(!isFinishing()&&!isDestroyed()&&selectedSources!=null&&index<selectedSources.length()&&inlineFrame!=null&&inlineSurface!=null&&inlinePlayerView!=null)startInlineSourceInternal(index);},100L);
   return;
  }
  try{startInlineSourceInternal(index);}
  catch(RuntimeException error){
   recordBug("INLINE_SOURCE_START",error,null);
   if(inlineStatus!=null){inlineStatus.setText("Could not open this source. Choose another source or retry.");inlineStatus.setVisibility(View.VISIBLE);}
   if(miniLoadingSpinner!=null)miniLoadingSpinner.setVisibility(View.GONE);
   setMiniStreamStarted(false);
  }
 }
 private boolean tryNextInlineSource(int generation){if(generation!=inlineLoadGeneration||selectedSources==null)return false;for(int next=selectedSourceIndex+1;next<selectedSources.length();next++){JSONObject candidate=selectedSources.optJSONObject(next);if(candidate==null)continue;String candidateUrl=firstNonEmpty(candidate,"streamUrl","mediaUrl","url","embedUrl");if(candidateUrl.isEmpty())continue;inlineRetryCount=0;startInlineSource(next);return true;}return false;}
 private void startInlineSourceInternal(int index){
  if(selectedSources==null||index<0||index>=selectedSources.length())return;selectedSourceIndex=index;rememberSelectedSource(index);final int generation=++inlineLoadGeneration;JSONObject s=selectedSources.optJSONObject(index);if(s==null)return;
  String url=firstNonEmpty(s,"streamUrl","mediaUrl","url","embedUrl");if(url.startsWith("/"))url=API+url;if(url.isEmpty()){if(inlineStatus!=null){inlineStatus.setText("This source has no playback URL.");inlineStatus.setVisibility(View.VISIBLE);}if(miniLoadingSpinner!=null)miniLoadingSpinner.setVisibility(View.GONE);return;}
  boolean directSource=directInline(s,url);if(inlineWebTimeout!=null)inlineNetworkHandler.removeCallbacks(inlineWebTimeout);if(inlinePlayer!=null){try{inlinePlayer.stop();inlinePlayer.clearMediaItems();}catch(RuntimeException ignored){}}if(inlinePlayerView!=null){inlinePlayerView.setPlayer(null);inlinePlayerView.setVisibility(View.GONE);}if(inlineWebView!=null){inlineWebView.stopLoading();inlineWebView.setVisibility(View.GONE);}
  if(inlineFrame==null||inlineSurface==null)return;
  if(directSource){
   inlinePlayerView.setVisibility(View.VISIBLE);if(inlinePlayerView.getParent()!=null)((android.view.ViewGroup)inlinePlayerView.getParent()).removeView(inlinePlayerView);inlineSurface.removeAllViews();inlineSurface.addView(inlinePlayerView,new FrameLayout.LayoutParams(-1,-1));
   Map<String,String> headers=new HashMap<>();JSONObject raw=s.optJSONObject("headers");if(raw!=null){Iterator<String> it=raw.keys();while(it.hasNext()){String k=it.next();headers.put(k,raw.optString(k));}}String ref=firstNonEmpty(s,"referer","referrer");if(!ref.isEmpty())headers.put("Referer",ref);
   DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory().setUserAgent(firstNonEmpty(s,"userAgent").isEmpty()?"Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36":firstNonEmpty(s,"userAgent")).setAllowCrossProtocolRedirects(true).setDefaultRequestProperties(headers);DefaultDataSource.Factory data=new DefaultDataSource.Factory(this,http);
   inlineRetryCount=0;if(inlineTrackSelector==null)inlineTrackSelector=new DefaultTrackSelector(this);final ExoPlayer sourcePlayer=inlinePlayer!=null?inlinePlayer:new ExoPlayer.Builder(this,new DefaultRenderersFactory(this).setEnableDecoderFallback(true)).setTrackSelector(inlineTrackSelector).build();inlinePlayer=sourcePlayer;inlinePlayerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FILL);inlinePlayerView.setPlayer(sourcePlayer);if(inlinePlayerListener!=null)sourcePlayer.removeListener(inlinePlayerListener);inlinePlayerListener=new Player.Listener(){public void onPlaybackStateChanged(int state){if(generation!=inlineLoadGeneration||inlinePlayer!=sourcePlayer)return;if(state==Player.STATE_BUFFERING){setMiniStreamStarted(false);if(inlineStatus!=null)inlineStatus.setVisibility(View.GONE);inlineNetworkHandler.removeCallbacksAndMessages(null);inlineNetworkHandler.postDelayed(()->{if(generation==inlineLoadGeneration&&inlinePlayer==sourcePlayer&&sourcePlayer.getPlaybackState()==Player.STATE_BUFFERING){if(inlineStatus!=null){inlineStatus.setText("Stream is buffering. Zekify will keep trying to reconnect.");inlineStatus.setVisibility(View.VISIBLE);}if(miniLoadingSpinner!=null)miniLoadingSpinner.setVisibility(View.GONE);inlinePlaybackRecoveryNeeded=true;if(!miniUserPaused)scheduleInlinePlaybackRecovery(generation);}},15000L);}else if(state==Player.STATE_READY){inlineNetworkHandler.removeCallbacksAndMessages(null);inlineRetryCount=0;setMiniStreamStarted(sourcePlayer.isPlaying());if(inlineStatus!=null)inlineStatus.setVisibility(View.GONE);}}public void onIsPlayingChanged(boolean isPlaying){if(generation==inlineLoadGeneration&&inlinePlayer==sourcePlayer){if(isPlaying){miniUserPaused=false;inlinePlaybackRecoveryNeeded=false;inlineNetworkWasLost=false;setMiniStreamStarted(true);if(inlineStatus!=null)inlineStatus.setVisibility(View.GONE);}else if(sourcePlayer.getPlaybackState()==Player.STATE_BUFFERING||sourcePlayer.getPlaybackState()==Player.STATE_IDLE){setMiniStreamStarted(false);}else if(miniStreamStarted){if(miniPlayButton!=null)miniPlayButton.setName("play");setMiniControlsVisible(true);scheduleMiniControlsHide();}}}public void onPlayerError(PlaybackException e){if(generation!=inlineLoadGeneration||inlinePlayer!=sourcePlayer)return;inlinePlaybackRecoveryNeeded=true;if(inlineStatus!=null){inlineStatus.setText("Connection lost. Reconnecting automatically…");inlineStatus.setVisibility(View.VISIBLE);}if(miniLoadingSpinner!=null)miniLoadingSpinner.setVisibility(View.GONE);scheduleInlinePlaybackRecovery(generation);}};sourcePlayer.addListener(inlinePlayerListener);
   boolean hls=isFctvHlsRelay(url)||url.toLowerCase(Locale.ROOT).matches("(?s).*\\.m3u8(?:[?#].*)?$");MediaItem item=new MediaItem.Builder().setUri(Uri.parse(url)).setMimeType(hls?MimeTypes.APPLICATION_M3U8:null).build();
   if(hls)inlinePlayer.setMediaSource(new HlsMediaSource.Factory(data).createMediaSource(item));else inlinePlayer.setMediaSource(new androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(data).createMediaSource(item));inlinePlayer.prepare();inlinePlayer.play();
  }else{
   ensureInlineWebView();inlineSurface.removeAllViews();inlineWebView.setVisibility(View.VISIBLE);inlineSurface.addView(inlineWebView,new FrameLayout.LayoutParams(-1,-1));if(inlineStatus!=null)inlineStatus.setVisibility(View.GONE);if(miniLoadingSpinner!=null)miniLoadingSpinner.setVisibility(View.VISIBLE);setMiniStreamStarted(false);inlineWebView.loadUrl(url);
  }
  renderMiniSources();
 }
 // Keep the ExoPlayer instance warm when switching matches; source changes reuse it instead of blocking the UI on release.\n private void stopInlinePlayback(false){stopInlinePlayback(false);}
 private void stopInlinePlayback(boolean keepPlayerWarm){try{dataUsageIo.execute(()->DataUsageTracker.stopSession(MainActivity.this));}catch(java.util.concurrent.RejectedExecutionException ignored){}miniTimelineHandler.removeCallbacksAndMessages(null);miniSeek=null;miniTime=null;miniPlayButton=null;miniDimOverlay=null;miniLoadingSpinner=null;miniStreamStarted=false;inlineSurface=null;inlineLoadGeneration++;inlineNetworkHandler.removeCallbacksAndMessages(null);if(inlinePlayer!=null){try{inlinePlayer.pause();if(!keepPlayerWarm){inlinePlayer.stop();inlinePlayer.clearMediaItems();inlinePlayer.release();inlinePlayer=null;inlineTrackSelector=null;}}catch(RuntimeException ignored){if(!keepPlayerWarm){inlinePlayer=null;inlineTrackSelector=null;}}}if(inlinePlayerView!=null){inlinePlayerView.setPlayer(null);inlinePlayerView.setVisibility(View.GONE);}if(inlineWebTimeout!=null)inlineNetworkHandler.removeCallbacks(inlineWebTimeout);if(inlineWebView!=null){inlineWebView.stopLoading();inlineWebView.setVisibility(View.GONE);}if(inlineFrame!=null)inlineFrame.removeAllViews();inlineFrame=null;inlineSurface=null;inlineSources=null;inlineStatus=null;}
 private void launchFullscreen(){launchFullscreen(false);}
 private void launchFullscreen(boolean lockOnOpen){if(selectedSources==null||selectedSources.length()==0)return;JSONObject source=selectedSources.optJSONObject(selectedSourceIndex);String activeUrl=source==null?"":firstNonEmpty(source,"streamUrl","mediaUrl","url","embedUrl");if(activeUrl.startsWith("/"))activeUrl=API+activeUrl;PlayerActivity.transferredMuted=miniMuted;if(inlinePlayer!=null){PlayerActivity.transferredPlayer=inlinePlayer;inlinePlayer=null;if(inlinePlayerView!=null){PlayerActivity.transferredPlayerView=inlinePlayerView;if(inlinePlayerView.getParent() instanceof ViewGroup)((ViewGroup)inlinePlayerView.getParent()).removeView(inlinePlayerView);inlinePlayerView=null;}}if(inlineWebView!=null){PlayerActivity.transferredWebView=inlineWebView;if(inlineWebView.getParent() instanceof ViewGroup)((ViewGroup)inlineWebView.getParent()).removeView(inlineWebView);inlineWebView=null;}PlayerActivity.returnToMainActivity=true;Intent i=new Intent(this,PlayerActivity.class);i.putExtra("sources",selectedSources.toString());i.putExtra("sourceIndex",selectedSourceIndex);i.putExtra("match",matchTitle(selected));i.putExtra("matchId",selected.optString("id"));i.putExtra("activeUrl",activeUrl);i.putExtra("lockOnOpen",lockOnOpen);startActivity(i);overridePendingTransition(0,0);}
 private void renderSourceChoices(JSONArray sources){
  if(sourceList==null)return;sourceList.removeAllViews();if(sources==null||sources.length()==0)return;
  TextView heading=txt("CHOOSE A STREAM SOURCE",10,MUTED,true);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.bottomMargin=dp(8);sourceList.addView(heading,hp);
  for(int i=0;i<sources.length();i++){final int index=i;JSONObject s=sources.optJSONObject(i);if(s==null)continue;boolean active=i==selectedSourceIndex;LinearLayout item=row();item.setBackground(active?chipSurface(true):sheetSurface(13));pad(item,13,11,13,11);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,dp(60));ip.bottomMargin=dp(7);sourceList.addView(item,ip);
   TextView radio=txt(active?"●":"○",18,Color.WHITE,true);item.addView(radio,new LinearLayout.LayoutParams(dp(22),-2));LinearLayout info=col();LinearLayout.LayoutParams inf=new LinearLayout.LayoutParams(0,-2,1);inf.leftMargin=dp(10);item.addView(info,inf);
   info.addView(txt(s.optString("source","Source "+(i+1)),13,Color.WHITE,true));String meta=s.optString("language","");if(s.optBoolean("hd"))meta+=(meta.isEmpty()?"":"  ·  ")+"HD";if(meta.isEmpty())meta="Stream "+(i+1);TextView sub=txt(meta,10,MUTED,false);LinearLayout.LayoutParams subp=new LinearLayout.LayoutParams(-1,-2);subp.topMargin=dp(3);info.addView(sub,subp);
   if(active)item.addView(txt("SELECTED",9,Color.WHITE,true));item.setOnClickListener(v->{selectedSourceIndex=index;renderSourceChoices(sources);if(matchPreview!=null){String previewUrl=firstNonEmpty(s,"streamUrl","mediaUrl","url","embedUrl");if(previewUrl.startsWith("/"))previewUrl=API+previewUrl;if(!previewUrl.isEmpty())matchPreview.loadUrl(previewUrl);}});
  }
 }
 private void openPendingMatchIfAvailable(){if(offlineDialog!=null&&offlineDialog.isShowing())return;if(pendingMatchId==null||pendingMatchId.isEmpty())return;for(JSONObject match:matches){if(pendingMatchId.equals(match.optString("id"))){pendingMatchId="";selectMatch(match);return;}}pendingMatchId="";Toast.makeText(this,"That match is no longer in the latest fixtures.",Toast.LENGTH_SHORT).show();}
 @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if("com.v3x.zekify.OPEN_UPDATE".equals(intent.getAction())){checkForUpdates(true);return;}String id=intent.getStringExtra("matchId");if(id!=null&&!id.isEmpty()){pendingMatchId=id;openPendingMatchIfAvailable();}}
 private int popularScore(JSONObject match){if(match==null)return 0;if(match.optBoolean("popular")||match.optBoolean("isPopular")||match.optBoolean("featured")||match.optBoolean("trending"))return 1000;int score=Math.max(match.optInt("popularity",0),match.optInt("popularScore",0));score=Math.max(score,match.optInt("viewers",0));score=Math.max(score,match.optInt("watchers",0));score=Math.max(score,match.optInt("views",0));return Math.max(0,score);}
 private final java.util.concurrent.ConcurrentHashMap<String,String> hotTeamNameCache=new java.util.concurrent.ConcurrentHashMap<>();
 private String normalizeHotTeam(String value){
  if(value==null||value.isEmpty())return "";
  String key=value.toLowerCase(Locale.ROOT);
  String cached=hotTeamNameCache.get(key);if(cached!=null)return cached;
  String decomposed=java.text.Normalizer.normalize(key.replace("&","and"),java.text.Normalizer.Form.NFD);
  StringBuilder out=new StringBuilder(decomposed.length());boolean space=true;
  for(int i=0;i<decomposed.length();){int cp=decomposed.codePointAt(i);i+=Character.charCount(cp);int type=Character.getType(cp);
   if(type==Character.NON_SPACING_MARK||type==Character.COMBINING_SPACING_MARK||type==Character.ENCLOSING_MARK)continue;
   if((cp>='a'&&cp<='z')||(cp>='0'&&cp<='9')){out.append((char)cp);space=false;}
   else if(!space){out.append(' ');space=true;}
  }
  int len=out.length();if(len>0&&out.charAt(len-1)==' ')out.setLength(len-1);
  String normalized=out.toString();
  StringBuilder cleaned=new StringBuilder(normalized.length());
  for(String token:normalized.split(" ")){
   if(token.isEmpty()||token.equals("fc")||token.equals("cf")||token.equals("sc")||token.equals("afc")||token.equals("ac")||token.equals("club")||token.equals("football")||token.equals("sporting"))continue;
   if(cleaned.length()>0)cleaned.append(' ');cleaned.append(token);
  }
  String result=cleaned.toString();hotTeamNameCache.putIfAbsent(key,result);return result;
 }
 private void sortMatchesByPriority(ArrayList<JSONObject> items){
  if(items==null||items.size()<2)return;
  final java.util.IdentityHashMap<JSONObject,int[]> scores=new java.util.IdentityHashMap<>();
  for(JSONObject item:items)scores.put(item,new int[]{hotScore(item),popularScore(item)});
  Collections.sort(items,(a,b)->{int[] x=scores.get(a),y=scores.get(b);int hot=Integer.compare(y[0],x[0]);return hot!=0?hot:Integer.compare(y[1],x[1]);});
 }
 private boolean isAutomaticHotClub(String value){
  String n=normalizeHotTeam(value);
  String[] clubs={"real madrid","barcelona","atletico madrid","manchester united","manchester city","liverpool","arsenal","chelsea","tottenham hotspur","newcastle united","bayern munich","bayern munchen","bayern","borussia dortmund","bayer leverkusen","paris saint germain","psg","juventus","inter milan","internazionale","ac milan","napoli","roma","ajax","psv eindhoven","feyenoord","benfica","porto","sporting cp","celtic","rangers","galatasaray","fenerbahce","al ahly","mamelodi sundowns","esperance de tunis","flamengo","palmeiras","corinthians","sao paulo","boca juniors","river plate","al hilal","al hilal saudi","al nassr","al ittihad","al ahli saudi","monterrey","club america","tigres uanl","inter miami"};
  for(String club:clubs)if(n.equals(normalizeHotTeam(club)))return true;
  return false;
 }
 private int nationalTeamWeight(String value){
  String n=normalizeHotTeam(value);
  String[] elite={"argentina","brazil","france","england","spain","germany","italy","portugal","netherlands"};
  for(String country:elite)if(n.equals(normalizeHotTeam(country)))return 5;
  String[] major={"morocco","egypt","nigeria","ghana","senegal","ivory coast","cote d ivoire","algeria","mexico","united states","usa","uruguay","colombia","belgium","croatia","japan","south korea","korea republic","turkey","scotland"};
  for(String country:major)if(n.equals(normalizeHotTeam(country)))return 4;
  if(n.equals("congo"))return 1;
  String[] strong={"jamaica","south africa","cameroon","tunisia","dr congo","democratic republic of the congo","congo dr","costa rica","canada","australia","switzerland","denmark","sweden","norway","poland","serbia","ukraine","czech republic","austria","wales","ecuador","chile","paraguay","peru","saudi arabia","qatar","iran","uzbekistan"};
  for(String country:strong)if(n.equals(normalizeHotTeam(country)))return 3;
  String[] emerging={"mali","burkina faso","zambia","zimbabwe","uganda","kenya","tanzania","angola","mozambique","cape verde","gabon","gambia","benin","togo","mauritania","libya","sudan","ethiopia","new zealand","honduras","panama","haiti","trinidad and tobago"};
  for(String country:emerging)if(n.equals(normalizeHotTeam(country)))return 2;
  return 0;
 }
 private boolean isMajorRivalry(JSONObject match){
  String h=normalizeHotTeam(team(match,"home")),a=normalizeHotTeam(team(match,"away"));
  String pair=h.compareTo(a)<=0?h+"|"+a:a+"|"+h;
  String[] rivalries={"argentina|brazil","england|scotland","england|france","england|germany","france|germany","morocco|egypt","ghana|nigeria","ivory coast|senegal","cote d ivoire|senegal","jamaica|mexico","mexico|united states","mexico|usa","japan|south korea","south korea|korea republic","celtic|rangers","arsenal|tottenham hotspur","inter milan|ac milan","atletico madrid|real madrid","barcelona|real madrid","boca juniors|river plate","fenerbahce|galatasaray","al ahly|zamalek"};
  for(String rivalry:rivalries)if(pair.equals(rivalry))return true;
  return false;
 }
 private int nationalFixtureScore(JSONObject match){
  return nationalTeamWeight(team(match,"home"))+nationalTeamWeight(team(match,"away"));
 }
 private boolean hasOtherMajorLiveFixture(JSONObject current){
  String currentId=current==null?"":current.optString("id");
  for(JSONObject other:matches){
   if(other==null||!isLiveMatch(other)||currentId.equals(other.optString("id")))continue;
   if(isAutomaticHotClub(team(other,"home"))||isAutomaticHotClub(team(other,"away"))||isMajorRivalry(other)||nationalFixtureScore(other)>=7)return true;
  }
  return false;
 }
 private boolean isHighProfileCompetition(JSONObject match){
  String competition=leagueName(match).toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").trim();
  String[] major={"uefa champions league","champions league","uefa europa league","europa league","uefa conference league","conference league","premier league","la liga","laliga","bundesliga","serie a","ligue 1","copa libertadores","caf champions league","africa cup of nations","afcon","fifa world cup","world cup","uefa euro","european championship","copa america","fifa club world cup","club world cup","fa cup","copa del rey","dfb pokal","coppa italia","coupe de france","gold cup","concacaf nations league","world cup qualifiers","fifa world cup qualification","africa cup of nations qualification"};
  for(String name:major)if(competition.contains(name))return true;
  return false;
 }
 private int hotScore(JSONObject match){
  if(match==null)return 0;
  boolean live=isLiveMatch(match);
  boolean homeClub=isAutomaticHotClub(team(match,"home"));
  boolean awayClub=isAutomaticHotClub(team(match,"away"));
  if(homeClub||awayClub)return live?100:78;
  if(isMajorRivalry(match))return live?95:74;
  int nationalScore=nationalFixtureScore(match);
  if(nationalScore>=7)return isHighProfileCompetition(match)?(live?90:70):(live?85:65);
  if(nationalScore>=6&&!hasOtherMajorLiveFixture(match))return isHighProfileCompetition(match)?(live?88:68):(live?80:62);
  if(isHighProfileCompetition(match)&&popularScore(match)>0)return live?75:60;
  return 0;
 }
 private boolean isHotMatch(JSONObject match){return hotScore(match)>0;}
 
 private Set<String> getScheduledIds(){Set<String> stored=appPrefs==null?null:appPrefs.getStringSet(REMINDER_IDS,Collections.emptySet());return stored==null?new HashSet<>():new HashSet<>(stored);}
 private boolean isMatchScheduled(JSONObject match){return match!=null&&getScheduledIds().contains(match.optString("id"));}
 private void createReminderChannel(){if(Build.VERSION.SDK_INT>=26){NotificationManager manager=getSystemService(NotificationManager.class);if(manager!=null){NotificationChannel channel=new NotificationChannel("zekify_match_reminders_v2","Match reminders",NotificationManager.IMPORTANCE_HIGH);channel.setDescription("Kickoff reminders for matches selected in Zekify TV");channel.setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION),new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());channel.enableVibration(true);manager.createNotificationChannel(channel);}}}
 private boolean hasNotificationPermission(){return Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
  private void requestNotificationPermission(){if(Build.VERSION.SDK_INT>=33&&!hasNotificationPermission())requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},4102);}
  private void requestUpdateNotificationPermission(){if(Build.VERSION.SDK_INT>=33&&!hasNotificationPermission()&&!appPrefs.getBoolean("update_notification_permission_asked",false)){appPrefs.edit().putBoolean("update_notification_permission_asked",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},4103);}}
  @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==4102){if(grantResults.length>0&&grantResults[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)Toast.makeText(this,"Notifications enabled. Tap the match bell again to schedule it.",Toast.LENGTH_LONG).show();else Toast.makeText(this,"Notifications are blocked. Enable them in Android app settings to receive match alerts.",Toast.LENGTH_LONG).show();}if(requestCode==4103){if(grantResults.length>0&&grantResults[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)checkForUpdates(true);else Toast.makeText(this,"Allow notifications to receive Zekify TV update alerts.",Toast.LENGTH_LONG).show();}}
 private void showWebsiteUpdateDialog(){
  if(isFinishing()||isDestroyed())return;Dialog dialog=new Dialog(this);LinearLayout panel=col();panel.setBackground(shape(0xff11151d,25));pad(panel,22,22,22,18);
  LinearLayout logo=new LinearLayout(this);logo.setGravity(Gravity.CENTER);logo.setBackground(shape(Color.BLACK,20));logo.addView(new Ball(this),new LinearLayout.LayoutParams(dp(54),dp(54)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(70),dp(70));lp.gravity=Gravity.CENTER;lp.bottomMargin=dp(15);panel.addView(logo,lp);
  TextView title=txt("You're up to date",19,Color.WHITE,true);title.setGravity(Gravity.CENTER);panel.addView(title);
  TextView body=txt("Discover the latest from Zekify TV on our website.",12,MUTED,false);body.setGravity(Gravity.CENTER);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);bp.topMargin=dp(7);panel.addView(body,bp);
  LinearLayout visit=row();visit.setGravity(Gravity.CENTER);visit.setBackground(ripple(ORANGE,15));ImageView browser=new ImageView(this);int browserId=getResources().getIdentifier("zekify_ic_website","drawable",getPackageName());if(browserId!=0)browser.setImageResource(browserId);browser.setColorFilter(Color.WHITE);visit.addView(browser,new LinearLayout.LayoutParams(dp(20),dp(20)));TextView visitLabel=txt("Visit our website",14,Color.WHITE,true);LinearLayout.LayoutParams vlp=new LinearLayout.LayoutParams(-2,-2);vlp.leftMargin=dp(9);visit.addView(visitLabel,vlp);LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,dp(50));vp.topMargin=dp(20);panel.addView(visit,vp);visit.setOnClickListener(v->{dialog.dismiss();openExternal("https://zekify.cc.cd");});
  TextView close=txt("Close",12,MUTED,true);close.setGravity(Gravity.CENTER);panel.addView(close,new LinearLayout.LayoutParams(-1,dp(42)));close.setOnClickListener(v->dialog.dismiss());
  dialog.setContentView(panel);dialog.show();Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(48),dp(380)),-2);}
 }
 private void checkForUpdates(boolean showUpToDate){
  if(isFinishing()||isDestroyed())return;
  ZekifyUpdateManager.check(this,(update,error)->{
   if(isFinishing()||isDestroyed())return;
   if(error!=null&&!error.trim().isEmpty()){startupUpdateReady=true;maybeFinishStartupSync();if(showUpToDate)Toast.makeText(this,"Update check failed: "+error,Toast.LENGTH_LONG).show();return;}
   if(update!=null){
    startupUpdateReady=true;
    if(startupSyncActive){startupSyncActive=false;if(startupTimeoutTask!=null)startupTimeoutHandler.removeCallbacks(startupTimeoutTask);hideStartupSplash();}
    requestUpdateNotificationPermission();
    ZekifyUpdateManager.showRequiredUpdate(this,update);
    return;
   }
   startupUpdateReady=true;maybeFinishStartupSync();
   if(showUpToDate)showWebsiteUpdateDialog();
  });
 }
 private void checkForUpdatesAutomatically(){
  if(appPrefs==null||isFinishing()||isDestroyed()||!hasInternetConnection())return;
  long now=System.currentTimeMillis();
  long last=appPrefs.getLong("updater_last_auto_check",0L);
  if(now-last<5L*60L*1000L)return;
  appPrefs.edit().putLong("updater_last_auto_check",now).apply();
  ZekifyUpdateManager.check(this,(update,error)->{
   if(isFinishing()||isDestroyed()||error!=null||update==null)return;
   requestUpdateNotificationPermission();
   String updateKey=update.version+":"+update.buildCode;
   String prompted=appPrefs.getString("updater_prompted_version","");
   if(updateKey.equals(prompted))return;
   appPrefs.edit().putString("updater_prompted_version",updateKey).apply();
   ZekifyUpdateManager.showRequiredUpdate(this,update);
  });
 }
 private void toggleMatchReminder(JSONObject match){if(match==null||appPrefs==null)return;String id=match.optString("id","");long kickoff=match.optLong("date",0);if(id.isEmpty()||kickoff<=System.currentTimeMillis()){Toast.makeText(this,"Only upcoming matches can be scheduled.",Toast.LENGTH_SHORT).show();return;}Set<String> ids=getScheduledIds();if(ids.contains(id)){ids.remove(id);cancelReminder(id,15);cancelReminder(id,0);JSONObject records=getScheduledRecords();records.remove(id);appPrefs.edit().putString("scheduled_match_records",records.toString()).putStringSet(REMINDER_IDS,new HashSet<>(ids)).apply();Toast.makeText(this,"Match reminder removed.",Toast.LENGTH_SHORT).show();}else{if(!hasNotificationPermission()){requestNotificationPermission();Toast.makeText(this,"Allow notifications, then tap this bell again.",Toast.LENGTH_LONG).show();return;}boolean first=scheduleReminder(match,15,"reminder");boolean second=setting("kickoff_alert",true)&&scheduleReminder(match,0,"kickoff-check");if(!first&&!second){Toast.makeText(this,"Could not schedule this reminder. Check Android alarm and notification settings.",Toast.LENGTH_LONG).show();return;}ids.add(id);JSONObject records=getScheduledRecords();try{records.put(id,match);}catch(JSONException ignored){}appPrefs.edit().putString("scheduled_match_records",records.toString()).putStringSet(REMINDER_IDS,new HashSet<>(ids)).apply();Toast.makeText(this,"Match scheduled. Alerts set for 15 minutes before kickoff and kickoff.",Toast.LENGTH_LONG).show();}if(selected==null)render();}
 private boolean scheduleReminder(JSONObject match,int minutes,String kind){try{long kickoff=match.optLong("date",0);long at=minutes==0?kickoff:kickoff-minutes*60_000L;if(kickoff<=System.currentTimeMillis()||at<=System.currentTimeMillis())return false;Intent intent=new Intent(this,MatchReminderReceiver.class);intent.putExtra("matchId",match.optString("id"));intent.putExtra("matchTitle",matchTitle(match));intent.putExtra("kind",kind);int requestCode=match.optString("id").hashCode()*31+minutes;PendingIntent pending=PendingIntent.getBroadcast(this,requestCode,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);AlarmManager alarm=(AlarmManager)getSystemService(ALARM_SERVICE);if(alarm==null)return false;alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pending);return true;}catch(RuntimeException error){return false;}}
 private void cancelReminder(String id,int minutes){Intent intent=new Intent(this,MatchReminderReceiver.class);int requestCode=id.hashCode()*31+minutes;PendingIntent pending=PendingIntent.getBroadcast(this,requestCode,intent,PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE);if(pending!=null){AlarmManager alarm=(AlarmManager)getSystemService(ALARM_SERVICE);if(alarm!=null)alarm.cancel(pending);pending.cancel();}}
 private JSONObject getScheduledRecords(){try{return new JSONObject(appPrefs==null?"{}":appPrefs.getString("scheduled_match_records","{}"));}catch(Exception ignored){return new JSONObject();}}
 private boolean matchHasStarted(JSONObject match){if(match==null)return true;String status=match.optString("status","").trim().toLowerCase(Locale.ROOT);return match.optLong("date",0L)<=System.currentTimeMillis()||status.equals("live")||status.equals("in play")||status.equals("1h")||status.equals("2h")||status.equals("ht")||status.equals("finished")||status.equals("ft")||status.equals("ended")||status.equals("full time")||status.equals("completed");}
 private void removeScheduledMatch(String id){if(id==null||id.isEmpty())return;Set<String> ids=new HashSet<>(getScheduledIds());ids.remove(id);cancelReminder(id,15);cancelReminder(id,0);JSONObject records=getScheduledRecords();records.remove(id);appPrefs.edit().putString("scheduled_match_records",records.toString()).putStringSet(REMINDER_IDS,ids).apply();}
 private void pruneStartedScheduledMatches(){Set<String> ids=new HashSet<>(getScheduledIds());if(ids.isEmpty())return;JSONObject records=getScheduledRecords();boolean changed=false;for(String id:new HashSet<>(ids)){JSONObject match=records.optJSONObject(id);for(JSONObject current:matches){if(id.equals(current.optString("id"))){match=current;try{records.put(id,current);}catch(Exception ignored){}break;}}if(match!=null&&matchHasStarted(match)){ids.remove(id);cancelReminder(id,15);cancelReminder(id,0);records.remove(id);changed=true;}}if(changed)appPrefs.edit().putString("scheduled_match_records",records.toString()).putStringSet(REMINDER_IDS,ids).apply();}
 private void showScheduledMatches(){showDestination("schedule");}
 private void openExternal(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception error){Toast.makeText(this,"No app is available to open this link.",Toast.LENGTH_SHORT).show();}}
 private void showDataUsage(){
  try{dataUsageIo.execute(()->DataUsageTracker.sample(MainActivity.this));}catch(java.util.concurrent.RejectedExecutionException ignored){}
  Dialog d=new Dialog(this);LinearLayout panel=col();panel.setBackground(shape(0xff0b0b0b,22));pad(panel,18,16,18,16);
  LinearLayout head=row();head.addView(txt("DATA USAGE",15,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));NativeIcon close=new NativeIcon(this,"close",Color.WHITE);head.addView(close,new LinearLayout.LayoutParams(dp(34),dp(34)));close.setOnClickListener(v->d.dismiss());panel.addView(head);
  TextView note=txt("Zekify TV only · measured app UID traffic · Africa/Kampala",9,MUTED,false);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=dp(5);panel.addView(note,np);
  LinearLayout totals=row();LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,-2);tp.topMargin=dp(14);panel.addView(totals,tp);
  TextView wifi=txt("—",22,Color.WHITE,true),mobile=txt("—",22,Color.WHITE,true),all=txt("—",22,Color.WHITE,true);
  totals.addView(dataUsageTile("WI-FI",wifi),new LinearLayout.LayoutParams(0,-2,1));totals.addView(dataUsageTile("MOBILE",mobile),new LinearLayout.LayoutParams(0,-2,1));
  LinearLayout period=row();LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(42));pp.topMargin=dp(14);panel.addView(period,pp);
  ScrollView scroll=new ScrollView(this);LinearLayout content=col();scroll.addView(content);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,0,1);sp.topMargin=dp(12);panel.addView(scroll,sp);
  Runnable[] render={null};final int[] selectedPeriod={1};
  render[0]=()->{period.removeAllViews();String[] labels={"TODAY","7 DAYS","THIS MONTH"};int[] days={1,7,-1};for(int i=0;i<labels.length;i++){final int ix=i;TextView b=txt(labels[i],10,selectedPeriod[0]==i?Color.BLACK:Color.WHITE,true);b.setGravity(Gravity.CENTER);b.setBackground(shape(selectedPeriod[0]==i?Color.WHITE:0xff1b1b1b,20));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-1,1);bp.rightMargin=dp(5);period.addView(b,bp);b.setOnClickListener(v->{selectedPeriod[0]=ix;render[0].run();});}
   int count=days[selectedPeriod[0]];long w=DataUsageTracker.total(this,count,"wifi"),m=DataUsageTracker.total(this,count,"mobile"),t=w+m;wifi.setText(formatDataBytes(w));mobile.setText(formatDataBytes(m));all.setText(formatDataBytes(t));content.removeAllViews();
   TextView totalLabel=txt("TOTAL ZEKIFY TV USAGE  ·  "+formatDataBytes(t),12,Color.WHITE,true);content.addView(totalLabel);TextView detail=txt("Wi-Fi  "+formatDataBytes(w)+"     Mobile  "+formatDataBytes(m),10,MUTED,false);LinearLayout.LayoutParams dp0=new LinearLayout.LayoutParams(-1,-2);dp0.topMargin=dp(5);content.addView(detail,dp0);
   TextView daysHead=txt("DAILY BREAKDOWN",10,Color.WHITE,true);LinearLayout.LayoutParams daysHeadP=new LinearLayout.LayoutParams(-1,-2);daysHeadP.topMargin=dp(18);daysHeadP.bottomMargin=dp(8);content.addView(daysHead,daysHeadP);
   JSONArray daily=DataUsageTracker.dailyBreakdown(this,count);for(int di=0;di<daily.length();di++){JSONObject day=daily.optJSONObject(di);if(day==null)continue;long dw=day.optLong("wifi"),dm=day.optLong("mobile"),dt=dw+dm;String raw=day.optString("date","");String dateLabel=raw.length()==8?raw.substring(0,4)+"-"+raw.substring(4,6)+"-"+raw.substring(6):raw;LinearLayout dayCard=col();dayCard.setBackground(shape(0xff171717,12));pad(dayCard,10,9,10,9);LinearLayout.LayoutParams dayP=new LinearLayout.LayoutParams(-1,-2);dayP.bottomMargin=dp(6);content.addView(dayCard,dayP);LinearLayout dayTop=row();dayTop.setGravity(Gravity.CENTER_VERTICAL);dayTop.addView(txt(dateLabel,10,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));dayTop.addView(txt(formatDataBytes(dt),10,Color.WHITE,true));dayCard.addView(dayTop);LinearLayout bar=row();bar.setVisibility(dt>0?View.VISIBLE:View.GONE);LinearLayout.LayoutParams barP=new LinearLayout.LayoutParams(-1,dp(4));barP.topMargin=dp(7);dayCard.addView(bar,barP);float ww=dt>0?Math.max(.02f,(float)dw/dt):1f, mw=dt>0?Math.max(.02f,(float)dm/dt):1f;View wb=new View(this);wb.setBackground(shape(0xffeeeeee,4));View mb=new View(this);mb.setBackground(shape(0xff666666,4));bar.addView(wb,new LinearLayout.LayoutParams(0,-1,ww));LinearLayout.LayoutParams mbp=new LinearLayout.LayoutParams(0,-1,mw);mbp.leftMargin=dp(2);bar.addView(mb,mbp);TextView networkDetail=txt("Wi-Fi "+formatDataBytes(dw)+"  ·  Mobile "+formatDataBytes(dm),8,MUTED,false);LinearLayout.LayoutParams ndp=new LinearLayout.LayoutParams(-1,-2);ndp.topMargin=dp(5);dayCard.addView(networkDetail,ndp);}
   TextView matchHead=txt("MATCHES USING THE MOST DATA",10,Color.WHITE,true);LinearLayout.LayoutParams mh=new LinearLayout.LayoutParams(-1,-2);mh.topMargin=dp(18);mh.bottomMargin=dp(8);content.addView(matchHead,mh);
   JSONArray rows=DataUsageTracker.matches(this,count);ArrayList<JSONObject> list=new ArrayList<>();for(int j=0;j<rows.length();j++){JSONObject item=rows.optJSONObject(j);if(item!=null)list.add(item);}Collections.sort(list,(a,b)->Long.compare(b.optLong("bytes"),a.optLong("bytes")));
   if(list.isEmpty()){TextView empty=txt("Match-level usage will appear as Zekify TV records streaming sessions.",10,MUTED,false);content.addView(empty);}else for(JSONObject item:list){LinearLayout row=row();row.setBackground(shape(0xff171717,13));pad(row,12,11,12,11);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.bottomMargin=dp(7);content.addView(row,rp);LinearLayout words=col();row.addView(words,new LinearLayout.LayoutParams(0,-2,1));words.addView(txt(item.optString("title","Streaming session"),11,Color.WHITE,true));TextView meta=txt(item.optString("date","")+"  ·  "+formatUsageDuration(item.optLong("durationMs"))+"  ·  Wi-Fi "+formatDataBytes(item.optLong("wifi"))+"  ·  Mobile "+formatDataBytes(item.optLong("mobile")),9,MUTED,false);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=dp(4);words.addView(meta,mp);row.addView(txt(formatDataBytes(item.optLong("bytes")),11,Color.WHITE,true));}
   TextView limitation=txt("Traffic is measured from Zekify TV's Android UID counters. Match attribution is session-correlated and may include other Zekify TV network requests during that session; Android may not expose historical per-network UID totals on every device.",9,MUTED,false);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);content.addView(limitation,lp);
  };render[0].run();dialogWindow(d,panel,.94f,.86f);
 }
 private View dataUsageTile(String title,TextView value){LinearLayout tile=col();tile.setBackground(shape(0xff191919,14));pad(tile,11,10,11,10);tile.addView(txt(title,9,MUTED,true));LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,-2);vp.topMargin=dp(5);tile.addView(value,vp);return tile;}
 private String formatUsageDuration(long millis){long minutes=Math.max(0,millis/60000L);long hours=minutes/60L;long rem=minutes%60L;return hours>0?hours+"h "+rem+"m":minutes+"m";}
 private String formatDataBytes(long bytes){if(bytes<=0)return "0 MB";double mb=bytes/1048576.0;return mb>=1024?String.format(Locale.US,"%.2f GB",mb/1024):String.format(Locale.US,"%.1f MB",mb);}
 private void showSpeedTest(){
  Dialog d=new Dialog(this);LinearLayout panel=col();panel.setBackground(shape(0xff101010,22));pad(panel,18,16,18,16);
  LinearLayout head=row();head.addView(txt("NETWORK SPEED TEST",15,Color.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));NativeIcon close=new NativeIcon(this,"close",Color.WHITE);head.addView(close,new LinearLayout.LayoutParams(dp(34),dp(34)));close.setOnClickListener(v->d.dismiss());panel.addView(head);
  ScrollView bodyScroll=new ScrollView(this);bodyScroll.setFillViewport(false);bodyScroll.setVerticalScrollBarEnabled(false);bodyScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);LinearLayout body=col();bodyScroll.addView(body);panel.addView(bodyScroll,new LinearLayout.LayoutParams(-1,0,1));
  String networkLabel="Network: Unknown";String providerLabel="Provider: Unknown";try{android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);android.net.Network active=cm==null?null:cm.getActiveNetwork();android.net.NetworkCapabilities caps=cm==null||active==null?null:cm.getNetworkCapabilities(active);if(caps!=null){if(caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI))networkLabel="Network: Wi-Fi";else if(caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR))networkLabel="Network: Mobile data";else if(caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))networkLabel="Network: Ethernet";}android.telephony.TelephonyManager tm=(android.telephony.TelephonyManager)getSystemService(TELEPHONY_SERVICE);if(tm!=null&&!tm.getNetworkOperatorName().trim().isEmpty())providerLabel="Provider: "+tm.getNetworkOperatorName();}catch(Exception ignored){}LinearLayout networkInfo=col();networkInfo.setBackground(shape(PANEL,12));pad(networkInfo,12,10,12,10);LinearLayout networkHeader=row();NativeIcon networkGlyph=new NativeIcon(this,networkLabel.contains("Wi-Fi")?"wifi":"signal",Color.WHITE);networkHeader.addView(networkGlyph,new LinearLayout.LayoutParams(dp(20),dp(20)));TextView networkText=txt(networkLabel,11,Color.WHITE,true);LinearLayout.LayoutParams nwp=new LinearLayout.LayoutParams(0,-2,1);nwp.leftMargin=dp(8);networkHeader.addView(networkText,nwp);networkInfo.addView(networkHeader);TextView providerView=txt(providerLabel,10,MUTED,false);networkInfo.addView(providerView);final String detectedNetwork=networkLabel;final String[] detectedProvider={providerLabel};if(detectedProvider[0].equals("Provider: Unknown")){providerView.setText("ISP: Detecting from public IP…");apiIo.execute(()->{String isp="";HttpURLConnection ipConn=null;try{ipConn=(HttpURLConnection)new URL("https://ipwho.is/").openConnection();ipConn.setConnectTimeout(5000);ipConn.setReadTimeout(5000);try(InputStream in=ipConn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[2048];int n;while((n=in.read(b))!=-1)out.write(b,0,n);JSONObject data=new JSONObject(out.toString("UTF-8"));JSONObject connection=data.optJSONObject("connection");if(connection!=null)isp=connection.optString("isp","");}}catch(Exception ignored){}finally{if(ipConn!=null)ipConn.disconnect();}final String value=isp;runOnUiThread(()->{if(d.isShowing()){providerView.setText(value.isEmpty()?"ISP: Not available":"ISP: "+value);detectedProvider[0]=value.isEmpty()?"Provider: Unknown":"Provider: "+value;}});});}LinearLayout.LayoutParams nip=new LinearLayout.LayoutParams(-1,-2);nip.topMargin=dp(10);body.addView(networkInfo,nip);TextView intro=txt("Live ping, jitter and throughput measurements over your active connection.",10,MUTED,false);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,-2);ip.topMargin=dp(6);body.addView(intro,ip);
  LinearLayout latency=row();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(58));lp.topMargin=dp(14);body.addView(latency,lp);
  TextView ping=metricValue("—","PING","ms"),jitter=metricValue("—","JITTER","ms");
  latency.addView(metricTile(ping,"PING","ms"),new LinearLayout.LayoutParams(0,-1,1));latency.addView(metricTile(jitter,"JITTER","ms"),new LinearLayout.LayoutParams(0,-1,1));
  SpeedGaugeView gauge=new SpeedGaugeView(this);LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(-1,dp(270));gp.topMargin=dp(3);body.addView(gauge,gp);
  LinearLayout throughput=row();LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,dp(64));tp.topMargin=dp(2);body.addView(throughput,tp);
  TextView down=metricValue("—","DOWNLOAD","Mbps"),up=metricValue("—","UPLOAD","Mbps");
  throughput.addView(metricTile(down,"DOWNLOAD","Mbps"),new LinearLayout.LayoutParams(0,-1,1));throughput.addView(metricTile(up,"UPLOAD","Mbps"),new LinearLayout.LayoutParams(0,-1,1));
  TextView status=txt("Ready to test. The gauge follows measured network speed in real time.",10,MUTED,false);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(12);body.addView(status,sp);
  TextView historySummary=txt(speedTestHistorySummary(),9,MUTED,false);LinearLayout.LayoutParams historyP=new LinearLayout.LayoutParams(-1,-2);historyP.topMargin=dp(10);body.addView(historySummary,historyP);
  Button start=btn("Start speed test",true);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(46));bp.topMargin=dp(12);body.addView(start,bp);
  start.setOnClickListener(v->{start.setEnabled(false);start.setText("Testing…");ping.setText("…");jitter.setText("…");down.setText("…");up.setText("…");gauge.setSpeed(0);gauge.setCaption("MEASURING LATENCY");status.setText("Measuring ping and jitter…");
   apiIo.execute(()->{String error=null;double p=0,j=0,dl=0,ul=0;try{
    ArrayList<Long> samples=new ArrayList<>();for(int n=0;n<4;n++){HttpURLConnection c=(HttpURLConnection)new URL("https://speed.cloudflare.com/__down?bytes=0").openConnection();c.setConnectTimeout(10000);c.setReadTimeout(10000);c.setRequestMethod("GET");long t=System.nanoTime();int code=c.getResponseCode();if(code<200||code>=400)throw new IOException("Ping endpoint returned "+code);try(InputStream in=c.getInputStream()){while(in.read()!=-1){}}finally{c.disconnect();}samples.add((System.nanoTime()-t)/1000000L);}
    long total=0;for(long x:samples)total+=x;p=total/(double)samples.size();double dev=0;for(long x:samples)dev+=Math.abs(x-p);j=dev/samples.size();
    final double pingResult=p,jitterResult=j;runOnUiThread(()->{if(d.isShowing()){ping.setText(String.format(Locale.US,"%.0f",pingResult));jitter.setText(String.format(Locale.US,"%.0f",jitterResult));gauge.setCaption("DOWNLOAD SPEED");status.setText("Testing download speed…");}});
    long downloadTotal=0;long downloadNanos=0;ArrayList<Double> downloadRates=new ArrayList<>();int downloadBytes=10*1024*1024;long lastGaugeUpdate=0;
    do {
     HttpURLConnection dc=(HttpURLConnection)new URL("https://speed.cloudflare.com/__down?bytes="+downloadBytes).openConnection();dc.setConnectTimeout(15000);dc.setReadTimeout(60000);long dt=System.nanoTime();int received=0;
     try(InputStream in=dc.getInputStream()){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){received+=n;long elapsed=System.nanoTime()-dt;double live=received*8.0/Math.max(.001,elapsed/1e9)/1000000.0;if(elapsed-lastGaugeUpdate>100_000_000L){lastGaugeUpdate=elapsed;final double rate=live;runOnUiThread(()->{if(d.isShowing()){gauge.setSpeed(rate);down.setText(String.format(Locale.US,"%.1f",rate));}});}}}
     finally{dc.disconnect();}
     long elapsed=System.nanoTime()-dt;if(received<=0)throw new IOException("Download returned no data");downloadTotal+=received;downloadNanos+=elapsed;downloadRates.add(received*8.0/Math.max(.001,elapsed/1e9)/1000000.0);
     dl=downloadTotal*8.0/Math.max(.001,downloadNanos/1e9)/1000000.0;
     final double current=dl;final int downloadSampleCount=downloadRates.size();runOnUiThread(()->{if(d.isShowing()){gauge.setSpeed(current);down.setText(String.format(Locale.US,"%.1f",current));status.setText("Measuring download… "+downloadSampleCount+" samples");}});
    } while((downloadNanos<10_000_000_000L || !speedSamplesStable(downloadRates)) && downloadRates.size()<8 && downloadNanos<45_000_000_000L);
    final double finalDownload=dl;runOnUiThread(()->{if(d.isShowing()){down.setText(String.format(Locale.US,"%.1f",finalDownload));gauge.setCaption("UPLOAD SPEED");gauge.setSpeed(0);status.setText("Download complete. Testing upload…");}});
    byte[] payload=new byte[5*1024*1024];new Random().nextBytes(payload);long uploadTotal=0;long uploadNanos=0;ArrayList<Double> uploadRates=new ArrayList<>();lastGaugeUpdate=0;
    do {
     HttpURLConnection uc=(HttpURLConnection)new URL("https://speed.cloudflare.com/__up").openConnection();uc.setConnectTimeout(15000);uc.setReadTimeout(60000);uc.setRequestMethod("POST");uc.setDoOutput(true);uc.setFixedLengthStreamingMode(payload.length);uc.setRequestProperty("Content-Type","application/octet-stream");long ut=System.nanoTime();
     try(OutputStream out=uc.getOutputStream()){int sent=0;while(sent<payload.length){int chunk=Math.min(65536,payload.length-sent);out.write(payload,sent,chunk);sent+=chunk;long elapsed=System.nanoTime()-ut;double live=sent*8.0/Math.max(.001,elapsed/1e9)/1000000.0;if(elapsed-lastGaugeUpdate>100_000_000L){lastGaugeUpdate=elapsed;final double rate=live;runOnUiThread(()->{if(d.isShowing()){gauge.setSpeed(rate);up.setText(String.format(Locale.US,"%.1f",rate));}});}}}
     int response=uc.getResponseCode();try(InputStream in=(response>=400?uc.getErrorStream():uc.getInputStream())){if(in!=null)while(in.read()!=-1){}}finally{uc.disconnect();}
     if(response<200||response>=400)throw new IOException("Upload endpoint returned "+response);
     long elapsed=System.nanoTime()-ut;uploadTotal+=payload.length;uploadNanos+=elapsed;uploadRates.add(payload.length*8.0/Math.max(.001,elapsed/1e9)/1000000.0);
     ul=uploadTotal*8.0/Math.max(.001,uploadNanos/1e9)/1000000.0;
     final double current=ul;final int uploadSampleCount=uploadRates.size();runOnUiThread(()->{if(d.isShowing()){gauge.setSpeed(current);up.setText(String.format(Locale.US,"%.1f",current));status.setText("Measuring upload… "+uploadSampleCount+" samples");}});
    } while((uploadNanos<10_000_000_000L || !speedSamplesStable(uploadRates)) && uploadRates.size()<8 && uploadNanos<45_000_000_000L);
   }catch(Exception e){error=e.getMessage()==null?"Speed test failed.":e.getMessage();}
   final String failure=error;final double fp=p,fj=j,fd=dl,fu=ul;runOnUiThread(()->{if(!d.isShowing())return;start.setEnabled(true);start.setText("Run again");if(failure!=null){gauge.setCaption("TEST INCOMPLETE");status.setText("Test incomplete: "+failure);}else{ping.setText(String.format(Locale.US,"%.0f",fp));jitter.setText(String.format(Locale.US,"%.0f",fj));down.setText(String.format(Locale.US,"%.1f",fd));up.setText(String.format(Locale.US,"%.1f",fu));gauge.setCaption("DOWNLOAD RESULT");gauge.setSpeed(fd);status.setText("Test complete · Results are estimates and vary with network conditions.");saveSpeedTestResult(fp,fj,fd,fu,detectedNetwork,detectedProvider[0]);historySummary.setText(speedTestHistorySummary());}});
   });
  });
  dialogWindow(d,panel,.94f,.88f);
 }
 private void saveSpeedTestResult(double ping,double jitter,double download,double upload,String network,String provider){try{JSONArray history=new JSONArray(appPrefs.getString("speed_test_history","[]"));JSONObject item=new JSONObject();item.put("time",System.currentTimeMillis());item.put("ping",ping);item.put("jitter",jitter);item.put("download",download);item.put("upload",upload);item.put("network",network);item.put("provider",provider);history.put(item);while(history.length()>10){JSONArray trimmed=new JSONArray();for(int i=1;i<history.length();i++)trimmed.put(history.get(i));history=trimmed;}appPrefs.edit().putString("speed_test_history",history.toString()).apply();}catch(Exception ignored){}}
 private String speedTestHistorySummary(){try{JSONArray a=new JSONArray(appPrefs.getString("speed_test_history","[]"));if(a.length()==0)return "No previous tests saved.";StringBuilder b=new StringBuilder("RECENT TESTS");for(int i=Math.max(0,a.length()-3);i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x==null)continue;b.append("\n").append(String.format(Locale.US,"↓ %.1f Mbps   ↑ %.1f Mbps   Ping %.0f ms",x.optDouble("download"),x.optDouble("upload"),x.optDouble("ping")));}return b.toString();}catch(Exception e){return "No previous tests saved.";}}
 private class SpeedGaugeView extends View{
   private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private double displayedSpeed=0,targetSpeed=0;private String caption="READY TO TEST";private final int accent=Color.WHITE,track=0xff343434;
   SpeedGaugeView(Context context){super(context);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
   void setSpeed(double value){targetSpeed=Math.max(0,Math.min(1000,value));postInvalidate();}
   void setCaption(String value){caption=value;postInvalidate();}
   private void centered(Canvas canvas,String value,float x,float y){canvas.drawText(value,x-paint.measureText(value)/2f,y,paint);}
   @Override protected void onDraw(Canvas canvas){
    super.onDraw(canvas);float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
    float cx=w/2f,cy=h*.66f,r=Math.min(w*.39f,h*.54f),stroke=dp(13);RectF arc=new RectF(cx-r,cy-r,cx+r,cy+r);
    double delta=targetSpeed-displayedSpeed;if(Math.abs(delta)>.05){displayedSpeed+=delta*.18;postInvalidateDelayed(16);}else displayedSpeed=targetSpeed;
    float progress=(float)(displayedSpeed/1000.0);
    paint.setShader(null);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(stroke);paint.setStrokeCap(Paint.Cap.ROUND);paint.setColor(track);canvas.drawArc(arc,180,180,false,paint);
    paint.setColor(accent);if(progress>.001f)canvas.drawArc(arc,180,180*progress,false,paint);
    paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setStrokeCap(Paint.Cap.BUTT);
    for(int i=0;i<=20;i++){float angle=(float)Math.toRadians(180+i*9);float inner=r-(i%4==0?dp(15):dp(8));float outer=r+dp(1);float x1=cx+(float)Math.cos(angle)*inner,y1=cy+(float)Math.sin(angle)*inner;float x2=cx+(float)Math.cos(angle)*outer,y2=cy+(float)Math.sin(angle)*outer;paint.setColor(i<=Math.round(progress*20)?accent:0xff777777);canvas.drawLine(x1,y1,x2,y2,paint);}
    paint.setStyle(Paint.Style.FILL);paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));paint.setTextSize(dp(10));paint.setColor(0xffbdbdbd);
    for(int i=0;i<=5;i++){float angle=(float)Math.toRadians(180+i*36);float labelRadius=r-dp(29);float x=cx+(float)Math.cos(angle)*labelRadius;float y=cy+(float)Math.sin(angle)*labelRadius+dp(4);centered(canvas,String.valueOf(i*200),x,y);}
    paint.setColor(0xffa0a0a0);paint.setTextSize(dp(10));paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));centered(canvas,caption.toUpperCase(Locale.ROOT),cx,dp(22));
    paint.setColor(Color.WHITE);paint.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));paint.setTextSize(dp(34));centered(canvas,String.format(Locale.US,"%.1f",displayedSpeed),cx,cy+dp(34));
    paint.setColor(0xffbdbdbd);paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));paint.setTextSize(dp(12));centered(canvas,"Mbps",cx,cy+dp(54));
   }
  }
  private boolean speedSamplesStable(ArrayList<Double> rates){if(rates.size()<3)return false;int n=rates.size();double a=rates.get(n-1),b=rates.get(n-2),d=rates.get(n-3);double mean=(a+b+d)/3.0;if(mean<=0)return false;double spread=Math.max(Math.max(Math.abs(a-mean),Math.abs(b-mean)),Math.abs(d-mean))/mean;return spread<=0.08;}
 private TextView metricValue(String value,String label,String unit){TextView t=txt(value,18,Color.WHITE,true);t.setGravity(Gravity.CENTER);return t;}
 private View metricTile(TextView value,String label,String unit){LinearLayout tile=col();tile.setGravity(Gravity.CENTER);tile.setBackground(shape(PANEL,12));tile.setPadding(dp(2),dp(8),dp(2),dp(8));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-1);p.setMargins(dp(2),0,dp(2),0);tile.setLayoutParams(p);TextView title=txt(label,9,Color.WHITE,true);title.setGravity(Gravity.CENTER);tile.addView(title);tile.addView(value,new LinearLayout.LayoutParams(-1,0,1));TextView suffix=txt(unit,9,MUTED,false);suffix.setGravity(Gravity.CENTER);tile.addView(suffix);return tile;}
 private void showLiveScores(){startActivity(new Intent(this,LiveScoreActivity.class));}
 private void registerNetworkRecovery(){connectivityManager=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);if(connectivityManager==null)return;networkCallback=new ConnectivityManager.NetworkCallback(){private void refreshConnectionState(){inlineNetworkHandler.post(()->{if(isFinishing()||isDestroyed())return;if(hasInternetConnection()){internetReachable=true;hideOfflineGate();if(matches.isEmpty())load();if(inlinePlaybackRecoveryNeeded||inlineNetworkWasLost)scheduleInlinePlaybackRecovery(inlineLoadGeneration);}else{internetReachable=false;showOfflineGate();}});}@Override public void onAvailable(Network network){inlineNetworkHandler.postDelayed(this::refreshConnectionState,1200L);}@Override public void onCapabilitiesChanged(Network network,android.net.NetworkCapabilities capabilities){refreshConnectionState();}@Override public void onLost(Network network){inlineNetworkWasLost=true;if(inlinePlayer!=null)inlinePlaybackRecoveryNeeded=true;inlineNetworkHandler.post(()->{internetReachable=false;showOfflineGate();if(inlineStatus!=null){inlineStatus.setText("Connection lost. Waiting to reconnect…");inlineStatus.setVisibility(View.VISIBLE);}});}};try{connectivityManager.registerDefaultNetworkCallback(networkCallback);}catch(RuntimeException ignored){networkCallback=null;}}
 private void homeAndRender(){String target=matchReturnDestination;stopInlinePlayback(false);selected=null;selectedSources=null;pendingMotionKind="match-back";if("home".equals(target)){home();renderLeagues();render();}else showDestination(target);}
  private void returnHomeFromMiniPlayer(){sourceChoicePending=false;stopInlinePlayback(false);selected=null;detail=null;selectedSources=null;matchReturnDestination="home";destination="home";home();renderLeagues();render();}
 private void handleBackNavigation(){
  if(selected!=null){pendingMotionKind="shared-x";homeAndRender();return;}
  if(!"home".equals(destination)){pendingMotionKind="fade-through";showDestination("home");return;}
  if(setting("confirm_exit",false)){new AlertDialog.Builder(this).setTitle("Exit Zekify TV?").setMessage("Close the app now?").setNegativeButton("Stay",null).setPositiveButton("Exit",(d,w)->finish()).show();}else finish();
 }
 @Override public void onBackPressed(){handleBackNavigation();}
 @Override public void onUserLeaveHint(){
  super.onUserLeaveHint();
  if(!setting("floating_player",false)||selected==null||Build.VERSION.SDK_INT<26)return;
  if(!android.provider.Settings.canDrawOverlays(this)){Toast.makeText(this,"Enable Display over other apps for Zekify TV in Android settings.",Toast.LENGTH_LONG).show();return;}
  View videoSurface=null;
  if(inlinePlayer!=null&&inlinePlayer.isPlaying()&&inlinePlayerView!=null)videoSurface=inlinePlayerView;
  else if(inlineWebView!=null&&inlineWebView.getVisibility()==View.VISIBLE&&inlineStatus!=null&&!inlineStatus.getText().toString().toLowerCase(Locale.ROOT).contains("failed"))videoSurface=inlineWebView;
  if(videoSurface==null)return;
  final View activeSurface=videoSurface;
  FloatingPlayerService.show(this,activeSurface,()->runOnUiThread(()->{if(inlinePlayer!=null)inlinePlayer.pause();if(inlineWebView!=null)inlineWebView.onPause();}));
 }
 @Override public void onPictureInPictureModeChanged(boolean inPictureInPictureMode,Configuration newConfig){
  super.onPictureInPictureModeChanged(inPictureInPictureMode,newConfig);
  if(!inPictureInPictureMode&&mainPipActive&&!isFinishing()){mainPipActive=false;inlineFrame=null;render();}
 }
 @Override protected void onResume(){super.onResume();configureTransparentSystemNavigation();androidx.core.view.ViewCompat.requestApplyInsets(getWindow().getDecorView());try{dataUsageIo.execute(()->DataUsageTracker.sample(MainActivity.this));}catch(java.util.concurrent.RejectedExecutionException ignored){}inlineNetworkHandler.removeCallbacks(appDataUsageTicker);inlineNetworkHandler.post(appDataUsageTicker);appForeground=true;boolean returnedFromFullscreen=PlayerActivity.returningPlayer!=null||PlayerActivity.returningPlayerView!=null||PlayerActivity.returningWebView!=null;LiveSourcePrefetch.schedule(this);if(hasInternetConnection()){hideOfflineGate();long matchesCachedAt=appPrefs.getLong("matches_cached_at_"+selectedSport,0L);boolean matchesStale=matchesCachedAt<=0L||System.currentTimeMillis()-matchesCachedAt>120000L;if(!returnedFromFullscreen&&(matches.isEmpty()||(!matchesLoading.get()&&matchesStale)))load();checkForUpdatesAutomatically();}else showOfflineGate();FloatingPlayerService.hideForReturn();if(PlayerActivity.returningSourceIndex>=0){selectedSourceIndex=PlayerActivity.returningSourceIndex;PlayerActivity.returningSourceIndex=-1;}if(PlayerActivity.returningPlayer!=null){inlinePlayer=PlayerActivity.returningPlayer;PlayerActivity.returningPlayer=null;}if(PlayerActivity.returningPlayerView!=null){inlinePlayerView=PlayerActivity.returningPlayerView;PlayerActivity.returningPlayerView=null;}if(PlayerActivity.returningWebView!=null){inlineWebView=PlayerActivity.returningWebView;PlayerActivity.returningWebView=null;}if(inlineSurface!=null){inlineSurface.removeAllViews();if(inlinePlayer!=null&&inlinePlayerView!=null){inlinePlayerView.setPlayer(inlinePlayer);inlinePlayerView.setVisibility(View.VISIBLE);inlineSurface.addView(inlinePlayerView,new FrameLayout.LayoutParams(-1,-1));}else if(inlineWebView!=null&&inlineWebView.getVisibility()==View.VISIBLE){if(inlineWebView.getParent() instanceof ViewGroup)((ViewGroup)inlineWebView.getParent()).removeView(inlineWebView);inlineSurface.addView(inlineWebView,new FrameLayout.LayoutParams(-1,-1));}}if(inlinePlayer!=null)inlinePlayer.play();if(inlineWebView!=null){inlineWebView.onResume();inlineWebView.setOnTouchListener(new MiniGestureSurface(false));}if(inlinePlayerView!=null)inlinePlayerView.setOnTouchListener(new MiniGestureSurface(true));if(returnedFromFullscreen){miniMuted=PlayerActivity.returningMuted;PlayerActivity.returningMuted=false;miniLocked=false;updateMiniLockState();if(miniMuteButton!=null)miniMuteButton.setImageResource(miniDrawable(miniMuted?"volume_off":"volume_up"));if(inlinePlayer!=null)inlinePlayer.setVolume(miniMuted?0f:1f);if(inlineWebView!=null)inlineWebView.evaluateJavascript("(function(){document.querySelectorAll('video,audio').forEach(v=>v.muted="+miniMuted+");})()",null);}if(inlinePlayer!=null&&miniSeek!=null){miniTimelineHandler.removeCallbacks(miniTimelineTicker);miniTimelineHandler.post(miniTimelineTicker);}if(selected!=null&&inlineFrame!=null)showMiniControls();}
 @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus){configureTransparentSystemNavigation();androidx.core.view.ViewCompat.requestApplyInsets(getWindow().getDecorView());}}
 @Override protected void onPause(){try{dataUsageIo.execute(()->DataUsageTracker.sample(MainActivity.this));}catch(java.util.concurrent.RejectedExecutionException ignored){}inlineNetworkHandler.removeCallbacks(appDataUsageTicker);appForeground=false;boolean inPip=Build.VERSION.SDK_INT>=24&&isInPictureInPictureMode();boolean floating=FloatingPlayerService.isShowing();if(!inPip&&!floating&&inlinePlayer!=null)inlinePlayer.pause();if(!inPip&&!floating&&inlineWebView!=null)inlineWebView.onPause();super.onPause();}
 @Override protected void onDestroy(){stopFreezeWatchdog();if(castContext!=null){try{castContext.getSessionManager().removeSessionManagerListener(castSessionListener,CastSession.class);}catch(Exception ignored){}}if(Build.VERSION.SDK_INT>=33&&predictiveBackCallback!=null){try{getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(predictiveBackCallback);}catch(Exception ignored){}}if(!FloatingPlayerService.isShowing())stopInlinePlayback(false);inlineNetworkHandler.removeCallbacksAndMessages(null);if(connectivityManager!=null&&networkCallback!=null){try{connectivityManager.unregisterNetworkCallback(networkCallback);}catch(RuntimeException ignored){}networkCallback=null;}apiIo.shutdownNow();imageIo.shutdownNow();shareIo.shutdownNow();dataUsageIo.shutdown();super.onDestroy();}

 private static class NativeIcon extends View {
  private String name; private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  NativeIcon(Context c,String name,int color){super(c);this.name=name;paint.setColor(color);paint.setStrokeWidth(2f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);setClickable(true);setFocusable(true);setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN){v.animate().cancel();v.animate().scaleX(.88f).scaleY(.88f).alpha(.78f).setDuration(90L).start();}else if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL){v.animate().cancel();v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(150L).setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();}return false;});}
  void setIconColor(int color){paint.setColor(color);invalidate();} void setName(String value){name=value;invalidate();}
  @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float side=Math.min(getWidth(),getHeight());canvas.save();canvas.translate((getWidth()-side)/2f,(getHeight()-side)/2f);canvas.scale(side/24f,side/24f);paint.setStyle(Paint.Style.STROKE);Path p=new Path();
   switch(name){
    case "telegram":paint.setStyle(Paint.Style.FILL);paint.setColor(0xff229ED9);canvas.drawCircle(12,12,11,paint);paint.setColor(Color.WHITE);Path telegramPlane=new Path();telegramPlane.moveTo(4.2f,11.1f);telegramPlane.lineTo(19.8f,5.3f);telegramPlane.quadTo(20.8f,5f,20.2f,7f);telegramPlane.lineTo(17.5f,18.3f);telegramPlane.quadTo(17.1f,19.5f,16f,18.8f);telegramPlane.lineTo(11.9f,15.6f);telegramPlane.lineTo(9.7f,17.7f);telegramPlane.lineTo(9.8f,13.9f);telegramPlane.lineTo(17.1f,8.2f);telegramPlane.lineTo(8.3f,12.5f);telegramPlane.close();canvas.drawPath(telegramPlane,paint);break;
    case "broadcast":
     // Figma-generated broadcast geometry, drawn natively at any requested tint.
     paint.setStyle(Paint.Style.FILL);canvas.drawCircle(12f,12f,2f,paint);paint.setStyle(Paint.Style.STROKE);
     p.moveTo(8.464f,8.464f);p.cubicTo(7.99957f,8.92831f,7.63115f,9.47956f,7.3798f,10.0863f);p.cubicTo(7.12844f,10.693f,6.99907f,11.3433f,6.99907f,12f);p.cubicTo(6.99907f,12.6567f,7.12844f,13.307f,7.3798f,13.9137f);p.cubicTo(7.63115f,14.5204f,7.99957f,15.0717f,8.464f,15.536f);
     p.moveTo(15.536f,8.464f);p.cubicTo(16.0004f,8.92831f,16.3688f,9.47956f,16.6202f,10.0863f);p.cubicTo(16.8716f,10.693f,17.0009f,11.3433f,17.0009f,12f);p.cubicTo(17.0009f,12.6567f,16.8716f,13.307f,16.6202f,13.9137f);p.cubicTo(16.3688f,14.5204f,16.0004f,15.0717f,15.536f,15.536f);
     p.moveTo(5.636f,5.636f);p.cubicTo(4.80026f,6.47173f,4.13732f,7.46389f,3.68502f,8.55582f);p.cubicTo(3.23272f,9.64776f,2.99992f,10.8181f,2.99992f,12f);p.cubicTo(2.99992f,13.1819f,3.23272f,14.3522f,3.68502f,15.4442f);p.cubicTo(4.13732f,16.5361f,4.80026f,17.5283f,5.636f,18.364f);
     p.moveTo(18.364f,5.636f);p.cubicTo(19.1997f,6.47173f,19.8627f,7.46389f,20.315f,8.55582f);p.cubicTo(20.7673f,9.64776f,21.0001f,10.8181f,21.0001f,12f);p.cubicTo(21.0001f,13.1819f,20.7673f,14.3522f,20.315f,15.4442f);p.cubicTo(19.8627f,16.5361f,19.1997f,17.5283f,18.364f,18.364f);
     canvas.drawPath(p,paint);break;
     case "heart":case "heart-filled":p.moveTo(12,21);p.cubicTo(10,19,3,13,3,8);p.cubicTo(3,3,9,2,12,7);p.cubicTo(15,2,21,3,21,8);p.cubicTo(21,13,14,19,12,21);p.close();if(name.equals("heart-filled")){paint.setStyle(Paint.Style.FILL);canvas.drawPath(p,paint);paint.setStyle(Paint.Style.STROKE);}else canvas.drawPath(p,paint);break;
    case "home":p.moveTo(3,11);p.lineTo(12,4);p.lineTo(21,11);p.moveTo(5,10);p.lineTo(5,20);p.lineTo(19,20);p.lineTo(19,10);p.moveTo(10,20);p.lineTo(10,14);p.lineTo(14,14);p.lineTo(14,20);canvas.drawPath(p,paint);break;
    case "compass":canvas.drawCircle(12,12,9,paint);p.moveTo(15.5f,8.5f);p.lineTo(13,13);p.lineTo(8.5f,15.5f);p.lineTo(11,11);p.close();canvas.drawPath(p,paint);break;
    case "activity":p.moveTo(2,13);p.lineTo(7,13);p.lineTo(10,6);p.lineTo(14,18);p.lineTo(17,11);p.lineTo(22,11);canvas.drawPath(p,paint);break;
    case "profile":case "user":canvas.drawCircle(12,8,4,paint);p.moveTo(4,21);p.cubicTo(4,14,20,14,20,21);canvas.drawPath(p,paint);break;
    case "menu":p.moveTo(4,6);p.lineTo(20,6);p.moveTo(4,12);p.lineTo(20,12);p.moveTo(4,18);p.lineTo(20,18);canvas.drawPath(p,paint);break;
    case "search":canvas.drawCircle(10.5f,10.5f,6.5f,paint);p.moveTo(15.5f,15.5f);p.lineTo(21,21);canvas.drawPath(p,paint);break;
    case "details":canvas.drawCircle(12,12,9,paint);canvas.drawLine(12,11,12,17,paint);paint.setStyle(Paint.Style.FILL);canvas.drawCircle(12,7,1.2f,paint);break;
    case "chart":p.moveTo(4,20);p.lineTo(4,13);p.moveTo(10,20);p.lineTo(10,8);p.moveTo(16,20);p.lineTo(16,4);p.moveTo(22,20);p.lineTo(22,10);canvas.drawPath(p,paint);break;
    case "wifi":canvas.drawArc(2,3,22,23,225,90,false,paint);canvas.drawArc(5,7,19,21,225,90,false,paint);canvas.drawArc(8,11,16,19,225,90,false,paint);paint.setStyle(Paint.Style.FILL);canvas.drawCircle(12,20,1.4f,paint);break;
    case "signal":canvas.drawRect(3,15,6,21,paint);canvas.drawRect(8,11,11,21,paint);canvas.drawRect(13,7,16,21,paint);canvas.drawRect(18,3,21,21,paint);break;
    case "back":p.moveTo(15,18);p.lineTo(9,12);p.lineTo(15,6);p.moveTo(9,12);p.lineTo(21,12);canvas.drawPath(p,paint);break;
    case "next":p.moveTo(3,12);p.lineTo(21,12);p.moveTo(15,6);p.lineTo(21,12);p.lineTo(15,18);canvas.drawPath(p,paint);break;
    case "play":paint.setStyle(Paint.Style.FILL);p.moveTo(7,4);p.lineTo(20,12);p.lineTo(7,20);p.close();canvas.drawPath(p,paint);break;
    case "calendar":canvas.drawRoundRect(3,5,21,21,2,2,paint);p.moveTo(7,3);p.lineTo(7,8);p.moveTo(17,3);p.lineTo(17,8);p.moveTo(3,10);p.lineTo(21,10);canvas.drawPath(p,paint);break;
    case "bell":case "bell-on":p.moveTo(5,17);p.cubicTo(7,15,7,13,7,10);p.cubicTo(7,4,17,4,17,10);p.cubicTo(17,13,17,15,19,17);p.close();canvas.drawPath(p,paint);canvas.drawLine(4,18,20,18,paint);canvas.drawArc(9,18,15,22,0,180,false,paint);if(name.equals("bell-on")){paint.setStyle(Paint.Style.FILL);canvas.drawCircle(18,5,2,paint);}break;
    case "filter":p.moveTo(3,5);p.lineTo(21,5);p.lineTo(14,13);p.lineTo(14,20);p.lineTo(10,18);p.lineTo(10,13);p.close();canvas.drawPath(p,paint);break;
    case "refresh":p.addArc(4,4,20,20,-45,275);canvas.drawPath(p,paint);p.moveTo(18,3);p.lineTo(21,4);p.lineTo(20,8);canvas.drawPath(p,paint);break;
    case "globe":canvas.drawCircle(12,12,9,paint);canvas.drawOval(7,3,17,21,paint);canvas.drawLine(3,12,21,12,paint);canvas.drawArc(3,8,21,16,0,180,false,paint);break;
     case "bug":canvas.drawOval(8,7,16,19,paint);p.moveTo(12,3);p.lineTo(12,7);p.moveTo(5,9);p.lineTo(8,11);p.moveTo(19,9);p.lineTo(16,11);p.moveTo(4,14);p.lineTo(8,14);p.moveTo(20,14);p.lineTo(16,14);p.moveTo(6,20);p.lineTo(9,17);p.moveTo(18,20);p.lineTo(15,17);p.moveTo(12,10);p.lineTo(12,17);canvas.drawPath(p,paint);break;
    case "settings":canvas.drawCircle(12,12,8,paint);canvas.drawCircle(12,12,3,paint);for(int i=0;i<8;i++){double a=Math.PI*i/4;canvas.drawLine(12+(float)Math.cos(a)*8,12+(float)Math.sin(a)*8,12+(float)Math.cos(a)*10,12+(float)Math.sin(a)*10,paint);}break;
    case "copy":canvas.drawRoundRect(7,3,20,18,2,2,paint);canvas.drawRoundRect(4,7,17,21,2,2,paint);break;
    case "close":p.moveTo(6,6);p.lineTo(18,18);p.moveTo(18,6);p.lineTo(6,18);canvas.drawPath(p,paint);break;
    case "cancel":paint.setStyle(Paint.Style.FILL);Path cancelPath=new Path();cancelPath.moveTo(12,2);cancelPath.cubicTo(6.477f,2,2,6.477f,2,12);cancelPath.cubicTo(2,17.523f,6.477f,22,12,22);cancelPath.cubicTo(17.523f,22,22,17.523f,22,12);cancelPath.cubicTo(22,6.477f,17.523f,2,12,2);cancelPath.close();canvas.drawPath(cancelPath,paint);paint.setColor(0xff101B2A);Path cancelMark=new Path();cancelMark.moveTo(8.41f,7);cancelMark.lineTo(12,10.59f);cancelMark.lineTo(15.59f,7);cancelMark.lineTo(17,8.41f);cancelMark.lineTo(13.41f,12);cancelMark.lineTo(17,15.59f);cancelMark.lineTo(15.59f,17);cancelMark.lineTo(12,13.41f);cancelMark.lineTo(8.41f,17);cancelMark.lineTo(7,15.59f);cancelMark.lineTo(10.59f,12);cancelMark.lineTo(7,8.41f);cancelMark.close();canvas.drawPath(cancelMark,paint);paint.setColor(Color.rgb(178,192,210));break;
     case "fullscreen":p.moveTo(9,3);p.lineTo(3,3);p.lineTo(3,9);p.moveTo(15,3);p.lineTo(21,3);p.lineTo(21,9);p.moveTo(3,15);p.lineTo(3,21);p.lineTo(9,21);p.moveTo(21,15);p.lineTo(21,21);p.lineTo(15,21);canvas.drawPath(p,paint);break;
     case "pause":paint.setStyle(Paint.Style.FILL);canvas.drawRoundRect(6,4,10,20,1,1,paint);canvas.drawRoundRect(14,4,18,20,1,1,paint);break;
     case "volume":p.moveTo(3,9);p.lineTo(7,9);p.lineTo(12,5);p.lineTo(12,19);p.lineTo(7,15);p.lineTo(3,15);p.close();canvas.drawPath(p,paint);p.moveTo(16,9);p.quadTo(20,12,16,15);canvas.drawPath(p,paint);break;
     case "volume-off":p.moveTo(3,9);p.lineTo(7,9);p.lineTo(12,5);p.lineTo(12,19);p.lineTo(7,15);p.lineTo(3,15);p.close();canvas.drawPath(p,paint);p.moveTo(16,9);p.lineTo(21,16);p.moveTo(21,9);p.lineTo(16,16);canvas.drawPath(p,paint);break;
     case "sun":canvas.drawCircle(12,12,4,paint);for(int i=0;i<8;i++){double a=Math.PI*i/4;canvas.drawLine(12+(float)Math.cos(a)*7,12+(float)Math.sin(a)*7,12+(float)Math.cos(a)*10,12+(float)Math.sin(a)*10,paint);}break;
     case "fit":canvas.drawRoundRect(3,5,21,19,2,2,paint);p.moveTo(8,9);p.lineTo(8,15);p.moveTo(16,9);p.lineTo(16,15);canvas.drawPath(p,paint);break;
     case "lock":canvas.drawRoundRect(5,10,19,21,2,2,paint);canvas.drawArc(7,3,17,15,180,180,false,paint);break;
     case "unlock":canvas.drawRoundRect(5,10,19,21,2,2,paint);canvas.drawArc(7,3,17,15,200,145,false,paint);break;
    case "share":p.moveTo(7,12);p.lineTo(17,6);p.moveTo(7,12);p.lineTo(17,18);canvas.drawPath(p,paint);canvas.drawCircle(5,12,2.5f,paint);canvas.drawCircle(19,5,2.5f,paint);canvas.drawCircle(19,19,2.5f,paint);break;
    case "mail":canvas.drawRoundRect(2,4,22,20,2,2,paint);p.moveTo(3,6);p.lineTo(12,13);p.lineTo(21,6);canvas.drawPath(p,paint);break;
    case "instagram":canvas.drawRoundRect(2.5f,2.5f,21.5f,21.5f,6,6,paint);canvas.drawCircle(12,12,4.6f,paint);paint.setStyle(Paint.Style.FILL);canvas.drawCircle(17.7f,6.5f,1.35f,paint);break;
    case "tiktok":p.moveTo(13,3);p.lineTo(13,15.4f);p.cubicTo(13,19.5f,7.4f,21.5f,5.1f,18.2f);p.cubicTo(2.7f,14.8f,5.1f,11.2f,9.3f,11.2f);p.lineTo(9.3f,14.1f);p.cubicTo(7.1f,14.1f,6.5f,16.2f,7.8f,17.3f);p.cubicTo(9.1f,18.4f,10.5f,17.4f,10.5f,15.6f);p.lineTo(10.5f,3);p.close();canvas.drawPath(p,paint);p.reset();p.moveTo(13,3);p.cubicTo(14,6.5f,16.2f,8,20.5f,8.2f);p.lineTo(20.5f,11.1f);p.cubicTo(16.9f,11,14.8f,9.9f,13,8.3f);canvas.drawPath(p,paint);break;
    case "x":p.moveTo(4,3);p.lineTo(10,3);p.lineTo(20,21);p.lineTo(14,21);p.close();canvas.drawPath(p,paint);p.reset();p.moveTo(20,3);p.lineTo(22,3);p.lineTo(9,21);p.lineTo(3,21);p.close();canvas.drawPath(p,paint);break;
    default:canvas.drawCircle(12,12,7,paint);break;
   }
   canvas.restore();
  }
 }
 private static class Ball extends View{
  private static Bitmap originalLogo;
  private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  Ball(Context c){this(c,false,false);}
  Ball(Context c,boolean animated,boolean reduceMotion){super(c);if(originalLogo==null)originalLogo=BitmapFactory.decodeResource(c.getResources(),R.drawable.zekify_splash_logo);setScaleX(1f);setScaleY(1f);setAlpha(1f);if(animated&&!reduceMotion){setAlpha(0f);setScaleX(.92f);setScaleY(.92f);android.view.animation.Interpolator entrance=new android.view.animation.PathInterpolator(.4f,0f,.2f,1f);animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(380L).setInterpolator(entrance).start();}}
  @Override protected void onDraw(Canvas c){super.onDraw(c);if(originalLogo==null)return;float u=Math.min(getWidth(),getHeight());float left=(getWidth()-u)/2f,top=(getHeight()-u)/2f;c.drawBitmap(originalLogo,null,new RectF(left,top,left+u,top+u),p);}
 }
}
