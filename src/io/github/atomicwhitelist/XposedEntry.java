package io.github.atomicwhitelist;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * libxposed entry point for 原子随身听 (com.vivo.musicwidgetmix) 5.2.0.6.
 *
 * Reverse-engineered whitelist gates (obfuscated names from classes.dex):
 *
 *   com.vivo.musicwidgetmix.utils.d
 *     P(Context,String)Z  main/resident whitelist membership
 *     Q(Context,String)Z  resident/keep-alive whitelist membership
 *     M(Context,String)Z  cooperate/partner whitelist membership
 *     S(Context,String)Z  lock-screen whitelist membership
 *     d(Context,String)Z  per-package version/support check used to filter lists
 *     p/o(Context)List    cooperate list (p: base, o: minus remove list)
 *     u/t(Context)List    installed cooperate list (u: base, t: minus remove list)
 *     A/z(Context)List    lock-screen list (A: base, z: minus remove list)
 *     C(Context)List      installed lock-screen support list
 *     I(Context)List      installed cooperate support list
 *
 *   com.vivo.musicwidgetmix.utils.MusicListUtils
 *     g()List             official remove_music_list
 *     e(Context)List      selected/favorite apps in the widget editor
 *     h(Context)List      "other" apps in the widget editor
 *     f(Context)List      recommended apps ("more") in the widget editor
 *
 *   t3.v (WhitelistManager)
 *     d()List             hard-coded fallback main whitelist
 *     b()List             hard-coded fallback cooperate whitelist
 *     c()List             hard-coded island notification whitelist
 */
public final class XposedEntry extends XposedModule {
    private static final String TAG = "AtomicWhitelist";
    private static final String TARGET_PACKAGE = "com.vivo.musicwidgetmix";

    private static volatile Context sAppContext;

    private Class<?> mListUtilsClass;
    private int mHookCount;
    private String mProcessName = "unknown";

