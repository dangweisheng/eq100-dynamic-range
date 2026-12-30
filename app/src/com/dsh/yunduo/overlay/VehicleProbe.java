package com.dsh.yunduo.overlay;

import android.content.Context;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Direct original-car (VHAL / CarPropertyManager) probe.
 * Does not use the third-party launcher or its cocreate ContentProvider.
 * Uses reflection so the probe compiles without converting the device's dex-based android.car.jar.
 */
public final class VehicleProbe {
    private static final String TAG = "DSH_YUNDUO";

    public static final int P_VEC_CURRENT_VOLTAGE = 0x21605057;
    public static final int P_VEC_INSTANT_CURRENT = 0x21605058;
    public static final int P_VEC_CURRENT_POWER = 0x21605046;
    public static final int P_BATTERY_LOW_VOLTAGE = 0x21405156;
    public static final int P_AVAILABLE_BATTERY_ENERGY = 0x21605132;
    public static final int P_PERF_ODOMETER = 0x21605138;
    public static final int P_ENERGY_SOC_RAW = 0x21405018;
    public static final int P_REMAIN_ODO = 0x21605044;
    public static final int P_EV_BATTERY_LEVEL = 0x11600309;
    public static final int P_EV_CHARGE_RATE = 0x1160030c;
    public static final int P_PERF_VEHICLE_SPEED = 0x11600207;
    public static final int P_CAR_SPEED = 0x21405019;
    public static final int P_CURRENT_GEAR = 0x21405021;

    public static final int[] PROBE_IDS = {
            P_VEC_CURRENT_VOLTAGE,
            P_VEC_INSTANT_CURRENT,
            P_VEC_CURRENT_POWER,
            P_BATTERY_LOW_VOLTAGE,
            P_AVAILABLE_BATTERY_ENERGY,
            P_PERF_ODOMETER,
            P_ENERGY_SOC_RAW,
            P_REMAIN_ODO,
            P_EV_BATTERY_LEVEL,
            P_EV_CHARGE_RATE,
            P_PERF_VEHICLE_SPEED,
            P_CAR_SPEED,
            P_CURRENT_GEAR,
    };

    public static String probe(Context ctx, String[] grantStateOut) {
        StringBuilder sb = new StringBuilder();
        Object car = null;
        try {
            sb.append("pkg=").append(ctx.getPackageName()).append('\n');
            sb.append("uid=").append(android.os.Process.myUid()).append('\n');
            String[] perms = {
                    "android.car.permission.CAR_VENDOR_EXTENSION",
                    "android.car.permission.CAR_MILEAGE",
                    "android.car.permission.CAR_ENERGY_PORTS",
                    "android.car.permission.CAR_INFO",
                    "android.car.permission.CAR_ENERGY",
                    "android.car.permission.CAR_SPEED",
                    "android.car.permission.CAR_POWERTRAIN",
            };
            for (String p : perms) {
                sb.append("perm ").append(p).append("=")
                        .append(ctx.checkSelfPermission(p)).append('\n');
            }
            Class<?> carClass = Class.forName("android.car.Car");
            Method createCar = carClass.getMethod("createCar", Context.class,
                    android.content.ServiceConnection.class, Handler.class);
            // The vendor Car class dereferences this client listener without a null check.
            ServiceConnection clientListener = new ServiceConnection() {
                @Override
                public void onServiceConnected(ComponentName name, IBinder binder) { }

                @Override
                public void onServiceDisconnected(ComponentName name) { }
            };
            car = createCar.invoke(null, ctx, clientListener, new Handler(Looper.getMainLooper()));
            sb.append("car=").append(car).append('\n');
            if (car == null) {
                Log.e(TAG, "Car.createCar returned null");
                return sb.toString();
            }
            // This vendor Car API does not auto-connect: connect() must be called explicitly.
            carClass.getMethod("connect").invoke(car);
            Method isConnected = carClass.getMethod("isConnected");
            for (int i = 0; i < 80 && !((Boolean) isConnected.invoke(car)); i++) {
                Thread.sleep(100);
            }
            sb.append("connected=").append(isConnected.invoke(car)).append('\n');
            if (!((Boolean) isConnected.invoke(car))) {
                Log.e(TAG, "Car not connected after wait");
                return sb.toString();
            }
            Method getCarManager = carClass.getMethod("getCarManager", String.class);
            Object pm = getCarManager.invoke(car, "property");
            sb.append("pm=").append(pm).append('\n');
            if (pm == null) {
                Log.e(TAG, "CarPropertyManager null");
                return sb.toString();
            }
            Class<?> pmClass = Class.forName("android.car.hardware.property.CarPropertyManager");
            Method getProperty = pmClass.getMethod("getProperty", int.class, int.class);
            Class<?> cpvClass = Class.forName("android.car.hardware.CarPropertyValue");
            Method getValue = cpvClass.getMethod("getValue");
            for (int id : PROBE_IDS) {
                String line;
                try {
                    Object v = getProperty.invoke(pm, id, 0);
                    Object val = v == null ? null : getValue.invoke(v);
                    line = String.format(Locale.US, "0x%08X = %s (%s)", id, val,
                            val == null ? "null" : val.getClass().getSimpleName());
                } catch (Throwable t) {
                    if (t instanceof InvocationTargetException && t.getCause() != null) {
                        t = t.getCause();
                    }
                    line = String.format(Locale.US, "0x%08X ERROR %s: %s", id,
                            t.getClass().getSimpleName(), t.getMessage());
                }
                Log.i(TAG, line);
                sb.append(line).append('\n');
            }
        } catch (Throwable t) {
            Log.e(TAG, "probe fatal " + t, t);
            sb.append("FATAL ").append(t).append('\n');
        } finally {
            if (car != null) {
                try {
                    Method disconnect = car.getClass().getMethod("disconnect");
                    disconnect.invoke(car);
                } catch (Throwable ignored) { }
            }
        }
        return sb.toString();
    }
}
