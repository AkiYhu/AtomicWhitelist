package io.github.akiyhu.atomicwhitelist;

import android.content.Context;
import android.util.Log;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindClass;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.ClassMatcher;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.ClassData;
import org.luckypray.dexkit.result.ClassDataList;
import org.luckypray.dexkit.result.MethodData;
import org.luckypray.dexkit.result.MethodDataList;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Resolves the obfuscated whitelist classes and methods of 原子随身听 at
 * runtime with DexKit, using stable strings / call relations instead of
 * hard-coded V5 class and method names.
 */
final class TargetResolver {
    private static final String TAG = "AtomicWhitelist";
    private static final String TARGET_PACKAGE = "com.vivo.musicwidgetmix";

    private static final String CTRL_LIST_UTILS = "lock supportList:";
    private static final String CTRL_LOCK_LIST_KEY = "lock_music_app_white_list";
    private static final String CTRL_RESIDENT_LIST_KEY = "resident_music_app_white_list";
    private static final String CTRL_INSTALLED_LIST_LOG =
            "getInstalledAndSupportPackages installList = ";
    private static final String CTRL_DATA_LIST_ERROR = "getDataList error : ";
    private static final String CTRL_REMOVE_LIST_FILE =
            "/data/bbkcore/NanoMusicPlayer_remove_app_lists_2.0.xml";
    private static final String CTRL_GET_STRING_ARRAY =
            "Landroid/content/res/Resources;->getStringArray(I)[Ljava/lang/String;";

    private TargetResolver() {
    }

    static final class Targets {
        Class<?> appUtils;
        Method mainWhitelist;             // P(Context,String)Z
        Method residentWhitelist;         // Q(Context,String)Z
        Method cooperateWhitelist;        // M(Context,String)Z
        Method lockWhitelist;             // S(Context,String)Z
        Method versionSupport;            // d(Context,String)Z
        Method blacklist;                 // O(Context,String)Z

        Method cooperateBaseList;         // p(Context)List
        Method cooperateList;             // o(Context)List
        Method installedCooperateBase;    // u(Context)List
        Method installedCooperateList;    // t(Context)List
        Method lockBaseList;              // A(Context)List
        Method lockList;                  // z(Context)List
        Method installedLockList;         // C(Context)ArrayList
        Method installedCooperateSupport; // I(Context)List

        Class<?> musicListUtils;
        Method removeMusicList;           // g()List
        Method favoritesList;             // e(Context)List
        Method otherList;                 // h(Context)List
        Method moreList;                  // f(Context)List
        Method rawDataList;               // d(Context,String)List

        Class<?> whitelistManager;
        Method fallbackMain;              // d()List
        Method fallbackCooperate;         // b()List
        Method fallbackIsland;            // c()List

        Class<?> islandManager;
        Method islandInit;                // r(Context)V

        int dexKitCount;
        int dexKitMethodCount;
        boolean dexKitUsed;
        boolean legacyFallbackUsed;
    }

    private static boolean sNativeLoaded;
    private static Throwable sNativeLoadError;

    static Targets resolve(ClassLoader cl) {
        Targets targets = new Targets();
        long started = System.nanoTime();
        try {
            ensureNativeLoaded();
            try (DexKitBridge bridge = DexKitBridge.create(cl, false)) {
                resolveWithDexKit(bridge, cl, targets);
            }
            targets.dexKitUsed = true;
        } catch (Throwable t) {
            Log.w(TAG, "DexKit target resolution failed, trying legacy symbols", t);
        }
        int beforeFallback = countResolvedMethods(targets);
        if (targets.dexKitUsed) {
            targets.dexKitMethodCount = beforeFallback;
            targets.dexKitCount = countResolved(targets);
        }
        if (beforeFallback < 23) {
            fillLegacyFallback(cl, targets);
            targets.legacyFallbackUsed = countResolvedMethods(targets) > beforeFallback;
        }
        long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
        Log.i(TAG, "target resolution: dexkit=" + targets.dexKitUsed
                + ", dexkitResolved=" + targets.dexKitCount + "/27"
                + ", final=" + countResolved(targets) + "/27"
                + ", methods=" + countResolvedMethods(targets) + "/23"
                + ", legacyFallback=" + targets.legacyFallbackUsed
                + ", elapsed=" + elapsedMs + "ms");
        logTargets(targets);
        return targets;
    }