    // Primary config channel: framework remote preferences (pushed live by
    // the module app). Provider in ConfigStore is only a fallback.
    private volatile SharedPreferences mRemotePrefs;
    private volatile Config mRemoteConfig;
    private volatile String mRemoteJson;

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        mProcessName = param.getProcessName();
        log(Log.INFO, TAG, "module loaded in " + mProcessName
                + ", framework=" + getFrameworkName()
                + ", api=" + getApiVersion());
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!TARGET_PACKAGE.equals(param.getPackageName())) return;
        final ClassLoader cl = param.getClassLoader();
        try {
            mRemotePrefs = getRemotePreferences(ConfigStore.REMOTE_GROUP);
            log(Log.INFO, TAG, "remote preferences channel ready");
        } catch (Throwable t) {
            mRemotePrefs = null;
            log(Log.WARN, TAG, "remote preferences unavailable, using provider fallback", t);
        }
        try {
            Class<?> appUtils = Class.forName("com.vivo.musicwidgetmix.utils.d", false, cl);
            mListUtilsClass = Class.forName("com.vivo.musicwidgetmix.utils.MusicListUtils", false, cl);
            Class<?> whitelistManager = Class.forName("t3.v", false, cl);
            Class<?> islandManager = Class.forName("t3.a", false, cl);

            installAppUtilsHooks(appUtils);
            installMusicListHooks();
            installWhitelistManagerHooks(whitelistManager);
            installIslandContextHook(islandManager);

            log(Log.INFO, TAG, "installed " + mHookCount + " hooks in " + mProcessName);
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "failed to install hooks", t);
        }
    }

    // ---------------------------------------------------------------------
    // Hook installation
    // ---------------------------------------------------------------------

    private void installAppUtilsHooks(Class<?> cls) {
        hookBoolean(cls, "P", (cfg, ctx, pkg, base) -> {
            if (cfg.isExcluded(pkg)) return false;
            boolean custom = cfg.isAdded(pkg) && cfg.addToMain;
            return cfg.replaceOfficial ? custom : (base || custom);
        });
        hookBoolean(cls, "Q", (cfg, ctx, pkg, base) -> {
            if (cfg.isExcluded(pkg)) return false;
            boolean custom = cfg.isAdded(pkg) && cfg.addToMain;
            return cfg.replaceOfficial ? custom : (base || custom);
        });
        hookBoolean(cls, "M", (cfg, ctx, pkg, base) -> {
            if (cfg.isExcluded(pkg)) return false;
            boolean custom = cfg.isAdded(pkg) && cfg.addToCooperate;
            return cfg.replaceOfficial ? custom : (base || custom);
        });
        hookBoolean(cls, "S", (cfg, ctx, pkg, base) -> {
            if (cfg.isExcluded(pkg)) return false;
            boolean custom = cfg.isAdded(pkg) && cfg.addToLock;
            return cfg.replaceOfficial ? custom : (base || custom);
        });
        hookBoolean(cls, "d", (cfg, ctx, pkg, base) -> {
            if (cfg.isExcluded(pkg)) return false;
            boolean custom = cfg.isAdded(pkg) && isInstalled(ctx, pkg)
                    && (cfg.addToMain || cfg.addToCooperate || cfg.addToLock);
            return cfg.replaceOfficial ? custom : (base || custom);
        });

        hookListWithContext(cls, "p", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToCooperate, false));
        hookListWithContext(cls, "o", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToCooperate, false));
        hookListWithContext(cls, "u", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToCooperate, true));
        hookListWithContext(cls, "t", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToCooperate, true));

        hookListWithContext(cls, "A", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToLock, false));
        hookListWithContext(cls, "z", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToLock, false));
        hookListWithContext(cls, "C", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToLock, true));
        hookListWithContext(cls, "I", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToCooperate, true));
    }

    private void installMusicListHooks() {
        if (mListUtilsClass == null) return;

        // Official remove_music_list. Returning empty disables it.
        Method removeList = findMethod(mListUtilsClass, "g");
        if (removeList != null) {
            intercept(removeList, chain -> {
                Object base = chain.proceed();
                Config cfg = config(null);
                if (!cfg.enabled) return base;
                if (cfg.ignoreRemoveList) return new ArrayList<String>();
                return base;
            });
        }

        hookListWithContext(mListUtilsClass, "e", this::adjustFavorites);
        hookListWithContext(mListUtilsClass, "h", this::adjustOther);
        hookListWithContext(mListUtilsClass, "f", (base, cfg, ctx) -> {
            ArrayList<String> out = new ArrayList<>();
            if (cfg.replaceOfficial) return out;
            for (String pkg : base) {
                if (!cfg.isExcluded(pkg)) addUnique(out, pkg);
            }
            return out;
        });
    }

    private void installWhitelistManagerHooks(Class<?> cls) {
        // Fallback lists inside WhitelistManager (no Context arguments).
        hookListWithoutContext(cls, "d", (base, cfg) -> {
            ArrayList<String> out = new ArrayList<>();
            if (!cfg.replaceOfficial) {
                for (String pkg : base) {
                    if (!cfg.isExcluded(pkg)) addUnique(out, pkg);
                }
            }
            if (cfg.addToMain) {
                for (String pkg : cfg.added) {
                    if (!cfg.isExcluded(pkg)) addUnique(out, pkg);
                }
            }
            return out;
        });
        hookListWithoutContext(cls, "b", (base, cfg) -> {
            ArrayList<String> out = new ArrayList<>();
            if (!cfg.replaceOfficial) {
                for (String pkg : base) {
                    if (!cfg.isExcluded(pkg)) addUnique(out, pkg);
                }
            }
            if (cfg.addToCooperate) {
                for (String pkg : cfg.added) {
                    if (!cfg.isExcluded(pkg)) addUnique(out, pkg);
                }
            }
            return out;
        });
        hookListWithoutContext(cls, "c", (base, cfg) -> {
            ArrayList<String> out = new ArrayList<>();
            if (!cfg.replaceOfficial) {
                for (String pkg : base) {
                    if (!cfg.isExcluded(pkg)) addUnique(out, pkg);
                }
            }
            if (cfg.addToIsland) {
                for (String pkg : cfg.added) {
                    if (!cfg.isExcluded(pkg)) addUnique(out, pkg);
                }
            }
            return out;
        });
    }

    private void installIslandContextHook(Class<?> cls) {
        // t3.a.r(Context) is the island manager initializer. Capturing the
        // context here lets context-less hooks (WhitelistManager.c) read config.
        Method init = findMethod(cls, "r", Context.class);
        if (init == null) return;
        intercept(init, chain -> {
            captureContext(chain.getArg(0));
            return chain.proceed();
        });
    }

    // ---------------------------------------------------------------------
    // List adjustment logic
    // ---------------------------------------------------------------------

    /**
     * Adds configured packages to a whitelist returned by a target method.
     * In replaceOfficial mode the official base list is discarded entirely.
     */
    private static List<String> extendList(List<String> base, Config cfg, Context ctx,
                                           boolean addFlag, boolean requireInstalled) {
        ArrayList<String> out = new ArrayList<>();
        if (!cfg.replaceOfficial) {
            for (String pkg : base) {
                if (pkg != null && !cfg.isExcluded(pkg)) addUnique(out, pkg);
            }
        }
        if (addFlag) {
            for (String pkg : cfg.added) {
                if (cfg.isExcluded(pkg)) continue;
                if (requireInstalled && !isInstalled(ctx, pkg)) continue;
                addUnique(out, pkg);
            }
        }
        return out;
    }

    /**
     * MusicListUtils.e: selected/favorite apps shown in the widget editor.
     */
    private List<String> adjustFavorites(List<String> base, Config cfg, Context ctx) {
        ArrayList<String> out = new ArrayList<>();
        List<String> rawSelected = rawDataList(ctx, "musicwidget_list_pkg_type_key");

        if (cfg.replaceOfficial) {
            if (!cfg.addToCooperate) return out;
            if (rawSelected.isEmpty()) {
                for (String pkg : cfg.added) {
                    if (!cfg.isExcluded(pkg) && isInstalled(ctx, pkg)) addUnique(out, pkg);
                }
            } else {
                for (String pkg : rawSelected) {
                    if (cfg.isAdded(pkg) && !cfg.isExcluded(pkg) && isInstalled(ctx, pkg)) {
                        addUnique(out, pkg);
                    }
                }
            }
            return out;
        }

        for (String pkg : base) {
            if (!cfg.isExcluded(pkg)) addUnique(out, pkg);
        }
        if (cfg.addToCooperate) {
            if (rawSelected.isEmpty()) {
                for (String pkg : cfg.added) {
                    if (!cfg.isExcluded(pkg) && isInstalled(ctx, pkg)) addUnique(out, pkg);
                }
            } else {
                for (String pkg : rawSelected) {
                    if (cfg.isAdded(pkg) && !cfg.isExcluded(pkg) && isInstalled(ctx, pkg)) {
                        addUnique(out, pkg);
                    }
                }
            }
        }
        return out;
    }

    /**
     * MusicListUtils.h: "other" apps (configured but not selected) shown in the
     * widget editor. A newly added package appears here as long as the target
     * already has a saved selection list and the package is not in it.
     */
    private List<String> adjustOther(List<String> base, Config cfg, Context ctx) {
        ArrayList<String> out = new ArrayList<>();
        List<String> rawSelected = rawDataList(ctx, "musicwidget_list_pkg_type_key");

        if (!cfg.replaceOfficial) {
            for (String pkg : base) {
                if (!cfg.isExcluded(pkg)) addUnique(out, pkg);
            }
        }

        if (cfg.addToCooperate) {
            if (!rawSelected.isEmpty()) {
                for (String pkg : cfg.added) {
                    if (cfg.isExcluded(pkg) || !isInstalled(ctx, pkg)) continue;
                    if (rawSelected.contains(pkg)) {
                        // It is already in the selected list, so it must not
                        // also be shown under "other".
                        out.remove(pkg);
                    } else {
                        addUnique(out, pkg);
                    }
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------------
    // Generic hook plumbing
    // ---------------------------------------------------------------------

    private interface BoolAdjuster {
        boolean adjust(Config cfg, Context ctx, String pkg, boolean base) throws Throwable;
    }

    private interface ContextListAdjuster {
        List<String> adjust(List<String> base, Config cfg, Context ctx) throws Throwable;
    }

    private interface NoContextListAdjuster {
        List<String> adjust(List<String> base, Config cfg) throws Throwable;
    }

    private void hookBoolean(Class<?> cls, String name, BoolAdjuster adjuster) {
        Method method = findMethod(cls, name, Context.class, String.class);
        if (method == null) return;
        intercept(method, chain -> {
            Context ctx = captureContext(chain.getArg(0));
            Object baseObj = chain.proceed();
            String pkg = (String) chain.getArg(1);
            Config cfg = config(ctx);
            if (!cfg.enabled) return baseObj;
            return adjuster.adjust(cfg, ctx, pkg, Boolean.TRUE.equals(baseObj));
        });
    }

    private void hookListWithContext(Class<?> cls, String name, ContextListAdjuster adjuster) {
        Method method = findMethod(cls, name, Context.class);
        if (method == null) return;
        intercept(method, chain -> {
            // Capture before proceed(): nested calls may need the context.
            Context ctx = captureContext(chain.getArg(0));
            Object baseObj = chain.proceed();
            Config cfg = config(ctx);
            if (!cfg.enabled) return baseObj;
            return adjuster.adjust(asStringList(baseObj), cfg, ctx);
        });
    }

    private void hookListWithoutContext(Class<?> cls, String name, NoContextListAdjuster adjuster) {
        Method method = findMethod(cls, name);
        if (method == null) return;
        intercept(method, chain -> {
            Object baseObj = chain.proceed();
            Config cfg = config(null);
            if (!cfg.enabled) return baseObj;
            return adjuster.adjust(asStringList(baseObj), cfg);
        });
    }

    private void intercept(Method method, XposedInterface.Hooker hooker) {
        try {
            hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(hooker);
            mHookCount++;
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "unable to hook " + method, t);
        }
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        try {
            return cls.getDeclaredMethod(name, params);
        } catch (Throwable t) {
            Log.e(TAG, "method not found: " + cls.getName() + "#" + name, t);
            return null;
        }
    }

    private static Context captureContext(Object arg) {
        if (arg instanceof Context) {
            Context ctx = (Context) arg;
            Context app = null;
            try {
                app = ctx.getApplicationContext();
            } catch (Throwable ignored) {
            }
            sAppContext = app != null ? app : ctx;
            return ctx;
        }
        return sAppContext;
    }

    private Config config(Context ctx) {
        SharedPreferences remote = mRemotePrefs;
        if (remote != null) {
            try {
                String json = remote.getString(ConfigStore.REMOTE_KEY, null);
                if (json != null) {
                    Config cached = mRemoteConfig;
                    if (cached != null && json.equals(mRemoteJson)) return cached;
                    Config parsed = Config.fromJson(json);
                    mRemoteJson = json;
                    mRemoteConfig = parsed;
                    return parsed;
                }
            } catch (Throwable ignored) {
                // Fall through to the ContentProvider fallback.
            }
        }
        Context c = ctx != null ? ctx : sAppContext;
        if (c == null) {
            // Do not poison ConfigStore's cache with a disabled config.
            return Config.disabled();
        }
        return ConfigStore.get(c);
    }

    @SuppressWarnings("unchecked")
    private static ArrayList<String> asStringList(Object obj) {
        ArrayList<String> out = new ArrayList<>();
        if (obj instanceof List) {
            for (Object item : (List<Object>) obj) {
                if (item instanceof String) out.add((String) item);
            }
        }
        return out;
    }

    private List<String> rawDataList(Context ctx, String key) {
        ArrayList<String> out = new ArrayList<>();
        if (ctx == null || mListUtilsClass == null) return out;
        try {
            Method method = mListUtilsClass.getDeclaredMethod("d", Context.class, String.class);
            return asStringList(method.invoke(null, ctx, key));
        } catch (Throwable t) {
            return out;
        }
    }

    private static boolean isInstalled(Context ctx, String pkg) {
        if (ctx == null || pkg == null) return false;
        try {
            ctx.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void addUnique(List<String> list, String pkg) {
        if (pkg != null && !pkg.isEmpty() && !list.contains(pkg)) list.add(pkg);
    }
}
