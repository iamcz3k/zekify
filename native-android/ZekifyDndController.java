package com.v3x.zekify;

import android.app.Activity;
import android.app.Application;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Build;

/** Keeps player DND enabled across Zekify screens and restores it after the app backgrounds. */
public final class ZekifyDndController implements Application.ActivityLifecycleCallbacks {
    private static final ZekifyDndController INSTANCE = new ZekifyDndController();
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final String PREFS = "zekify_dnd_state";
    private static boolean registered;
    private static boolean enabled;
    private static int resumedActivities;
    private static int previousFilter = NotificationManager.INTERRUPTION_FILTER_ALL;
    private static Context appContext;
    private static android.content.SharedPreferences activityPrefs(Context context) { return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    private static final Runnable DISABLE_AFTER_EXIT = () -> disable();

    private ZekifyDndController() {}
    public static synchronized void register(Activity activity) {
        if (activity == null) return;
        appContext = activity.getApplicationContext();
        if (!registered) {
            activity.getApplication().registerActivityLifecycleCallbacks(INSTANCE);
            registered = true;
        }
    }
    public static synchronized boolean isEnabled() { return enabled; }
    /** Restores the pre-DND filter after Android restarts the app process while DND was active. */
    public static synchronized void recoverAfterProcessDeath(Context context) {
        if (context == null || enabled) return;
        android.content.SharedPreferences state = activityPrefs(context);
        if (!state.getBoolean("active", false)) return;
        int restore = state.getInt("previous_filter", NotificationManager.INTERRUPTION_FILTER_ALL);
        NotificationManager nm = (NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && (Build.VERSION.SDK_INT < 23 || nm.isNotificationPolicyAccessGranted())) {
            try { nm.setInterruptionFilter(restore); } catch (SecurityException ignored) {}
        }
        state.edit().putBoolean("active", false).remove("previous_filter").apply();
    }
    public static synchronized boolean hasAccess(Context context) {
        NotificationManager nm = (NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && (Build.VERSION.SDK_INT < 23 || nm.isNotificationPolicyAccessGranted());
    }
    public static synchronized boolean enable(Context context) {
        NotificationManager nm = (NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || (Build.VERSION.SDK_INT >= 23 && !nm.isNotificationPolicyAccessGranted())) return false;
        try {
            if (!enabled) previousFilter = nm.getCurrentInterruptionFilter();
            activityPrefs(context).edit().putBoolean("active", true).putInt("previous_filter", previousFilter).apply();
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE);
            enabled = true;
            HANDLER.removeCallbacks(DISABLE_AFTER_EXIT);
            return true;
        } catch (SecurityException denied) { return false; }
    }
    public static synchronized void disable() {
        HANDLER.removeCallbacks(DISABLE_AFTER_EXIT);
        if (!enabled || appContext == null) return;
        NotificationManager nm = (NotificationManager)appContext.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try { nm.setInterruptionFilter(previousFilter); } catch (SecurityException ignored) {}
        }
        enabled = false;
        if (appContext != null) activityPrefs(appContext).edit().putBoolean("active", false).remove("previous_filter").apply();
    }
    @Override public void onActivityResumed(Activity activity) {
        synchronized (ZekifyDndController.class) {
            resumedActivities++;
            HANDLER.removeCallbacks(DISABLE_AFTER_EXIT);
        }
    }
    @Override public void onActivityPaused(Activity activity) {
        synchronized (ZekifyDndController.class) {
            resumedActivities = Math.max(0, resumedActivities - 1);
            if (resumedActivities == 0) HANDLER.postDelayed(DISABLE_AFTER_EXIT, 900L);
        }
    }
    @Override public void onActivityCreated(Activity a, android.os.Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, android.os.Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}
}
