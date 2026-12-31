package io.github.akiyhu.atomicwhitelist;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.HookBuilder;
import io.github.libxposed.api.XposedInterface.HookHandle;
import io.github.libxposed.api.XposedInterface.Hooker;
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
 *
 * Code hot reload (libxposed API 102): onHotReloaded() receives the hook handles
 * of the previous generation. Each handle is atomically updated with
 * replaceHook() when its executable is still hooked; obsolete handles are
 * unhooked. Hooks are installed independently per target class so a symbol
 * mismatch on another host version only disables the affected hooks instead of
 * failing the whole module.
 */
public final class XposedEntry extends XposedModule {
    private static final String TAG = "AtomicWhitelist";
    private static final String TARGET_PACKAGE = "com.vivo.musicwidgetmix";

    private static final String CLASS_APP_UTILS = "com.vivo.musicwidgetmix.utils.d";
    private static final String CLASS_MUSIC_LIST_UTILS =
            "com.vivo.musicwidgetmix.utils.MusicListUtils";
    private static final String CLASS_WHITELIST_MANAGER = "t3.v";
    private static final String CLASS_ISLAND_MANAGER = "t3.a";

    private static volatile Context sAppContext;

    // Primary config channel: framework remote preferences (pushed live by
    // the module app). Provider in ConfigStore is only a fallback.
    private volatile SharedPreferences mRemotePrefs;
    private volatile Config mRemoteConfig;
    private volatile String mRemoteJson;

