package io.github.akiyhu.atomicwhitelist;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * Read-only provider that lets the hooked target process fetch the module's
 * configuration JSON. It intentionally exposes nothing except this config.
 */
public class ConfigProvider extends ContentProvider {
    private static final String[] COLUMNS = new String[]{"config"};

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        if (uri == null || !"config".equals(uri.getLastPathSegment())) return null;
        MatrixCursor cursor = new MatrixCursor(COLUMNS);
        Config config = getContext() == null
                ? Config.defaults()
                : ConfigStore.loadLocal(getContext());
        cursor.addRow(new Object[]{config.toJson()});
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.item/vnd.atomicwhitelist.config";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
