package com.dsh.yunduo.overlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import java.util.Locale;

public class OverlayService extends Service {
    private static final String TAG = "DSH_YUNDUO";
    private static final String CHANNEL = "yunduo_overlay";
    private static final int NOTIF_ID = 4201;
    /** Published by extras/energy_watch.sh from the settings app's last-20km average. */
    private static final String KEY_ENERGY_AVG = "dsh_energy_avg_kwh100";
    public static final String ACTION_TOGGLE_ENERGY = "com.dsh.yunduo.action.TOGGLE_ENERGY";

    private WindowManager wm;
    private View overlay;
    private InfoBarView infoBar;
    private EnergyPanelView energyPanel;
    private float lastRangeKm;
    private float lastEnergyKwh;
    private float lastPowerKw;
    private float lastBaselineKwh100;
    private float lastSocPct;
    private volatile boolean running = true;
    private Thread worker;
    private RangeEngine engine;
    private boolean secureWriteGranted;
    private long lastVoiceSuppressLog;
    private volatile boolean tempProbed;
    private final Handler ui = new Handler(Looper.getMainLooper());
    /** true = white text/dark backdrop; false = black text/light backdrop. */
    private boolean lastUseWhiteText = true;
    /** Theme (not wallpaper) controls the energy card palette. */
    private boolean lastNightTheme = true;