    private static synchronized void ensureNativeLoaded() {
        if (sNativeLoaded) return;
        if (sNativeLoadError != null) throw new IllegalStateException(sNativeLoadError);
        try {
            System.loadLibrary("dexkit");
            sNativeLoaded = true;
        } catch (Throwable t) {
            sNativeLoadError = t;
            throw t;
        }
    }

    private static void resolveWithDexKit(DexKitBridge bridge, ClassLoader cl, Targets t) {
        // -----------------------------------------------------------------
        // MusicListUtils: key strings for persisted editor lists are stable.
        // -----------------------------------------------------------------
        ClassData listUtilsClass = findOneClass(bridge, "MusicListUtils", FindClass.create()
                .searchPackages(TARGET_PACKAGE)
                .matcher(ClassMatcher.create()
                        .usingEqStrings(
                                "musicwidget_list_pkg_type_key",
                                "musicwidget_list_pkg_other_type_key",
                                "remove_music_list")));
        if (listUtilsClass != null) {
            t.musicListUtils = toClass(listUtilsClass, cl);
            List<MethodData> methods = methodsInClass(bridge, listUtilsClass);
            for (MethodData md : methods) {
                if (md.getParamCount() == 0
                        && "java.util.List".equals(md.getReturnTypeName())
                        && hasString(md, CTRL_REMOVE_LIST_FILE)) {
                    t.removeMusicList = toMethod(md, cl);
                } else if (isContextList(md)) {
                    if (hasString(md, "musicwidget_list_pkg_type_key")) {
                        t.favoritesList = toMethod(md, cl);
                    } else if (hasString(md, "musicwidget_list_pkg_other_type_key")) {
                        t.otherList = toMethod(md, cl);
                    }
                } else if (md.getParamCount() == 2
                        && md.getParamTypeNames().get(0).equals("android.content.Context")
                        && md.getParamTypeNames().get(1).equals("java.lang.String")
                        && "java.util.List".equals(md.getReturnTypeName())
                        && hasString(md, CTRL_DATA_LIST_ERROR)) {
                    t.rawDataList = toMethod(md, cl);
                }
            }
            MethodData removeData = findMethodDataByMethod(t.removeMusicList, methods);
            if (removeData != null) {
                for (MethodData md : methods) {
                    if (md != removeData && isContextList(md)
                            && invokes(md, removeData.getDescriptor())
                            && !hasString(md, "musicwidget_list_pkg_type_key")
                            && !hasString(md, "musicwidget_list_pkg_other_type_key")) {
                        t.moreList = toMethod(md, cl);
                        break;
                    }
                }
            }
        }

        // -----------------------------------------------------------------
        // AppUtils: locate the holder class by its list keys / log strings.
        // -----------------------------------------------------------------
        ClassData appUtilsClass = findOneClass(bridge, "AppUtils", FindClass.create()
                .searchPackages(TARGET_PACKAGE)
                .matcher(ClassMatcher.create()
                        .usingEqStrings(
                                CTRL_LOCK_LIST_KEY,
                                CTRL_RESIDENT_LIST_KEY,
                                CTRL_LIST_UTILS,
                                CTRL_INSTALLED_LIST_LOG)));
        if (appUtilsClass == null) return;
        t.appUtils = toClass(appUtilsClass, cl);

        List<MethodData> methods = methodsInClass(bridge, appUtilsClass);
        List<MethodData> contextLists = new ArrayList<>();
        List<MethodData> stringBoolMethods = new ArrayList<>();
        for (MethodData md : methods) {
            if (isContextList(md)) {
                contextLists.add(md);
                if (hasString(md, CTRL_LOCK_LIST_KEY)) {
                    t.lockBaseList = toMethod(md, cl);
                } else if (hasString(md, CTRL_INSTALLED_LIST_LOG)) {
                    t.installedCooperateList = toMethod(md, cl);
                } else if (hasString(md, "supportList:")) {
                    t.installedCooperateSupport = toMethod(md, cl);
                }
            } else if (md.getParamCount() == 1
                    && md.getParamTypeNames().get(0).equals("android.content.Context")
                    && "java.util.ArrayList".equals(md.getReturnTypeName())
                    && hasString(md, CTRL_LIST_UTILS)) {
                t.installedLockList = toMethod(md, cl);
            }

            if (isContextStringBool(md)) {
                stringBoolMethods.add(md);
                if (hasString(md, CTRL_RESIDENT_LIST_KEY)) {
                    t.residentWhitelist = toMethod(md, cl);
                } else if (hasString(md, "9.3.7.0") && hasString(md, "9.8.5.0")) {
                    t.versionSupport = toMethod(md, cl);
                } else if (hasString(md, ":")
                        && !hasString(md, "com.android.bbkmusic.local")
                        && !hasString(md, CTRL_RESIDENT_LIST_KEY)) {
                    t.mainWhitelist = toMethod(md, cl);
                } else if (invokes(md, CTRL_GET_STRING_ARRAY)
                        && !hasString(md, ":")
                        && !hasString(md, CTRL_RESIDENT_LIST_KEY)) {
                    t.blacklist = toMethod(md, cl);
                }
            }
        }

        MethodData lockBaseData = findMethodDataByMethod(t.lockBaseList, methods);
        MethodData cooperateBaseData = null;
        MethodData cooperateData = null;
        MethodData installedCooperateListData = findMethodDataByMethod(t.installedCooperateList, methods);
        MethodData lockBaseData2 = lockBaseData;

        // Remaining Context -> List methods are p, o, u, z.
        List<MethodData> unresolvedLists = new ArrayList<>();
        for (MethodData md : contextLists) {
            if (isSameMethod(md, t.lockBaseList)
                    || isSameMethod(md, t.installedCooperateList)
                    || isSameMethod(md, t.installedCooperateSupport)) {
                continue;
            }
            unresolvedLists.add(md);
        }
        // z() is the one calling A().
        if (lockBaseData2 != null) {
            for (MethodData md : new ArrayList<>(unresolvedLists)) {
                if (invokes(md, lockBaseData2.getDescriptor())) {
                    t.lockList = toMethod(md, cl);
                    unresolvedLists.remove(md);
                }
            }
        }
        // p() does not call any of the remaining Context -> List candidates;
        // o() and u() both call p().
        List<MethodData> remaining = new ArrayList<>(unresolvedLists);
        for (MethodData md : unresolvedLists) {
            boolean callsAnother = false;
            for (MethodData other : unresolvedLists) {
                if (md != other && invokes(md, other.getDescriptor())) {
                    callsAnother = true;
                    break;
                }
            }
            if (!callsAnother) {
                cooperateBaseData = md;
                remaining.remove(md);
                break;
            }
        }
        if (cooperateBaseData != null) {
            t.cooperateBaseList = toMethod(cooperateBaseData, cl);
            MethodData removeData = null;
            if (t.removeMusicList != null) {
                for (MethodData md : methodsInClass(bridge, listUtilsClass)) {
                    if (isSameMethod(md, t.removeMusicList)) {
                        removeData = md;
                        break;
                    }
                }
            }
            for (MethodData md : remaining) {
                if (removeData != null && invokes(md, removeData.getDescriptor())) {
                    cooperateData = md;
                    t.cooperateList = toMethod(md, cl);
                } else {
                    t.installedCooperateBase = toMethod(md, cl);
                }
            }
        }

        // M and S call o() and z() respectively.
        if (cooperateData != null) {
            for (MethodData md : stringBoolMethods) {
                if (invokes(md, cooperateData.getDescriptor())) {
                    t.cooperateWhitelist = toMethod(md, cl);
                }
            }
        }
        MethodData lockData = findMethodDataByMethod(t.lockList, methods);
        if (lockData != null) {
            for (MethodData md : stringBoolMethods) {
                if (invokes(md, lockData.getDescriptor())) {
                    t.lockWhitelist = toMethod(md, cl);
                }
            }
        }

        // -----------------------------------------------------------------
        // WhitelistManager: derived from what AppUtils.P / AppUtils.p call.
        // -----------------------------------------------------------------
        MethodData mainWhitelistData = findMethodDataByMethod(t.mainWhitelist, methods);
        MethodData wlMainData = findInvoked(mainWhitelistData, 0, "java.util.List");
        MethodData wlCooperateData = findInvoked(cooperateBaseData, 0, "java.util.List");
        ClassData wlClassData = wlMainData != null ? wlMainData.getDeclaredClass()
                : (wlCooperateData != null ? wlCooperateData.getDeclaredClass() : null);
        if (wlClassData != null) {
            t.whitelistManager = toClass(wlClassData, cl);
        }
        t.fallbackMain = toMethod(wlMainData, cl);
        t.fallbackCooperate = toMethod(wlCooperateData, cl);

        // -----------------------------------------------------------------
        // IslandNotificationManager: unique class string + init(Context).
        // -----------------------------------------------------------------
        ClassData islandClass = findOneClass(bridge, "IslandManager", FindClass.create()
                .matcher(ClassMatcher.create()
                        .usingEqStrings("IslandNotificationManager")
                        .addMethod(MethodMatcher.create()
                                .paramTypes(Context.class)
                                .returnType("void")
                                .usingEqStrings("init"))));
        if (islandClass != null) {
            t.islandManager = toClass(islandClass, cl);
            for (MethodData md : methodsInClass(bridge, islandClass)) {
                if (md.getParamCount() == 1
                        && md.getParamTypeNames().get(0).equals("android.content.Context")
                        && "void".equals(md.getReturnTypeName())
                        && hasString(md, "init")) {
                    t.islandInit = toMethod(md, cl);
                    break;
                }
            }
            if (wlClassData != null) {
                for (MethodData md : methodsInClass(bridge, wlClassData)) {
                    if ("java.util.List".equals(md.getReturnTypeName())
                            && md.getParamCount() == 0
                            && isCalledByClass(md, islandClass.getName())) {
                        t.fallbackIsland = toMethod(md, cl);
                        break;
                    }
                }
            }
        }
    }

