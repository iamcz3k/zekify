package com.v3x.zekify;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.content.Intent;
import android.net.Uri;

public class LiveScoreActivity extends Activity {
    private static final String HOME = "https://www.livescore.com/en/";
    private WebView web;
    private ProgressBar progress;
    private TextView error;
    private boolean pageLoaded = false;

    private int dp(float value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, 1);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(5,5,5));
        getWindow().setNavigationBarColor(Color.rgb(5,5,5));
        if (!SecurityGuard.verify(this)) {
            SecurityGuard.showBlocked(this);
            return;
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(5,5,5));
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        root.addView(shell, new FrameLayout.LayoutParams(-1,-1));

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(12), dp(5), dp(12), dp(5));
        toolbar.setBackgroundColor(Color.rgb(5,5,5));
        shell.addView(toolbar, new LinearLayout.LayoutParams(-1,dp(54)));

        TextView back = text("‹",30,Color.WHITE,false);
        back.setBackground(rounded(0xff191919,14));
        toolbar.addView(back,new LinearLayout.LayoutParams(dp(42),dp(42)));
        back.setOnClickListener(v -> {
            if (web != null && web.canGoBack()) web.goBack();
            else finish();
        });

        TextView title = text("LiveScore",18,Color.WHITE,true);
        title.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams titleP = new LinearLayout.LayoutParams(0,-1,1);
        titleP.leftMargin = dp(12);
        toolbar.addView(title,titleP);

        TextView refresh = text("↻",24,Color.WHITE,false);
        refresh.setBackground(rounded(0xff191919,14));
        toolbar.addView(refresh,new LinearLayout.LayoutParams(dp(42),dp(42)));
        refresh.setOnClickListener(v -> loadHome());

        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffff8a3d));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff202020));
        shell.addView(progress,new LinearLayout.LayoutParams(-1,dp(2)));

        FrameLayout content = new FrameLayout(this);
        shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));

        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(5,5,5));
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(false);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setSupportMultipleWindows(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web,true);

        error = text("LiveScore could not load. Check your connection and tap to retry.",13,Color.WHITE,false);
        error.setPadding(dp(24),dp(24),dp(24),dp(24));
        error.setBackground(rounded(0xff151515,18));
        error.setVisibility(View.GONE);
        content.addView(web,new FrameLayout.LayoutParams(-1,-1));
        FrameLayout.LayoutParams errorP = new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);
        errorP.setMargins(dp(22),0,dp(22),0);
        content.addView(error,errorP);
        error.setOnClickListener(v -> loadHome());

        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view,int value) {
                progress.setProgress(value);
                progress.setVisibility(value >= 100 ? View.GONE : View.VISIBLE);
            }
            @Override public void onReceivedTitle(WebView view,String pageTitle) {
                if (pageTitle != null && !pageTitle.trim().isEmpty()) title.setText(pageTitle);
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
                if ("https".equals(scheme) || "http".equals(scheme)) return false;
                return true;
            }
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap favicon) {
                pageLoaded = false;
                error.setVisibility(View.GONE);
                progress.setVisibility(View.VISIBLE);
                progress.setProgress(5);
            }
            @Override public void onPageFinished(WebView view,String url) {
                pageLoaded = true;
                progress.setVisibility(View.GONE);
                error.setVisibility(View.GONE);
                CookieManager.getInstance().flush();
            }
            @Override public void onReceivedError(WebView view,WebResourceRequest request,android.webkit.WebResourceError failure) {
                if (request.isForMainFrame()) {
                    progress.setVisibility(View.GONE);
                    error.setVisibility(View.VISIBLE);
                }
            }
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,android.webkit.WebResourceResponse response) {
                if (request.isForMainFrame() && response.getStatusCode() >= 400) {
                    progress.setVisibility(View.GONE);
                    error.setVisibility(View.VISIBLE);
                }
            }
        });

        setContentView(root);
        if (!getSharedPreferences("zekify_cache",MODE_PRIVATE).getBoolean("reduce_motion",false)) {
            root.setAlpha(0f); root.setScaleX(.985f); root.setScaleY(.985f); root.setTranslationX(dp(24));
            root.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(0f).setDuration(300L)
                .setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start();
        }
        if (state != null && web.restoreState(state) != null) {
            // WebView restored its previous LiveScore page and navigation state.
        } else {
            loadHome();
        }
    }

    private void loadHome() {
        if (web == null) return;
        error.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        web.loadUrl(HOME);
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        if (web != null) web.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (web != null) {
            web.stopLoading();
            web.loadUrl("about:blank");
            web.setWebChromeClient(null);
            web.setWebViewClient(null);
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