    private volatile Class<?> mListUtilsClass;
    private volatile Method mIsBlackListMethod;
    private final List<HookHandle> mHookHandles = new ArrayList<>();
    private final List<String> mFailedHooks = new ArrayList<>();
    private int mHookCount;
    private String mProcessName = "unknown";

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        mProcessName = param.getProcessName();
        if (param.isSystemServer()) {
            log(Log.WARN, TAG, "module loaded in system_server; this module only targets "
                    + TARGET_PACKAGE);
            return;
        }
        log(Log.INFO, TAG, "module loaded in " + mProcessName
                + ", framework=" + getFrameworkName() + " " + getFrameworkVersion()
                + ", api=" + getApiVersion());
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!TARGET_PACKAGE.equals(param.getPackageName())) return;
        attachRemotePrefs();
        installHooks(param.getClassLoader(), null);
        logSummary("initial install");
    }

    // ---------------------------------------------------------------------
    // API 102 code hot reload
    // ---------------------------------------------------------------------

    @Override
    public boolean onHotReloading(XposedModuleInterface.HotReloadingParam param) {
        // No non-neutral state has to survive reload: config is re-read from
        // remote preferences and all hooks are rebuilt from old HookHandles.
        log(Log.INFO, TAG, "onHotReloading: accepting code hot reload in " + mProcessName
                + " (hooks=" + mHookCount + ")");
        return true;
    }

    @Override
    public void onHotReloaded(XposedModuleInterface.HotReloadedParam param) {
        mProcessName = param.getProcessName();
        List<HookHandle> oldHandles = param.getOldHookHandles();
        log(Log.INFO, TAG, "onHotReloaded: replacing " + oldHandles.size()
                + " old hooks in " + mProcessName);

        attachRemotePrefs();
        captureApplicationContext();
        ClassLoader hostClassLoader = findHostClassLoader(oldHandles);
        installHooks(hostClassLoader, oldHandles);
        logSummary("hot reload");
    }

    private void attachRemotePrefs() {
        try {
            mRemotePrefs = getRemotePreferences(ConfigStore.REMOTE_GROUP);
            log(Log.INFO, TAG, "remote preferences channel ready");
        } catch (Throwable t) {
            mRemotePrefs = null;
            log(Log.WARN, TAG, "remote preferences unavailable, using provider fallback", t);
        }
    }

    private static void captureApplicationContext() {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Object app = activityThread.getDeclaredMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                Context ctx = (Context) app;
                Context appCtx = ctx.getApplicationContext();
                sAppContext = appCtx != null ? appCtx : ctx;
            }
        } catch (Throwable ignored) {
            // Hooks with Context arguments will capture it lazily.
        }
    }

    private static ClassLoader findHostClassLoader(List<HookHandle> oldHandles) {
        if (oldHandles != null) {
            for (HookHandle handle : oldHandles) {
                try {
                    Class<?> declaring = handle.getExecutable().getDeclaringClass();
                    if (declaring != null && declaring.getClassLoader() != null) {
                        return declaring.getClassLoader();
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        ClassLoader contextLoader = null;
        try {
            contextLoader = Thread.currentThread().getContextClassLoader();
        } catch (Throwable ignored) {
        }
        if (contextLoader != null) return contextLoader;
        try {
            return ClassLoader.getSystemClassLoader();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Holds previous-generation HookHandles. A matching handle is reused via
     * replaceHook() so the Hooker is swapped atomically; anything left over is
     * unhooked after the new generation has been installed.
     */
    private static final class OldHookPool {
        private final List<HookHandle> pending;

        OldHookPool(List<HookHandle> handles) {
            pending = new ArrayList<>(handles);
        }

        HookHandle take(String id, Method method) {
            int fallbackIndex = -1;
            for (int i = 0; i < pending.size(); i++) {
                HookHandle handle = pending.get(i);
                try {
                    if (!method.equals(handle.getExecutable())) continue;
                    String oldId = handle.getId();
                    if (id.equals(oldId)) {
                        pending.remove(i);
                        return handle;
                    }
                    if (fallbackIndex < 0) fallbackIndex = i;
                } catch (Throwable ignored) {
                }
            }
            if (fallbackIndex >= 0) return pending.remove(fallbackIndex);
            return null;
        }

        void unhookRemaining() {
            for (HookHandle handle : pending) {
                try {
                    handle.unhook();
                } catch (Throwable ignored) {
                }
            }
            pending.clear();
        }
    }

    // ---------------------------------------------------------------------
    // Hook installation
    // ---------------------------------------------------------------------

    private void installHooks(ClassLoader cl, List<HookHandle> oldHandles) {
        mHookCount = 0;
        mFailedHooks.clear();
        mHookHandles.clear();
        mListUtilsClass = null;
        mIsBlackListMethod = null;

        OldHookPool oldPool = oldHandles == null ? null : new OldHookPool(oldHandles);

        Class<?> appUtils = loadClass(cl, CLASS_APP_UTILS);
        Class<?> listUtils = loadClass(cl, CLASS_MUSIC_LIST_UTILS);
        Class<?> whitelistManager = loadClass(cl, CLASS_WHITELIST_MANAGER);
        Class<?> islandManager = loadClass(cl, CLASS_ISLAND_MANAGER);
        mListUtilsClass = listUtils;
        if (appUtils != null) {
            try {
                mIsBlackListMethod = appUtils.getDeclaredMethod("O", Context.class, String.class);
            } catch (Throwable ignored) {
                // Optional helper used only by global allow-all mode.
            }
            installAppUtilsHooks(appUtils, oldPool);
        }
        if (listUtils != null) installMusicListHooks(oldPool);
        if (whitelistManager != null) installWhitelistManagerHooks(whitelistManager, oldPool);
        if (islandManager != null) installIslandContextHook(islandManager, oldPool);

        if (oldPool != null) oldPool.unhookRemaining();
    }

    private static Class<?> loadClass(ClassLoader cl, String name) {
        if (cl == null) {
            Log.w(TAG, "no host classloader available for " + name);
            return null;
        }
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable t) {
            Log.w(TAG, "target class not found (unsupported host version?): " + name);
            return null;
        }
    }

    private void logSummary(String reason) {
        int failed = mFailedHooks.size();
        int level = failed == 0 ? Log.INFO : Log.WARN;
        log(level, TAG, reason + ": hooks=" + mHookCount + ", failed=" + failed
                + (failed > 0 ? " " + mFailedHooks : "")
                + " in " + mProcessName);
    }

    private void installAppUtilsHooks(Class<?> cls, OldHookPool pool) {
        hookBoolean(cls, "AppUtils.P", "P", (cfg, ctx, pkg, base) -> {
            if (isGlobalAllowed(cfg, ctx, pkg)) return true;
            if (cfg.isExcluded(pkg)) return false;
            boolean custom = cfg.isAdded(pkg) && cfg.addToMain;
            return cfg.replaceOfficial ? custom : (base || custom);
        }, pool);
        hookBoolean(cls, "AppUtils.Q", "Q", (cfg, ctx, pkg, base) -> {
            if (isGlobalAllowed(cfg, ctx, pkg)) return true;
            if (cfg.isExcluded(pkg)) return false;
            boolean custom = cfg.isAdded(pkg) && cfg.addToMain;
            return cfg.replaceOfficial ? custom : (base || custom);
        }, pool);
        hookBoolean(cls, "AppUtils.M", "M", (cfg, ctx, pkg, base) -> {
            if (isGlobalAllowed(cfg, ctx, pkg)) return true;
            if (cfg.isExcluded(pkg)) return false;
            boolean custom = cfg.isAdded(pkg) && cfg.addToCooperate;
            return cfg.replaceOfficial ? custom : (base || custom);
        }, pool);
        hookBoolean(cls, "AppUtils.S", "S", (cfg, ctx, pkg, base) -> {
            if (isGlobalAllowed(cfg, ctx, pkg)) return true;
            if (cfg.isExcluded(pkg)) return false;
            boolean custom = cfg.isAdded(pkg) && cfg.addToLock;
            return cfg.replaceOfficial ? custom : (base || custom);
        }, pool);
        hookBoolean(cls, "AppUtils.d", "d", (cfg, ctx, pkg, base) -> {
            if (isGlobalAllowed(cfg, ctx, pkg)) return true;
            if (cfg.isExcluded(pkg)) return false;
            boolean custom = cfg.isAdded(pkg) && isInstalled(ctx, pkg)
                    && (cfg.addToMain || cfg.addToCooperate || cfg.addToLock);
            return cfg.replaceOfficial ? custom : (base || custom);
        }, pool);

        hookListWithContext(cls, "AppUtils.p", "p", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToCooperate, false), pool);
        hookListWithContext(cls, "AppUtils.o", "o", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToCooperate, false), pool);
        hookListWithContext(cls, "AppUtils.u", "u", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToCooperate, true), pool);
        hookListWithContext(cls, "AppUtils.t", "t", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToCooperate, true), pool);

        hookListWithContext(cls, "AppUtils.A", "A", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToLock, false), pool);
        hookListWithContext(cls, "AppUtils.z", "z", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToLock, false), pool);
        hookListWithContext(cls, "AppUtils.C", "C", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToLock, true), pool);
        hookListWithContext(cls, "AppUtils.I", "I", (base, cfg, ctx) ->
                extendList(base, cfg, ctx, cfg.addToCooperate, true), pool);
    }

    private void installMusicListHooks(OldHookPool pool) {
        if (mListUtilsClass == null) return;

        // Official remove_music_list. Returning empty disables it.
        Method removeList = findMethod(mListUtilsClass, "MusicListUtils.g", "g");
        if (removeList != null) {
            registerHook("MusicListUtils.g", removeList, chain -> {
                Object base = chain.proceed();
                Config cfg = config(null);
                if (!cfg.enabled) return base;
                if (cfg.ignoreRemoveList) return new ArrayList<String>();
                return base;
            }, pool);
        }

        hookListWithContext(mListUtilsClass, "MusicListUtils.e", "e",
                this::adjustFavorites, pool);
        hookListWithContext(mListUtilsClass, "MusicListUtils.h", "h",
                this::adjustOther, pool);
        hookListWithContext(mListUtilsClass, "MusicListUtils.f", "f", (base, cfg, ctx) -> {
            ArrayList<String> out = new ArrayList<>();
            if (cfg.replaceOfficial) return out;
            for (String pkg : base) {
                if (!cfg.isExcluded(pkg)) addUnique(out, pkg);
            }
            return out;
        }, pool);
    }

    private void installWhitelistManagerHooks(Class<?> cls, OldHookPool pool) {
        // Fallback lists inside WhitelistManager (no Context arguments).
        hookListWithoutContext(cls, "WhitelistManager.d", "d", (base, cfg) -> {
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
            return wrapGlobalList(out, cfg);
        }, pool);
        hookListWithoutContext(cls, "WhitelistManager.b", "b", (base, cfg) -> {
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
            return wrapGlobalList(out, cfg);
        }, pool);
        hookListWithoutContext(cls, "WhitelistManager.c", "c", (base, cfg) -> {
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
            return wrapGlobalList(out, cfg);
        }, pool);
    }

    private List<String> wrapGlobalList(ArrayList<String> out, Config cfg) {
        return cfg.allowAllPlayers ? new AllowAllList(out, cfg) : out;
    }

    /**
     * Membership list used by global allow-all mode. Iteration/size stay small
     * (safe for UI and copy operations), while contains() accepts any package
     * permitted by isGlobalAllowed().
     */
    private final class AllowAllList extends ArrayList<String> {
        private final Config cfg;

        AllowAllList(List<String> source, Config cfg) {
            super(source);
            this.cfg = cfg;
        }

        @Override
        public boolean contains(Object element) {
            if (super.contains(element)) return true;
            return element instanceof String
                    && isGlobalAllowed(cfg, sAppContext, (String) element);
        }
    }

    /**
     * Global allow-all mode: every package except system core, host/module,
     * user-excluded packages and the host's native process blacklist is allowed.
     */
    private boolean isGlobalAllowed(Config cfg, Context ctx, String rawPkg) {
        if (!cfg.allowAllPlayers || rawPkg == null || rawPkg.isEmpty()) return false;
        String pkg = rawPkg;
        int colon = pkg.indexOf(':');
        if (colon > 0) pkg = pkg.substring(0, colon);

        if (cfg.isExcluded(rawPkg) || cfg.isExcluded(pkg)) return false;
        if ("android".equals(pkg)
                || "com.android.systemui".equals(pkg)
                || TARGET_PACKAGE.equals(pkg)
                || "io.github.akiyhu.atomicwhitelist".equals(pkg)) {
            return false;
        }
        if (isNativeBlacklisted(ctx, rawPkg)) return false;
        return true;
    }

    private boolean isNativeBlacklisted(Context ctx, String rawPkg) {
        Method method = mIsBlackListMethod;
        if (method == null || ctx == null || rawPkg == null) return false;
        try {
            return Boolean.TRUE.equals(method.invoke(null, ctx, rawPkg));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void installIslandContextHook(Class<?> cls, OldHookPool pool) {
        // t3.a.r(Context) is the island manager initializer. Capturing the
        // context here lets context-less hooks (WhitelistManager.c) read config.
        Method init = findMethod(cls, "IslandManager.r", "r", Context.class);
        if (init == null) return;
        registerHook("IslandManager.r", init, chain -> {
            captureContext(chain.getArg(0));
            return chain.proceed();
        }, pool);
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

    private void hookBoolean(Class<?> cls, String id, String name, BoolAdjuster adjuster,
                             OldHookPool pool) {
        Method method = findMethod(cls, id, name, Context.class, String.class);
        if (method == null) return;
        Hooker hooker = chain -> {
            Context ctx = captureContext(chain.getArg(0));
            Object baseObj = chain.proceed();
            String pkg = (String) chain.getArg(1);
            Config cfg = config(ctx);
            if (!cfg.enabled) return baseObj;
            return adjuster.adjust(cfg, ctx, pkg, Boolean.TRUE.equals(baseObj));
        };
        registerHook(id, method, hooker, pool);
    }

    private void hookListWithContext(Class<?> cls, String id, String name,
                                     ContextListAdjuster adjuster, OldHookPool pool) {
        Method method = findMethod(cls, id, name, Context.class);
        if (method == null) return;
        Hooker hooker = chain -> {
            // Capture before proceed(): nested calls may need the context.
            Context ctx = captureContext(chain.getArg(0));
            Object baseObj = chain.proceed();
            Config cfg = config(ctx);
            if (!cfg.enabled) return baseObj;
            return adjuster.adjust(asStringList(baseObj), cfg, ctx);
        };
        registerHook(id, method, hooker, pool);
    }

    private void hookListWithoutContext(Class<?> cls, String id, String name,
                                        NoContextListAdjuster adjuster, OldHookPool pool) {
        Method method = findMethod(cls, id, name);
        if (method == null) return;
        Hooker hooker = chain -> {
            Object baseObj = chain.proceed();
            Config cfg = config(null);
            if (!cfg.enabled) return baseObj;
            return adjuster.adjust(asStringList(baseObj), cfg);
        };
        registerHook(id, method, hooker, pool);
    }

    private void registerHook(String id, Method method, Hooker hooker, OldHookPool pool) {
        try {
            if (pool != null && getApiVersion() >= XposedInterface.API_102) {
                HookHandle previous = pool.take(id, method);
                if (previous != null) {
                    try {
                        previous.replaceHook(hooker);
                        mHookHandles.add(previous);
                        mHookCount++;
                        return;
                    } catch (Throwable t) {
                        log(Log.WARN, TAG, "replaceHook failed for " + id
                                + ", installing fresh hook", t);
                        try {
                            previous.unhook();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            HookBuilder builder = hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE);
            if (getApiVersion() >= XposedInterface.API_102) {
                builder.setId(id);
            }
            HookHandle handle = builder.intercept(hooker);
            mHookHandles.add(handle);
            mHookCount++;
        } catch (Throwable t) {
            mFailedHooks.add(id);
            log(Log.ERROR, TAG, "unable to hook " + id + " -> " + method, t);
        }
    }

    private Method findMethod(Class<?> cls, String id, String name, Class<?>... params) {
        try {
            return cls.getDeclaredMethod(name, params);
        } catch (Throwable t) {
            mFailedHooks.add(id);
            log(Log.WARN, TAG, "method not found (host version mismatch?): "
                    + cls.getName() + "#" + name);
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