    private static List<MethodData> methodsInClass(DexKitBridge bridge, ClassData classData) {
        List<MethodData> out = new ArrayList<>();
        if (classData == null) return out;
        MethodDataList list = classData.getMethods();
        if (list != null) {
            out.addAll(list);
        } else {
            MethodDataList fallback = bridge.findMethod(FindMethod.create()
                    .searchInClass(singleClass(classData)));
            if (fallback != null) out.addAll(fallback);
        }
        return out;
    }

    private static ClassData findOneClass(DexKitBridge bridge, String label, FindClass query) {
        ClassDataList list = bridge.findClass(query);
        if (list == null || list.isEmpty()) {
            Log.w(TAG, "DexKit class not found: " + label);
            return null;
        }
        if (list.size() > 1) {
            Log.w(TAG, "DexKit class query ambiguous for " + label + ": " + list.size()
                    + ", picking " + list.get(0).getName());
        }
        return list.get(0);
    }

    private static Collection<ClassData> singleClass(ClassData classData) {
        ArrayList<ClassData> list = new ArrayList<>(1);
        list.add(classData);
        return list;
    }

    private static boolean isContextList(MethodData md) {
        return md.getParamCount() == 1
                && "android.content.Context".equals(md.getParamTypeNames().get(0))
                && "java.util.List".equals(md.getReturnTypeName());
    }

