package io.github.atomicwhitelist;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

public class MainActivity extends Activity {
    private static final String TARGET_PACKAGE = "com.vivo.musicwidgetmix";
    private static final String TARGET_EDIT_ACTIVITY =
            "com.vivo.musicwidgetmix.activity.WidgetAppEditActivity";
    private static final int REQ_ADD = 1001;
    private static final int REQ_EXCLUDE = 1002;

    private Config mConfig;
    private String mLastJson = "";

    private boolean mBinding = false;
    private Switch mEnabledSwitch;
    private Switch mMainSwitch;
    private Switch mCoopSwitch;
    private Switch mLockSwitch;
    private Switch mIslandSwitch;
    private Switch mIgnoreRemoveSwitch;
    private Switch mReplaceSwitch;

    private LinearLayout mAddedContainer;
    private LinearLayout mExcludedContainer;
    private TextView mAddedEmpty;
    private TextView mExcludedEmpty;
    private TextView mAddedBadge;
    private TextView mExcludedBadge;
    private TextView mTargetStatus;
    private TextView mBridgeStatus;

    private final Runnable mServiceListener = new Runnable() {
        @Override
        public void run() {
            runOnUiThread(() -> updateBridgeStatus());
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mConfig = ConfigStore.loadLocal(this);
        mLastJson = mConfig.toJson();
        setContentView(buildContent());
        bindToUi();
    }

    @Override
    protected void onStart() {
        super.onStart();
        WhitelistApp.addServiceListener(mServiceListener);
        updateBridgeStatus();
    }

    @Override
    protected void onStop() {
        WhitelistApp.removeServiceListener(mServiceListener);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Config disk = ConfigStore.loadLocal(this);
        String json = disk.toJson();
        if (!json.equals(mLastJson)) {
            mConfig = disk;
            mLastJson = json;
            bindToUi();
        }
        updateTargetStatus();
        updateBridgeStatus();
    }

    // ---------------------------------------------------------------------
    // UI construction
    // ---------------------------------------------------------------------

    private View buildContent() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(getColor(R.color.bg));
        scroll.setFitsSystemWindows(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), dp(38));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildHeader(root);
        buildMasterCard(root);
        buildAddedSection(root);
        buildScopeSection(root);
        buildAdvancedSection(root);
        buildExcludedSection(root);
        buildInstructionsSection(root);

