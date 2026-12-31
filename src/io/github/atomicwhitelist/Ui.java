package io.github.atomicwhitelist;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small programmatic UI toolkit so the module needs no AndroidX dependency. */
final class Ui {
    private Ui() {
    }

    static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, String value, float sp, int color, boolean medium) {
        TextView tv = new TextView(c);
        tv.setText(value);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        tv.setLineSpacing(0f, 1.12f);
        if (medium) tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return tv;
    }

    static GradientDrawable rounded(int color, float radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    static GradientDrawable roundedStroke(int color, float radiusDp, int strokeColor, float strokeDp, Context c) {
        GradientDrawable d = rounded(color, radiusDp, c);
        d.setStroke(dp(c, strokeDp), strokeColor);
        return d;
    }

    static Drawable ripple(Context c, int color, float radiusDp, int rippleColor) {
        Drawable content = rounded(color, radiusDp, c);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    static Drawable rippleStroke(Context c, int color, float radiusDp, int strokeColor,
                                 float strokeDp, int rippleColor) {
        Drawable content = roundedStroke(color, radiusDp, strokeColor, strokeDp, c);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    static LinearLayout card(Context c) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(c.getColor(R.color.surface), 20f, c));
        card.setElevation(dp(c, 1));
        card.setClipToOutline(true);
        return card;
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(c.getColor(R.color.divider));
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f))));
        return v;
    }

    static View indentedDivider(Context c) {
        View v = divider(c);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        lp.setMarginStart(dp(c, 16));
        v.setLayoutParams(lp);
        return v;
    }

    static TextView button(Context c, String label, boolean primary) {
        return button(c, label, primary, false);
    }

    static TextView button(Context c, String label, boolean primary, boolean danger) {
        TextView b = text(c, label, 14.5f, 0, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 48));
        b.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        b.setClickable(true);
        b.setFocusable(true);
        if (primary) {
            b.setTextColor(c.getColor(R.color.surface));
            b.setBackground(ripple(c, c.getColor(R.color.accent), 14f, 0x33FFFFFF));
        } else if (danger) {
            b.setTextColor(c.getColor(R.color.danger));
            b.setBackground(rippleStroke(c, c.getColor(R.color.danger_soft), 14f,
                    c.getColor(R.color.danger_soft), 1f, 0x33E5484D));
        } else {
            b.setTextColor(c.getColor(R.color.accent));
            b.setBackground(ripple(c, c.getColor(R.color.accent_soft), 14f, 0x334B5BFF));
        }
        return b;
    }

    static TextView badge(Context c, String label, int bgColor, int textColor) {
        TextView badge = text(c, label, 11.5f, textColor, true);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
        badge.setBackground(rounded(bgColor, 20f, c));
        return badge;
    }

    static LinearLayout.LayoutParams matchWrap(int topMarginDp, Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, topMarginDp);
        return lp;
    }

    static LinearLayout.LayoutParams wrapWrap(Context c) {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static void setMargins(View v, int leftDp, int topDp, int rightDp, int bottomDp, Context c) {
        ViewGroup.LayoutParams raw = v.getLayoutParams();
        if (raw instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
            lp.setMargins(dp(c, leftDp), dp(c, topDp), dp(c, rightDp), dp(c, bottomDp));
            v.setLayoutParams(lp);
        } else if (raw instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) raw;
            lp.setMargins(dp(c, leftDp), dp(c, topDp), dp(c, rightDp), dp(c, bottomDp));
            v.setLayoutParams(lp);
        }
    }
}
