package com.dsh.yunduo.overlay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/**
 * Reproduces the third-party launcher's top-left power strip:
 *
 *   [battery-stack] 165KM  21.1kWh   Pwr 0.3kW  [battery] 14.0V
 *                   ────────────────
 *                   green / gray SOC bar
 *
 * Drawn transparently (no card) so it sits directly on the original launcher's
 * top bar, right after the message/information icon.
 */
public final class InfoBarView extends View {
    private static final int C_TEXT = 0xFFE8E9EA;
    private static final int C_SUBTEXT = 0xFFE8E9EA;
    private static final int C_GREEN = 0xFF41BA41;
    private static final int C_GRAY = 0xFFD5D8DB;
    private static final int C_TEXT_DAY = 0xFF171C27;
    private static final int C_GREEN_DAY = 0xFF20A653;
    private static final int C_GRAY_DAY = 0x66202A3B;
    private static final float RANGE_BIG_SIZE = 23f;
    private static final float RANGE_SMALL_SIZE = 13f;
    private static final float WIDTH = 435f;
    private static final float HEIGHT = 40f;
    private static final float TEXT_START = 58f;
    private static final float BASELINE = 26f;
    // The small range/energy text is top-aligned with the other top-bar text
    // (row 36). Its bottom is row 51; leave a real 4px gap (rows 52-55) before
    // the original-style 8px bar starting at row 56.
    private static final float RANGE_BASELINE = BASELINE - 3f;
    private static final float BAR_TOP = 27f;
    private static final float BAR_HEIGHT = 8f;
    /**
     * C2e layout (search + avatar kept in their original positions):
     * overlay starts at screen x=205 (width 435, ending exactly at x=640).
     * The traction-battery group is left in its original local coordinates,
     * so its ink starts at screen x~206. The PWR group and 12V battery group
     * are scaled to 73% via canvas transforms and placed at screen x~431..513
     * and ~524..603, with their bottom edges aligned to the SOC bar bottom
     * y=63. Their source positions below are the original 273px-window
     * coordinates (x509..621 and x659..768, bright bottom y54/y56, y=29 top).
     */
    private static final float LOW_BATTERY_GROUP_X = 388f;
    private static final float PWR_SCALE = 83f / 113f;
    private static final float PWR_SHIFT_X = 227f - PWR_SCALE * (509f - 273f);
    private static final float PWR_SHIFT_Y = 34f - PWR_SCALE * (54f - 29f);
    private static final float LOW_SCALE = 80f / 110f;
    private static final float LOW_SHIFT_X = 320f - LOW_SCALE * (659f - 273f);
    private static final float LOW_SHIFT_Y = 34f - LOW_SCALE * (56f - 29f);
    // Fixed origin of the PWR drawing in the original 273px-window coordinate
    // system (afterEnergy+20 when the range/energy strings are 110/16.6).
    // Keeping this fixed stops PWR/12V from drifting left when the range or
    // energy text becomes narrower; the right blank stays ~36px.
    private static final float PWR_SOURCE_LOCAL_X = 234f;

    private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Typeface montserrat;

    private boolean hasData = false;
    private float rangeKm;
    private float energyKwh;
    private float powerKw;
    private float lowVoltageV;
    private float fraction;
    private String placeholder = "正在读取原车数据 …";
    private boolean useWhiteText = true;
    private int barTrackColor = C_GRAY;
    private int barFillColor = C_GREEN;

