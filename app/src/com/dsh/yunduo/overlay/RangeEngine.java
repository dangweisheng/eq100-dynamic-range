package com.dsh.yunduo.overlay;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Energy / dynamic-range calculation and trip accumulator.
 *
 * Baseline source: the head-unit settings app's average consumption
 * (Settings -> 能量中心 -> 平均电耗, last 20 km average), published by the
 * root helper extras/energy_watch.sh as Settings.Global dsh_energy_avg_kwh100
 * and passed in by OverlayService. The old 50 km weighted window is kept and
 * persisted only as a fallback when that setting is absent/invalid.
 */
public final class RangeEngine {
    private static final float CAPACITY_KWH = 43.4f;
    private static final float INITIAL_BASELINE = 12.8f;   // kWh/100km (near-50km weighted average)
    private static final float WINDOW_KM = 50.0f;
    private final SharedPreferences sp;

    public static final class State {
        public float rangeKm;
        public float energyKwh;
        public float baselineKwh100;
        public float todayDistanceKm;
        public float todayEnergyKwh;
    }

    public RangeEngine(Context ctx) {
        sp = ctx.getSharedPreferences("range_state", Context.MODE_PRIVATE);
        if (!sp.contains("capacity_kwh")) {
            sp.edit()
                    .putFloat("capacity_kwh", CAPACITY_KWH)
                    .putFloat("baseline", INITIAL_BASELINE)
                    .putFloat("win_dist", WINDOW_KM)
                    .putFloat("win_energy", WINDOW_KM * INITIAL_BASELINE / 100f)
                    .putString("today_date", today())
                    .putFloat("today_dist", 70.59375f)
                    .putFloat("today_energy", 11.1f)
                    .apply();
        }
    }

    private static String today() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    /**
     * @param settingsBaselineKwh100 Settings -> 能量中心 average consumption
     *                               (kWh/100km, last 20km) read from
     *                               Settings.Global dsh_energy_avg_kwh100;
     *                               <= 0 means unavailable -> use the old
     *                               50 km weighted fallback.
     */
    public State update(CarReader.Snapshot s, float settingsBaselineKwh100) {
        SharedPreferences.Editor ed = sp.edit();
        String date = today();
        // A pending Editor is not visible through sp.getFloat(). Decide the
        // reset BEFORE reading, otherwise the reset is overwritten at the end
        // of this method by the stale values read from SharedPreferences.
        boolean newDay = !date.equals(sp.getString("today_date", ""));
        float todayDist = newDay ? 0f : sp.getFloat("today_dist", 0f);
        float todayEnergy = newDay ? 0f : sp.getFloat("today_energy", 0f);
        float winDist = sp.getFloat("win_dist", 0f);
        float winEnergy = sp.getFloat("win_energy", 0f);

        if (sp.contains("last_odo") && sp.contains("last_energy")) {
            float dOdo = s.odometerKm - sp.getFloat("last_odo", s.odometerKm);
            float dEnergy = sp.getFloat("last_energy", s.energyKwh) - s.energyKwh;
            if (dOdo > 0.001f && dOdo < 5f) {
                todayDist += dOdo;
                winDist += dOdo;
                // Net energy change while actually driving. A rise (regen or
                // a noisy BMS reading that fell and then rose again) must
                // cancel against the earlier fall; otherwise every wobble
                // inflates the consumption permanently.
                if (dEnergy > -15f && dEnergy < 15f) {
                    todayEnergy += dEnergy;
                    winEnergy += dEnergy;
                }
            }
            if (winDist > WINDOW_KM) {
                // Proportional forgetting approximates a 50 km FIFO window.
                float k = WINDOW_KM / winDist;
                winDist = WINDOW_KM;
                winEnergy *= k;
            }
        }
        if (todayEnergy < 0f) todayEnergy = 0f;
        if (winEnergy < 0f) winEnergy = 0f;
        ed.putString("today_date", date)
                .putFloat("last_odo", s.odometerKm)
                .putFloat("last_energy", s.energyKwh)
                .putFloat("today_dist", todayDist)
                .putFloat("today_energy", todayEnergy)
                .putFloat("win_dist", winDist)
                .putFloat("win_energy", winEnergy);
        if (winDist >= 3f && winEnergy > 0f) {
            ed.putFloat("baseline", winEnergy / winDist * 100f);
        }
        ed.apply();

        State st = new State();
        st.energyKwh = s.energyKwh;
        // Prefer the value shown by Settings -> 能量中心. Only when the
        // helper/setting is unavailable use the locally computed 50km value.
        float fallback = sp.getFloat("baseline", INITIAL_BASELINE);
        st.baselineKwh100 = settingsBaselineKwh100 > 0f ? settingsBaselineKwh100 : fallback;
        st.rangeKm = st.baselineKwh100 > 0 ? s.energyKwh / st.baselineKwh100 * 100f : 0f;
        st.todayDistanceKm = todayDist;
        st.todayEnergyKwh = todayEnergy;
        return st;
    }
}
