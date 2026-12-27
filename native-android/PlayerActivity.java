package com.v3x.zekify;

import android.app.*;
import android.provider.Settings;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.util.Rational;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.os.Build;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import android.widget.FrameLayout;

import androidx.fragment.app.FragmentActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackGroup;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.mediarouter.app.MediaRouteButton;
import com.google.android.gms.cast.MediaInfo;
import com.google.android.gms.cast.MediaMetadata;
import com.google.android.gms.cast.framework.CastButtonFactory;
import com.google.android.gms.cast.framework.CastContext;
import com.google.android.gms.cast.framework.CastSession;
import com.google.android.gms.cast.framework.SessionManagerListener;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;

import org.json.*;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PlayerActivity extends FragmentActivity {
    static ExoPlayer transferredPlayer;
    static PlayerView transferredPlayerView;
    static WebView transferredWebView;
    static ExoPlayer returningPlayer;
    static PlayerView returningPlayerView;
    static WebView returningWebView;
    static int returningSourceIndex = -1;
    static boolean returnToMainActivity;
    static boolean transferredMuted;
    static boolean returningMuted;
    private boolean handedOffFromMain;
    private boolean handedBackToMain;
    private ExoPlayer player;
    private DefaultTrackSelector trackSelector;
    private String activeUrl = "";
    private int retryCount = 0;
    private final Handler recoveryHandler = new Handler(Looper.getMainLooper());
    private final Handler webLoadHandler = new Handler(Looper.getMainLooper());
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean playbackRecoveryNeeded = false;
    private boolean userPausedPlayback = false;
    private boolean networkWasLost = false;
    private boolean webLoadFailed = false;
    // True once the provider's main document has rendered its first frame.
    // Some live providers never fire onPageFinished because of long-running requests.
    private boolean webPageCommitted = false;
    private PlayerView playerView;
    private WebView webView;
    private FrameLayout root;
    private TextView watermarkView;
    private LinearLayout toolbar;
    private TextView status;
    private View bufferingIndicator;
    private boolean exitAnimationRunning=false;
    private LinearLayout timelinePanel;
    private SeekBar timelineSeek;
    private TextView timelineCurrent, timelineDuration, timelineLive;
    private boolean timelineUserSeeking=false;
    private final Handler timelineHandler=new Handler(Looper.getMainLooper());
    private final Runnable timelineTicker=new Runnable(){@Override public void run(){updateTimeline();if(!isFinishing())timelineHandler.postDelayed(this,500L);}};
    private final Runnable webLoadWatchdog = () -> {
        if (webView != null && webView.getVisibility() == View.VISIBLE && !webPageCommitted && !isFinishing()) {
            webLoadFailed = true;
            if (!tryNextSourceSilently()) {
                status.setText("Stream source timed out. No other source is available.");
                status.setVisibility(View.VISIBLE);
            }
        }
    };
    private int resizeMode = 1; // 0=Fit, 1=Fill, 2=Zoom; default Fill
    private View resizeButton;
    private View stretchButton;
    private boolean stretchEnabled = true;
    private View gestureIndicator;
    private GestureMeterView gestureProgress;
    private int lastMeterTick = -1;
    private Vibrator meterVibrator;
    private final Handler gestureHandler = new Handler(Looper.getMainLooper());
    private final Runnable hideGestureIndicator = () -> { if (gestureIndicator != null) gestureIndicator.setVisibility(View.GONE); };
    private JSONArray sources;
    private int sourceIndex = 0;
    private String matchTitle = "";
    private View customVideoView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private boolean customViewTransition = false;
    private boolean fullscreenRequested = false;
    private boolean switchingSource = false;
    private final Handler controlsHandler = new Handler(Looper.getMainLooper());
    private boolean controlsVisible = true;
    private boolean screenLocked = false;
    private boolean muted = false;
    private boolean reverseLandscapeOrientation = false;
    private int previousInterruptionFilter = NotificationManager.INTERRUPTION_FILTER_ALL;
    private final Handler dataUsageHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService dataUsageIo = Executors.newSingleThreadExecutor();
    private final Runnable dataUsageTicker = new Runnable() { @Override public void run() { try { dataUsageIo.execute(() -> DataUsageTracker.sample(PlayerActivity.this)); } catch (java.util.concurrent.RejectedExecutionException ignored) { } if (!isFinishing()) dataUsageHandler.postDelayed(this, 10000L); } };
    private View lockButton, muteButton, unlockButton, playPauseButton;
    private LinearLayout playbackControls;
    private boolean webViewPlaying = true;
    private CastContext castContext;
    private CastSession castSession;
    private MediaRouteButton castRouteButton;
    private final SessionManagerListener<CastSession> castSessionListener = new SessionManagerListener<CastSession>() {
        @Override public void onSessionStarting(CastSession session) { }
        @Override public void onSessionStarted(CastSession session, String sessionId) { castSession = session; castCurrentStream(); }
        @Override public void onSessionStartFailed(CastSession session, int error) { Toast.makeText(PlayerActivity.this, "Could not start casting.", Toast.LENGTH_SHORT).show(); }
        @Override public void onSessionEnding(CastSession session) { }
        @Override public void onSessionEnded(CastSession session, int error) { castSession = null; }
        @Override public void onSessionResuming(CastSession session, String sessionId) { }
        @Override public void onSessionResumed(CastSession session, boolean wasSuspended) { castSession = session; castCurrentStream(); }
        @Override public void onSessionResumeFailed(CastSession session, int error) { castSession = null; }
        @Override public void onSessionSuspended(CastSession session, int reason) { }
    };
    private final Runnable hideControlsTask = () -> setControlsVisible(false);
    private final Runnable webPlaybackStateTicker = new Runnable() { @Override public void run() { if (!controlsVisible || webView == null || webView.getVisibility() != View.VISIBLE || isFinishing()) return; updatePlayPauseIcon(); controlsHandler.postDelayed(this, 350L); } };

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            castContext = CastContext.getSharedInstance(this);
            castContext.getSessionManager().addSessionManagerListener(castSessionListener, CastSession.class);
            castSession = castContext.getSessionManager().getCurrentCastSession();
        } catch (Exception ignored) { castContext = null; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        meterVibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        if (android.os.Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams windowParams = getWindow().getAttributes();
            windowParams.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(windowParams);
        }
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff0d0d0f));
        getWindow().getDecorView().setBackgroundColor(0xff0d0d0f);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        hideBars();
        try {
            sources = new JSONArray(getIntent().getStringExtra("sources"));
        } catch (Exception ignored) {
            sources = new JSONArray();
        }
        sourceIndex = Math.max(0, getIntent().getIntExtra("sourceIndex", 0));
        if (sourceIndex >= sources.length()) sourceIndex = 0;
        matchTitle = getIntent().getStringExtra("match");
        if (matchTitle == null) matchTitle = "";
        dataUsageHandler.removeCallbacks(dataUsageTicker); dataUsageHandler.post(dataUsageTicker);
        handedOffFromMain = returnToMainActivity;
        fullscreenRequested = handedOffFromMain;
        returnToMainActivity = false;
        muted = transferredMuted;
        transferredMuted = false;
        player = transferredPlayer;
        transferredPlayer = null;
        build();
        updateMuteIcon();
        applyMuteToWebView();
        registerNetworkRecovery();
        activeUrl = getIntent().getStringExtra("activeUrl");
        if (activeUrl == null) activeUrl = "";
        if (player != null) {
            playerView.setPlayer(player);
            setControlsVisible(!handedOffFromMain);
        } else if (webView != null && webView.getVisibility() == View.VISIBLE) {
            webView.onResume();
            setControlsVisible(!handedOffFromMain);
        } else if (sources.length() > 0) playSource();
        else showError("No stream sources are available.");
        if (player != null || (webView != null && webView.getVisibility() == View.VISIBLE) || sources.length() > 0) {
            String usageMatchId = getIntent().getStringExtra("matchId");
            final String trackedMatchId = usageMatchId == null ? matchTitle : usageMatchId;
            dataUsageIo.execute(() -> DataUsageTracker.startSession(PlayerActivity.this, trackedMatchId, matchTitle));
        }
        if (getIntent().getBooleanExtra("lockOnOpen", false)) lockScreen();
    }

    private void hideBars() {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN |
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.hide(android.view.WindowInsets.Type.statusBars()
                    | android.view.WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            );
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideBars();
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable panel(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(12);
        b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(panel(0xdd191919, 12));
        b.setMinHeight(dp(42));
        b.setPadding(dp(10), 0, dp(10), 0);
        return b;
    }

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(0xff0d0d0f);
        // The status overlay is used by every playback path, including transferred WebViews.
        // It must exist before any WebView callback or onCreate branch calls setText().
        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(13);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(16), dp(9), dp(16), dp(9));
        status.setBackground(panel(0xdd151515, 22));
        status.setElevation(dp(8));
        status.setVisibility(View.GONE);

        FrameLayout.LayoutParams playerParams =
            new FrameLayout.LayoutParams(-1, -1);

        playerView = transferredPlayerView != null ? transferredPlayerView : new PlayerView(this);
        transferredPlayerView = null;
        if (playerView.getParent() instanceof ViewGroup) {
            ((ViewGroup) playerView.getParent()).removeView(playerView);
        }
        playerView.setUseController(false);
        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FILL);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        bufferingIndicator = playerView.findViewById(androidx.media3.ui.R.id.exo_buffering);
        if (bufferingIndicator instanceof ProgressBar && Build.VERSION.SDK_INT >= 21) {
            ((ProgressBar) bufferingIndicator).setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xffff8a3d));
        }
        playerView.setShutterBackgroundColor(0xff0d0d0f);
        playerView.setBackgroundColor(0xff0d0d0f);
        playerView.setOnTouchListener(new GestureSurface(true));
        root.addView(playerView, playerParams);

        webView = transferredWebView != null ? transferredWebView : new WebView(this);
        transferredWebView = null;
        if (webView.getParent() instanceof ViewGroup) ((ViewGroup) webView.getParent()).removeView(webView);
        webView.setBackgroundColor(0xff0d0d0f);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setLongClickable(false);
        webView.setOnLongClickListener(v -> true);
        webView.setOnTouchListener(new GestureSurface(false));

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadsImagesAutomatically(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        if (android.os.Build.VERSION.SDK_INT >= 26) settings.setSafeBrowsingEnabled(true);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                webLoadFailed = false;
                webPageCommitted = false;
                webLoadHandler.removeCallbacks(webLoadWatchdog);
                webLoadHandler.postDelayed(webLoadWatchdog, 25000L);
                status.setVisibility(View.GONE);
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                // A provider may keep network requests open forever. Once its page is
                // visibly rendered, the app's loading overlay must no longer cover video.
                webPageCommitted = true;
                webLoadHandler.removeCallbacks(webLoadWatchdog);
                webLoadFailed = false;
                status.setVisibility(View.GONE);
                applyWebVideoSizing();
                applyMuteToWebView();
                if (fullscreenRequested) hideBars();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                webPageCommitted = true;
                webLoadHandler.removeCallbacks(webLoadWatchdog);
                webLoadFailed = false;
                status.setVisibility(View.GONE);
                applyWebVideoSizing();
                if (fullscreenRequested) {
                    status.setVisibility(View.GONE);
                    webView.postDelayed(() -> { if (webView != null && fullscreenRequested && !isFinishing()) applyWebVideoSizing(); }, 350L);
                    webView.postDelayed(() -> { if (webView != null && fullscreenRequested && !isFinishing()) applyWebVideoSizing(); }, 1200L);
                    hideBars();
                }
                if (toolbar != null && controlsVisible) toolbar.bringToFront();
                scheduleControlsHide();
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                webLoadHandler.removeCallbacks(webLoadWatchdog);
                webLoadFailed = true;
                recordPlaybackFailure("WEBVIEW_RENDERER", new RuntimeException(
                    "WebView renderer exited. didCrash=" + (detail != null && detail.didCrash())));
                if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
                view.destroy();
                if (webView == view) webView = null;
                status.setText("This stream's browser process stopped. Try another source.");
                status.setVisibility(View.VISIBLE);
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    webLoadHandler.removeCallbacks(webLoadWatchdog);
                    webLoadFailed = true;
                    if (!tryNextSourceSilently()) {
                        status.setText("This source could not be reached. Waiting for connection recovery…");
                        status.setVisibility(View.VISIBLE);
                        if (!userPausedPlayback) scheduleAutomaticRecovery(3000L);
                    }
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, android.webkit.WebResourceResponse response) {
                if (response.getStatusCode() >= 400) {
                    String failedUrl = request.getUrl() == null ? "" : request.getUrl().toString().toLowerCase(Locale.ROOT);
                    boolean mediaRequest = failedUrl.matches("(?s).*\\.(m3u8|mpd|ts|m4s|mp4|aac|mp3)(?:[?#].*)?$");
                    if (request.isForMainFrame()) {
                        webLoadFailed = true;
                        if (!tryNextSourceSilently()) {
                            status.setText("Stream request failed (" + response.getStatusCode() + "). No other source is available.");
                            status.setVisibility(View.VISIBLE);
                        }
                    } else if (mediaRequest) {
                        webLoadFailed = true;
                        status.setText("Stream media request failed. Waiting for recovery…");
                        status.setVisibility(View.VISIBLE);
                        if (!userPausedPlayback) scheduleAutomaticRecovery(2500L);
                    }
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String scheme = request.getUrl().getScheme();
                return !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customVideoView != null || customViewTransition) {
                    callback.onCustomViewHidden();
                    return;
                }
                customViewTransition = true;
                try {
                    android.view.ViewParent parent = view.getParent();
                    if (parent instanceof ViewGroup) {
                        ((ViewGroup) parent).removeView(view);
                    }
                    view.setOnTouchListener(new GestureSurface(false));
                    root.addView(view, new FrameLayout.LayoutParams(-1, -1));
                    customVideoView = view;
                    ensureWatermark();
                    customViewCallback = callback;
                    fullscreenRequested = true;
                    webView.setVisibility(View.GONE);
                    setControlsVisible(true);
                    scheduleControlsHide();
                    hideBars();
                } catch (RuntimeException error) {
                    customVideoView = null;
                    customViewCallback = null;
                    webView.setVisibility(View.VISIBLE);
                    try { callback.onCustomViewHidden(); } catch (RuntimeException ignored) {}
                    Toast.makeText(PlayerActivity.this,
                        "This provider could not open fullscreen. Playback is still available.",
                        Toast.LENGTH_LONG).show();
                } finally {
                    customViewTransition = false;
                }
            }

            @Override
            public void onHideCustomView() {
                hideCustomVideoView();
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage message) {
                return true;
            }
        });

        root.addView(webView, playerParams);
        webView.setVisibility(View.GONE);
        if (transferredWebView != null) {
            int transferredWebViewVisibility = transferredWebView.getVisibility();
            WebView placeholder = webView;
            if (placeholder.getParent() instanceof ViewGroup) {
                ((ViewGroup) placeholder.getParent()).removeView(placeholder);
            }
            placeholder.destroy();
            webView = transferredWebView;
            transferredWebView = null;
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
            webView.setOnTouchListener(new GestureSurface(false));
            webView.setWebChromeClient(new WebChromeClient() {
                @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                    if (customVideoView != null || customViewTransition) { callback.onCustomViewHidden(); return; }
                    customViewTransition = true;
                    try {
                        if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
                        view.setOnTouchListener(new GestureSurface(false));
                        root.addView(view, new FrameLayout.LayoutParams(-1, -1));
                        customVideoView = view;
                        customViewCallback = callback;
                        fullscreenRequested = true;
                        webView.setVisibility(View.GONE);
                        setControlsVisible(true);
                        scheduleControlsHide();
                        hideBars();
                    } catch (RuntimeException error) {
                        customVideoView = null;
                        customViewCallback = null;
                        try { callback.onCustomViewHidden(); } catch (RuntimeException ignored) {}
                    } finally { customViewTransition = false; }
                }
                @Override public void onHideCustomView() { hideCustomVideoView(); }
            });
            root.addView(webView, playerParams);
            webView.setVisibility(transferredWebViewVisibility);
            if (transferredWebViewVisibility == View.VISIBLE) {
                webView.postDelayed(this::applyWebVideoSizing, 500L);
            }
        }

        timelinePanel = new LinearLayout(this);
        timelinePanel.setOrientation(LinearLayout.VERTICAL);
        timelinePanel.setPadding(0, 0, 0, 0);
        timelinePanel.setBackgroundColor(Color.TRANSPARENT);
        timelinePanel.setElevation(0f);
        LinearLayout timelineLabels = new LinearLayout(this);
        timelineLabels.setOrientation(LinearLayout.HORIZONTAL);
        timelineLabels.setGravity(Gravity.CENTER_VERTICAL);
        timelineCurrent = new TextView(this);
        timelineCurrent.setTextColor(Color.WHITE);
        timelineCurrent.setTextSize(11);
        timelineCurrent.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        timelineLabels.addView(timelineCurrent, new LinearLayout.LayoutParams(0, -2, 1f));
        timelineLive = null;
        timelineDuration = new TextView(this);
        timelineDuration.setTextColor(0xffc2c2c2);
        timelineDuration.setTextSize(11);
        timelineDuration.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams durationParams = new LinearLayout.LayoutParams(-2, -2);
        durationParams.leftMargin = dp(10);
        timelineLabels.addView(timelineDuration, durationParams);
        timelinePanel.addView(timelineLabels, new LinearLayout.LayoutParams(-1, -2));
        timelineSeek = new SeekBar(this);
        timelineSeek.setMax(1000);
        timelineSeek.setPadding(0, 0, 0, 0);
        timelineSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffff8a3d));
        timelineSeek.setSecondaryProgressTintList(android.content.res.ColorStateList.valueOf(0xffe5e9ef));
        timelineSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        timelineSeek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff727b89));
        timelineSeek.setSplitTrack(false);
        GradientDrawable timelineThumb = new GradientDrawable();
        timelineThumb.setShape(GradientDrawable.OVAL);
        timelineThumb.setColor(Color.WHITE);
        timelineThumb.setStroke(dp(2), 0xffff8a3d);
        timelineThumb.setSize(dp(16), dp(16));
        timelineSeek.setThumb(timelineThumb);
        timelineSeek.setThumbOffset(dp(8));
        timelineSeek.setElevation(dp(3));
        timelineSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && timelineUserSeeking && player != null) {
                    long duration = player.getDuration();
                    if (duration > 0 && duration != androidx.media3.common.C.TIME_UNSET) timelineCurrent.setText(formatTimelineTime(duration * progress / 1000L));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { timelineUserSeeking = true; }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                timelineUserSeeking = false;
                if (player != null && player.isCurrentMediaItemSeekable()) {
                    long duration = player.getDuration();
                    if (duration > 0 && duration != androidx.media3.common.C.TIME_UNSET) player.seekTo(Math.max(0L, Math.min(duration, duration * seekBar.getProgress() / 1000L)));
                    updateTimeline();
                }
                scheduleControlsHide();
            }
        });
        timelinePanel.addView(timelineSeek, new LinearLayout.LayoutParams(-1, dp(28)));
        FrameLayout.LayoutParams timelineParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        timelineParams.setMargins(dp(18), 0, dp(18), dp(22));
        root.addView(timelinePanel, timelineParams);
        timelinePanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        statusParams.setMargins(dp(16), 0, dp(16), dp(24));
        root.addView(status, statusParams);

        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(0, 0, 0, 0);
        toolbar.setBackgroundColor(Color.TRANSPARENT);
        toolbar.setElevation(0);
        View back = iconButton("back");
        back.setContentDescription("Back to match");
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(46), dp(46)));
        HorizontalScrollView sourceStrip = new HorizontalScrollView(this);
        sourceStrip.setHorizontalScrollBarEnabled(false);
        sourceStrip.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout sourceItems = new LinearLayout(this);
        sourceItems.setOrientation(LinearLayout.HORIZONTAL);
        sourceItems.setGravity(Gravity.CENTER_VERTICAL);
        sourceStrip.addView(sourceItems, new HorizontalScrollView.LayoutParams(-2, dp(46)));
        LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(0, dp(46), 1f);
        stripParams.leftMargin = dp(8);
        toolbar.addView(sourceStrip, stripParams);
        if (sources != null) {
            for (int i = 0; i < sources.length(); i++) {
                JSONObject source = sources.optJSONObject(i);
                if (source == null) continue;
                final int index = i;
                TextView chip = new TextView(this);
                chip.setText(currentSourceNameFor(source, i) + (source.optBoolean("hd") ? " · HD" : ""));
                chip.setTextColor(i == sourceIndex ? Color.BLACK : Color.WHITE);
                chip.setTextSize(11);
                chip.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(13), 0, dp(13), 0);
                chip.setMinHeight(dp(38));
                chip.setBackground(panel(i == sourceIndex ? 0xffff8a3d : 0xe6242424, 22));
                LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(-2, dp(38));
                chipParams.rightMargin = dp(7);
                sourceItems.addView(chip, chipParams);
                chip.setOnClickListener(v -> {
                    if (index == sourceIndex) return;
                    sourceIndex = index;
                    playSource();
                    for (int j = 0; j < sourceItems.getChildCount(); j++) {
                        View child = sourceItems.getChildAt(j);
                        if (child instanceof TextView) {
                            ((TextView) child).setTextColor(j == sourceIndex ? Color.BLACK : Color.WHITE);
                            child.setBackground(panel(j == sourceIndex ? 0xffff8a3d : 0xe6242424, 22));
                        }
                    }
                    scheduleControlsHide();
                });
            }
        }
        lockButton = playerIconButton("lock", "Lock player controls");
        LinearLayout.LayoutParams lockParams = new LinearLayout.LayoutParams(dp(40), dp(46));
        lockParams.leftMargin = dp(2);
        toolbar.addView(lockButton, lockParams);
        lockButton.setOnClickListener(v -> lockScreen());
        try {
            castRouteButton = new MediaRouteButton(this);
            castRouteButton.setBackgroundColor(Color.TRANSPARENT);
            configureCastButton(castRouteButton);
            animateOnPress(castRouteButton);
            toolbar.addView(castRouteButton, new LinearLayout.LayoutParams(dp(44), dp(46)));
        } catch (Exception ignored) { castRouteButton = null; }
        FrameLayout.LayoutParams barParams =
            new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        barParams.setMargins(dp(12), dp(12), dp(12), 0);
        root.addView(toolbar, barParams);
        playbackControls = new LinearLayout(this);
        playbackControls.setOrientation(LinearLayout.HORIZONTAL);
        playbackControls.setGravity(Gravity.CENTER);
        playbackControls.setPadding(dp(4), dp(4), dp(4), dp(4));
        playbackControls.setBackgroundColor(Color.TRANSPARENT);
        muteButton = playerIconButton("volume_up", "Mute sound");
        playbackControls.addView(muteButton, new LinearLayout.LayoutParams(dp(38), dp(44)));
        muteButton.setOnClickListener(v -> toggleMute());
        View minimizeButton = playerIconButton("minimize", "Minimize player");
        playbackControls.addView(minimizeButton, new LinearLayout.LayoutParams(dp(38), dp(44)));
        minimizeButton.setOnClickListener(v -> finish());
        View rewindButton = playerIconButton("rewind", "Rewind 10 seconds");
        playbackControls.addView(rewindButton, new LinearLayout.LayoutParams(dp(38), dp(44)));
        rewindButton.setOnClickListener(v -> { seekBy(-10000L); scheduleControlsHide(); });
        playPauseButton = playerIconButton("play", "Play playback");
        playbackControls.addView(playPauseButton, new LinearLayout.LayoutParams(dp(46), dp(46)));
        playPauseButton.setOnClickListener(v -> togglePlayback());
        View forwardButton = playerIconButton("forward", "Forward 10 seconds");
        playbackControls.addView(forwardButton, new LinearLayout.LayoutParams(dp(38), dp(44)));
        forwardButton.setOnClickListener(v -> { seekBy(10000L); scheduleControlsHide(); });
        View fitButton = playerIconButton("fit", "Change video fit");
        playbackControls.addView(fitButton, new LinearLayout.LayoutParams(dp(38), dp(44)));
        fitButton.setOnClickListener(v -> toggleResizeMode());
        View rotateButton = playerIconButton("rotate", "Rotate screen");
        if (rotateButton instanceof ViewGroup && ((ViewGroup) rotateButton).getChildCount() > 0) {
            View rotateGlyph = ((ViewGroup) rotateButton).getChildAt(0);
            rotateGlyph.setLayoutParams(new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        }
        playbackControls.addView(rotateButton, new LinearLayout.LayoutParams(dp(34), dp(40)));
        rotateButton.setOnClickListener(v -> togglePlayerOrientation());
        FrameLayout.LayoutParams playbackParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        playbackParams.bottomMargin = dp(62);
        root.addView(playbackControls, playbackParams);
        buildGestureIndicator();
        buildUnlockControl();
        ensureWatermark();
        if (handedOffFromMain) {
            controlsVisible = false;
            toolbar.setVisibility(View.GONE);
            if (playbackControls != null) playbackControls.setVisibility(View.GONE);
        }
        root.setOnClickListener(v -> { if (screenLocked) toggleUnlockControl(); else toggleControls(); });
        timelineHandler.removeCallbacks(timelineTicker);
        timelineHandler.post(timelineTicker);
        setContentView(root);
        boolean reduceMotion=getSharedPreferences("zekify_cache",MODE_PRIVATE).getBoolean("setting_reduce_motion",false);root.setAlpha(0f);root.setTranslationY(reduceMotion?0f:dp(10));root.animate().alpha(1f).translationY(0f).setDuration(reduceMotion?120L:260L).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
        scheduleControlsHide();
    }

    private View textControl(String label) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setTextColor(Color.WHITE);
        button.setTextSize(11);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(9), 0, dp(9), 0);
        button.setBackground(panel(0xe6242424, 18));
        button.setMinimumWidth(dp(48));
        button.setMinimumHeight(dp(42));
        button.setClickable(true);
        button.setFocusable(true);
        return button;
    }

    private View iconButton(String name) {
        FrameLayout holder = new FrameLayout(this);
        holder.setBackground(panel(0xe6242424, 20));
        holder.setElevation(dp(4));
        holder.setMinimumWidth(dp(46));
        holder.setMinimumHeight(dp(46));
        ImageView glyph = new ImageView(this);
        glyph.setImageResource(getResources().getIdentifier(
            "zekify_ic_" + name.replace("-", "_"), "drawable", getPackageName()));
        glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams glyphParams = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER);
        holder.addView(glyph, glyphParams);
        holder.setClickable(true);
        holder.setFocusable(true);
        animateOnPress(holder);
        return holder;
    }

    private void configureCastButton(MediaRouteButton button) {
        CastButtonFactory.setUpMediaRouteButton(this, button);
        android.graphics.drawable.Drawable indicator = getDrawable(R.drawable.zekify_ic_cast);
        if (indicator != null) {
            indicator = indicator.mutate();
            if (Build.VERSION.SDK_INT >= 21) indicator.setTint(Color.WHITE);
            button.setRemoteIndicatorDrawable(indicator);
        }
    }

    private void animateOnPress(View view) {
        view.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                v.animate().cancel(); v.animate().scaleX(.88f).scaleY(.88f).alpha(.78f).setDuration(90L).start();
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                v.animate().cancel(); v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(150L).setInterpolator(new android.view.animation.OvershootInterpolator(1.15f)).start();
            }
            return false;
        });
    }
    private void togglePlayerOrientation() {
        reverseLandscapeOrientation = !reverseLandscapeOrientation;
        setRequestedOrientation(reverseLandscapeOrientation
            ? ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        if (Build.VERSION.SDK_INT >= 21 && root != null) {
            boolean reduceMotion=getSharedPreferences("zekify_cache",MODE_PRIVATE).getBoolean("setting_reduce_motion",false);root.animate().cancel();root.setAlpha(reduceMotion?0.92f:0.94f);root.setScaleY(reduceMotion?1f:0.985f);root.animate().alpha(1f).scaleY(1f).setDuration(reduceMotion?120L:220L).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
        }
    }
    private boolean tryNextSourceSilently() {
        if (sources == null || isFinishing()) return false;
        while (sourceIndex + 1 < sources.length()) {
            sourceIndex++;
            JSONObject candidate = currentSource();
            String candidateUrl = candidate == null ? "" : firstNonEmpty(candidate, "streamUrl", "mediaUrl", "url", "embedUrl");
            if (candidateUrl.isEmpty()) continue;
            retryCount = 0; recoveryHandler.removeCallbacksAndMessages(null);
            if (status != null) status.setVisibility(View.GONE);
            playSource();
            updateSourceStripSelection();
            return true;
        }
        return false;
    }
    private void updateSourceStripSelection() {
        if (toolbar == null) return;
        for (int i=0;i<toolbar.getChildCount();i++) {
            View child=toolbar.getChildAt(i);
            if (!(child instanceof HorizontalScrollView)) continue;
            View inner=((HorizontalScrollView)child).getChildAt(0);
            if (!(inner instanceof ViewGroup)) continue;
            ViewGroup strip=(ViewGroup)inner;
            for(int j=0;j<strip.getChildCount();j++) {
                View chip=strip.getChildAt(j);
                if(chip instanceof TextView) {
                    ((TextView)chip).setTextColor(j==sourceIndex?Color.BLACK:Color.WHITE);
                    chip.setBackground(panel(j==sourceIndex?0xffff8a3d:0xe6242424,22));
                    if(j==sourceIndex) ((HorizontalScrollView)child).smoothScrollTo(chip.getLeft(),0);
                }
            }
        }
    }
    private View playerIconButton(String icon, String description) {
        FrameLayout holder = new FrameLayout(this);
        holder.setBackgroundColor(Color.TRANSPARENT);
        holder.setClickable(true);
        holder.setFocusable(true);
        holder.setContentDescription(description);
        animateOnPress(holder);
        ImageView glyph = new ImageView(this);
        int drawable = getResources().getIdentifier("zekify_ic_" + icon, "drawable", getPackageName());
        if (drawable != 0) glyph.setImageResource(drawable);
        glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams glyphParams = new FrameLayout.LayoutParams(dp(23), dp(23), Gravity.CENTER);
        holder.addView(glyph, glyphParams);
        return holder;
    }

    private void updateMuteIcon() {
        if (muteButton instanceof ViewGroup && ((ViewGroup) muteButton).getChildCount() > 0
            && ((ViewGroup) muteButton).getChildAt(0) instanceof ImageView) {
            ImageView glyph = (ImageView) ((ViewGroup) muteButton).getChildAt(0);
            int drawable = getResources().getIdentifier(muted ? "zekify_ic_volume_off" : "zekify_ic_volume_up", "drawable", getPackageName());
            if (drawable != 0) glyph.setImageResource(drawable);
        }
        if (muteButton != null) muteButton.setContentDescription(muted ? "Unmute sound" : "Mute sound");
    }

    private void toggleMute() {
        muted = !muted;
        if (player != null) player.setVolume(muted ? 0f : 1f);
        applyMuteToWebView();
        updateMuteIcon();
        scheduleControlsHide();
    }

    private void applyMuteToWebView() {
        if (webView == null || webView.getVisibility() != View.VISIBLE) return;
        String value = muted ? "true" : "false";
        String js = "(function(){var m=" + value + ";function apply(){document.querySelectorAll('video,audio').forEach(function(v){v.muted=m;});}"
            + "apply();if(!window.__zekifyMuteObserver){window.__zekifyMuteObserver=new MutationObserver(apply);"
            + "window.__zekifyMuteObserver.observe(document.documentElement,{childList:true,subtree:true});}"
            + "})();";
        try { webView.evaluateJavascript(js, null); } catch (RuntimeException ignored) {}
    }

    private void buildUnlockControl() {
        FrameLayout unlock = new FrameLayout(this);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xdfffffff);
        background.setCornerRadius(dp(22));
        unlock.setBackground(background);
        unlock.setElevation(dp(7));
        unlock.setClickable(true);
        unlock.setFocusable(true);
        unlock.setContentDescription("Unlock player controls");
        ImageView glyph = new ImageView(this);
        int drawable = getResources().getIdentifier("zekify_ic_unlock", "drawable", getPackageName());
        if (drawable != 0) glyph.setImageResource(drawable);
        glyph.setColorFilter(0xff171717);
        glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout unlockContent = new LinearLayout(this);
        unlockContent.setGravity(Gravity.CENTER);
        unlockContent.setOrientation(LinearLayout.HORIZONTAL);
        unlockContent.setPadding(dp(12), 0, dp(12), 0);
        unlockContent.addView(glyph, new LinearLayout.LayoutParams(dp(19), dp(19)));
        TextView unlockText = new TextView(this);
        unlockText.setText("Tap to unlock");
        unlockText.setTextColor(0xff171717);
        unlockText.setTextSize(12);
        unlockText.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams unlockTextParams = new LinearLayout.LayoutParams(-2, -2);
        unlockTextParams.leftMargin = dp(7);
        unlockContent.addView(unlockText, unlockTextParams);
        unlock.addView(unlockContent, new FrameLayout.LayoutParams(-2, -1, Gravity.CENTER));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(148), dp(44), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        params.bottomMargin = dp(64);
        root.addView(unlock, params);
        unlock.setVisibility(View.GONE);
        unlock.setOnClickListener(v -> unlockScreen());
        unlockButton = unlock;
    }

    private void lockScreen() {
        screenLocked = true;
        updateLockButtonIcon(true);
        controlsHandler.removeCallbacks(hideControlsTask);
        setControlsVisible(false);
        hideUnlockControl();
        if (gestureIndicator != null) gestureIndicator.setVisibility(View.GONE);
        if (gestureProgress != null) gestureHandler.removeCallbacks(hideGestureIndicator);
        showLockStateMessage(true, "Locked");
    }

    private void updateLockButtonIcon(boolean locked) {
        if (!(lockButton instanceof ViewGroup) || ((ViewGroup) lockButton).getChildCount() == 0) return;
        View child = ((ViewGroup) lockButton).getChildAt(0);
        if (child instanceof ImageView) {
            int drawable = getResources().getIdentifier(locked ? "zekify_ic_unlock" : "zekify_ic_lock", "drawable", getPackageName());
            if (drawable != 0) ((ImageView) child).setImageResource(drawable);
        }
        if (lockButton != null) lockButton.setContentDescription(locked ? "Unlock player controls" : "Lock player controls");
    }

    private void showLockStateMessage(boolean locked, String message) {
        if (root == null) return;
        LinearLayout toast = new LinearLayout(this);
        toast.setGravity(Gravity.CENTER);
        toast.setOrientation(LinearLayout.HORIZONTAL);
        toast.setPadding(dp(16), dp(10), dp(16), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xb8000000);
        bg.setCornerRadius(dp(24));
        toast.setBackground(bg);
        ImageView icon = new ImageView(this);
        int drawable = getResources().getIdentifier(locked ? "zekify_ic_lock" : "zekify_ic_unlock", "drawable", getPackageName());
        if (drawable != 0) icon.setImageResource(drawable);
        toast.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView label = new TextView(this);
        label.setText(message);
        label.setTextColor(Color.WHITE);
        label.setTextSize(13);
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-2, -2);
        labelParams.leftMargin = dp(8);
        toast.addView(label, labelParams);
        root.addView(toast, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        toast.bringToFront();
        toast.setClickable(false);
        toast.setFocusable(false);
        controlsHandler.postDelayed(() -> { if (toast.getParent() == root) root.removeView(toast); }, 1300L);
    }

    private void unlockScreen() {
        screenLocked = false;
        updateLockButtonIcon(false);
        hideUnlockControl();
        showLockStateMessage(false, "Unlocked");
        setControlsVisible(true);
        scheduleControlsHide();
    }

    private void showUnlockControl() {
        if (!screenLocked || unlockButton == null) return;
        unlockButton.setVisibility(View.VISIBLE);
        unlockButton.bringToFront();
        controlsHandler.removeCallbacks(hideUnlockTask);
        controlsHandler.postDelayed(hideUnlockTask, 5000L);
    }

    private void hideUnlockControl() {
        controlsHandler.removeCallbacks(hideUnlockTask);
        if (unlockButton != null) unlockButton.setVisibility(View.GONE);
    }

    private void toggleUnlockControl() {
        if (!screenLocked) return;
        if (unlockButton != null && unlockButton.getVisibility() == View.VISIBLE) hideUnlockControl();
        else showUnlockControl();
    }

    private final Runnable hideUnlockTask = () -> {
        if (unlockButton != null) unlockButton.setVisibility(View.GONE);
    };

    private void adjustVolume(int direction) {
        android.media.AudioManager audio = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (audio == null) return;
        int current = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);
        int max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,
            Math.max(0, Math.min(max, current + direction)), 0);
    }

    private void setFullscreenBrightness(int percent) {
        int value = Math.max(2, Math.min(100, percent));
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = value / 100f;
        getWindow().setAttributes(lp);
    }

    private void setFullscreenVolume(int percent) {
        android.media.AudioManager audio = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (audio == null) return;
        int max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
        int target = Math.max(0, Math.min(max, Math.round(max * Math.max(0, Math.min(100, percent)) / 100f)));
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, target, 0);
        if (target > 0 && muted) {
            muted = false;
            if (player != null) player.setVolume(1f);
            applyMuteToWebView();
            updateMuteIcon();
        } else if (target == 0 && !muted) {
            muted = true;
            if (player != null) player.setVolume(0f);
            applyMuteToWebView();
            updateMuteIcon();
        }
    }

    private void ensureWatermark() {
        if (root == null) return;
        if (watermarkView == null) {
            watermarkView = new TextView(this);
            watermarkView.setText("ZEKIFy");
            watermarkView.setTextColor(0xB3E0E0E0);
            watermarkView.setTextSize(12);
            watermarkView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            watermarkView.setClickable(false);
            watermarkView.setFocusable(false);
            watermarkView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            watermarkView.setShadowLayer(dp(2), 0f, 0f, 0x99000000);
        }
        if (watermarkView.getParent() instanceof ViewGroup && watermarkView.getParent() != root) {
            ((ViewGroup) watermarkView.getParent()).removeView(watermarkView);
        }
        if (watermarkView.getParent() == null) {
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.RIGHT);
            params.rightMargin = dp(12);
            params.bottomMargin = dp(12);
            root.addView(watermarkView, params);
        }
        watermarkView.bringToFront();
    }

    private void buildGestureIndicator() {
        FrameLayout panel = new FrameLayout(this);
        panel.setBackgroundColor(Color.TRANSPARENT);
        panel.setElevation(0f);
        panel.setClipToOutline(false);
        gestureProgress = new GestureMeterView(this);
        FrameLayout.LayoutParams meterParams = new FrameLayout.LayoutParams(dp(104), dp(104), Gravity.CENTER);
        panel.addView(gestureProgress, meterParams);
        gestureIndicator = panel;
        gestureIndicator.setVisibility(View.GONE);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(124), dp(124), Gravity.CENTER);
        params.topMargin = -dp(28);
        root.addView(gestureIndicator, params);
    }

    private final class GestureMeterView extends View {
        private final Paint meterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float level = 50f;
        private float iconMotion = 1f;
        private boolean brightnessMode = false;
        private android.animation.ValueAnimator levelAnimator;

        GestureMeterView(Context context) {
            super(context);
            setContentDescription("Volume and brightness level");
        }

        int getProgress() { return Math.round(level); }

        void setProgress(int value) {
            float target = Math.max(0, Math.min(100, value));
            if (levelAnimator != null) {
                levelAnimator.cancel();
                levelAnimator.removeAllUpdateListeners();
            }
            levelAnimator = android.animation.ValueAnimator.ofFloat(level, target);
            levelAnimator.setDuration(75L);
            levelAnimator.setInterpolator(new android.view.animation.LinearInterpolator());
            levelAnimator.addUpdateListener(a -> { level = (Float)a.getAnimatedValue(); invalidate(); });
            levelAnimator.start();
        }

        void setBrightness(boolean value) {
            if (brightnessMode != value) {
                brightnessMode = value;
                iconMotion = 0.72f;
                android.animation.ValueAnimator pulse = android.animation.ValueAnimator.ofFloat(0.72f, 1f);
                pulse.setDuration(220L);
                pulse.setInterpolator(new android.view.animation.OvershootInterpolator(1.25f));
                pulse.addUpdateListener(a -> { iconMotion = (Float)a.getAnimatedValue(); invalidate(); });
                pulse.start();
            }
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth()/2f, cy = getHeight()/2f;
            float radius = Math.min(getWidth(), getHeight()) * .405f;
            float stroke = dp(5);
            meterPaint.setStyle(Paint.Style.STROKE);
            meterPaint.setStrokeWidth(stroke);
            meterPaint.setStrokeCap(Paint.Cap.ROUND);
            meterPaint.setColor(0xff454545);
            canvas.drawCircle(cx, cy, radius, meterPaint);
            meterPaint.setColor(Color.WHITE);
            canvas.drawArc(cx-radius, cy-radius, cx+radius, cy+radius, -90f, 360f*level/100f, false, meterPaint);

            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(iconMotion, iconMotion);
            meterPaint.setColor(Color.WHITE);
            meterPaint.setStrokeWidth(dp(2.2f));
            meterPaint.setStrokeCap(Paint.Cap.ROUND);
            meterPaint.setStyle(Paint.Style.STROKE);
            if (brightnessMode) {
                float core = dp(7);
                canvas.drawCircle(0, 0, core, meterPaint);
                int rays = 8;
                float intensity = Math.max(.2f, level/100f);
                for (int i=0;i<rays;i++) {
                    double angle = Math.PI*2*i/rays;
                    float inner = dp(13);
                    float outer = inner + dp(3 + 5*intensity);
                    meterPaint.setAlpha(Math.round(100 + 155*intensity));
                    canvas.drawLine((float)Math.cos(angle)*inner,(float)Math.sin(angle)*inner,
                        (float)Math.cos(angle)*outer,(float)Math.sin(angle)*outer,meterPaint);
                }
            } else {
                Path speaker = new Path();
                speaker.moveTo(-dp(15),-dp(6));
                speaker.lineTo(-dp(8),-dp(6));
                speaker.lineTo(0,-dp(13));
                speaker.lineTo(0,dp(13));
                speaker.lineTo(-dp(8),dp(6));
                speaker.lineTo(-dp(15),dp(6));
                speaker.close();
                meterPaint.setStyle(Paint.Style.FILL);
                canvas.drawPath(speaker,meterPaint);
                meterPaint.setStyle(Paint.Style.STROKE);
                int waves = level <= 0 ? 0 : level < 28 ? 1 : level < 62 ? 2 : 3;
                for (int i=0;i<waves;i++) {
                    float reach = dp(16 + i*7);
                    meterPaint.setAlpha(255);
                    canvas.drawArc(dp(1),-reach*.58f,reach,reach*.58f,-55f,110f,false,meterPaint);
                }
                if (level <= 0) {
                    meterPaint.setStrokeWidth(dp(2.4f));
                    canvas.drawLine(dp(7),-dp(10),dp(20),dp(10),meterPaint);
                    canvas.drawLine(dp(20),-dp(10),dp(7),dp(10),meterPaint);
                }
            }
            canvas.restore();
        }
    }

    private void updateMeterHaptics(int percent) {
        int mark = Math.max(0, Math.min(5, Math.max(0, Math.min(100, percent)) / 20));
        if (lastMeterTick < 0) {
            lastMeterTick = mark;
            return;
        }
        if (mark != lastMeterTick) {
            performMeterHaptic();
            lastMeterTick = mark;
        }
    }

    private void performMeterHaptic() {
        boolean enabled = getSharedPreferences("zekify_cache", MODE_PRIVATE)
            .getBoolean("setting_haptics", true);
        if (!enabled || meterVibrator == null || !meterVibrator.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                meterVibrator.vibrate(VibrationEffect.createOneShot(14L, 110));
            } else {
                meterVibrator.vibrate(14L);
            }
        } catch (RuntimeException ignored) { }
    }

    private void showGestureLevel(boolean brightness, int percent) {
        if (gestureIndicator == null || gestureProgress == null) return;
        int value = Math.max(0, Math.min(100, percent));
        gestureIndicator.setTag(brightness ? Boolean.TRUE : Boolean.FALSE);
        gestureProgress.setBrightness(brightness);
        gestureProgress.setProgress(value);
        updateMeterHaptics(value);
        gestureIndicator.setVisibility(View.VISIBLE);
        gestureIndicator.bringToFront();
        gestureHandler.removeCallbacks(hideGestureIndicator);
        gestureHandler.postDelayed(hideGestureIndicator, 900L);
    }

    private class GestureSurface implements View.OnTouchListener {
        private final boolean direct;
        private float downX, downY, lastX, lastY, volumeAccumulator;
        private long lastTap, startPosition;
        private boolean moved;

        GestureSurface(boolean direct) { this.direct = direct; }

        @Override public boolean onTouch(View view, MotionEvent e) {
            if (screenLocked) {
                if (e.getAction() == MotionEvent.ACTION_UP) toggleUnlockControl();
                return true;
            }
            float x = e.getX(), y = e.getY();
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                downX = x; downY = y; lastX = x; lastY = y;
                startPosition = player == null ? 0 : player.getCurrentPosition();
                volumeAccumulator = 0f;
                lastMeterTick = -1;
                moved = false;
                return direct;
            }
            if (e.getAction() == MotionEvent.ACTION_MOVE) {
                float dx = x - downX, dy = y - downY;
                if (Math.abs(dx) > dp(18) || Math.abs(dy) > dp(18)) moved = true;
                if (moved && Math.abs(dy) > Math.abs(dx)) {
                    float delta = (lastY - y) / Math.max(1, view.getHeight());
                    if (downX < view.getWidth() / 2f) {
                        WindowManager.LayoutParams lp = getWindow().getAttributes();
                        float current = lp.screenBrightness < 0 ? 0.5f : lp.screenBrightness;
                        float next = Math.max(0.02f, Math.min(1f, current + delta));
                        lp.screenBrightness = next;
                        getWindow().setAttributes(lp);
                        showGestureLevel(true, Math.round(next * 100f));
                    } else {
                        android.media.AudioManager audio = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
                        if (audio != null) {
                            int max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
                            int current = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);
                            volumeAccumulator += delta * Math.max(1, max);
                            int steps = Math.round(volumeAccumulator);
                            if (steps != 0) {
                                int target = Math.max(0, Math.min(max, current + steps));
                                audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, target, 0);
                                if (target > 0 && muted && steps > 0) {
                                    muted = false;
                                    if (player != null) player.setVolume(1f);
                                    applyMuteToWebView();
                                    updateMuteIcon();
                                } else if (target == 0 && !muted) {
                                    muted = true;
                                    if (player != null) player.setVolume(0f);
                                    applyMuteToWebView();
                                    updateMuteIcon();
                                }
                                volumeAccumulator -= steps;
                            }
                            int actual = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);
                            showGestureLevel(false, max <= 0 ? 0 : Math.round(actual * 100f / max));
                        }
                    }
                }
                lastX = x; lastY = y;
                return direct || moved;
            }
            if (e.getAction() == MotionEvent.ACTION_UP) {
                long now = System.currentTimeMillis();
                if (!moved) {
                    lastTap = now;
                    toggleControls();
                }
                return direct || moved;
            }
            if (e.getAction() == MotionEvent.ACTION_CANCEL) {
                gestureHandler.removeCallbacks(hideGestureIndicator);
                gestureHandler.postDelayed(hideGestureIndicator, 250L);
            }
            return direct;
        }
    }
    private void seekBy(long delta){if(player!=null){if(!player.isCurrentMediaItemSeekable()){Toast.makeText(this,"This live stream does not support rewind or forward.",Toast.LENGTH_SHORT).show();return;}player.seekTo(Math.max(0,player.getCurrentPosition()+delta));return;}if(webView!=null&&webView.getVisibility()==View.VISIBLE){webView.evaluateJavascript("(function(){var v=document.querySelector('video');if(v&&isFinite(v.duration)){v.currentTime=Math.max(0,Math.min(v.duration,v.currentTime+"+(delta/1000.0)+"));}})()",null);return;}Toast.makeText(this,"Seeking is unavailable for this source.",Toast.LENGTH_SHORT).show();}

    private void castCurrentStream(){
        if (castSession == null) return;
        JSONObject source = currentSource();
        if (source == null) return;
        String url = firstNonEmpty(source, "streamUrl", "mediaUrl", "url", "embedUrl");
        if (url.isEmpty() || !isDirectMedia(source, url)) {
            Toast.makeText(this, "Casting requires a direct video stream. This provider only exposes an embedded player.", Toast.LENGTH_LONG).show();
            return;
        }
        JSONObject headers = source == null ? null : source.optJSONObject("headers");
        if ((headers != null && headers.length() > 0)
            || !firstNonEmpty(source, "referer", "referrer", "origin").isEmpty()) {
            Toast.makeText(this, "This stream requires provider-specific headers and cannot be sent to a Cast receiver.", Toast.LENGTH_LONG).show();
            return;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        String contentType = isHls(source, url) ? "application/x-mpegURL"
            : lower.matches("(?s).*\\.(mpd)(?:[?#].*)?$") ? "application/dash+xml"
            : lower.matches("(?s).*\\.(mp4|m4v|mov|webm)(?:[?#].*)?$") ? "video/mp4"
            : "application/octet-stream";
        MediaMetadata metadata = new MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE);
        if (!matchTitle.isEmpty()) metadata.putString(MediaMetadata.KEY_TITLE, matchTitle);
        MediaInfo media = new MediaInfo.Builder(url)
            .setStreamType(MediaInfo.STREAM_TYPE_LIVE)
            .setContentType(contentType)
            .setMetadata(metadata)
            .build();
        RemoteMediaClient remote = castSession.getRemoteMediaClient();
        if (remote == null) {
            Toast.makeText(this, "The Cast receiver is not ready yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (player != null) player.pause();
        remote.load(media, true, 0);
        Toast.makeText(this, "Sending stream to Cast device…", Toast.LENGTH_SHORT).show();
    }

    private void togglePlayback(){if(player!=null){if(player.isPlaying()){userPausedPlayback=true;player.pause();}else{userPausedPlayback=false;if(playbackRecoveryNeeded||player.getPlaybackState()==Player.STATE_IDLE){playbackRecoveryNeeded=false;status.setText("Resuming stream…");status.setVisibility(View.VISIBLE);player.prepare();}player.play();}updatePlayPauseIcon();}else if(webView!=null&&webView.getVisibility()==View.VISIBLE){webView.evaluateJavascript("(function(){var v=document.querySelector('video');if(v){if(v.paused){var p=v.play();if(p&&p.catch)p.catch(function(){});return 'play';}v.pause();return 'pause';}return 'none';})()",value->{boolean playRequested="\"play\"".equals(value);boolean pauseRequested="\"pause\"".equals(value);if(playRequested)userPausedPlayback=false;else if(pauseRequested)userPausedPlayback=true;applyPlayPauseIcon(playRequested);if(playRequested&&webLoadFailed)retrySource();});}scheduleControlsHide();}
    private void updatePlayPauseIcon(){if(player!=null){applyPlayPauseIcon(player.isPlaying());return;}if(webView!=null&&webView.getVisibility()==View.VISIBLE){webView.evaluateJavascript("(function(){var v=document.querySelector('video');return !!v&&!v.paused;})()",value->applyPlayPauseIcon("true".equals(value)));return;}applyPlayPauseIcon(webViewPlaying);}
    private void applyPlayPauseIcon(boolean playing){if(!(playPauseButton instanceof ViewGroup)||((ViewGroup)playPauseButton).getChildCount()==0)return;View child=((ViewGroup)playPauseButton).getChildAt(0);if(child instanceof ImageView){int icon=getResources().getIdentifier(playing?"zekify_ic_pause":"zekify_ic_play","drawable",getPackageName());if(icon!=0)((ImageView)child).setImageResource(icon);}if(playPauseButton!=null)playPauseButton.setContentDescription(playing?"Pause playback":"Play playback");}

    private JSONObject currentSource() {
        return sources == null ? null : sources.optJSONObject(sourceIndex);
    }

    private String currentSourceName(JSONObject source) {
        return source == null ? "Source " + (sourceIndex + 1)
            : source.optString("source", "Source " + (sourceIndex + 1));
    }

    private void chooseSource() {
        if (sources == null || sources.length() == 0) return;
        String[] names = new String[sources.length()];
        for (int i = 0; i < sources.length(); i++) {
            JSONObject s = sources.optJSONObject(i);
            names[i] = currentSourceNameFor(s, i) + (s != null && s.optBoolean("hd") ? " · HD" : "");
        }
        new AlertDialog.Builder(this)
            .setTitle("Choose stream source")
            .setSingleChoiceItems(names, sourceIndex, (dialog, which) -> {
                sourceIndex = which;
                dialog.dismiss();
                playSource();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private String currentSourceNameFor(JSONObject source, int index) {
        return source == null ? "Source " + (index + 1)
            : source.optString("source", "Source " + (index + 1));
    }

    private String firstNonEmpty(JSONObject source, String... keys) {
        for (String key : keys) {
            String value = source.optString(key, "").trim();
            if (!value.isEmpty() && !"null".equalsIgnoreCase(value)) return value;
        }
        return "";
    }

    private boolean isFctvHlsRelay(String url) {
        try {
            Uri uri = Uri.parse(url);
            String path = uri.getPath();
            return path != null && path.equals("/api/public/fctv-hls")
                && !uri.getQueryParameter("slot").isEmpty();
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isDirectMedia(JSONObject source, String url) {
        String type = firstNonEmpty(source, "type", "format", "mimeType").toLowerCase(Locale.ROOT);
        String lower = url.toLowerCase(Locale.ROOT);
        if (isFctvHlsRelay(url)) return true;
        if (type.contains("hls") || type.contains("mpegurl") || type.contains("dash")
            || type.contains("mp4") || type.contains("video/")) return true;
        return lower.matches("(?s).*\\.(m3u8|mpd|mp4|m4v|webm|mov|mp3)(?:[?#].*)?$");
    }

    private boolean isHls(JSONObject source, String url) {
        String type = firstNonEmpty(source, "type", "format", "mimeType").toLowerCase(Locale.ROOT);
        return isFctvHlsRelay(url) || type.contains("hls") || type.contains("mpegurl")
            || url.toLowerCase(Locale.ROOT).matches("(?s).*\\.m3u8(?:[?#].*)?$");
    }

    private boolean isProviderEmbed(String url) {
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
            return host.endsWith("cdnlivetv.tv") && path.contains("/api/v1/channels/player");
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean hasValidatedInternet() {
        if (connectivityManager == null) connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (connectivityManager == null) return false;
        try {
            Network active = connectivityManager.getActiveNetwork();
            if (active == null) return false;
            android.net.NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(active);
            return capabilities != null
                && capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (RuntimeException ignored) { return false; }
    }

    private void scheduleAutomaticRecovery(long delayMs) {
        recoveryHandler.removeCallbacks(automaticRecoveryTask);
        recoveryHandler.postDelayed(automaticRecoveryTask, Math.max(500L, delayMs));
    }

    private final Runnable automaticRecoveryTask = () -> attemptAutomaticRecovery();

    private void attemptAutomaticRecovery() {
        if (isFinishing() || isDestroyed() || activeUrl.isEmpty() || userPausedPlayback) return;
        if (!hasValidatedInternet()) {
            scheduleAutomaticRecovery(4000L);
            return;
        }
        if (webView != null && webView.getVisibility() == View.VISIBLE) {
            if (webLoadFailed || networkWasLost) {
                status.setText("Connection restored. Reconnecting stream…");
                status.setVisibility(View.VISIBLE);
                webLoadFailed = false;
                networkWasLost = false;
                webView.stopLoading();
                webView.loadUrl(activeUrl);
            } else {
                webView.evaluateJavascript("(function(){var v=document.querySelector('video');if(v&&v.paused){var p=v.play();return !!p;}return true;})()", null);
            }
            return;
        }
        if (player != null) {
            try {
                if (playbackRecoveryNeeded || player.getPlaybackState() == Player.STATE_IDLE) {
                    status.setText("Connection restored. Reconnecting stream…");
                    status.setVisibility(View.VISIBLE);
                    playbackRecoveryNeeded = false;
                    player.prepare();
                }
                player.play();
            } catch (RuntimeException error) {
                playbackRecoveryNeeded = true;
                recordPlaybackFailure("AUTO_RECOVERY", error);
                scheduleAutomaticRecovery(4000L);
            }
        }
    }

    private void registerNetworkRecovery() {
        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (connectivityManager == null) return;
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override public void onLost(Network network) {
                networkWasLost = true;
                if (player != null) playbackRecoveryNeeded = true;
                if (!activeUrl.isEmpty()) recoveryHandler.post(() -> {
                    if (isFinishing()) return;
                    status.setText("Connection lost. Zekify will reconnect automatically…");
                    status.setVisibility(View.VISIBLE);
                });
            }
            @Override public void onAvailable(Network network) { scheduleAutomaticRecovery(1500L); }
            @Override public void onCapabilitiesChanged(Network network, android.net.NetworkCapabilities capabilities) {
                if (capabilities != null && capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                    scheduleAutomaticRecovery(1000L);
            }
        };
        try { connectivityManager.registerDefaultNetworkCallback(networkCallback); }
        catch (RuntimeException ignored) { networkCallback = null; }
    }

    private void stopPlayback() {
        recoveryHandler.removeCallbacksAndMessages(null);
        if (player != null) {
            player.stop();
            player.release();
            player = null;
        }
        trackSelector = null;
        if (playerView != null) playerView.setPlayer(null);
        if (webView != null) {
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.setVisibility(View.GONE);
        }
        if (playerView != null) playerView.setVisibility(View.GONE);
    }

    private void playSource() {
        JSONObject source = currentSource();
        if (source == null) {
            showError("Invalid stream source information.");
            return;
        }

        String url = firstNonEmpty(source, "streamUrl", "mediaUrl", "url", "embedUrl");
        if (url.startsWith("/")) url = "https://repo-seed-transplanter.lovable.app" + url;
        if (url.isEmpty()) {
            showError("This source does not include a playback link.");
            return;
        }

        // Keep the current fullscreen state when switching; an already-visible WebView
        // counts too, not only a native PlayerView or provider custom view.
        boolean keepFullscreen = fullscreenRequested || customVideoView != null
            || (playerView != null && playerView.getVisibility() == View.VISIBLE && player != null)
            || (webView != null && webView.getVisibility() == View.VISIBLE);
        switchingSource = keepFullscreen;
        fullscreenRequested = keepFullscreen;
        if (customVideoView != null) hideCustomVideoView(true);
        hideBars();
        status.setVisibility(View.GONE);
        recoveryHandler.removeCallbacksAndMessages(null);
        activeUrl = url;
        retryCount = 0;

        // Keep the WebView alive for embed-to-embed switches and the ExoPlayer/PlayerView
        // alive for direct-to-direct switches. Only change engines when source types differ.
        boolean direct = !isProviderEmbed(url) && isDirectMedia(source, url);
        if (direct) {
            if (webView != null) {
                webView.stopLoading();
                webView.setVisibility(View.GONE);
            }
            if (playerView != null) playerView.setVisibility(View.VISIBLE);
        } else {
            recoveryHandler.removeCallbacksAndMessages(null);
            if (player != null) {
                player.stop();
                player.release();
                player = null;
                trackSelector = null;
            }
            if (playerView != null) {
                playerView.setPlayer(null);
                playerView.setVisibility(View.GONE);
            }
        }

        if (timelinePanel != null) timelinePanel.setVisibility(direct ? View.VISIBLE : View.GONE);
        if (direct) playDirectMedia(source, url);
        else playEmbeddedPage(url);
    }

    private void toggleResizeMode() {
        resizeMode = (resizeMode + 1) % 3;
        String nextLabel = resizeMode == 0 ? "Fill" : (resizeMode == 1 ? "Zoom" : "Fit");
        if (resizeButton instanceof TextView) {
            ((TextView) resizeButton).setText(nextLabel);
            resizeButton.setContentDescription("Switch video to " + nextLabel);
        }
        if (playerView != null) {
            int mode = resizeMode == 0 ? AspectRatioFrameLayout.RESIZE_MODE_FIT
                : (resizeMode == 1 ? AspectRatioFrameLayout.RESIZE_MODE_FILL
                : AspectRatioFrameLayout.RESIZE_MODE_ZOOM);
            playerView.setResizeMode(mode);
        }
        applyWebVideoSizing();
        scheduleControlsHide();
    }

    private void toggleStretch() {
        stretchEnabled = !stretchEnabled;
        resizeMode = stretchEnabled ? 1 : 0;
        if (stretchButton instanceof ViewGroup && ((ViewGroup) stretchButton).getChildCount() > 0
            && ((ViewGroup) stretchButton).getChildAt(0) instanceof ImageView) {
            ImageView glyph = (ImageView) ((ViewGroup) stretchButton).getChildAt(0);
            int icon = getResources().getIdentifier(
                stretchEnabled ? "zekify_ic_stretch" : "zekify_ic_fit", "drawable", getPackageName());
            if (icon != 0) glyph.setImageResource(icon);
        }
        if (stretchButton != null) stretchButton.setContentDescription(stretchEnabled
            ? "Disable edge-to-edge stretch" : "Stretch video to all screen edges");
        if (playerView != null) {
            playerView.setResizeMode(stretchEnabled
                ? AspectRatioFrameLayout.RESIZE_MODE_FILL
                : AspectRatioFrameLayout.RESIZE_MODE_FIT);
            playerView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            playerView.requestLayout();
            playerView.invalidate();
        }
        applyWebVideoSizing();
        scheduleControlsHide();
    }

    private void chooseQuality() {
        if (player == null || trackSelector == null) {
            Toast.makeText(this, "Quality selection is controlled by this stream provider.", Toast.LENGTH_LONG).show();
            return;
        }
        androidx.media3.exoplayer.trackselection.MappingTrackSelector.MappedTrackInfo info =
            trackSelector.getCurrentMappedTrackInfo();
        if (info == null) {
            Toast.makeText(this, "This source has not exposed selectable quality levels.", Toast.LENGTH_LONG).show();
            return;
        }
        java.util.ArrayList<TrackSelectionOverride> overrides = new java.util.ArrayList<>();
        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        labels.add("Auto");
        for (int r = 0; r < info.getRendererCount(); r++) {
            if (info.getRendererType(r) != androidx.media3.common.C.TRACK_TYPE_VIDEO) continue;
            androidx.media3.exoplayer.source.TrackGroupArray groups = info.getTrackGroups(r);
            for (int g = 0; g < groups.length; g++) {
                TrackGroup group = groups.get(g);
                java.util.HashSet<String> seen = new java.util.HashSet<>();
                for (int t = 0; t < group.length; t++) {
                    androidx.media3.common.Format format = group.getFormat(t);
                    if (format.height > 0) {
                        String key = format.width + "x" + format.height + "@" + format.bitrate;
                        if (!seen.add(key)) continue;
                        String label = (format.width > 0 ? format.width + " × " : "") + format.height + "p";
                        if (format.bitrate > 0) label += ", " + String.format(Locale.ROOT, "%.2f Mbps", format.bitrate / 1000000f);
                        labels.add(label);
                        overrides.add(new TrackSelectionOverride(group, t));
                    }
                }
            }
        }
        if (labels.size() == 1) {
            Toast.makeText(this, "Only one quality is available for this stream.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] options = labels.toArray(new String[0]);
        new AlertDialog.Builder(this)
            .setTitle("Stream quality")
            .setItems(options, (dialog, which) -> {
                if (which == 0) {
                    trackSelector.setParameters(trackSelector.buildUponParameters()
                        .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_VIDEO).build());
                } else {
                    TrackSelectionOverride override = overrides.get(which - 1);
                    trackSelector.setParameters(trackSelector.buildUponParameters()
                        .setOverrideForType(override).build());
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private String formatTimelineTime(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        long hours = seconds / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long remainder = seconds % 60L;
        return hours > 0 ? String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, remainder) : String.format(Locale.getDefault(), "%d:%02d", minutes, remainder);
    }

    private void updateTimeline() {
        if (timelinePanel == null || timelineSeek == null) return;
        boolean supported = player != null && playerView != null && playerView.getVisibility() == View.VISIBLE && player.getPlaybackState() != Player.STATE_IDLE && player.isCurrentMediaItemLive() && player.isCurrentMediaItemSeekable();
        long duration = supported ? player.getDuration() : 0L;
        if (!supported || duration <= 0L || duration == androidx.media3.common.C.TIME_UNSET) { timelinePanel.setVisibility(View.GONE); return; }
        if (!controlsVisible) { timelinePanel.setVisibility(View.GONE); return; }
        if (timelinePanel.getVisibility() != View.VISIBLE) timelinePanel.setVisibility(View.VISIBLE);
        long position = Math.max(0L, Math.min(duration, player.getCurrentPosition()));
        long buffered = Math.max(position, Math.min(duration, player.getBufferedPosition()));
        timelineSeek.setSecondaryProgress((int)Math.max(0L, Math.min(1000L, buffered * 1000L / duration)));
        if (!timelineUserSeeking) { timelineSeek.setProgress((int)Math.max(0L, Math.min(1000L, position * 1000L / duration))); timelineCurrent.setText(formatTimelineTime(position)); }
        timelineDuration.setText(formatTimelineTime(duration));
    }
    private void setControlsVisible(boolean visible) {
        if (screenLocked && visible) { toggleUnlockControl(); return; }
        controlsVisible = visible;
        if (toolbar != null) {
            toolbar.animate().cancel();
            if (visible) {
                toolbar.setVisibility(View.VISIBLE);
                toolbar.setAlpha(0f);
                toolbar.bringToFront();
                toolbar.animate().alpha(1f).setDuration(150L).start();
            } else {
                toolbar.animate().alpha(0f).setDuration(110L).withEndAction(() -> {
                    if (!controlsVisible && toolbar != null) toolbar.setVisibility(View.GONE);
                }).start();
            }
        }
        if (playbackControls != null) {
            playbackControls.animate().cancel();
            if (visible) { playbackControls.setVisibility(View.VISIBLE); playbackControls.setAlpha(1f); playbackControls.bringToFront(); }
            else playbackControls.setVisibility(View.GONE);
        }
        if (timelinePanel != null) timelinePanel.setVisibility(visible && player != null && playerView != null && playerView.getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);
        if (timelinePanel != null && timelinePanel.getVisibility() == View.VISIBLE) timelinePanel.bringToFront();
        if (visible) { updatePlayPauseIcon(); if (player == null && webView != null && webView.getVisibility() == View.VISIBLE) { controlsHandler.removeCallbacks(webPlaybackStateTicker); controlsHandler.post(webPlaybackStateTicker); } scheduleControlsHide(); }
        else { controlsHandler.removeCallbacks(hideControlsTask); controlsHandler.removeCallbacks(webPlaybackStateTicker); }
        ensureWatermark();
    }

    private void scheduleControlsHide() {
        controlsHandler.removeCallbacks(hideControlsTask);
        if (!screenLocked && controlsVisible && toolbar != null && toolbar.getVisibility() == View.VISIBLE) {
            controlsHandler.postDelayed(hideControlsTask, 5000L);
        }
    }

    private void toggleControls() {
        if (screenLocked) { toggleUnlockControl(); return; }
        // Every tap on the player toggles controls; visible controls can be dismissed immediately.
        setControlsVisible(!controlsVisible);
    }

    private void applyWebVideoSizing() {
        if (webView == null) return;
        String fit = stretchEnabled ? "fill" : "contain";
        String js = "(function(){"
            + "function size(){var s=document.getElementById('zekify-video-sizing');"
            + "if(!s){s=document.createElement('style');s.id='zekify-video-sizing';"
            + "(document.head||document.documentElement).appendChild(s);}"
            + "s.textContent='html,body{position:fixed!important;inset:0!important;width:100%!important;height:100%!important;margin:0!important;padding:0!important;overflow:hidden!important;background:#000!important;}'"
            + "+'iframe,video,#player,.player,.jwplayer,.video-js,.plyr{position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;aspect-ratio:auto!important;object-fit:"
            + fit + "!important;margin:0!important;}';"
            + "document.querySelectorAll('iframe,video,#player,.player,.jwplayer,.video-js,.plyr').forEach(function(v){"
            + "v.style.setProperty('position','fixed','important');v.style.setProperty('inset','0','important');"
            + "v.style.setProperty('width','100vw','important');v.style.setProperty('height','100vh','important');"
            + "v.style.setProperty('max-width','none','important');v.style.setProperty('max-height','none','important');"
            + "v.style.setProperty('aspect-ratio','auto','important');v.style.setProperty('object-fit','" + fit + "','important');});}"
            + "size();if(!window.zekifySizingObserver){window.zekifySizingObserver=new MutationObserver(size);"
            + "window.zekifySizingObserver.observe(document.documentElement,{childList:true,subtree:true});}"
            + "})();";
        webView.evaluateJavascript(js, null);
    }

    private void playEmbeddedPage(String url) {
        if (webView == null) return;
        playerView.setVisibility(View.GONE);
        webView.setVisibility(View.VISIBLE);
        webView.onResume();
        webLoadHandler.removeCallbacks(webLoadWatchdog);
        webLoadFailed = false;
        webPageCommitted = false;
        webView.stopLoading();
        webView.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (fullscreenRequested) {
            status.setVisibility(View.GONE);
            webView.bringToFront();
            if (controlsVisible && toolbar != null) toolbar.bringToFront();
            hideBars();
            scheduleControlsHide();
        }
        webView.loadUrl(url);
        webView.postDelayed(this::applyMuteToWebView, 900L);
    }

    private void recordPlaybackFailure(String source, Throwable error) {
        try {
            android.content.SharedPreferences prefs = getSharedPreferences("zekify_cache", MODE_PRIVATE);
            JSONArray logs = new JSONArray(prefs.getString("bug_logs", "[]"));
            JSONObject entry = new JSONObject();
            String type = error == null ? "Error" : error.getClass().getSimpleName();
            String message = error == null ? "Unknown playback error" : String.valueOf(error.getMessage());
            String code = "ZEK-" + Long.toString(System.currentTimeMillis(), 36).toUpperCase(Locale.ROOT)
                + "-" + Integer.toHexString((source + type + message).hashCode()).toUpperCase(Locale.ROOT);
            entry.put("code", code);
            entry.put("source", source);
            entry.put("type", type);
            entry.put("message", message);
            entry.put("time", System.currentTimeMillis());
            entry.put("details", error == null ? "" : android.util.Log.getStackTraceString(error));
            logs.put(entry);
            while (logs.length() > 50) {
                JSONArray trimmed = new JSONArray();
                for (int i = 1; i < logs.length(); i++) trimmed.put(logs.get(i));
                logs = trimmed;
            }
            prefs.edit().putString("bug_logs", logs.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void playDirectMedia(JSONObject source, String url) {
        if (webView != null) webView.setVisibility(View.GONE);
        playerView.setResizeMode(stretchEnabled
            ? AspectRatioFrameLayout.RESIZE_MODE_FILL
            : AspectRatioFrameLayout.RESIZE_MODE_FIT);
        playerView.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        playerView.setVisibility(View.VISIBLE);
        playerView.requestLayout();

        Map<String, String> headers = new HashMap<>();
        JSONObject rawHeaders = source.optJSONObject("headers");
        if (rawHeaders != null) {
            Iterator<String> keys = rawHeaders.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                headers.put(key, rawHeaders.optString(key));
            }
        }
        String referer = firstNonEmpty(source, "referer", "referrer");
        if (!referer.isEmpty()) headers.put("Referer", referer);
        String origin = firstNonEmpty(source, "origin");
        if (!origin.isEmpty()) headers.put("Origin", origin);

        String userAgent = firstNonEmpty(source, "userAgent");
        if (userAgent.isEmpty()) {
            userAgent = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
        }

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setConnectTimeoutMs(10000)
            .setReadTimeoutMs(15000)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(headers);
        DefaultDataSource.Factory data = new DefaultDataSource.Factory(this, http);

        if (trackSelector == null) trackSelector = new DefaultTrackSelector(this);
        if (player == null) {
            try {
                player = new ExoPlayer.Builder(this, new DefaultRenderersFactory(this).setEnableDecoderFallback(true))
                    .setTrackSelector(trackSelector)
                    .build();
            } catch (RuntimeException playerInitError) {
                recordPlaybackFailure("EXOPLAYER_INIT", playerInitError);
                if (!tryNextSourceSilently()) {
                    status.setText("The device could not start this stream player. Choose another source or retry.");
                    status.setVisibility(View.VISIBLE);
                }
                return;
            }
            player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_BUFFERING) {
                    if(bufferingIndicator!=null){bufferingIndicator.animate().cancel();bufferingIndicator.setAlpha(1f);bufferingIndicator.setVisibility(View.VISIBLE);}
                    recoveryHandler.removeCallbacks(automaticRecoveryTask);
                    recoveryHandler.postDelayed(() -> {
                        if (player != null && !isFinishing() && player.getPlaybackState() == Player.STATE_BUFFERING) {
                            status.setText("Stream is buffering. Zekify will keep trying to reconnect.");
                            status.setVisibility(View.VISIBLE);
                            playbackRecoveryNeeded=true;scheduleAutomaticRecovery(1000L);
                        }
                    }, 15000L);
                } else if (playbackState == Player.STATE_READY) {
                    recoveryHandler.removeCallbacks(automaticRecoveryTask);
                    retryCount = 0;
                    playbackRecoveryNeeded = false;
                    status.setVisibility(View.GONE);
                }
                updatePlayPauseIcon();
            }

            @Override public void onRenderedFirstFrame() { if(bufferingIndicator!=null){bufferingIndicator.animate().cancel();bufferingIndicator.animate().alpha(0f).setDuration(220L).withEndAction(()->{if(bufferingIndicator!=null){bufferingIndicator.setVisibility(View.GONE);bufferingIndicator.setAlpha(1f);}}).start();} }
            @Override public void onIsPlayingChanged(boolean isPlaying) { updatePlayPauseIcon(); if(isPlaying){userPausedPlayback=false;playbackRecoveryNeeded=false;networkWasLost=false;status.setVisibility(View.GONE);recoveryHandler.removeCallbacks(automaticRecoveryTask);} }

            @Override
            public void onPlayerError(PlaybackException error) {
                recordPlaybackFailure("EXOPLAYER", error);
                if (!isFinishing() && !userPausedPlayback) {
                    playbackRecoveryNeeded = true;
                    status.setText("Stream connection lost. Reconnecting automatically…");
                    status.setVisibility(View.VISIBLE);
                    scheduleAutomaticRecovery(1800L);
                } else {
                    status.setText("Stream stopped. Press Play to resume.");
                    status.setVisibility(View.VISIBLE);
                }
            }
            });
        }
        playerView.setPlayer(player);
        player.setVolume(muted ? 0f : 1f);

        MediaItem item = new MediaItem.Builder()
            .setUri(Uri.parse(url))
            .setMimeType(isHls(source, url) ? MimeTypes.APPLICATION_M3U8 : null)
            .build();

        try {
            if (isHls(source, url)) {
                player.setMediaSource(new HlsMediaSource.Factory(data).createMediaSource(item));
            } else {
                player.setMediaSource(
                    new androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(data)
                        .createMediaSource(item)
                );
            }
            player.prepare();
            player.play();
        } catch (RuntimeException playbackSetupError) {
            recordPlaybackFailure("PLAYBACK_START", playbackSetupError);
            if (!tryNextSourceSilently()) {
                status.setText("This stream could not be started. Choose another source or retry.");
                status.setVisibility(View.VISIBLE);
            }
        }
    }

    private void retrySource() {
        retryCount = 0;
        playbackRecoveryNeeded = false;
        networkWasLost = false;
        recoveryHandler.removeCallbacks(automaticRecoveryTask);
        if (webView != null && webView.getVisibility() == View.VISIBLE) {
            webLoadFailed = false;
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.postDelayed(() -> {
                if (webView != null && !isFinishing() && !activeUrl.isEmpty()) {
                    status.setText("Retrying stream…");
                    status.setVisibility(View.VISIBLE);
                    webView.loadUrl(activeUrl);
                }
            }, 250);
        } else {
            playSource();
        }
    }

    private void hideCustomVideoView() { hideCustomVideoView(false); }

    private void hideCustomVideoView(boolean preserveFullscreen) {
        if (customVideoView == null || customViewTransition) return;
        customViewTransition = true;
        View videoView = customVideoView;
        WebChromeClient.CustomViewCallback callback = customViewCallback;
        customVideoView = null;
        customViewCallback = null;
        try {
            android.view.ViewParent parent = videoView.getParent();
            if (parent instanceof ViewGroup) {
                ((ViewGroup) parent).removeView(videoView);
            }
            if (webView != null) webView.setVisibility(View.VISIBLE);
            if (preserveFullscreen || fullscreenRequested) {
                fullscreenRequested = true;
                status.setVisibility(View.GONE);
                setControlsVisible(false);
            } else {
                if (toolbar != null) toolbar.bringToFront();
                setControlsVisible(true);
                scheduleControlsHide();
            }
            hideBars();
        } finally {
            customViewTransition = false;
        }
        // When replacing a source, do not tell the old provider that the user
        // exited fullscreen. That callback collapses the WebChrome custom view
        // and makes the replacement source fall back to its embedded layout.
        // The old page is immediately unloaded by playSource(), so discard the
        // callback and keep the activity's fullscreen session alive.
        if (callback != null && !preserveFullscreen) {
            try { callback.onCustomViewHidden(); } catch (RuntimeException ignored) {}
        }
        if (preserveFullscreen) {
            switchingSource = false;
            if (webView != null) webView.postDelayed(() -> { if (webView != null && !isFinishing()) { status.setVisibility(View.GONE); hideBars(); } }, 300L);
        } else if (!switchingSource) fullscreenRequested = false;
    }

    private void showError(String message) {
        status.setText(message);
        status.setVisibility(View.VISIBLE);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideBars();
        if (webView != null) webView.onResume();
        if (player != null) player.play();
    }

    private void returnPlaybackToMain() {
        if (!handedOffFromMain || handedBackToMain) return;
        if (playerView != null) {
            if (playerView.getParent() instanceof ViewGroup) {
                ((ViewGroup) playerView.getParent()).removeView(playerView);
            }
            playerView.setOnTouchListener(null);
            playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FILL);
            playerView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            playerView.requestLayout();
            returningPlayerView = playerView;
            playerView = null;
        }
        returningPlayer = player;
        player = null;
        if (webView != null) {
            webView.setWebChromeClient(new WebChromeClient());
            webView.setOnTouchListener(null);
            if (webView.getParent() instanceof ViewGroup) {
                ((ViewGroup) webView.getParent()).removeView(webView);
            }
            returningWebView = webView;
            webView = null;
        }
        returningSourceIndex = sourceIndex;
        returningMuted = muted;
        handedBackToMain = true;
    }


    @Override
    public void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (Build.VERSION.SDK_INT < 26
            || !getSharedPreferences("zekify_cache", MODE_PRIVATE).getBoolean("setting_floating_player", false)) return;
        boolean playing = player != null ? player.isPlaying() : webViewPlaying;
        boolean webPlaying = webView != null && webView.getVisibility() == View.VISIBLE && !webLoadFailed;
        if (!playing && !webPlaying) return;
        try {
            PictureInPictureParams params = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16, 9))
                .build();
            enterPictureInPictureMode(params);
        } catch (RuntimeException ignored) { }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff0d0d0f));
        getWindow().getDecorView().setBackgroundColor(0xff0d0d0f);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (root != null) { root.setBackgroundColor(0xff0d0d0f); root.requestLayout(); }
        if (playerView != null) { playerView.setBackgroundColor(0xff0d0d0f); playerView.requestLayout(); }
        if (webView != null) { webView.setBackgroundColor(0xff0d0d0f); webView.requestLayout(); }
        if (fullscreenRequested) hideBars();
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, newConfig);
        if (inPictureInPictureMode) {
            setControlsVisible(false);
            if (toolbar != null) toolbar.setVisibility(View.GONE);
        } else if (!isFinishing()) {
            if (toolbar != null) toolbar.setVisibility(View.VISIBLE);
            setControlsVisible(true);
            scheduleControlsHide();
        }
    }



    @Override
    public void finish() {
        if(root==null||isFinishing()||exitAnimationRunning){super.finish();return;}
        exitAnimationRunning=true;
        if(handedOffFromMain){
            // Keep the live surface visible while it is handed back to MainActivity.
            // Fading this fullscreen window to black first caused a visible black flash.
            root.animate().cancel();
            root.setAlpha(1f);
            super.finish();
            overridePendingTransition(0,0);
            return;
        }
        boolean reduceMotion=getSharedPreferences("zekify_cache",MODE_PRIVATE).getBoolean("setting_reduce_motion",false);root.animate().cancel();
        root.animate().alpha(0f).translationY(reduceMotion?0f:dp(10)).setDuration(reduceMotion?120L:260L).setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).withEndAction(()->{super.finish();overridePendingTransition(0,0);}).start();
    }
    @Override
    protected void onStop() { super.onStop(); }

    @Override
    protected void onPause() {
        boolean inPictureInPicture = Build.VERSION.SDK_INT >= 24 && isInPictureInPictureMode();
        if (webView != null && !inPictureInPicture) webView.onPause();
        if (player != null && !inPictureInPicture) player.pause();
        if (isFinishing()) returnPlaybackToMain();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        dataUsageHandler.removeCallbacksAndMessages(null);
        try { dataUsageIo.execute(() -> DataUsageTracker.stopSession(PlayerActivity.this)); } catch (java.util.concurrent.RejectedExecutionException ignored) { }
        dataUsageIo.shutdown();
        webLoadHandler.removeCallbacksAndMessages(null);
        timelineHandler.removeCallbacksAndMessages(null);
        if (connectivityManager != null && networkCallback != null) {
            try { connectivityManager.unregisterNetworkCallback(networkCallback); } catch (RuntimeException ignored) {}
            networkCallback = null;
        }
        controlsHandler.removeCallbacks(hideControlsTask);
        controlsHandler.removeCallbacks(webPlaybackStateTicker);
        if (castContext != null) {
            try { castContext.getSessionManager().removeSessionManagerListener(castSessionListener, CastSession.class); } catch (Exception ignored) { }
        }
        recoveryHandler.removeCallbacksAndMessages(null);
        if (customVideoView != null) hideCustomVideoView();
        if (handedOffFromMain && !handedBackToMain) returnPlaybackToMain();
        if (!handedBackToMain) {
            stopPlayback();
            if (webView != null) {
                webView.destroy();
                webView = null;
            }
        }
        super.onDestroy();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP && muted) {
            // A hardware volume-up press is an explicit request to hear the stream again.
            muted = false;
            if (player != null) player.setVolume(1f);
            applyMuteToWebView();
            updateMuteIcon();
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (customVideoView != null) {
            hideCustomVideoView();
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        finish();
    }
}