    private static boolean isContextStringBool(MethodData md) {
        return md.getParamCount() == 2
                && "android.content.Context".equals(md.getParamTypeNames().get(0))
                && "java.lang.String".equals(md.getParamTypeNames().get(1))
                && "boolean".equals(md.getReturnTypeName());
    }

    private static boolean hasString(MethodData md, String value) {
        List<String> strings = md.getUsingStrings();
        return strings != null && strings.contains(value);
    }

    private static boolean invokes(MethodData caller, String descriptor) {
        if (caller == null || descriptor == null) return false;
        MethodDataList invokes = caller.getInvokes();
        if (invokes == null) return false;
        for (MethodData invoked : invokes) {
            if (descriptor.equals(invoked.getDescriptor())) return true;
        }
        return false;
    }

    private static boolean isCalledByClass(MethodData target, String className) {
        if (target == null) return false;
        MethodDataList callers = target.getCallers();
        if (callers == null) return false;
        for (MethodData caller : callers) {
            if (className.equals(caller.getDeclaredClassName())) return true;
        }
        return false;
    }

    private static MethodData findInvoked(MethodData caller, int paramCount, String returnType) {
        if (caller == null) return null;
        MethodDataList invokes = caller.getInvokes();
        if (invokes == null) return null;
        for (MethodData invoked : invokes) {
            if (invoked.getParamCount() == paramCount
                    && returnType.equals(invoked.getReturnTypeName())) {
                return invoked;
            }
        }
        return null;
    }

