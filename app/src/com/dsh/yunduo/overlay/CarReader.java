package com.dsh.yunduo.overlay;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Persistent connection to the original car's CarPropertyManager.
 * All identifiers are vendor (SGMW / spm8666p2) vehicle properties.
 */
public final class CarReader {
    private static final int P_VEC_CURRENT_VOLTAGE = 0x21605057;
    private static final int P_VEC_INSTANT_CURRENT = 0x21605058;
    private static final int P_BATTERY_LOW_VOLTAGE = 0x21405156;
    private static final int P_AVAILABLE_BATTERY_ENERGY = 0x21605132;
    private static final int P_ENERGY_SOC_VALUE = 0x21405018;
    private static final int P_PERF_ODOMETER = 0x21605138;
    private static final int P_REMAIN_ODO = 0x21605044;
    private static final int P_CAR_SPEED = 0x21405019;
    private static final int P_CURRENT_GEAR = 0x21405021;
    private static final int P_ENV_TEMPERATURE = 0x21605109;
    private static final int P_OUTSIDE_TEMPERATURE = 0x21405020;
    private static final int P_HVAC_TEMPERATURE_SET = 0x25405015;
    private static final int P_HVAC_TEMPERATURE_REQ = 0x25705127;
    private static final int P_HVAC_TEMPERATURE_CURRENT = 0x15600502;

    private Object car;
    private Object manager;
    private Class<?> carClass;
    private Class<?> managerClass;
    private Class<?> valueClass;
    private Method isConnected;
    private Method getProperty;
    private Method getValue;
    private Method disconnect;

    public static final class Snapshot {
        public float voltageV;
        public float currentA;
        public float lowVoltageV;
        public float energyKwh;
        public float odometerKm;
        public float rmOdoKm;
        public int speedKmh;
        public int gearCode;
        /** BMS SOC percentage (0..100), or -1 when the property is unavailable. */
        public float socPct;
        public long sampledAtMs;

        public float powerKw() {
            return voltageV * currentA / 1000f;
        }
    }

    public boolean isConnected() {
        if (car == null || isConnected == null) return false;
        try {
            return (Boolean) isConnected.invoke(car);
        } catch (Throwable t) {
            return false;
        }
    }

    public void connect(Context ctx) throws Exception {
        disconnect();
        carClass = Class.forName("android.car.Car");
        managerClass = Class.forName("android.car.hardware.property.CarPropertyManager");
        valueClass = Class.forName("android.car.hardware.CarPropertyValue");
        Method createCar = carClass.getMethod("createCar", Context.class,
                ServiceConnection.class, Handler.class);
        Method connect = carClass.getMethod("connect");
        ServiceConnection clientListener = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) { }
            @Override public void onServiceDisconnected(ComponentName name) { }
        };
        car = createCar.invoke(null, ctx.getApplicationContext(), clientListener,
                new Handler(Looper.getMainLooper()));
        if (car == null) throw new IllegalStateException("Car.createCar returned null");
        isConnected = carClass.getMethod("isConnected");
        connect.invoke(car);
        for (int i = 0; i < 100 && !isConnected(); i++) {
            Thread.sleep(100);
        }
        if (!isConnected()) throw new IllegalStateException("Car service not connected");
        Method getCarManager = carClass.getMethod("getCarManager", String.class);
        manager = getCarManager.invoke(car, "property");
        if (manager == null) throw new IllegalStateException("CarPropertyManager is null");
        getProperty = managerClass.getMethod("getProperty", int.class, int.class);
        getValue = valueClass.getMethod("getValue");
        disconnect = carClass.getMethod("disconnect");
    }

    public void disconnect() {
        if (car != null && disconnect != null) {
            try { disconnect.invoke(car); } catch (Throwable ignored) { }
        }
        car = null;
        manager = null;
    }

    private Object raw(int id) throws Exception {
        try {
            Object v = getProperty.invoke(manager, id, 0);
            return v == null ? null : getValue.invoke(v);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw new RuntimeException(cause);
        }
    }

    private float floatProp(int id) throws Exception {
        Object v = raw(id);
        if (v instanceof Number) return ((Number) v).floatValue();
        throw new IllegalStateException("property 0x" + Integer.toHexString(id) + " is " + v);
    }

    private int intProp(int id) throws Exception {
        Object v = raw(id);
        if (v instanceof Number) return ((Number) v).intValue();
        throw new IllegalStateException("property 0x" + Integer.toHexString(id) + " is " + v);
    }

    public Snapshot read() throws Exception {
        if (manager == null) throw new IllegalStateException("not connected");
        Snapshot s = new Snapshot();
        s.voltageV = floatProp(P_VEC_CURRENT_VOLTAGE);
        s.currentA = floatProp(P_VEC_INSTANT_CURRENT);
        s.lowVoltageV = intProp(P_BATTERY_LOW_VOLTAGE) / 1000f;
        s.energyKwh = floatProp(P_AVAILABLE_BATTERY_ENERGY);
        s.odometerKm = floatProp(P_PERF_ODOMETER);
        s.rmOdoKm = floatProp(P_REMAIN_ODO);
        s.speedKmh = intProp(P_CAR_SPEED);
        s.gearCode = intProp(P_CURRENT_GEAR);
        try {
            s.socPct = floatProp(P_ENERGY_SOC_VALUE);
        } catch (Throwable t) {
            s.socPct = -1f;
        }
        s.sampledAtMs = System.currentTimeMillis();
        return s;
    }

    /** Diagnostic: probe all temperature-related properties without changing the UI. */
    public String probeTemperatures() {
        StringBuilder sb = new StringBuilder();
        int[] ids = {P_ENV_TEMPERATURE, P_OUTSIDE_TEMPERATURE, P_HVAC_TEMPERATURE_CURRENT,
                P_HVAC_TEMPERATURE_SET, P_HVAC_TEMPERATURE_REQ};
        for (int id : ids) {
            sb.append(String.format(java.util.Locale.US, " 0x%08X=", id));
            try {
                Object v = raw(id);
                sb.append(v);
                if (v != null) sb.append(" (").append(v.getClass().getSimpleName()).append(")");
            } catch (Throwable t) {
                Throwable c = (t instanceof InvocationTargetException && t.getCause() != null)
                        ? t.getCause() : t;
                sb.append("ERR ").append(c.getClass().getSimpleName())
                        .append(": ").append(c.getMessage());
            }
        }
        return sb.toString();
    }
}
