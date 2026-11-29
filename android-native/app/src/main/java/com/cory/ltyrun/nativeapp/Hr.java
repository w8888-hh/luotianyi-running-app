package com.cory.ltyrun.nativeapp;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 心率：标准蓝牙心率服务 0x180D / 特征 0x2A37，外加手动记录。
 *
 * 没接手环也能用 —— 手输的数字同样进曲线和历史，这是网页版就有的兜底。
 * 连接失败只报状态不崩溃（模拟器 / 没配对设备时都会走这条路）。
 */
final class Hr {

    static final UUID SVC_HR = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb");
    static final UUID CH_HR = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb");
    static final UUID DESC_CC = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    interface Listener {
        void onHr(int bpm);

        void onStatus(String text, boolean connected);
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static Context ctx;
    private static Listener cb;
    private static BluetoothGatt gatt;
    private static BluetoothLeScanner scanner;
    private static boolean connected;
    private static final List<Integer> HIST = new ArrayList<>();
    private static volatile int last = 0;

    private Hr() { }

    static void init(Context c) {
        ctx = c.getApplicationContext();
        HIST.clear();
        try {
            SharedPreferences sp = ctx.getSharedPreferences("lty_store_v1", Context.MODE_PRIVATE);
            String s = sp.getString("hrhist", "");
            if (s.length() > 0) for (String x : s.split(",")) {
                try { HIST.add(Integer.parseInt(x)); } catch (Exception e) { }
            }
        } catch (Exception e) { }
    }

    static List<Integer> history() { return HIST; }

    static int last() { return last; }

    static boolean connected() { return connected; }

    static void add(int bpm) {
        if (bpm < 30 || bpm > 230) return;
        last = bpm;
        HIST.add(bpm);
        while (HIST.size() > 240) HIST.remove(0);
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < HIST.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(HIST.get(i));
            }
            ctx.getSharedPreferences("lty_store_v1", Context.MODE_PRIVATE)
                    .edit().putString("hrhist", sb.toString()).apply();
        } catch (Exception e) { }
        UI.post(new Runnable() {
            @Override public void run() { if (cb != null) cb.onHr(bpm); }
        });
    }

    static void setListener(Listener l) { cb = l; }

    static void clearHistory() {
        HIST.clear();
        last = 0;
        try {
            ctx.getSharedPreferences("lty_store_v1", Context.MODE_PRIVATE)
                    .edit().remove("hrhist").apply();
        } catch (Exception e) { }
    }

    /* ---------------- BLE ---------------- */

    /*
     * 连接策略参考 GitHub 主流方案（Nordic Android-BLE-Library 等的做法）：
     * 1. 扫描收集一个窗口（4.5s），按 RSSI 选最强的 —— 第一个广播包就连，弱信号下极易失败；
     *    记住过的设备（hrmac）优先，哪怕它的信号略弱。
     * 2. connectGatt 显式带 TRANSPORT_LE，双模设备不会被 BR/EDR 抢道。
     * 3. 连接超时 20s；onConnectionStateChange 里的 status=133（GATT_ERROR，Android 经典 bug）
     *    和意外断开都自动重试，最多 3 次 —— 第二次起用 autoConnect 提高成功率。
     * 4. 断开必须 gatt.close() 释放句柄再重连，否则重连必 133。
     * 5. API 33+ 的 onCharacteristicChanged 新签名一并 override，不然部分 ROM 丢心率回调。
     */

    private static final int SCAN_MS = 4500;
    private static final int CONNECT_TIMEOUT_MS = 20000;
    private static final int MAX_RETRY = 3;
    private static boolean scanning = false;
    private static boolean closing = false;     /* 用户主动断开，不再自动重连 */
    private static int retries = 0;
    private static BluetoothDevice pending;     /* 正在连接/已连接的设备 */
    private static final List<ScanResult> FOUND = new ArrayList<>();
    private static Runnable scanTimer, connTimer;

    static boolean hasBlePerms() {
        if (ctx == null) return false;
        if (Build.VERSION.SDK_INT >= 31) {
            return ctx.checkSelfPermission("android.permission.BLUETOOTH_CONNECT")
                    == android.content.pm.PackageManager.PERMISSION_GRANTED
                    && ctx.checkSelfPermission("android.permission.BLUETOOTH_SCAN")
                    == android.content.pm.PackageManager.PERMISSION_GRANTED;
        }
        return ctx.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION")
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    static void connect() {
        if (ctx == null) return;
        if (!hasBlePerms()) {
            status("需要蓝牙权限 · 再点一次授权", false);
            return;
        }
        /* 连点两下「连接」不能起两轮扫描：原来没有这个门禁，第二次 startScan 会把 FOUND 清空
           并再挂一个 scanTimer，两次 pickBest 里的 connectDev 就会各建一个 gatt 句柄。 */
        if (scanning) {
            status("正在搜索心率带…", false);
            return;
        }
        /* 已经在连/已连上：不能再建第二个 gatt 句柄。原代码在这里没有门禁，
           用户在「连接中…」时再点一次会 d.connectGatt() 覆盖掉 gatt 字段，
           旧句柄没人 close（泄漏），旧句柄的回调还会继续回来改状态。 */
        if (gatt != null) {
            status(connected ? "已连接" : "正在连接…", connected);
            return;
        }
        BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
        if (ad == null || !ad.isEnabled()) {
            status("蓝牙没开 · 用手动记录也行", false);
            return;
        }
        try {
            scanner = ad.getBluetoothLeScanner();
            if (scanner == null) {
                status("这台设备不支持 BLE 扫描", false);
                return;
            }
            closing = false;
            retries = 0;
            FOUND.clear();
            scanning = true;
            status("正在搜索心率带…", false);
            ScanFilter f = new ScanFilter.Builder()
                    .setServiceUuid(new android.os.ParcelUuid(SVC_HR)).build();
            ScanSettings s = new ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();
            scanner.startScan(Collections.singletonList(f), s, scanCb);
            /* 扫描窗口结束：从收到的设备里挑一个连接 */
            scanTimer = new Runnable() {
                @Override public void run() { pickBest(); }
            };
            UI.postDelayed(scanTimer, SCAN_MS);
        } catch (SecurityException e) {
            status("缺少蓝牙权限", false);
        } catch (Exception e) {
            status("搜索失败", false);
        }
    }

    private static String name(BluetoothDevice d) {
        try {
            String n = d.getName();
            return (n == null || n.length() == 0) ? "心率设备" : n;
        } catch (SecurityException e) {
            return "心率设备";
        }
    }

    private static void pickBest() {
        if (!scanning) return;
        scanning = false;
        stopScan();
        if (FOUND.isEmpty()) {
            status("没搜到心率设备 · 确认手表里「心率广播」已打开，再点一次连接", false);
            android.util.Log.d("HrBLE", "扫描 4.5s 结束，0 个设备");
            return;
        }
        String want = ctx.getSharedPreferences("lty_store_v1", Context.MODE_PRIVATE)
                .getString("hrmac", "");
        BluetoothDevice best = null;
        int bestRssi = Integer.MIN_VALUE;
        for (ScanResult r : FOUND) {
            BluetoothDevice d = r.getDevice();
            try {
                if (want.length() > 0 && want.equals(d.getAddress())) {
                    best = d;           /* 记住过的设备优先，不比信号 */
                    break;
                }
                if (r.getRssi() > bestRssi) {
                    bestRssi = r.getRssi();
                    best = d;
                }
            } catch (SecurityException e) { }
        }
        if (best == null) best = FOUND.get(0).getDevice();
        connectDev(best, false);
    }

    private static void connectDev(final BluetoothDevice d, final boolean auto) {
        try {
            pending = d;
            status("连接 " + name(d) + (retries > 0 ? "（重试 " + retries + "/" + MAX_RETRY + "）" : "") + "…", false);
            gatt = d.connectGatt(ctx, auto, gattCb, BluetoothDevice.TRANSPORT_LE);
            /* 连接超时：direct connect 常见的挂死保护 */
            connTimer = new Runnable() {
                @Override public void run() {
                    if (gatt == null || connected) return;
                    retryOrFail("连接超时");
                }
            };
            UI.postDelayed(connTimer, CONNECT_TIMEOUT_MS);
        } catch (SecurityException e) {
            status("缺少蓝牙权限", false);
        } catch (Exception e) {
            retryOrFail("连接失败");
        }
    }

    /** 失败/断开统一入口：关句柄、计数重试，超过上限报状态 */
    private static void retryOrFail(String why) {
        closeGatt();
        if (closing) return;
        if (retries >= MAX_RETRY) {
            retries = 0;
            status(why + " · 可重新连接", false);
            return;
        }
        retries++;
        status(why + " · 重试 " + retries + "/" + MAX_RETRY, false);
        final BluetoothDevice d = pending;
        if (d == null) {
            status(why + " · 可重新连接", false);
            return;
        }
        UI.postDelayed(new Runnable() {
            @Override public void run() { connectDev(d, retries >= 2); }
        }, 700L * retries);   /* 退避：0.7s / 1.4s / 2.1s */
    }

    private static void closeGatt() {
        if (connTimer != null) { UI.removeCallbacks(connTimer); connTimer = null; }
        try {
            if (gatt != null) gatt.close();
        } catch (Exception e) { }
        gatt = null;
    }

    private static void status(final String s, final boolean c) {
        connected = c;
        UI.post(new Runnable() {
            @Override public void run() { if (cb != null) cb.onStatus(s, c); }
        });
    }

    private static void stopScan() {
        try {
            if (scanner != null) scanner.stopScan(scanCb);
        } catch (Exception e) { }
        if (scanTimer != null) { UI.removeCallbacks(scanTimer); scanTimer = null; }
    }

    private static final ScanCallback scanCb = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) {
            try {
                String mac = r.getDevice().getAddress();
                for (int i = 0; i < FOUND.size(); i++) {
                    ScanResult old = FOUND.get(i);
                    try {
                        if (mac.equals(old.getDevice().getAddress())) {
                            if (r.getRssi() > old.getRssi()) FOUND.set(i, r);
                            return;
                        }
                    } catch (SecurityException e) { }
                }
                FOUND.add(r);
                android.util.Log.d("HrBLE", "发现 " + name(r.getDevice()) + " rssi="
                        + r.getRssi() + " 累计=" + FOUND.size());
                status("发现 " + FOUND.size() + " 个心率设备，信号最强的优先…", false);
            } catch (Exception e) { }
        }

        @Override public void onScanFailed(int code) {
            scanning = false;
            status("搜索失败（" + code + "）", false);
        }
    };

    private static final BluetoothGattCallback gattCb = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int st, int ns) {
            if (ns == BluetoothGatt.STATE_CONNECTED) {
                android.util.Log.d("HrBLE", "已连上 gatt，开始发现服务");
                if (connTimer != null) { UI.removeCallbacks(connTimer); connTimer = null; }
                /*
                 * 只 catch SecurityException 是不够的：这条回调跑在蓝牙 binder 线程上，
                 * 系统蓝牙进程被回收时这里抛的是 DeadObjectException（RemoteException 的子类，
                 * 不是 SecurityException）—— 没人接就是一次未捕获异常，整个进程崩掉。
                 * 这类「连接中把蓝牙关掉 / 手环断连」正是用户最容易复现的路径。
                 */
                try {
                    g.discoverServices();
                } catch (Exception e) {
                    retryOrFail("服务发现失败");
                }
            } else if (ns == BluetoothGatt.STATE_DISCONNECTED) {
                android.util.Log.d("HrBLE", "断开 st=" + st + " closing=" + closing + " retries=" + retries);
                if (closing) {
                    closeGatt();
                    status("未连接", false);
                } else {
                    /* 133 / 掉线：close 掉旧句柄再重连（不 close 重连必失败） */
                    retryOrFail("连接中断");
                }
            }
        }

        @Override public void onServicesDiscovered(BluetoothGatt g, int st) {
            if (st != BluetoothGatt.GATT_SUCCESS) {
                retryOrFail("服务发现失败");
                return;
            }
            BluetoothGattService s = g.getService(SVC_HR);
            if (s == null) {
                closing = true;
                closeGatt();
                status("这台设备没有心率服务", false);
                return;
            }
            BluetoothGattCharacteristic ch = s.getCharacteristic(CH_HR);
            if (ch == null) {
                closing = true;
                closeGatt();
                status("没有心率特征", false);
                return;
            }
            try {
                g.setCharacteristicNotification(ch, true);
                BluetoothGattDescriptor d = ch.getDescriptor(DESC_CC);
                if (d != null) {
                    d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                    boolean ok = g.writeDescriptor(d);   /* API 33 起返回 int，仍以回调为准 */
                    if (!ok) {
                        retryOrFail("订阅心率失败");
                        return;
                    }
                }
                connected = true;
                retries = 0;
                android.util.Log.d("HrBLE", "订阅成功，已连接 " + name(g.getDevice()));
                try {
                    ctx.getSharedPreferences("lty_store_v1", Context.MODE_PRIVATE)
                            .edit().putString("hrmac", g.getDevice().getAddress()).apply();
                } catch (Exception e) { }
                status("已连接 " + name(g.getDevice()) + " · 等待心率", true);
            } catch (SecurityException e) {
                status("缺少蓝牙权限", false);
            } catch (Exception e) {
                /* 同上：binder 断了抛 DeadObjectException，不接住就是整进程崩 */
                retryOrFail("订阅心率失败");
            }
        }

        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int st) {
            if (!DESC_CC.equals(d.getUuid())) return;
            if (st != BluetoothGatt.GATT_SUCCESS && !closing) {
                retryOrFail("订阅心率失败");
            }
        }

        /* 旧签名（targetSdk 34 及以下仍回调） */
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic ch) {
            parseHr(ch.getValue());
        }

        /* API 33+ 新签名：部分新 ROM 只走这条，不 override 会静默丢心率 */
        @Override public void onCharacteristicChanged(BluetoothGatt g,
                BluetoothGattCharacteristic ch, byte[] v) {
            parseHr(v);
        }
    };

    /* 心率测量 0x2A37 解析：bit0 = 值宽度（uint8 / uint16） */
    private static void parseHr(byte[] v) {
        if (v == null || v.length < 2) return;
        int bpm;
        if ((v[0] & 0x01) != 0 && v.length >= 3) {
            bpm = ((v[2] & 0xFF) << 8) | (v[1] & 0xFF);
        } else {
            bpm = v[1] & 0xFF;
        }
        add(bpm);
    }

    static void disconnect() {
        closing = true;
        scanning = false;
        stopScan();
        closeGatt();
        pending = null;
        status("未连接", false);
    }

    /**
     * 心率面板被关掉（不管是点 × 还是返回键/点遮罩）时调用：
     * 还没连上就把扫描和连接尝试取消掉，避免面板都关了后台还在扫、还在重连；
     * 已经连上的保持不动 —— 运动页还要用 Hr.last() 画心率曲线。
     */
    static void detach() {
        cb = null;
        if (connected) return;
        closing = true;          /* 阻止 retryOrFail 继续往后重试 */
        scanning = false;
        retries = 0;
        stopScan();
        closeGatt();
        pending = null;
        connected = false;
    }
}
