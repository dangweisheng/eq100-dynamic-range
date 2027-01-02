package com.dsh.yunduo.overlay;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/**
 * Expandable energy card, styled after the original Settings -> 车辆 -> 能量 page:
 * dark blue-purple rounded card, white numbers, muted labels and a green SOC bar.
 * It hangs directly below the top range strip and is toggled by tapping that strip.
 */
public final class EnergyPanelView extends View {
    public static final float WIDTH = 435f;
    public static final float HEIGHT = 260f;

    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint title = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint value = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unit = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barBg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final LinearGradient darkGradient;
    private final LinearGradient lightGradient;

    private float rangeKm;
    private float energyKwh;
    private float powerKw;
    private float baselineKwh100;
    private float socPct;
    private boolean lightPalette = false;

    public EnergyPanelView(Context context) {
        super(context);
        setBackground(null);
        setClickable(true);
        setFocusable(false);

        darkGradient = new LinearGradient(0f, 0f, 0f, HEIGHT,
                Color.rgb(57, 59, 90), Color.rgb(42, 44, 66), Shader.TileMode.CLAMP);
        lightGradient = new LinearGradient(0f, 0f, 0f, HEIGHT,
                Color.rgb(249, 251, 255), Color.rgb(227, 234, 246), Shader.TileMode.CLAMP);
        bg.setShader(darkGradient);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1.2f);
        line.setStrokeWidth(1.1f);

        Typeface plain = Typeface.create("sans-serif", Typeface.NORMAL);
        Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);

        title.setTypeface(medium);
        title.setTextSize(20f);
        hint.setTypeface(plain);
        hint.setTextSize(12.5f);
        hint.setTextAlign(Paint.Align.RIGHT);

        label.setTypeface(plain);
        label.setTextSize(14.2f);

        value.setTypeface(medium);
        unit.setTypeface(plain);
        unit.setTextSize(13f);
        applyPalette();
    }

    /** true = light card/dark text for bright day wallpapers; false = original dark card. */
    public void setLightPalette(boolean light) {
        if (this.lightPalette == light) return;
        this.lightPalette = light;
        applyPalette();
        invalidate();
    }

    private void applyPalette() {
        if (lightPalette) {
            bg.setShader(lightGradient);
            border.setColor(0xFFC7D1E4);
            line.setColor(0xFFC4CCDF);
            title.setColor(0xFF1B2232);
            hint.setColor(0xFF77819B);
            label.setColor(0xFF56607A);
            value.setColor(0xFF101724);
            unit.setColor(0xFF5A6480);
            barBg.setColor(0xFFC3CCDD);
            barFill.setColor(0xFF20B25C);
            accent.setColor(0xFF576BCE);
        } else {
            bg.setShader(darkGradient);
            border.setColor(0x70484968);
            line.setColor(0x664B5379);
            title.setColor(0xFFF2F4FF);
            hint.setColor(0xFF9DA6C7);
            label.setColor(0xFFABB3D0);
            value.setColor(0xFFF6F8FF);
            unit.setColor(0xFFAEB6D1);
            barBg.setColor(0xFF555E86);
            barFill.setColor(0xFF3FD08B);
            accent.setColor(0xFF7F8DE0);
        }
    }

    /** socPct may be negative: caller could not read it and has already supplied a fallback. */
    public void setValues(float rangeKm, float energyKwh, float powerKw,
                          float baselineKwh100, float socPct) {
        this.rangeKm = rangeKm;
        this.energyKwh = energyKwh;
        this.powerKw = powerKw;
        this.baselineKwh100 = baselineKwh100;
        this.socPct = Math.max(0f, Math.min(100f, socPct));
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(Math.round(WIDTH), Math.round(HEIGHT));
    }

    private void drawValueWithUnit(Canvas c, String v, String u, float x, float baseline) {
        value.setTextSize(34f);
        c.drawText(v, x, baseline, value);
        float w = value.measureText(v);
        c.drawText(u, x + w + 5f, baseline, unit);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        final float w = WIDTH;
        final float h = HEIGHT;

        c.drawRoundRect(new RectF(0.6f, 0.6f, w - 0.6f, h - 0.6f), 18f, 18f, bg);
        c.drawRoundRect(new RectF(0.8f, 0.8f, w - 0.8f, h - 0.8f), 18f, 18f, border);

        label.setTextAlign(Paint.Align.LEFT);
        unit.setTextAlign(Paint.Align.LEFT);

        // Header
        c.drawText("能量", 24f, 37f, title);
        c.drawRoundRect(new RectF(24f, 43f, 58f, 45.3f), 1.1f, 1.1f, accent);
        c.drawText("点卡片收起", w - 24f, 34f, hint);

        c.drawRect(24f, 52f, w - 24f, 52f + 1.1f, line);

        // --- Top row: 百公里电耗 / 瞬时功率 ---------------------------------
        c.drawText("百公里电耗", 24f, 80f, label);
        // Same 2-decimal format as Settings -> 能量中心 -> 平均电耗.
        drawValueWithUnit(c, String.format(Locale.US, "%.2f", baselineKwh100),
                "kWh/100km", 24f, 119f);

        c.drawText("瞬时功率", 280f, 80f, label);
        drawValueWithUnit(c, String.format(Locale.US, "%.1f", powerKw),
                "kW", 280f, 119f);

        c.drawRect(24f, 133f, w - 24f, 133f + 1.1f, line);

        // --- Middle row: 剩余续航 / 电池电量 --------------------------------
        c.drawText("剩余续航", 24f, 162f, label);
        value.setTextSize(30f);
        c.drawText(String.format(Locale.US, "%.0f", rangeKm), 24f, 198f, value);
        c.drawText("km", 24f + value.measureText(String.format(Locale.US, "%.0f", rangeKm)) + 5f,
                198f, unit);

        c.drawText("电池电量", 280f, 162f, label);
        value.setTextSize(30f);
        String e = String.format(Locale.US, "%.1f", energyKwh);
        c.drawText(e, 280f, 198f, value);
        c.drawText("kWh", 280f + value.measureText(e) + 5f, 198f, unit);

        c.drawRect(24f, 213f, w - 24f, 214.1f, line);

        // --- Bottom row: SOC text + green bar ------------------------------
        String s = String.format(Locale.US, "%.0f%%", socPct);
        c.drawText("电池 SOC", 24f, 237f, label);
        value.setTextSize(19f);
        c.drawText(s, w - 24f - value.measureText(s), 238f, value);

        RectF bar = new RectF(24f, 243f, w - 24f, 253f);
        c.drawRoundRect(bar, 5f, 5f, barBg);
        float fraction = socPct / 100f;
        if (fraction > 0f) {
            c.save();
            c.clipRect(bar.left, bar.top, bar.left + bar.width() * fraction, bar.bottom);
            c.drawRoundRect(bar, 5f, 5f, barFill);
            c.restore();
        }
    }
}