    private static MethodData findMethodDataByMethod(Method method, List<MethodData> methods) {
        if (method == null) return null;
        String desc = methodDescriptor(method.getDeclaringClass(), method);
        for (MethodData md : methods) {
            if (desc.equals(md.getDescriptor())) return md;
        }
        return null;
    }

    private static boolean isSameMethod(MethodData md, Method method) {
        if (md == null || method == null) return false;
        return methodDescriptor(method.getDeclaringClass(), method).equals(md.getDescriptor());
    }

    private static String methodDescriptor(Class<?> cls, Method method) {
        StringBuilder sb = new StringBuilder();
        sb.append('L').append(cls.getName().replace('.', '/')).append(";->")
                .append(method.getName()).append('(');
        for (Class<?> p : method.getParameterTypes()) sb.append(typeDescriptor(p));
        sb.append(')').append(typeDescriptor(method.getReturnType()));
        return sb.toString();
    }

    private static String typeDescriptor(Class<?> cls) {
        if (cls.isArray()) return cls.getName().replace('.', '/');
        if (!cls.isPrimitive()) return "L" + cls.getName().replace('.', '/') + ";";
        if (cls == void.class) return "V";
        if (cls == boolean.class) return "Z";
        if (cls == byte.class) return "B";
        if (cls == char.class) return "C";
        if (cls == short.class) return "S";
        if (cls == int.class) return "I";
        if (cls == long.class) return "J";
        if (cls == float.class) return "F";
        if (cls == double.class) return "D";
        return "Ljava/lang/Object;";
    }

    private static Class<?> toClass(ClassData data, ClassLoader cl) {
        if (data == null) return null;
        try {
            return Class.forName(data.getName(), false, cl);
        } catch (Throwable t) {
            Log.w(TAG, "unable to load resolved class " + data.getName(), t);
            return null;
        }
    }

    private static Method toMethod(MethodData data, ClassLoader cl) {
        if (data == null) return null;
        try {
            return data.getMethodInstance(cl);
        } catch (Throwable t) {
            Log.w(TAG, "unable to resolve method " + data.getDescriptor(), t);
            return null;
        }
    }

    // ---------------------------------------------------------------------
    // Legacy 5.2.0.6 fallback (only if DexKit is unavailable or misses a target)
    // ---------------------------------------------------------------------

    private static void fillLegacyFallback(ClassLoader cl, Targets t) {
        Class<?> appUtils = t.appUtils != null ? t.appUtils : loadClass(cl,
                "com.vivo.musicwidgetmix.utils.d");
        if (appUtils != null) {
            t.appUtils = appUtils;
            if (t.mainWhitelist == null) t.mainWhitelist = method(appUtils, "P", Context.class, String.class);
            if (t.residentWhitelist == null) t.residentWhitelist = method(appUtils, "Q", Context.class, String.class);
            if (t.cooperateWhitelist == null) t.cooperateWhitelist = method(appUtils, "M", Context.class, String.class);
            if (t.lockWhitelist == null) t.lockWhitelist = method(appUtils, "S", Context.class, String.class);
            if (t.versionSupport == null) t.versionSupport = method(appUtils, "d", Context.class, String.class);
            if (t.blacklist == null) t.blacklist = method(appUtils, "O", Context.class, String.class);
            if (t.cooperateBaseList == null) t.cooperateBaseList = method(appUtils, "p", Context.class);
            if (t.cooperateList == null) t.cooperateList = method(appUtils, "o", Context.class);
            if (t.installedCooperateBase == null) t.installedCooperateBase = method(appUtils, "u", Context.class);
            if (t.installedCooperateList == null) t.installedCooperateList = method(appUtils, "t", Context.class);
            if (t.lockBaseList == null) t.lockBaseList = method(appUtils, "A", Context.class);
            if (t.lockList == null) t.lockList = method(appUtils, "z", Context.class);
            if (t.installedLockList == null) t.installedLockList = method(appUtils, "C", Context.class);
            if (t.installedCooperateSupport == null) t.installedCooperateSupport = method(appUtils, "I", Context.class);
        }
        Class<?> listUtils = t.musicListUtils != null ? t.musicListUtils : loadClass(cl,
                "com.vivo.musicwidgetmix.utils.MusicListUtils");
        if (listUtils != null) {
            t.musicListUtils = listUtils;
            if (t.removeMusicList == null) t.removeMusicList = method(listUtils, "g");
            if (t.favoritesList == null) t.favoritesList = method(listUtils, "e", Context.class);
            if (t.otherList == null) t.otherList = method(listUtils, "h", Context.class);
            if (t.moreList == null) t.moreList = method(listUtils, "f", Context.class);
            if (t.rawDataList == null) t.rawDataList = method(listUtils, "d", Context.class, String.class);
        }
        Class<?> wl = t.whitelistManager != null ? t.whitelistManager : loadClass(cl, "t3.v");
        if (wl != null) {
            t.whitelistManager = wl;
            if (t.fallbackMain == null) t.fallbackMain = method(wl, "d");
            if (t.fallbackCooperate == null) t.fallbackCooperate = method(wl, "b");
            if (t.fallbackIsland == null) t.fallbackIsland = method(wl, "c");
        }
        Class<?> island = t.islandManager != null ? t.islandManager : loadClass(cl, "t3.a");
        if (island != null) {
            t.islandManager = island;
            if (t.islandInit == null) t.islandInit = method(island, "r", Context.class);
        }
    }