        TextView footer = Ui.text(this, "配置即时保存 · AtomicWhitelist 1.0", 11.5f,
                getColor(R.color.text_tertiary), false);
        footer.setGravity(Gravity.CENTER);
        root.addView(footer, Ui.matchWrap(22, this));
        // Avoid ScrollView auto-scrolling to the first focusable child.
        scroll.post(() -> scroll.scrollTo(0, 0));
        return scroll;
    }

    private void buildHeader(LinearLayout root) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);

        TextView overline = Ui.text(this, "ATOMIC WALKMAN · WHITELIST", 10.5f,
                getColor(R.color.accent), true);
        overline.setLetterSpacing(0.12f);
        header.addView(overline);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams titleRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleRowLp.topMargin = dp(6);
        titleRow.setLayoutParams(titleRowLp);

        TextView title = Ui.text(this, "白名单自定义", 28f, getColor(R.color.text_primary), true);
        titleRow.addView(title);

        TextView apiBadge = Ui.badge(this, "libxposed API", getColor(R.color.accent_soft),
                getColor(R.color.accent));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.leftMargin = dp(10);
        apiBadge.setLayoutParams(badgeLp);
        titleRow.addView(apiBadge);
        header.addView(titleRow);

        TextView subtitle = Ui.text(this,
                "为原子随身听 5.2.0.6 自由追加、排除和接管应用白名单。",
                13f, getColor(R.color.text_secondary), false);
        header.addView(subtitle, Ui.matchWrap(6, this));
        root.addView(header);
    }

    private void buildMasterCard(LinearLayout root) {
        LinearLayout card = Ui.card(this);
        mEnabledSwitch = addSwitchRow(card,
                "启用模块",
                "总开关。关闭后所有 Hook 直接放行，完全保持原子随身听原逻辑。");
        root.addView(card, Ui.matchWrap(18, this));
    }

    private void buildAddedSection(LinearLayout root) {
        mAddedBadge = addSection(root, "白名单追加",
                "加入以下应用后，它们会出现在原子随身听编辑页的「其他」列表里，可自由添加到桌面组件。");

        LinearLayout card = Ui.card(this);
        card.setPadding(dp(4), dp(4), dp(4), dp(4));
        mAddedContainer = new LinearLayout(this);
        mAddedContainer.setOrientation(LinearLayout.VERTICAL);
        card.addView(mAddedContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mAddedEmpty = Ui.text(this,
                "尚未添加应用\n点击下方按钮，从已安装应用中选择或手动输入包名。",
                13f, getColor(R.color.text_secondary), false);
        mAddedEmpty.setGravity(Gravity.CENTER);
        mAddedEmpty.setPadding(dp(16), dp(24), dp(16), dp(24));
        card.addView(mAddedEmpty, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(card, Ui.matchWrap(2, this));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        TextView pick = Ui.button(this, "＋ 选择已安装应用", true);
        pick.setOnClickListener(v -> launchPicker(REQ_ADD, mConfig.added, AppPickerActivity.MODE_ADD));
        buttons.addView(pick, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));

        TextView manual = Ui.button(this, "手动输入包名", false);
        manual.setOnClickListener(v -> showManualInputDialog(false));
        LinearLayout.LayoutParams manualLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        manualLp.leftMargin = dp(10);
        buttons.addView(manual, manualLp);
        root.addView(buttons, Ui.matchWrap(10, this));
    }

    private void buildScopeSection(LinearLayout root) {
        addSection(root, "生效范围",
                "选择追加的白名单要接管哪些能力，可单独开关。");

        LinearLayout card = Ui.card(this);
        mMainSwitch = addSwitchRow(card, "主白名单",
                "播放识别、控制中心、媒体会话与常驻保活");
        mCoopSwitch = addSwitchRow(card, "合作列表（编辑页显示）",
                "让应用出现在原子随身听编辑页的「其他」中并可被选择");
        mLockSwitch = addSwitchRow(card, "锁屏白名单",
                "锁屏音乐组件可显示并控制该应用");
        mIslandSwitch = addSwitchRow(card, "通知岛白名单",
                "OriginOS 原子岛 / 超级通知可显示该应用");
        root.addView(card, Ui.matchWrap(2, this));
    }

    private void buildAdvancedSection(LinearLayout root) {
        addSection(root, "高级规则",
                "用于恢复被官方限制的应用，或完全接管白名单。");

        LinearLayout card = Ui.card(this);
        mIgnoreRemoveSwitch = addSwitchRow(card, "忽略官方移除名单",
                "让 remove_app_lists 失效，例如恢复被官方移除的 QQ 音乐");
        mReplaceSwitch = addSwitchRow(card, "仅使用自定义白名单",
                "清空官方默认、合作、锁屏和推荐列表，只保留上方追加的应用（实验性）");
        root.addView(card, Ui.matchWrap(2, this));
    }

    private void buildExcludedSection(LinearLayout root) {
        mExcludedBadge = addSection(root, "白名单排除",
                "以下应用会从所有白名单中剔除，优先级高于官方名单与自定义追加。");

        LinearLayout card = Ui.card(this);
        card.setPadding(dp(4), dp(4), dp(4), dp(4));
        mExcludedContainer = new LinearLayout(this);
        mExcludedContainer.setOrientation(LinearLayout.VERTICAL);
        card.addView(mExcludedContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mExcludedEmpty = Ui.text(this, "尚未排除任何应用", 13f,
                getColor(R.color.text_secondary), false);
        mExcludedEmpty.setGravity(Gravity.CENTER);
        mExcludedEmpty.setPadding(dp(16), dp(20), dp(16), dp(20));
        card.addView(mExcludedEmpty, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(card, Ui.matchWrap(2, this));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        TextView pick = Ui.button(this, "＋ 选择要排除的应用", false, true);
        pick.setOnClickListener(v -> launchPicker(REQ_EXCLUDE, mConfig.excluded,
                AppPickerActivity.MODE_EXCLUDE));
        buttons.addView(pick, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));

        TextView manual = Ui.button(this, "手动输入包名", false, true);
        manual.setOnClickListener(v -> showManualInputDialog(true));
        LinearLayout.LayoutParams manualLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        manualLp.leftMargin = dp(10);
        buttons.addView(manual, manualLp);
        root.addView(buttons, Ui.matchWrap(10, this));
    }

    private void buildInstructionsSection(LinearLayout root) {
        addSection(root, "使用说明", null);

        LinearLayout card = Ui.card(this);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView steps = Ui.text(this,
                "1. 在 LSPosed 或兼容 libxposed API 的框架中启用本模块。\n"
                        + "2. 作用域勾选「原子随身听」（com.vivo.musicwidgetmix）。\n"
                        + "3. 强行停止并重新打开原子随身听，进入编辑页即可看到追加的应用。\n"
                        + "4. 修改配置后无需重启手机；若桌面组件未刷新，重新打开目标应用即可。",
                13f, getColor(R.color.text_primary), false);
        steps.setLineSpacing(dp(3), 1.15f);
        card.addView(steps);

        mBridgeStatus = Ui.text(this, "同步通道检测中…", 12f,
                getColor(R.color.text_secondary), false);
        card.addView(mBridgeStatus, Ui.matchWrap(10, this));

        card.addView(Ui.divider(this), Ui.matchWrap(14, this));

        LinearLayout targetRow = new LinearLayout(this);
        targetRow.setOrientation(LinearLayout.HORIZONTAL);
        targetRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trLp.topMargin = dp(12);
        targetRow.setLayoutParams(trLp);

        LinearLayout targetText = new LinearLayout(this);
        targetText.setOrientation(LinearLayout.VERTICAL);
        TextView targetName = Ui.text(this, "原子随身听", 14f,
                getColor(R.color.text_primary), true);
        mTargetStatus = Ui.text(this, "检测中…", 11.5f,
                getColor(R.color.text_secondary), false);
        targetText.addView(targetName);
        targetText.addView(mTargetStatus, Ui.matchWrap(2, this));
        targetRow.addView(targetText, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView openEdit = Ui.text(this, "打开编辑页 ›", 13.5f,
                getColor(R.color.accent), true);
        openEdit.setPadding(dp(10), dp(8), dp(4), dp(8));
        openEdit.setBackground(Ui.ripple(this, getColor(R.color.accent_soft), 10f, 0x334B5BFF));
        openEdit.setOnClickListener(v -> openTargetEditor());
        targetRow.addView(openEdit);
        card.addView(targetRow);

        TextView openApp = Ui.button(this, "打开原子随身听", false);
        openApp.setOnClickListener(v -> openTargetApp());
        card.addView(openApp, Ui.matchWrap(10, this));

        root.addView(card, Ui.matchWrap(2, this));
    }

    private TextView addSection(LinearLayout root, String title, String subtitle) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(24);
        head.setLayoutParams(hlp);

        TextView t = Ui.text(this, title, 16f, getColor(R.color.text_primary), true);
        head.addView(t);

        TextView badge = Ui.badge(this, "0 个", getColor(R.color.accent_soft),
                getColor(R.color.accent));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(8);
        badge.setLayoutParams(blp);
        head.addView(badge);
        root.addView(head);

        if (!TextUtils.isEmpty(subtitle)) {
            TextView s = Ui.text(this, subtitle, 12.5f,
                    getColor(R.color.text_secondary), false);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(5);
            slp.bottomMargin = dp(10);
            s.setLayoutParams(slp);
            root.addView(s);
        } else {
            head.setPadding(0, 0, 0, dp(10));
        }
        return badge;
    }

    private Switch addSwitchRow(LinearLayout card, String title, String subtitle) {
        if (card.getChildCount() > 0) card.addView(Ui.indentedDivider(this));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(12), dp(12));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, title, 14.5f, getColor(R.color.text_primary), true);
        TextView s = Ui.text(this, subtitle, 12f, getColor(R.color.text_secondary), false);
        s.setPadding(0, dp(3), dp(10), 0);
        left.addView(t);
        left.addView(s);
        row.addView(left, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Switch sw = new Switch(this);
        sw.setShowText(false);
        row.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(row);
        return sw;
    }

    // ---------------------------------------------------------------------
    // State binding
    // ---------------------------------------------------------------------

    private void bindToUi() {
        mBinding = true;
        mEnabledSwitch.setChecked(mConfig.enabled);
        mMainSwitch.setChecked(mConfig.addToMain);
        mCoopSwitch.setChecked(mConfig.addToCooperate);
        mLockSwitch.setChecked(mConfig.addToLock);
        mIslandSwitch.setChecked(mConfig.addToIsland);
        mIgnoreRemoveSwitch.setChecked(mConfig.ignoreRemoveList);
        mReplaceSwitch.setChecked(mConfig.replaceOfficial);
        mBinding = false;

        mEnabledSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (mBinding) return;
            mConfig.enabled = checked;
            persist();
        });
        mMainSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (mBinding) return;
            mConfig.addToMain = checked;
            persist();
        });
        mCoopSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (mBinding) return;
            mConfig.addToCooperate = checked;
            persist();
        });
        mLockSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (mBinding) return;
            mConfig.addToLock = checked;
            persist();
        });
        mIslandSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (mBinding) return;
            mConfig.addToIsland = checked;
            persist();
        });
        mIgnoreRemoveSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (mBinding) return;
            mConfig.ignoreRemoveList = checked;
            persist();
        });
        mReplaceSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (mBinding) return;
            mConfig.replaceOfficial = checked;
            persist();
        });

        renderAdded();
        renderExcluded();
        updateTargetStatus();
    }

    private void persist() {
        mConfig.normalize();
        ConfigStore.saveLocal(this, mConfig);
        mLastJson = mConfig.toJson();
    }

    private void renderAdded() {
        List<String> list = mConfig.addedList();
        mAddedBadge.setText(list.size() + " 个");
        mAddedEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        mAddedContainer.removeAllViews();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) mAddedContainer.addView(Ui.indentedDivider(this));
            mAddedContainer.addView(buildAppRow(list.get(i), false));
        }
    }

    private void renderExcluded() {
        List<String> list = mConfig.excludedList();
        mExcludedBadge.setText(list.size() + " 个");
        mExcludedEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        mExcludedContainer.removeAllViews();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) mExcludedContainer.addView(Ui.indentedDivider(this));
            mExcludedContainer.addView(buildAppRow(list.get(i), true));
        }
    }

    private View buildAppRow(final String pkg, final boolean excluded) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(6), dp(10));

        ImageView icon = new ImageView(this);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        icon.setLayoutParams(iconLp);

        String label;
        boolean installed = true;
        Drawable drawable;
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            drawable = pm.getApplicationIcon(ai);
            CharSequence cs = pm.getApplicationLabel(ai);
            label = cs == null ? pkg : cs.toString();
        } catch (Throwable t) {
            installed = false;
            drawable = getPackageManager().getDefaultActivityIcon();
            label = "未安装的应用";
        }
        icon.setImageDrawable(drawable);
        row.addView(icon);

        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams middleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        middleLp.leftMargin = dp(12);
        middleLp.rightMargin = dp(6);
        middle.setLayoutParams(middleLp);

        TextView name = Ui.text(this, label, 14.5f,
                installed ? getColor(R.color.text_primary) : getColor(R.color.text_secondary), true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        TextView sub = Ui.text(this, installed ? pkg : pkg + "  ·  未安装", 11.5f,
                getColor(R.color.text_secondary), false);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        middle.addView(name);
        middle.addView(sub, Ui.matchWrap(2, this));
        row.addView(middle);

        TextView remove = Ui.text(this, "移除", 13f,
                excluded ? getColor(R.color.danger) : getColor(R.color.accent), true);
        remove.setGravity(Gravity.CENTER);
        remove.setPadding(dp(11), dp(8), dp(11), dp(8));
        remove.setBackground(Ui.ripple(this,
                excluded ? getColor(R.color.danger_soft) : getColor(R.color.accent_soft),
                10f, excluded ? 0x33E5484D : 0x334B5BFF));
        remove.setOnClickListener(v -> {
            if (excluded) {
                mConfig.excluded.remove(pkg);
            } else {
                mConfig.added.remove(pkg);
            }
            persist();
            renderAdded();
            renderExcluded();
            Toast.makeText(this, "已移除 " + pkg, Toast.LENGTH_SHORT).show();
        });
        row.addView(remove);
        return row;
    }

    // ---------------------------------------------------------------------
    // App picker / manual input
    // ---------------------------------------------------------------------

    private void launchPicker(int requestCode, LinkedHashSet<String> selected, String mode) {
        Intent intent = new Intent(this, AppPickerActivity.class);
        intent.putExtra(AppPickerActivity.EXTRA_MODE, mode);
        intent.putStringArrayListExtra(AppPickerActivity.EXTRA_SELECTED, new ArrayList<>(selected));
        startActivityForResult(intent, requestCode);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode != REQ_ADD && requestCode != REQ_EXCLUDE) return;
        ArrayList<String> result = data.getStringArrayListExtra(AppPickerActivity.EXTRA_RESULT);
        if (result == null) result = new ArrayList<>();
        LinkedHashSet<String> clean = new LinkedHashSet<>();
        for (String pkg : result) {
            if (Config.isValidPackageName(pkg)) clean.add(pkg);
        }
        if (requestCode == REQ_ADD) {
            mConfig.added.clear();
            for (String pkg : clean) {
                mConfig.excluded.remove(pkg);
                mConfig.added.add(pkg);
            }
        } else {
            mConfig.excluded.clear();
            for (String pkg : clean) {
                mConfig.added.remove(pkg);
                mConfig.excluded.add(pkg);
            }
        }
        persist();
        renderAdded();
        renderExcluded();
    }

    private void showManualInputDialog(final boolean exclude) {
        final EditText input = new EditText(this);
        input.setHint(exclude ? "com.example.player\n每行一个包名，也可用逗号分隔"
                : "com.example.player\n每行一个包名，也可用逗号分隔");
        input.setHintTextColor(getColor(R.color.text_tertiary));
        input.setTextColor(getColor(R.color.text_primary));
        input.setTextSize(14f);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setMinLines(4);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackground(Ui.roundedStroke(getColor(R.color.bg), 14f,
                getColor(R.color.divider), 1f, this));

        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(22), dp(10), dp(22), 0);
        wrap.addView(input, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(exclude ? "手动排除包名" : "手动添加包名")
                .setView(wrap)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String raw = input.getText() == null ? "" : input.getText().toString();
                    String[] tokens = raw.split("[\\s,;，；]+");
                    int addedCount = 0;
                    int invalidCount = 0;
                    for (String token : tokens) {
                        String pkg = token.trim();
                        if (pkg.isEmpty()) continue;
                        if (!Config.isValidPackageName(pkg)) {
                            invalidCount++;
                            continue;
                        }
                        if (exclude) {
                            mConfig.added.remove(pkg);
                            if (mConfig.excluded.add(pkg)) addedCount++;
                        } else {
                            mConfig.excluded.remove(pkg);
                            if (mConfig.added.add(pkg)) addedCount++;
                        }
                    }
                    if (addedCount == 0 && invalidCount == 0) {
                        input.setError("请输入至少一个包名");
                        return;
                    }
                    if (addedCount == 0 && invalidCount > 0) {
                        input.setError("没有有效的包名（示例：com.example.music）");
                        return;
                    }
                    persist();
                    renderAdded();
                    renderExcluded();
                    String msg = (exclude ? "已排除 " : "已添加 ") + addedCount + " 个应用";
                    if (invalidCount > 0) msg += "，忽略 " + invalidCount + " 个无效包名";
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                }));
        dialog.show();
    }

    // ---------------------------------------------------------------------
    // Target app helpers
    // ---------------------------------------------------------------------

    private void updateBridgeStatus() {
        if (mBridgeStatus == null) return;
        boolean bound = WhitelistApp.isServiceBound();
        if (bound) {
            mBridgeStatus.setText("● 同步通道：LSPosed 服务已连接，配置实时生效");
            mBridgeStatus.setTextColor(getColor(R.color.success));
        } else {
            mBridgeStatus.setText("○ 同步通道：等待 LSPosed 服务连接，当前使用 Provider 回退同步");
            mBridgeStatus.setTextColor(getColor(R.color.text_secondary));
        }
    }

    private void updateTargetStatus() {
        if (mTargetStatus == null) return;
        try {
            PackageInfo info = getPackageManager().getPackageInfo(TARGET_PACKAGE, 0);
            mTargetStatus.setText("已安装 · 版本 " + info.versionName
                    + " · 作用域 com.vivo.musicwidgetmix");
            mTargetStatus.setTextColor(getColor(R.color.success));
        } catch (Throwable t) {
            mTargetStatus.setText("未检测到原子随身听，请安装 5.2.0.6");
            mTargetStatus.setTextColor(getColor(R.color.danger));
        }
    }

    private void openTargetEditor() {
        try {
            Intent intent = new Intent();
            intent.setComponent(new ComponentName(TARGET_PACKAGE, TARGET_EDIT_ACTIVITY));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开编辑页，请确认已安装原子随身听", Toast.LENGTH_SHORT).show();
        }
    }

    private void openTargetApp() {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(TARGET_PACKAGE);
            if (launch == null) {
                openTargetEditor();
                return;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开原子随身听", Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(float value) {
        return Ui.dp(this, value);
    }
}
