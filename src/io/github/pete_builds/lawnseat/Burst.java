package io.github.pete_builds.lawnseat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** A pick was played. Mine: hearts flood the screen and fireworks go off. Someone else's: a
 *  balloon with their name floats up the right side, with a few claps. */
class Burst extends View {
    private static final String[] FACES = {"\u2764\uFE0F", "\uD83D\uDC99", "\uD83C\uDF89", "\uD83C\uDFB6", "\uD83D\uDC4F",
            "\uD83C\uDF88"};
    private static final int CLAP = 4;
    private static final int BALLOON = 5; // Not in my flood.
    private static final int LANES = 3;
    private static final int[] SPARKS = {0xFF8FB8FF, 0xFFFF6B7A, 0xFFFFFFFF, 0xFFC79BFF};
    private static final float SECONDS = 6.5f;
    private static final int FLOATERS = 70;
    private static final int SHELLS = 6;
    private static final int RAYS = 26;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Random random = new Random();
    private final Bitmap[] faces = new Bitmap[FACES.length];
    /** Per floater: start time, x, rise time, size, sway, face. */
    private final List<float[]> floaters = new ArrayList<>();
    /** Player names, one per balloon, in the same form as a floater. */
    private final Map<String, float[]> balloons = new LinkedHashMap<>();
    /** Per firework: start time, x, y, reach, color. */
    private final List<float[]> shells = new ArrayList<>();
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator clock;
    private float now;

    Burst(Context c) {
        super(c);
        setVisibility(GONE);
        label.setColor(Cards.TEXT);
        label.setTextSize(32);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Cards.MEDIUM);
        label.setShadowLayer(6, 0, 2, 0xE6000000);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(80);
        for (int i = 0; i < FACES.length; i++) {
            // Drawn once as pictures: drawing emoji as text every frame is slow on a TV.
            faces[i] = Bitmap.createBitmap(112, 112, Bitmap.Config.ARGB_8888);
            new Canvas(faces[i]).drawText(FACES[i], 6, 84, p);
        }
    }

    void go(boolean mine, List<String> others) {
        stop();
        floaters.clear();
        shells.clear();
        balloons.clear();
        int w = getRootView().getWidth();
        int h = getRootView().getHeight();
        for (int i = 0; mine && i < FLOATERS; i++) {
            floaters.add(new float[] {random.nextFloat() * 3.2f, random.nextFloat() * w,
                    2.2f + random.nextFloat() * 1.1f, 0.45f + random.nextFloat() * 0.65f,
                    20 + random.nextFloat() * 50, random.nextInt(BALLOON)});
        }
        for (int i = 0; mine && i < SHELLS; i++) {
            shells.add(new float[] {i * 0.65f, w * (0.12f + random.nextFloat() * 0.76f),
                    h * (0.14f + random.nextFloat() * 0.32f), 170 + random.nextFloat() * 130, i % SPARKS.length});
        }
        for (int i = 0; i < others.size(); i++) {
            float x = w - 220 - (i % LANES) * 290;
            float start = (i / LANES) * 0.9f + (i % LANES) * 0.25f;
            balloons.put(others.get(i), new float[] {start, x, 4, 1.15f, 12, BALLOON});
            for (int j = 0; !mine && j < 3; j++) {
                floaters.add(new float[] {start + random.nextFloat(), x - 130 + random.nextFloat() * 260,
                        2.6f + random.nextFloat(), 0.4f + random.nextFloat() * 0.25f, 18, CLAP});
            }
        }
        float seconds = Math.max(mine ? SECONDS : 0, others.isEmpty() ? 0 : 5 + (others.size() - 1) / LANES * 0.9f);
        setVisibility(VISIBLE);
        clock = ValueAnimator.ofFloat(0, seconds);
        clock.setDuration(Math.round(seconds * 1000));
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(a -> {
            now = (float) a.getAnimatedValue();
            invalidate();
        });
        clock.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                setVisibility(GONE);
            }
        });
        clock.start();
    }

    void stop() {
        if (clock != null) clock.cancel();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (clock == null) return;
        for (float[] s : shells) {
            float t = (now - s[0]) / 1.5f;
            if (t <= 0 || t >= 1) continue;
            float reach = s[3] * (1 - (1 - t) * (1 - t) * (1 - t));
            paint.setColor(SPARKS[(int) s[4]]);
            paint.setAlpha(Math.round(255 * (1 - t * t)));
            for (int i = 0; i < RAYS; i++) {
                double turn = Math.PI * 2 * i / RAYS;
                float far = i % 2 == 0 ? reach : reach * 0.62f;
                c.drawCircle(s[1] + (float) Math.cos(turn) * far,
                        s[2] + (float) Math.sin(turn) * far + 90 * t * t, 7 - 4 * t, paint);
            }
        }
        for (float[] f : floaters) rise(c, f, null);
        for (Map.Entry<String, float[]> b : balloons.entrySet()) rise(c, b.getValue(), b.getKey());
    }

    private void rise(Canvas c, float[] f, String name) {
        float t = (now - f[0]) / f[2];
        if (t <= 0 || t >= 1) return;
        int alpha = Math.round(255 * Math.min(1, (1 - t) * 2.5f));
        paint.setAlpha(alpha);
        float x = f[1] + (float) Math.sin(t * 7 + f[1]) * f[4];
        float y = getHeight() + 60 - t * getHeight() * (name == null ? 0.95f : 0.8f);
        c.save();
        c.translate(x, y);
        c.scale(f[3], f[3]);
        c.drawBitmap(faces[(int) f[5]], -56, -56, paint);
        c.restore();
        if (name == null) return;
        label.setAlpha(alpha);
        c.drawText(name, x, y + 84, label);
    }
}