    private static Class<?> loadClass(ClassLoader cl, String name) {
        if (cl == null) return null;
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable t) {
            Log.w(TAG, "legacy target class not found: " + name);
            return null;
        }
    }

    private static Method method(Class<?> cls, String name, Class<?>... params) {
        try {
            return cls.getDeclaredMethod(name, params);
        } catch (Throwable t) {
            Log.w(TAG, "legacy target method not found: " + cls.getName() + "#" + name);
            return null;
        }
    }

    private static int countResolvedMethods(Targets t) {
        int n = 0;
        Method[] all = {
                t.mainWhitelist, t.residentWhitelist, t.cooperateWhitelist, t.lockWhitelist,
                t.versionSupport, t.blacklist, t.cooperateBaseList, t.cooperateList,
                t.installedCooperateBase, t.installedCooperateList, t.lockBaseList, t.lockList,
                t.installedLockList, t.installedCooperateSupport, t.removeMusicList,
                t.favoritesList, t.otherList, t.moreList, t.rawDataList, t.fallbackMain,
                t.fallbackCooperate, t.fallbackIsland, t.islandInit
        };
        for (Method m : all) if (m != null) n++;
        return n;
    }

    private static int countResolved(Targets t) {
        int n = 0;
        Class<?>[] classes = {t.appUtils, t.musicListUtils, t.whitelistManager, t.islandManager};
        for (Class<?> c : classes) if (c != null) n++;
        return n + countResolvedMethods(t);
    }

    private static void logTargets(Targets t) {
        Log.i(TAG, "targets: appUtils=" + nameOf(t.appUtils)
                + ", musicListUtils=" + nameOf(t.musicListUtils)
                + ", whitelistManager=" + nameOf(t.whitelistManager)
                + ", islandManager=" + nameOf(t.islandManager));
        Log.i(TAG, "hooks: P=" + sig(t.mainWhitelist) + ", Q=" + sig(t.residentWhitelist)
                + ", M=" + sig(t.cooperateWhitelist) + ", S=" + sig(t.lockWhitelist)
                + ", d=" + sig(t.versionSupport) + ", O=" + sig(t.blacklist));
        Log.i(TAG, "lists: g=" + sig(t.removeMusicList) + ", e=" + sig(t.favoritesList)
                + ", h=" + sig(t.otherList) + ", f=" + sig(t.moreList)
                + ", raw=" + sig(t.rawDataList));
        Log.i(TAG, "lists2: p=" + sig(t.cooperateBaseList) + ", o=" + sig(t.cooperateList)
                + ", u=" + sig(t.installedCooperateBase) + ", t=" + sig(t.installedCooperateList)
                + ", A=" + sig(t.lockBaseList) + ", z=" + sig(t.lockList)
                + ", C=" + sig(t.installedLockList) + ", I=" + sig(t.installedCooperateSupport));
        Log.i(TAG, "whitelistManager: main=" + sig(t.fallbackMain)
                + ", cooperate=" + sig(t.fallbackCooperate)
                + ", island=" + sig(t.fallbackIsland)
                + "; islandInit=" + sig(t.islandInit));
    }

    private static String nameOf(Class<?> cls) {
        return cls == null ? "null" : cls.getName();
    }

    private static String sig(Method m) {
        if (m == null) return "null";
        return m.getDeclaringClass().getName() + "#" + m.getName();
    }
}