    public InfoBarView(Context context) {
        super(context);
        Typeface tf;
        try {
            tf = Typeface.createFromAsset(context.getAssets(), "montserrat_regular.otf");
        } catch (Throwable t) {
            tf = Typeface.create("sans-serif", Typeface.NORMAL);
        }
        montserrat = tf;
        big.setColor(C_TEXT);
        big.setTextSize(27f);
        big.setTypeface(montserrat);
        big.setShadowLayer(3f, 0f, 1f, 0xAA000000);
        small.setColor(C_SUBTEXT);
        small.setTextSize(15f);
        small.setTypeface(montserrat);
        small.setShadowLayer(3f, 0f, 1f, 0xAA000000);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2.4f);
        stroke.setColor(C_TEXT);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(C_TEXT);
        barPaint.setStyle(Paint.Style.FILL);
        hasData = false;
        applyPalette();
    }

    /** true = white text (night or dark wallpaper); false = black text (bright day wallpaper). */
    public void setUseWhiteText(boolean white) {
        if (this.useWhiteText == white) return;
        this.useWhiteText = white;
        applyPalette();
        invalidate();
    }

    private void applyPalette() {
        int c = useWhiteText ? C_TEXT : C_TEXT_DAY;
        int shadow = useWhiteText ? 0xAA000000 : 0x99FFFFFF;
        big.setColor(c);
        small.setColor(c);
        stroke.setColor(c);
        fillPaint.setColor(c);
        big.setShadowLayer(3f, 0f, 1f, shadow);
        small.setShadowLayer(3f, 0f, 1f, shadow);
        barTrackColor = useWhiteText ? C_GRAY : C_GRAY_DAY;
        barFillColor = useWhiteText ? C_GREEN : C_GREEN_DAY;
    }

    public void setPlaceholder(String text) {
        placeholder = text;
        hasData = false;
        invalidate();
    }

    public void setValues(float rangeKm, float energyKwh, float powerKw,
                          float lowVoltageV, float socFraction) {
        this.rangeKm = rangeKm;
        this.energyKwh = energyKwh;
        this.powerKw = powerKw;
        this.lowVoltageV = lowVoltageV;
        this.fraction = Math.max(0f, Math.min(1f, socFraction));
        this.hasData = true;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(Math.round(WIDTH), Math.round(HEIGHT));
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (!hasData) {
            big.setTextSize(24f);
            c.drawText(placeholder, 4f, 28f, big);
            big.setTextSize(27f);
            return;
        }

        // battery-stack icon (traction battery)
        drawBatteryStack(c, 2f, 4f);

        float x = TEXT_START;
        big.setTextSize(RANGE_BIG_SIZE);
        small.setTextSize(RANGE_SMALL_SIZE);
        x = drawBigSmall(c, x, String.format(Locale.US, "%d", Math.round(rangeKm)), "KM", RANGE_BASELINE);
        x += 15f;
        x = drawBigSmall(c, x, String.format(Locale.US, "%.1f", energyKwh), "kWh", RANGE_BASELINE);
        float afterEnergy = x;
        big.setTextSize(27f);
        small.setTextSize(15f);

        // SOC bar: left/right edges exactly match the range + energy text width.
        float barWidth = afterEnergy - TEXT_START;
        rect.set(TEXT_START, BAR_TOP, TEXT_START + barWidth, BAR_TOP + BAR_HEIGHT);
        barPaint.setColor(barTrackColor);
        c.drawRoundRect(rect, 4f, 4f, barPaint);
        if (fraction > 0f && barWidth > 4f) {
            c.save();
            c.clipRect(TEXT_START, BAR_TOP - 1f, TEXT_START + barWidth * fraction, BAR_TOP + BAR_HEIGHT + 1f);
            barPaint.setColor(barFillColor);
            c.drawRoundRect(rect, 4f, 4f, barPaint);
            c.restore();
        }

        // C2e: PWR group scaled to 73%, bottom aligned to the SOC bar bottom.
        c.save();
        c.translate(PWR_SHIFT_X, PWR_SHIFT_Y);
        c.scale(PWR_SCALE, PWR_SCALE);
        float pwrX = PWR_SOURCE_LOCAL_X;
        // "P" large with subscript "WR"
        c.drawText("P", pwrX, BASELINE, big);
        pwrX += big.measureText("P");
        small.setTextSize(12f);
        c.drawText("WR", pwrX, BASELINE, small);
        pwrX += small.measureText("WR") + 9f;
        small.setTextSize(15f);
        drawBigSmall(c, pwrX, String.format(Locale.US, "%.1f", powerKw), "kW");
        c.restore();
        big.setTextSize(27f);
        small.setTextSize(15f);

        // C2e: 12V battery + voltage group, also scaled to 73% and bottom aligned.
        c.save();
        c.translate(LOW_SHIFT_X, LOW_SHIFT_Y);
        c.scale(LOW_SCALE, LOW_SCALE);
        float lowX = LOW_BATTERY_GROUP_X; // original 273px-window coordinate
        drawLowBatteryIcon(c, lowX, 5f);
        lowX += 39f;
        drawBigSmall(c, lowX, String.format(Locale.US, "%.1f", lowVoltageV), "V");
        c.restore();
        big.setTextSize(27f);
        small.setTextSize(15f);
    }

    private float drawBigSmall(Canvas c, float x, String bigText, String smallText) {
        return drawBigSmall(c, x, bigText, smallText, BASELINE);
    }

    private float drawBigSmall(Canvas c, float x, String bigText, String smallText, float baseline) {
        c.drawText(bigText, x, baseline, big);
        x += big.measureText(bigText) + 1f;
        c.drawText(smallText, x, baseline, small);
        return x + small.measureText(smallText);
    }

    private void drawBatteryStack(Canvas c, float left, float top) {
        // Match the third-party icon: one front battery (30x19) with two
        // battery cards peeking out to the bottom-right. The back cards are
        // clipped against the front rectangle so their strokes never show
        // through the transparent middle of the front battery.
        float w = 30f, h = 19f;
        c.save();
        c.clipOutRect(left, top, left + w, top + h);
        for (int i = 2; i >= 1; i--) {
            float off = i * 4f;
            rect.set(left + off, top + off, left + off + w, top + off + h);
            c.drawRoundRect(rect, 2f, 2f, stroke);
        }
        c.restore();

        rect.set(left, top, left + w, top + h);
        c.drawRoundRect(rect, 2f, 2f, stroke);

        // minus on the left, plus on the right
        float cy = top + h / 2f;
        c.drawLine(left + 6f, cy, left + 13f, cy, stroke);
        float px = left + 23f;
        c.drawLine(px - 3.5f, cy, px + 3.5f, cy, stroke);
        c.drawLine(px, cy - 3.5f, px, cy + 3.5f, stroke);
    }

    private void drawLowBatteryIcon(Canvas c, float left, float top) {
        // Match the third-party 12V icon: a 31x18 body with two little
        // terminal posts on TOP (not a terminal nub on the side).
        rect.set(left + 4f, top, left + 12f, top + 4.5f);
        c.drawRoundRect(rect, 1f, 1f, fillPaint);
        rect.set(left + 19f, top, left + 27f, top + 4.5f);
        c.drawRoundRect(rect, 1f, 1f, fillPaint);

        rect.set(left, top + 4f, left + 31f, top + 22f);
        c.drawRoundRect(rect, 3f, 3f, stroke);

        float cy = top + 13f;
        c.drawLine(left + 5f, cy, left + 12f, cy, stroke);
        float px = left + 22f;
        c.drawLine(px - 3.5f, cy, px + 3.5f, cy, stroke);
        c.drawLine(px, cy - 4.5f, px, cy + 4.5f, stroke);
    }
}
