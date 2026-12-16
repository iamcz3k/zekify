package com.v3x.zekify;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.os.Build;
import android.os.Process;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** App-UID traffic accounting. It never reads traffic belonging to other apps. */
/** Version 3.8.2 test-build implementation. */
public final class DataUsageTracker {
    private static final String PREFS = "zekify_data_usage";
    private static final String LAST_RX = "last_rx";
    private static final String LAST_TX = "last_tx";
    private static final String SESSION_ID = "session_id";
    private static final String SESSION_TITLE = "session_title";
    private static final String SESSION_STARTED_AT = "session_started_at";
    private DataUsageTracker() {}

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
    private static String dayKey(long time) {
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("Africa/Kampala"));
        return f.format(new Date(time));
    }
    private static String transport(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null || Build.VERSION.SDK_INT < 23) return "unknown";
            Network n = cm.getActiveNetwork();
            NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
            if (caps == null) return "unknown";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "wifi";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "mobile";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "wifi";
        } catch (Exception ignored) {}
        return "unknown";
    }
    public static synchronized void startSession(Context c, String id, String title) {
        SharedPreferences p = prefs(c);
        String nextId = id == null ? "" : id;
        String activeId = p.getString(SESSION_ID, "");
        sample(c);
        if (!nextId.equals(activeId)) {
            if (activeId != null && !activeId.isEmpty()) stopSession(c);
            p.edit().putString(SESSION_ID, nextId)
                .putString(SESSION_TITLE, title == null ? "Streaming session" : title)
                .putLong(SESSION_STARTED_AT, System.currentTimeMillis())
                .putLong(LAST_RX, TrafficStats.getUidRxBytes(Process.myUid()))
                .putLong(LAST_TX, TrafficStats.getUidTxBytes(Process.myUid())).apply();
        } else {
            p.edit().putString(SESSION_TITLE, title == null ? "Streaming session" : title)
                .putLong(LAST_RX, TrafficStats.getUidRxBytes(Process.myUid()))
                .putLong(LAST_TX, TrafficStats.getUidTxBytes(Process.myUid()))
                .putLong(SESSION_STARTED_AT, p.getLong(SESSION_STARTED_AT, System.currentTimeMillis())).apply();
        }
    }
    public static synchronized void stopSession(Context c) {
        sample(c);
        SharedPreferences p = prefs(c);
        String id = p.getString(SESSION_ID, "");
        long started = p.getLong(SESSION_STARTED_AT, 0L);
        if (id != null && !id.isEmpty() && started > 0L) {
            String safe = Integer.toHexString(id.hashCode());
            String key = "match_duration_" + safe + "_" + dayKey(started);
            long duration = Math.max(0L, System.currentTimeMillis() - started);
            p.edit().putLong(key, p.getLong(key, 0L) + duration).apply();
        }
        p.edit().remove(SESSION_ID).remove(SESSION_TITLE).remove(SESSION_STARTED_AT).apply();
    }
    public static synchronized void sample(Context c) {
        if (c == null) return;
        SharedPreferences p = prefs(c);
        long rx = TrafficStats.getUidRxBytes(Process.myUid());
        long tx = TrafficStats.getUidTxBytes(Process.myUid());
        if (rx < 0 || tx < 0) return;
        long oldRx = p.getLong(LAST_RX, -1L), oldTx = p.getLong(LAST_TX, -1L);
        p.edit().putLong(LAST_RX, rx).putLong(LAST_TX, tx).apply();
        if (oldRx < 0 || oldTx < 0 || rx < oldRx || tx < oldTx) return;
        long delta = Math.max(0, rx - oldRx) + Math.max(0, tx - oldTx);
        if (delta == 0) return;
        String network = transport(c);
        if ("unknown".equals(network)) return;
        String day = dayKey(System.currentTimeMillis());
        String key = "day_" + day + "_" + network;
        p.edit().putLong(key, p.getLong(key, 0L) + delta).apply();
        String matchId = p.getString(SESSION_ID, "");
        if (matchId != null && !matchId.isEmpty()) {
            String safe = Integer.toHexString(matchId.hashCode());
            String mk = "match_" + safe + "_" + day + "_" + network;
            p.edit().putLong(mk, p.getLong(mk, 0L) + delta)
                .putString("match_meta_" + safe, matchId + "\n" + p.getString(SESSION_TITLE, "Streaming session") + "\n" + day)
                .apply();
        }
    }
    public static synchronized long total(Context c, int days, String network) {
        SharedPreferences p = prefs(c);
        long sum = 0;
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("Africa/Kampala"), Locale.US);
        int count = 0;
        while (true) {
            String day = dayKey(cal.getTimeInMillis());
            if ("all".equals(network)) sum += p.getLong("day_" + day + "_wifi", 0L) + p.getLong("day_" + day + "_mobile", 0L);
            else sum += p.getLong("day_" + day + "_" + network, 0L);
            count++;
            if (days < 0) { if (cal.get(Calendar.DAY_OF_MONTH) == 1) break; }
            else if (count >= Math.max(1, days)) break;
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        return sum;
    }
    public static synchronized JSONArray dailyBreakdown(Context c, int days) {
        SharedPreferences p = prefs(c);
        JSONArray rows = new JSONArray();
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("Africa/Kampala"), Locale.US);
        int count = 0;
        while (true) {
            String day = dayKey(cal.getTimeInMillis());
            JSONObject row = new JSONObject();
            try {
                long wifi = p.getLong("day_" + day + "_wifi", 0L);
                long mobile = p.getLong("day_" + day + "_mobile", 0L);
                row.put("date", day); row.put("wifi", wifi); row.put("mobile", mobile); row.put("total", wifi + mobile);
                rows.put(row);
            } catch (Exception ignored) {}
            count++;
            if (days < 0) { if (cal.get(Calendar.DAY_OF_MONTH) == 1) break; }
            else if (count >= Math.max(1, days)) break;
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        return rows;
    }

    public static synchronized JSONArray matches(Context c, int days) {
        SharedPreferences p = prefs(c);
        JSONArray result = new JSONArray();
        try {
            Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("Africa/Kampala"), Locale.US);
            java.util.HashMap<String, JSONObject> map = new java.util.HashMap<>();
            int count = 0;
            while (true) {
                String day = dayKey(cal.getTimeInMillis());
                for (String key : p.getAll().keySet()) {
                    if (!key.startsWith("match_") || !key.contains("_" + day + "_")) continue;
                    String[] bits = key.split("_");
                    if (bits.length < 4) continue;
                    String idHash = bits[1], network = bits[3];
                    JSONObject item = map.get(idHash);
                    if (item == null) {
                        String[] meta = p.getString("match_meta_" + idHash, "unknown\nStreaming session\n" + day).split("\n", 3);
                        item = new JSONObject();
                        item.put("id", meta[0]); item.put("title", meta.length > 1 ? meta[1] : "Streaming session");
                        item.put("date", meta.length > 2 ? meta[2] : day); item.put("bytes", 0L);
                        item.put("wifi", 0L); item.put("mobile", 0L); item.put("durationMs", 0L); map.put(idHash, item);
                    }
                    long value = p.getLong(key, 0L);
                    item.put("bytes", item.optLong("bytes") + value);
                    item.put(network, item.optLong(network) + value);
                }
                for (java.util.Map.Entry<String, JSONObject> entry : map.entrySet()) {
                    String durationKey = "match_duration_" + entry.getKey() + "_" + day;
                    JSONObject item = entry.getValue();
                    item.put("durationMs", item.optLong("durationMs") + p.getLong(durationKey, 0L));
                }
                count++;
                if (days < 0) { if (cal.get(Calendar.DAY_OF_MONTH) == 1) break; }
                else if (count >= Math.max(1, days)) break;
                cal.add(Calendar.DAY_OF_YEAR, -1);
            }
            for (JSONObject item : map.values()) result.put(item);
        } catch (Exception ignored) {}
        return result;
    }
}
