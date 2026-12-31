package io.github.pete_builds.lawnseat;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.text.LineBreaker;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** The look of the cards: one dark panel, one headline, quiet details, a blue accent. */
class Cards {
    static final int TEXT = 0xFFF4F6FA;
    static final int SOFT = 0xFFB3BDCB;
    static final int ACCENT = 0xFF8FB8FF;
    private static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    /** An empty card, off to the side and see-through until it is shown. */
    static LinearLayout panel(Context c) {
        LinearLayout p = new LinearLayout(c);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(32, 24, 32, 26);
        GradientDrawable back = new GradientDrawable();
        back.setColor(0xEB0E131C);
        back.setCornerRadius(24);
        back.setStroke(2, 0x1FFFFFFF);
        p.setBackground(back);
        p.setAlpha(0);
        p.setTranslationX(32);
        return p;
    }

    /** The small note for a new song: its name and nothing else. */
    static TextView pill(Context c) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTextColor(TEXT);
        t.setTypeface(MEDIUM);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        t.setPadding(26, 14, 26, 14);
        GradientDrawable back = new GradientDrawable();
        back.setColor(0xD90E131C);
        back.setCornerRadius(100);
        back.setStroke(2, 0x1FFFFFFF);
        t.setBackground(back);
        t.setAlpha(0);
        t.setTranslationX(32);
        return t;
    }

    static void show(View v, boolean on) {
        v.animate().alpha(on ? 1 : 0).translationX(on ? 0 : 32).setDuration(on ? 280 : 200).start();
    }

    private static TextView text(LinearLayout p, CharSequence s, float size, int color, Typeface face) {
        TextView t = new TextView(p.getContext());
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        t.setTypeface(face);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1.15f);
        t.setGravity(Gravity.END);
        t.setBreakStrategy(LineBreaker.BREAK_STRATEGY_SIMPLE); // Fill each line before the next.
        return t;
    }

    private static void add(LinearLayout p, View v, int gap) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l.topMargin = p.getChildCount() == 0 ? 0 : gap;
        p.addView(v, l);
    }

    /** A small section name, with a thin line above it when something comes before. */
    static void section(LinearLayout p, String name, float size) {
        if (p.getChildCount() > 0) {
            // A plain view would stretch the card to its limit. An empty text does not.
            View line = new TextView(p.getContext());
            line.setBackgroundColor(0x24FFFFFF);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 2);
            l.topMargin = Math.round(size * 1.2f);
            p.addView(line, l);
        }
        TextView t = text(p, name, Math.max(size * 0.86f, 11), ACCENT, MEDIUM);
        t.setLetterSpacing(0.03f);
        t.setPadding(0, 0, 0, 6);
        add(p, t, Math.round(size * 1.1f));
    }

    static void headline(LinearLayout p, String s, float size) {
        TextView t = text(p, s, size, TEXT, MEDIUM);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        add(p, t, 8);
    }

    static void body(LinearLayout p, CharSequence s, float size) {
        add(p, text(p, s, size, TEXT, REGULAR), 8);
    }

    /** "Set 1  song > song", the set name quieter. */
    static void named(LinearLayout p, String name, CharSequence s, float size) {
        SpannableStringBuilder line = new SpannableStringBuilder(name).append("  ");
        line.setSpan(new ForegroundColorSpan(SOFT), 0, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        body(p, line.append(s), size);
    }

    static void quiet(LinearLayout p, CharSequence s, float size) {
        quiet(p, s, size, Integer.MAX_VALUE);
    }

    /** Wraps at a width, so a long list of names does not widen the whole card. */
    static void quiet(LinearLayout p, CharSequence s, float size, int widest) {
        TextView t = text(p, s, size, SOFT, REGULAR);
        t.setMaxWidth(widest);
        add(p, t, 8);
    }

    /** One name with its value lined up on the right. */
    static LinearLayout row(LinearLayout p, String left, String right, float size, int color) {
        LinearLayout r = new LinearLayout(p.getContext());
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(p, left, size, color, REGULAR);
        name.setSingleLine(true);
        name.setGravity(right.isEmpty() ? Gravity.END : Gravity.START);
        name.setFontFeatureSettings("tnum");
        name.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (!right.isEmpty()) {
            TextView value = text(p, right, size, color, MEDIUM);
            value.setFontFeatureSettings("tnum");
            value.setPadding(28, 0, 0, 0);
            r.addView(value);
        }
        return r;
    }

    /** Rows in one or two columns, read down each column. */
    static void rows(LinearLayout p, List<LinearLayout> rows, int columns) {
        int deep = (rows.size() + columns - 1) / columns;
        for (int i = 0; i < deep; i++) {
            if (columns == 1) {
                add(p, rows.get(i), 8);
                continue;
            }
            LinearLayout pair = new LinearLayout(p.getContext());
            for (int col = 0; col < columns; col++) {
                int at = i + col * deep;
                boolean filled = at < rows.size();
                // An empty view with no set height would take all the height there is.
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(
                        0, filled ? ViewGroup.LayoutParams.WRAP_CONTENT : 1, 1);
                if (col > 0) l.leftMargin = 32;
                pair.addView(filled ? rows.get(at) : new View(p.getContext()), l);
            }
            add(p, pair, 5);
        }
    }
}
