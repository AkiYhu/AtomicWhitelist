package io.github.akiyhu.atomicwhitelist;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Shared configuration model. It is used both by the settings app and inside
 * the hooked target process, so it must not reference any UI or Xposed class.
 */
public final class Config {
    private static final Pattern PACKAGE_PATTERN = Pattern.compile(
            "^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+$");

    public boolean enabled = true;
    public boolean addToMain = true;
    public boolean addToCooperate = true;
    public boolean addToLock = true;
    public boolean addToIsland = true;
    public boolean ignoreRemoveList = false;
    public boolean replaceOfficial = false;
    public boolean allowAllPlayers = false;

    public final LinkedHashSet<String> added = new LinkedHashSet<>();
    public final LinkedHashSet<String> excluded = new LinkedHashSet<>();

    public static Config defaults() {
        return new Config();
    }

    public static Config disabled() {
        Config c = new Config();
        c.enabled = false;
        return c;
    }

    public static boolean isValidPackageName(String pkg) {
        return pkg != null && PACKAGE_PATTERN.matcher(pkg).matches();
    }

    public boolean isAdded(String pkg) {
        return pkg != null && added.contains(pkg);
    }

    public boolean isExcluded(String pkg) {
        return pkg != null && excluded.contains(pkg);
    }

    public boolean addPackage(String pkg) {
        if (!isValidPackageName(pkg)) return false;
        excluded.remove(pkg);
        added.add(pkg);
        return true;
    }

    public boolean excludePackage(String pkg) {
        if (!isValidPackageName(pkg)) return false;
        added.remove(pkg);
        excluded.add(pkg);
        return true;
    }

    /** Removes invalid entries and makes exclusion win over addition. */
    public void normalize() {
        sanitize(added);
        sanitize(excluded);
        for (String pkg : excluded) {
            added.remove(pkg);
        }
        for (String pkg : added) {
            excluded.remove(pkg);
        }
    }

    private static void sanitize(LinkedHashSet<String> set) {
        List<String> invalid = new ArrayList<>();
        for (String pkg : set) {
            if (!isValidPackageName(pkg)) invalid.add(pkg);
        }
        for (String pkg : invalid) set.remove(pkg);
    }

    public Config copy() {
        return fromJson(toJson());
    }

    public String toJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("enabled", enabled);
            root.put("addToMain", addToMain);
            root.put("addToCooperate", addToCooperate);
            root.put("addToLock", addToLock);
            root.put("addToIsland", addToIsland);
            root.put("ignoreRemoveList", ignoreRemoveList);
            root.put("replaceOfficial", replaceOfficial);
            root.put("allowAllPlayers", allowAllPlayers);
            root.put("added", new JSONArray(new ArrayList<>(added)));
            root.put("excluded", new JSONArray(new ArrayList<>(excluded)));
            return root.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    public static Config fromJson(String json) {
        Config c = defaults();
        if (json == null || json.trim().isEmpty()) return c;
        try {
            JSONObject root = new JSONObject(json);
            c.enabled = root.optBoolean("enabled", true);
            c.addToMain = root.optBoolean("addToMain", true);
            c.addToCooperate = root.optBoolean("addToCooperate", true);
            c.addToLock = root.optBoolean("addToLock", true);
            c.addToIsland = root.optBoolean("addToIsland", true);
            c.ignoreRemoveList = root.optBoolean("ignoreRemoveList", false);
            c.replaceOfficial = root.optBoolean("replaceOfficial", false);
            c.allowAllPlayers = root.optBoolean("allowAllPlayers", false);
            readArray(root.optJSONArray("added"), c.added);
            readArray(root.optJSONArray("excluded"), c.excluded);
            c.normalize();
        } catch (Throwable ignored) {
            return defaults();
        }
        return c;
    }

    private static void readArray(JSONArray array, LinkedHashSet<String> out) {
        if (array == null) return;
        for (int i = 0; i < array.length(); i++) {
            Object v = array.opt(i);
            if (v instanceof String) {
                String pkg = ((String) v).trim();
                if (!pkg.isEmpty()) out.add(pkg);
            }
        }
    }

    public List<String> addedList() {
        return new ArrayList<>(added);
    }

    public List<String> excludedList() {
        return new ArrayList<>(excluded);
    }
}
