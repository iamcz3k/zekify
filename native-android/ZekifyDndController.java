package com.v3x.zekify;

import android.app.Activity;
import android.app.Application;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Build;

/** Suppresses calls and notification interruptions while preserving media audio. */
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
    private static void restorePolicy(NotificationManager nm, android.content.SharedPreferences state) {
        if (nm == null || state == null || Build.VERSION.SDK_INT < 23) return;
        try {
            int categories = state.getInt("previous_categories", 0);
            int calls = state.getInt("previous_call_senders", NotificationManager.Policy.PRIORITY_SENDERS_ANY);
            int messages = state.getInt("previous_message_senders", NotificationManager.Policy.PRIORITY_SENDERS_ANY);
            int visual = state.getInt("previous_visual_effects", 0);
            if (Build.VERSION.SDK_INT >= 28) nm.setNotificationPolicy(new NotificationManager.Policy(categories, calls, messages, visual));\n            else nm.setNotificationPolicy(new NotificationManager.Policy(categories, calls, messages));
        } catch (Exception ignored) {}
    }
    /** Restore the pre-Focus policy if Android killed the app while Focus was active. */
    public static synchronized void recoverAfterProcessDeath(Context context) {
        if (context == null || enabled) return;
        android.content.SharedPreferences state = activityPrefs(context);
        if (!state.getBoolean("active", false)) return;
        NotificationManager nm = (NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && (Build.VERSION.SDK_INT < 23 || nm.isNotificationPolicyAccessGranted())) {
            try {
                restorePolicy(nm, state);
                nm.setInterruptionFilter(state.getInt("previous_filter", NotificationManager.INTERRUPTION_FILTER_ALL));
            } catch (SecurityException ignored) {}
        }
        state.edit().putBoolean("active", false).remove("previous_filter").remove("previous_categories").remove("previous_call_senders").remove("previous_message_senders").remove("previous_visual_effects").apply();
    }
    public static synchronized boolean hasAccess(Context context) {
        NotificationManager nm = (NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && (Build.VERSION.SDK_INT < 23 || nm.isNotificationPolicyAccessGranted());
    }
    public static synchronized boolean enable(Context context) {
        NotificationManager nm = (NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || (Build.VERSION.SDK_INT >= 23 && !nm.isNotificationPolicyAccessGranted())) return false;
        try {
            if (!enabled) {
                previousFilter = nm.getCurrentInterruptionFilter();
                android.content.SharedPreferences.Editor state = activityPrefs(context).edit()
                    .putBoolean("active", true).putInt("previous_filter", previousFilter);
                if (Build.VERSION.SDK_INT >= 23) {
                    NotificationManager.Policy oldPolicy = nm.getNotificationPolicy();
                    if (oldPolicy != null) {
                        state.putInt("previous_categories", oldPolicy.priorityCategories)
                            .putInt("previous_call_senders", oldPolicy.priorityCallSenders)
                            .putInt("previous_message_senders", oldPolicy.priorityMessageSenders)
                            .putInt("previous_visual_effects", oldPolicy.suppressedVisualEffects);
                    }
                    // Media is the only priority category. Calls, messages and other
                    // notification interruptions are suppressed, but stream audio remains audible.
                    nm.setNotificationPolicy(new NotificationManager.Policy(
                        NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA,
                        NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                        NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                        NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK
                    ));
                }
                state.apply();
            }
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
            enabled = true;
            HANDLER.removeCallbacks(DISABLE_AFTER_EXIT);
            return true;
        } catch (SecurityException denied) { return false; }
    }
    public static synchronized void disable() {
        HANDLER.removeCallbacks(DISABLE_AFTER_EXIT);
        if (!enabled || appContext == null) return;
        NotificationManager nm = (NotificationManager)appContext.getSystemService(Context.NOTIFICATION_SERVICE);
        android.content.SharedPreferences state = activityPrefs(appContext);
        if (nm != null) {
            try {
                restorePolicy(nm, state);
                nm.setInterruptionFilter(state.getInt("previous_filter", previousFilter));
            } catch (SecurityException ignored) {}
        }
        enabled = false;
        state.edit().putBoolean("active", false).remove("previous_filter").remove("previous_categories").remove("previous_call_senders").remove("previous_message_senders").remove("previous_visual_effects").apply();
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
