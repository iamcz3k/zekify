package com.v3x.zekify;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ColorDrawable;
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
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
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

        ToolbarIcon back = new ToolbarIcon(this,"back");
        back.setContentDescription("Back");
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

        ToolbarIcon refresh = new ToolbarIcon(this,"refresh");
        refresh.setContentDescription("Refresh LiveScore");
        refresh.setBackground(rounded(0xff191919,14));
        LinearLayout.LayoutParams refreshP = new LinearLayout.LayoutParams(dp(42),dp(42));
        refreshP.rightMargin = dp(7);
        toolbar.addView(refresh,refreshP);
        refresh.setOnClickListener(v -> refreshPage());

        ToolbarIcon more = new ToolbarIcon(this,"more");
        more.setContentDescription("More LiveScore options");
        more.setBackground(rounded(0xff191919,14));
        toolbar.addView(more,new LinearLayout.LayoutParams(dp(42),dp(42)));
        more.setOnClickListener(v -> showZekifyMenu());

        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffff8a3d));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff202020));
        shell.addView(progress,new LinearLayout.LayoutParams(-1,dp(2)));

        FrameLayout content = new FrameLayout(this);
        shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));

        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(5,5,5));
        web.setLayerType(View.LAYER_TYPE_HARDWARE,null);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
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
        settings.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);\n        settings.setLoadsImagesAutomatically(true);\n        if (android.os.Build.VERSION.SDK_INT >= 23) settings.setOffscreenPreRaster(true);
        if (android.os.Build.VERSION.SDK_INT >= 29) settings.setForceDark(WebSettings.FORCE_DARK_ON);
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
                view.setBackgroundColor(Color.rgb(5,5,5));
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
        if (state != null && web.restoreState(state) != null) {
            // WebView restored its previous LiveScore page and navigation state.
        } else {
            loadHome();
        }
    }

    private final class ToolbarIcon extends android.widget.ImageView {
        ToolbarIcon(android.content.Context context,String kind) {
            super(context);
            String iconName = "more".equals(kind) ? "menu" : kind;
            int iconId = getResources().getIdentifier("zekify_ic_" + iconName,"drawable",getPackageName());
            if (iconId != 0) setImageResource(iconId);
            setColorFilter(Color.WHITE);
            setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
            setPadding(dp(10),dp(10),dp(10),dp(10));
            setClickable(true);
            setFocusable(true);
            setContentDescription("back".equals(kind) ? "Back" : "refresh".equals(kind) ? "Refresh" : "More options");
        }
    }

    private void refreshPage() {
        if (web == null) return;
        error.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        if (web.getUrl() == null) loadHome();
        else web.reload();
    }

    private void showZekifyMenu() {
        Dialog dialog = new Dialog(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18),dp(18),dp(18),dp(14));
        GradientDrawable background = rounded(0xff101010,22);
        background.setStroke(dp(1),0x28ffffff);
        panel.setBackground(background);
        TextView heading = text("LIVESCORE OPTIONS",11,0xffff8a3d,true);
        heading.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        panel.addView(heading,new LinearLayout.LayoutParams(-1,dp(28)));
        TextView description = text("Quick actions",12,0xffa7a7a7,false);
        description.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        panel.addView(description,new LinearLayout.LayoutParams(-1,dp(30)));
        TextView refreshAction = text("Refresh current page",14,Color.WHITE,true);
        refreshAction.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        refreshAction.setPadding(dp(12),0,dp(12),0);
        refreshAction.setBackground(rounded(0xff1b1b1b,14));
        LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(-1,dp(48));
        refreshParams.topMargin = dp(12);
        panel.addView(refreshAction,refreshParams);
        refreshAction.setOnClickListener(v -> { dialog.dismiss(); refreshPage(); });
        TextView browserAction = text("Open in browser",14,Color.WHITE,true);
        browserAction.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        browserAction.setPadding(dp(12),0,dp(12),0);
        browserAction.setBackground(rounded(0xff1b1b1b,14));
        LinearLayout.LayoutParams browserParams = new LinearLayout.LayoutParams(-1,dp(48));
        browserParams.topMargin = dp(8);
        panel.addView(browserAction,browserParams);
        browserAction.setOnClickListener(v -> {
            dialog.dismiss();
            try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(web != null && web.getUrl() != null ? web.getUrl() : HOME))); }
            catch (Exception ignored) { Toast.makeText(LiveScoreActivity.this,"No browser is available.",Toast.LENGTH_SHORT).show(); }
        });
        TextView close = text("Close",12,0xffbdbdbd,true);
        close.setBackground(rounded(0xff171717,14));
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(-1,dp(42));
        closeParams.topMargin = dp(8);
        panel.addView(close,closeParams);
        close.setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(panel);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(40),dp(360)),-2);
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
