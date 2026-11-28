package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/**
 * 定位：拿真实距离与配速。
 *
 * 没有权限、室内没信号、模拟器没有 GPS —— 全部退回「按步频推算」，并在界面上标「估算」，
 * 不假装有数据。这是网页版就定下的原则（免责里写了距离与配速不准确）。
 */
final class Geo {

    interface Listener {
        /** distKm 累计距离；speed 当前速度 km/h；pace 秒/公里（0=未知）；real 是否来自真实定位 */
        void onGeo(double distKm, float speed, int pace, boolean real);
    }

    private static LocationManager lm;
    private static Listener cb;
    private static double dist = 0;
    private static Location lastLoc;
    private static boolean real = false;
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private Geo() { }

    static boolean hasPermission(Context c) {
        return c.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")
                == PackageManager.PERMISSION_GRANTED;
    }

    static void start(Context c, Listener l) {
        cb = l;
        dist = 0;
        lastLoc = null;
        real = false;
        if (!hasPermission(c)) return;
        try {
            lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return;
            String provider = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    ? LocationManager.GPS_PROVIDER : LocationManager.NETWORK_PROVIDER;
            lm.requestLocationUpdates(provider, 1000, 1f, listener, Looper.getMainLooper());
        } catch (SecurityException e) {
        } catch (Exception e) {
        }
    }

    private static final LocationListener listener = new LocationListener() {
        @Override public void onLocationChanged(Location loc) {
            if (loc == null) return;
            real = true;
            if (lastLoc != null) {
                double d = lastLoc.distanceTo(loc);
                if (d > 0.5f && d < 200f) dist += d;   /* 过滤跳点 */
            }
            lastLoc = loc;

            float speed = loc.hasSpeed() ? loc.getSpeed() * 3.6f : 0f;
            int pace = 0;
            if (speed > 1f) pace = (int) (3600f / speed);
            final double dd = dist / 1000.0;
            final float sp = speed;
            final int pc = pace;
            UI.post(new Runnable() {
                @Override public void run() {
                    if (cb != null) cb.onGeo(dd, sp, pc, true);
                }
            });
        }

        @Override public void onStatusChanged(String p, int s, Bundle b) { }

        @Override public void onProviderEnabled(String p) { }

        @Override public void onProviderDisabled(String p) { }
    };

    static void stop() {
        try {
            if (lm != null) lm.removeUpdates(listener);
        } catch (Exception e) { }
        lm = null;
        cb = null;
    }

    static double distKm() { return dist / 1000.0; }

    static boolean real() { return real; }
}