    @Override
    public void onCreate() {
        super.onCreate();
        engine = new RangeEngine(this);
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        secureWriteGranted = checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
        Log.i(TAG, "secureWriteGranted=" + secureWriteGranted);
        suppressVoiceTips();
        startForeground(NOTIF_ID, buildNotification());
        try {
            addOverlay();
        } catch (Throwable t) {
            Log.e(TAG, "addOverlay failed", t);
        }
    }

    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "云朵续航",
                NotificationManager.IMPORTANCE_LOW);
        nm.createNotificationChannel(ch);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("云朵续航空中显示已启用")
                .setContentText("数据直接来自原车 CarPropertyManager")
                .setOngoing(true)
                .build();
    }

    private void addOverlay() {
        if (overlay != null) return;
        lastUseWhiteText = readUseWhiteText();
        lastNightTheme = readNightTheme();
        Log.i(TAG, "palette initial useWhiteText=" + lastUseWhiteText
                + " nightTheme=" + lastNightTheme);
        infoBar = new InfoBarView(this);
        infoBar.setUseWhiteText(lastUseWhiteText);
        infoBar.setPlaceholder("正在读取原车数据 …");

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        // Top-left, immediately after the original launcher's message/info icon.
        // y=29 -> text rows ~36..54 + bar rows ~56..61; the whole block centres
        // on y~48.5, the same centre line as the 96px-tall top bar.
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 205;
        lp.y = 29;
        overlay = infoBar;
        wm.addView(overlay, lp);
    }

    /** Tap the top strip to expand/collapse the original-style energy card below it. */
    private void toggleEnergyPanel() {
        if (energyPanel != null) {
            try { wm.removeView(energyPanel); } catch (Throwable ignored) { }
            energyPanel = null;
            Log.i(TAG, "energy panel closed");
            return;
        }
        EnergyPanelView p = new EnergyPanelView(this);
        p.setLightPalette(!lastNightTheme);
        p.setValues(lastRangeKm, lastEnergyKwh, lastPowerKw,
                lastBaselineKwh100, lastSocPct);
        p.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                toggleEnergyPanel();
            }
        });
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 205;
        lp.y = 80;
        try {
            wm.addView(p, lp);
            energyPanel = p;
            Log.i(TAG, "energy panel opened");
        } catch (Throwable t) {
            energyPanel = null;
            Log.e(TAG, "energy panel add failed", t);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_TOGGLE_ENERGY.equals(intent.getAction())) {
            ui.post(new Runnable() {
                @Override public void run() {
                    toggleEnergyPanel();
                }
            });
            return START_STICKY;
        }
        if (worker == null || !worker.isAlive()) {
            running = true;
            worker = new Thread(new Runnable() {
                @Override public void run() { loop(); }
            }, "dsh-range-reader");
            worker.start();
        }
        return START_STICKY;
    }

    private void loop() {
        CarReader reader = new CarReader();
        int failures = 0;
        while (running) {
            try {
                if (!reader.isConnected()) {
                    reader.connect(OverlayService.this);
                    failures = 0;
                }
                CarReader.Snapshot s = reader.read();
                if (!tempProbed) {
                    tempProbed = true;
                    Log.i(TAG, "TEMP_PROBE" + reader.probeTemperatures());
                }
                final float settingsAvgKwh100 = readSettingsEnergyAvg();
                final RangeEngine.State state = engine.update(s, settingsAvgKwh100);
                final float power = s.powerKw();
                final float socPct = s.socPct >= 0f
                        ? s.socPct
                        : state.energyKwh / 43.4f * 100f;
                final int uiMode = getResources().getConfiguration().uiMode;
                final boolean nightTheme = (uiMode & Configuration.UI_MODE_NIGHT_MASK)
                        == Configuration.UI_MODE_NIGHT_YES;
                int wallpaperDark = 0;
                try {
                    wallpaperDark = Settings.Global.getInt(getContentResolver(),
                            "dsh_theme_statusbar_dark", 0);
                } catch (Throwable ignored) { }
                final int wallpaperDarkValue = wallpaperDark;
                int topbarWhite = -1;
                try {
                    topbarWhite = Settings.Global.getInt(getContentResolver(),
                            "dsh_topbar_text_white", -1);
                } catch (Throwable ignored) { }
                final int topbarWhiteValue = topbarWhite;
                // The system top-bar font follows the wallpaper, not the day/night theme:
                // e.g. dark theme + white wallpaper still shows black system text.
                // Prefer the actual SystemUI Clock text color (published by Frida), which
                // also covers split-screen/map dark backgrounds; fall back to wallpaper flag.
                final boolean useWhiteText = topbarWhiteValue >= 0
                        ? topbarWhiteValue == 1
                        : wallpaperDarkValue == 1;
                suppressVoiceTips();
                Log.i(TAG, String.format(Locale.US,
                        "display: %.0fkm %.1fkWh %.1fkW %.1fV | today %.1fkm/%.1fkWh baseline %.4f%s soc %.0f",
                        state.rangeKm, state.energyKwh, power, s.lowVoltageV,
                        state.todayDistanceKm, state.todayEnergyKwh, state.baselineKwh100,
                        settingsAvgKwh100 > 0f ? "[settings]" : "[50km-fallback]",
                        socPct));
                ui.post(new Runnable() {
                    @Override public void run() {
                        lastRangeKm = state.rangeKm;
                        lastEnergyKwh = state.energyKwh;
                        lastPowerKw = power;
                        lastBaselineKwh100 = state.baselineKwh100;
                        lastSocPct = socPct;
                        boolean themeChanged = false;
                        if (useWhiteText != lastUseWhiteText) {
                            lastUseWhiteText = useWhiteText;
                            themeChanged = true;
                        }
                        if (nightTheme != lastNightTheme) {
                            lastNightTheme = nightTheme;
                            themeChanged = true;
                        }
                        if (themeChanged) {
                            Log.i(TAG, "palette useWhiteText=" + useWhiteText
                                    + " nightTheme=" + nightTheme
                                    + " uiMode=" + uiMode
                                    + " wallpaperDark=" + wallpaperDarkValue
                                    + " topbarWhite=" + topbarWhiteValue);
                        }
                        if (infoBar != null) {
                            infoBar.setUseWhiteText(useWhiteText);
                            infoBar.setValues(state.rangeKm, state.energyKwh, power,
                                    s.lowVoltageV, state.energyKwh / 43.4f);
                        }
                        if (energyPanel != null) {
                            energyPanel.setLightPalette(!nightTheme);
                            energyPanel.setValues(state.rangeKm, state.energyKwh, power,
                                    state.baselineKwh100, socPct);
                        }
                        if (overlay != null) overlay.setVisibility(View.VISIBLE);
                    }
                });
                failures = 0;
            } catch (Throwable t) {
                failures++;
                Log.e(TAG, "reader loop error (" + failures + ")", t);
                reader.disconnect();
                if (failures == 1) {
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (infoBar != null) infoBar.setPlaceholder("原车数据连接中 …");
                        }
                    });
                }
            }
            try { Thread.sleep(1000); } catch (InterruptedException e) { break; }
            if (failures > 0) {
                try { Thread.sleep(Math.min(5000, failures * 1000L)); } catch (InterruptedException e) { break; }
            }
        }
        reader.disconnect();
    }

    /**
     * The top-bar text color follows the current wallpaper regardless of day/night
     * theme: statusBarDarkMode 0 = bright wallpaper -> black text, 1 = dark wallpaper
     * -> white text. It is published to Settings.Global by dsh_theme_watch.
     */
    private boolean readUseWhiteText() {
        try {
            int topbarWhite = Settings.Global.getInt(getContentResolver(),
                    "dsh_topbar_text_white", -1);
            if (topbarWhite == 0 || topbarWhite == 1) return topbarWhite == 1;
        } catch (Throwable ignored) { }
        int wallpaperDark = 0;
        try {
            wallpaperDark = Settings.Global.getInt(getContentResolver(),
                    "dsh_theme_statusbar_dark", 0);
        } catch (Throwable ignored) { }
        return wallpaperDark == 1;
    }

    /** The original desktop cards follow day/night theme, independently of wallpaper. */
    private boolean readNightTheme() {
        try {
            int uiMode = getResources().getConfiguration().uiMode;
            if ((uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES) {
                return true;
            }
        } catch (Throwable ignored) { }
        try {
            return Settings.Secure.getInt(getContentResolver(), "ui_night_mode", 0) == 2;
        } catch (Throwable ignored) { }
        return false;
    }

    /**
     * Read the settings app's "平均电耗" (last-20km average, 2 decimals shown in
     * Settings -> 能量中心). energy_watch.sh copies it from the settings Room DB
     * into Settings.Global dsh_energy_avg_kwh100. Returns 0 when unavailable,
     * which makes RangeEngine use its own 50km weighted fallback.
     */
    private float readSettingsEnergyAvg() {
        try {
            String raw = Settings.Global.getString(getContentResolver(), KEY_ENERGY_AVG);
            if (raw != null) {
                float v = Float.parseFloat(raw.trim());
                if (v > 0f && v < 100f) return v;
            }
        } catch (Throwable ignored) { }
        return 0f;
    }

    /**
     * The stock launcher's XiaoQi voice engine shows an idle "试试说..." bubble at
     * this exact top-left spot. Its own gate is Settings.Global
     * "sys.sgmw.statusbar_state" == 1 (checked by
     * StatusBarWindowManager.showStatusBarWindow). The framework resets the value
     * to 1 on boot, so the reader loop puts it back to 0 once we have
     * WRITE_SECURE_SETTINGS as a privileged app.
     */
    private void suppressVoiceTips() {
        if (!secureWriteGranted) return;
        try {
            int v = Settings.Global.getInt(getContentResolver(), "sys.sgmw.statusbar_state", 1);
            if (v != 0) {
                Settings.Global.putInt(getContentResolver(), "sys.sgmw.statusbar_state", 0);
                Log.i(TAG, "sys.sgmw.statusbar_state " + v + " -> 0 (voice tip hidden)");
            }
        } catch (Throwable t) {
            long now = System.currentTimeMillis();
            if (now - lastVoiceSuppressLog > 30000) {
                lastVoiceSuppressLog = now;
                Log.e(TAG, "suppressVoiceTips failed", t);
            }
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        if (overlay != null && wm != null) {
            try { wm.removeView(overlay); } catch (Throwable ignored) { }
            overlay = null;
        }
        if (energyPanel != null && wm != null) {
            try { wm.removeView(energyPanel); } catch (Throwable ignored) { }
            energyPanel = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
