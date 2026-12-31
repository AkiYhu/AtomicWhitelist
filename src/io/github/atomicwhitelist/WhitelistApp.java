package io.github.atomicwhitelist;

import android.app.Application;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/**
 * Module app Application. It binds to the libxposed framework service and
 * mirrors the config into framework remote preferences, which are readable
 * (and pushed live) inside the hooked target process.
 */
public class WhitelistApp extends Application implements XposedServiceHelper.OnServiceListener {
    private static final String TAG = "AtomicWhitelist";

    private static volatile XposedService sService;
    private static final Set<Runnable> sListeners = new CopyOnWriteArraySet<>();

    public static boolean isServiceBound() {
        return sService != null;
    }

    public static void addServiceListener(Runnable listener) {
        if (listener != null) sListeners.add(listener);
    }

    public static void removeServiceListener(Runnable listener) {
        if (listener != null) sListeners.remove(listener);
    }

    private static void notifyListeners() {
        for (Runnable listener : sListeners) {
            try {
                listener.run();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Pushes the config JSON to framework remote preferences if connected. */
    public static boolean pushRemote(String json) {
        XposedService service = sService;
        if (service == null || json == null) return false;
        try {
            SharedPreferences prefs = service.getRemotePreferences(ConfigStore.REMOTE_GROUP);
            return prefs.edit().putString(ConfigStore.REMOTE_KEY, json).commit();
        } catch (Throwable t) {
            Log.w(TAG, "push remote prefs failed", t);
            return false;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        XposedServiceHelper.registerListener(this);
    }

    @Override
    public void onServiceBind(XposedService service) {
        sService = service;
        // Sync the current local config as soon as the framework service is ready.
        try {
            pushRemote(ConfigStore.loadLocal(this).toJson());
        } catch (Throwable t) {
            Log.w(TAG, "initial remote sync failed", t);
        }
        notifyListeners();
    }

    @Override
    public void onServiceDied(XposedService service) {
        if (sService == service) sService = null;
        notifyListeners();
    }
}
