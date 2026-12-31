package io.github.akiyhu.atomicwhitelist;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;

/**
 * Config storage.
 *
 * Inside the module app, the config lives in its private SharedPreferences and
 * is exposed through {@link ConfigProvider}. Inside the hooked target process,
 * {@link #get(Context)} reads that provider with a very short in-memory cache.
 */
public final class ConfigStore {
    public static final String AUTHORITY = "io.github.akiyhu.atomicwhitelist.provider";
    public static final Uri CONFIG_URI = Uri.parse("content://" + AUTHORITY + "/config");
    public static final String REMOTE_GROUP = "config";
    public static final String REMOTE_KEY = "json";

    private static final String TAG = "AtomicWhitelist";
    private static final String PREFS = "config";
    private static final String KEY_JSON = "json";
    private static final long CACHE_TTL_MS = 500L;
    private static final Object LOCK = new Object();

    private static volatile Config sCached;
    private static volatile long sLastFetch;
    private static boolean sErrorLogged;

    private ConfigStore() {
    }

    /** Reads the local SharedPreferences (used by the settings app/provider). */
    public static Config loadLocal(Context context) {
        synchronized (LOCK) {
            Config cached = sCached;
            if (cached != null) {
                // The module app process only writes through saveLocal().
                return cached;
            }
            String json = null;
            try {
                SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                json = sp.getString(KEY_JSON, null);
            } catch (Throwable ignored) {
            }
            Config config = json == null ? Config.defaults() : Config.fromJson(json);
            sCached = config;
            return config;
        }
    }

    /** Persists the config locally and refreshes the in-process cache. */
    public static void saveLocal(Context context, Config config) {
        config.normalize();
        String json = config.toJson();
        synchronized (LOCK) {
            sCached = config;
            sLastFetch = SystemClock.elapsedRealtime();
            try {
                SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                sp.edit().putString(KEY_JSON, json).apply();
            } catch (Throwable t) {
                Log.w(TAG, "save config failed", t);
            }
        }
        // Primary sync channel: framework remote preferences. If the service is
        // not bound yet, onServiceBind() will push the latest local config later.
        WhitelistApp.pushRemote(json);
    }

    /**
     * Returns the current config in any process. If the provider cannot be read
     * the module is disabled (fail-open: the target app keeps its stock logic).
     */
    public static Config get(Context context) {
        long now = SystemClock.elapsedRealtime();
        Config cached = sCached;
        if (cached != null && now - sLastFetch < CACHE_TTL_MS) {
            return cached;
        }
        synchronized (LOCK) {
            now = SystemClock.elapsedRealtime();
            if (sCached != null && now - sLastFetch < CACHE_TTL_MS) {
                return sCached;
            }
            Config fetched = null;
            if (context != null) {
                Cursor cursor = null;
                try {
                    ContentResolver resolver = context.getContentResolver();
                    cursor = resolver.query(CONFIG_URI, new String[]{"config"}, null, null, null);
                    if (cursor != null && cursor.moveToFirst()) {
                        int index = cursor.getColumnIndex("config");
                        if (index >= 0) {
                            String json = cursor.getString(index);
                            if (json != null) fetched = Config.fromJson(json);
                        }
                    }
                    sErrorLogged = false;
                } catch (Throwable t) {
                    if (!sErrorLogged) {
                        sErrorLogged = true;
                        Log.w(TAG, "unable to read module config; hooks are pass-through", t);
                    }
                } finally {
                    if (cursor != null) {
                        try {
                            cursor.close();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            sCached = fetched != null ? fetched : Config.disabled();
            sLastFetch = now;
            return sCached;
        }
    }
}
