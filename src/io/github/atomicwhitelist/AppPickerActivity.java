package io.github.atomicwhitelist;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AppPickerActivity extends Activity {
    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_SELECTED = "selected";
    public static final String EXTRA_RESULT = "result";
    public static final String MODE_ADD = "add";
    public static final String MODE_EXCLUDE = "exclude";

    private static final String TARGET_PACKAGE = "com.vivo.musicwidgetmix";

    private final ArrayList<AppItem> mAll = new ArrayList<>();
    private final ArrayList<AppItem> mFiltered = new ArrayList<>();
    private final LinkedHashSet<String> mSelected = new LinkedHashSet<>();
    private final ArrayList<String> mInitialSelected = new ArrayList<>();
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());

    private AppAdapter mAdapter;
    private EditText mSearch;
    private TextView mCount;
    private TextView mConfirm;
    private TextView mEmpty;
    private View mLoading;
    private String mMode;
    private ExecutorService mExecutor;
    private volatile boolean mDestroyed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mMode = getIntent() == null ? MODE_ADD
                : getIntent().getStringExtra(EXTRA_MODE);
        if (!MODE_EXCLUDE.equals(mMode)) mMode = MODE_ADD;

        ArrayList<String> selected = getIntent() == null ? null
                : getIntent().getStringArrayListExtra(EXTRA_SELECTED);
        if (selected != null) {
            mInitialSelected.addAll(selected);
            mSelected.addAll(selected);
        }

        setContentView(buildContent());
        mExecutor = Executors.newSingleThreadExecutor();
        loadAppsInBackground();
    }

    @Override
    protected void onDestroy() {
        mDestroyed = true;
        if (mExecutor != null) mExecutor.shutdownNow();
        mMainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private View buildContent() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg));
        root.setFitsSystemWindows(true);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(12), dp(18), dp(6));

        TextView back = Ui.text(this, "‹ 返回", 14f, getColor(R.color.accent), true);
        back.setPadding(0, dp(4), dp(12), dp(6));
        back.setOnClickListener(v -> finish());
        header.addView(back, Ui.wrapWrap(this));

        boolean exclude = MODE_EXCLUDE.equals(mMode);
        TextView title = Ui.text(this, exclude ? "选择要排除的应用" : "选择要添加的应用",
                24f, getColor(R.color.text_primary), true);
        header.addView(title, Ui.matchWrap(2, this));

        TextView subtitle = Ui.text(this,
                exclude ? "被排除的应用会从原子随身听的所有白名单中移除。"
                        : "勾选后会追加到原子随身听白名单，可在编辑页「其他」中选择。",
                12.5f, getColor(R.color.text_secondary), false);
        header.addView(subtitle, Ui.matchWrap(5, this));
        root.addView(header);

        // Search
        LinearLayout searchWrap = new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.VERTICAL);
        searchWrap.setPadding(dp(14), dp(8), dp(14), dp(2));

        mSearch = new EditText(this);
        mSearch.setSingleLine(true);
        mSearch.setHint("搜索应用名称或包名");
        mSearch.setHintTextColor(getColor(R.color.text_tertiary));
        mSearch.setTextColor(getColor(R.color.text_primary));
        mSearch.setTextSize(14f);
        mSearch.setPadding(dp(14), dp(11), dp(14), dp(11));
        mSearch.setBackground(Ui.roundedStroke(getColor(R.color.surface), 14f,
                getColor(R.color.divider), 1f, this));
        mSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filter(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        searchWrap.addView(mSearch, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(searchWrap);

        mCount = Ui.text(this, "已选择 0 个", 12f, getColor(R.color.text_secondary), false);
        mCount.setPadding(dp(18), dp(8), dp(18), dp(4));
        root.addView(mCount, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // List
        FrameLayout listFrame = new FrameLayout(this);
        LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        listFrame.setLayoutParams(frameLp);

        ListView listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setClipToPadding(false);
        listView.setPadding(dp(12), dp(2), dp(12), dp(10));
        listView.setVerticalScrollBarEnabled(false);
        listView.setBackgroundColor(0x00000000);
        mAdapter = new AppAdapter();
        listView.setAdapter(mAdapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= mFiltered.size()) return;
            String pkg = mFiltered.get(position).pkg;
            if (!mSelected.remove(pkg)) mSelected.add(pkg);
            mAdapter.notifyDataSetChanged();
            updateCount();
        });
        listFrame.addView(listView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mEmpty = Ui.text(this, "没有匹配的应用", 13f,
                getColor(R.color.text_secondary), false);
        mEmpty.setGravity(Gravity.CENTER);
        mEmpty.setLineSpacing(dp(4), 1.15f);
        listFrame.addView(mEmpty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        listView.setEmptyView(mEmpty);

        LinearLayout loading = new LinearLayout(this);
        loading.setOrientation(LinearLayout.VERTICAL);
        loading.setGravity(Gravity.CENTER);
        loading.setBackgroundColor(getColor(R.color.bg));
        ProgressBar progress = new ProgressBar(this);
        loading.addView(progress, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView loadingText = Ui.text(this, "正在读取已安装应用…", 13f,
                getColor(R.color.text_secondary), false);
        LinearLayout.LayoutParams ltlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ltlp.topMargin = dp(10);
        loading.addView(loadingText, ltlp);
        listFrame.addView(loading, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mLoading = loading;

        root.addView(listFrame);

        // Bottom buttons
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setPadding(dp(14), dp(8), dp(14), dp(12));

        TextView cancel = Ui.button(this, "取消", false);
        cancel.setOnClickListener(v -> finish());
        bottom.addView(cancel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        mConfirm = Ui.button(this, "确定 (0)", true);
        mConfirm.setOnClickListener(v -> confirm());
        LinearLayout.LayoutParams confirmLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        confirmLp.leftMargin = dp(10);
        bottom.addView(mConfirm, confirmLp);
        root.addView(bottom);

        updateCount();
        return root;
    }

    private void loadAppsInBackground() {
        mExecutor.execute(() -> {
            final ArrayList<AppItem> loaded = loadApps();
            mMainHandler.post(() -> {
                if (mDestroyed || isFinishing()) return;
                mAll.clear();
                mAll.addAll(loaded);
                mLoading.setVisibility(View.GONE);
                if (mAll.isEmpty()) {
                    mEmpty.setText("未读取到应用列表\n请在系统设置中允许「读取已安装应用列表」权限后重试");
                } else {
                    mEmpty.setText("没有匹配的应用");
                }
                filter(mSearch.getText() == null ? "" : mSearch.getText().toString());
            });
        });
    }

    private ArrayList<AppItem> loadApps() {
        ArrayList<AppItem> result = new ArrayList<>();
        PackageManager pm = getPackageManager();
        String self = getPackageName();
        List<ApplicationInfo> installed;
        try {
            installed = pm.getInstalledApplications(0);
        } catch (Throwable t) {
            return result;
        }
        Drawable fallbackIcon = pm.getDefaultActivityIcon();
        for (ApplicationInfo ai : installed) {
            if (ai == null || ai.packageName == null) continue;
            String pkg = ai.packageName;
            if (self.equals(pkg) || TARGET_PACKAGE.equals(pkg)) continue;
            try {
                if (pm.getLaunchIntentForPackage(pkg) == null) continue;
                CharSequence cs = pm.getApplicationLabel(ai);
                String label = cs == null || cs.length() == 0 ? pkg : cs.toString();
                Drawable icon;
                try {
                    icon = pm.getApplicationIcon(ai);
                } catch (Throwable t) {
                    icon = fallbackIcon;
                }
                if (icon == null) icon = fallbackIcon;
                result.add(new AppItem(label, pkg, icon));
            } catch (Throwable ignored) {
            }
        }
        final Collator collator = Collator.getInstance(Locale.CHINA);
        Collections.sort(result, new Comparator<AppItem>() {
            @Override
            public int compare(AppItem a, AppItem b) {
                int c = collator.compare(a.label, b.label);
                return c != 0 ? c : a.pkg.compareToIgnoreCase(b.pkg);
            }
        });
        return result;
    }

    private void filter(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        mFiltered.clear();
        if (q.isEmpty()) {
            mFiltered.addAll(mAll);
        } else {
            for (AppItem item : mAll) {
                if (item.label.toLowerCase(Locale.ROOT).contains(q)
                        || item.pkg.toLowerCase(Locale.ROOT).contains(q)) {
                    mFiltered.add(item);
                }
            }
        }
        mAdapter.notifyDataSetChanged();
    }

    private void updateCount() {
        if (mCount != null) mCount.setText("已选择 " + mSelected.size() + " 个");
        if (mConfirm != null) mConfirm.setText("确定 (" + mSelected.size() + ")");
    }

    private void confirm() {
        ArrayList<String> result = new ArrayList<>(mSelected);
        Set<String> known = new HashSet<>();
        for (AppItem item : mAll) known.add(item.pkg);
        // Keep manually entered package names that are not in the launchable list.
        for (String pkg : mInitialSelected) {
            if (!known.contains(pkg) && !result.contains(pkg)) result.add(pkg);
        }
        Intent data = new Intent();
        data.putStringArrayListExtra(EXTRA_RESULT, result);
        setResult(RESULT_OK, data);
        finish();
    }

    private int dp(float value) {
        return Ui.dp(this, value);
    }

    private static final class AppItem {
        final String label;
        final String pkg;
        final Drawable icon;

        AppItem(String label, String pkg, Drawable icon) {
            this.label = label;
            this.pkg = pkg;
            this.icon = icon;
        }
    }

    private final class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return mFiltered.size();
        }

        @Override
        public Object getItem(int position) {
            return mFiltered.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Holder holder;
            if (convertView == null) {
                FrameLayout outer = new FrameLayout(AppPickerActivity.this);
                outer.setPadding(dp(2), dp(4), dp(2), dp(4));

                LinearLayout inner = new LinearLayout(AppPickerActivity.this);
                inner.setOrientation(LinearLayout.HORIZONTAL);
                inner.setGravity(Gravity.CENTER_VERTICAL);
                inner.setPadding(dp(12), dp(10), dp(8), dp(10));
                inner.setClipToOutline(true);
                outer.addView(inner, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                ImageView icon = new ImageView(AppPickerActivity.this);
                inner.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));

                LinearLayout middle = new LinearLayout(AppPickerActivity.this);
                middle.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams middleLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                middleLp.leftMargin = dp(12);
                middleLp.rightMargin = dp(6);
                inner.addView(middle, middleLp);

                TextView label = Ui.text(AppPickerActivity.this, "", 14.5f,
                        getColor(R.color.text_primary), true);
                label.setSingleLine(true);
                label.setEllipsize(TextUtils.TruncateAt.END);
                TextView pkg = Ui.text(AppPickerActivity.this, "", 11.5f,
                        getColor(R.color.text_secondary), false);
                pkg.setSingleLine(true);
                pkg.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                middle.addView(label);
                middle.addView(pkg, Ui.matchWrap(2, AppPickerActivity.this));

                CheckBox check = new CheckBox(AppPickerActivity.this);
                check.setClickable(false);
                check.setFocusable(false);
                inner.addView(check, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                holder = new Holder(inner, icon, label, pkg, check);
                outer.setTag(holder);
                convertView = outer;
            } else {
                holder = (Holder) convertView.getTag();
            }

            AppItem item = mFiltered.get(position);
            boolean selected = mSelected.contains(item.pkg);
            holder.icon.setImageDrawable(item.icon);
            holder.label.setText(item.label);
            holder.pkg.setText(item.pkg);
            holder.check.setChecked(selected);
            holder.inner.setBackground(Ui.rounded(selected
                            ? getColor(R.color.accent_soft) : getColor(R.color.surface),
                    16f, AppPickerActivity.this));
            return convertView;
        }
    }

    private static final class Holder {
        final LinearLayout inner;
        final ImageView icon;
        final TextView label;
        final TextView pkg;
        final CheckBox check;

        Holder(LinearLayout inner, ImageView icon, TextView label, TextView pkg, CheckBox check) {
            this.inner = inner;
            this.icon = icon;
            this.label = label;
            this.pkg = pkg;
            this.check = check;
        }
    }
}
