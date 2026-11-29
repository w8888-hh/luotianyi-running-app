package com.cory.ltyrun.nativeapp;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;

/**
 * 壳：背景层 + 内容层 + 覆盖层 + 底部五导航。
 *
 * 页面按 tab 懒建并缓存；切季节时整批重建以套用新主题（季节色是 static 的，旧 View 不会自己变）。
 */
public class MainActivity extends Activity {

    interface Page {
        void onShown();
    }

    FrameLayout root, content, overlay;
    BgView bg;
    LinearLayout nav;
    final View[] pages = new View[5];
    final LinearLayout[] items = new LinearLayout[5];
    final NavIcon[] icons = new NavIcon[5];
    final TextView[] labels = new TextView[5];
    int tab = 0;
    /** 上次见到的月份，用于从后台回来时判断是否跨季 */
    private int seasonMonth = -1;

    Player player;
    Metronome metro;

    /* 结果页打开时，运动页仍要活着（数据还在往上加） */
    View resultPage;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.init(this);
        Store.load(this);

        /*
         * 季节：Store.season < 0 = 没手动选过 → 按当前月份自动；
         * >= 0 说明用户在赏花页/首页手动切过季，要保留他的选择（上一个版本漏了这个判断，
         * 每次启动都强行按月份覆盖，表现为「手动换季节/主题色没了」）。
         */
        int si = Store.season >= 0 ? Math.min(3, Store.season) : autoSeason();
        T.setSeason(si);
        /* 自定义主题色优先于季节色（与网页版 ⑪ 一致） */
        if (Store.accent != null && Store.accent.length() > 0) T.setAccent(Store.accent);
        seasonMonth = Calendar.getInstance().get(Calendar.MONTH) + 1;

        player = new Player(this);
        metro = new Metronome();
        Lib.load(this);
        BpmTable.init(this);
        player.setList(Lib.toSongs());
        player.setVolume(0.80f);
        Voice.init(this, player);
        Voice.enabled = Store.voice;
        metro.setBpm(Store.bpm);
        metro.setTone(toneIndex(Store.tone));

        setupWindow();
        buildRoot();

        selectTab(0);
        if (!Store.guideDone) postGuide();
        askPermsLater();
    }

    /** 定位/蓝牙权限延后要，别和引导弹窗撞在一起 */
    private void askPermsLater() {
        if (Build.VERSION.SDK_INT < 23) return;
        root.postDelayed(new Runnable() {
            @Override public void run() {
                if (isFinishing()) return;
                String[] perms = Build.VERSION.SDK_INT >= 31
                        ? new String[]{"android.permission.ACCESS_FINE_LOCATION",
                        "android.permission.BLUETOOTH_SCAN",
                        "android.permission.BLUETOOTH_CONNECT"}
                        : new String[]{"android.permission.ACCESS_FINE_LOCATION"};
                boolean need = false;
                for (String p : perms) {
                    if (checkSelfPermission(p) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        need = true;
                    }
                }
                if (need) requestPermissions(perms, 7001);
            }
        }, 4000);
    }

    /** 心率面板点「连接」时缺权限：当场请求，授权回调里自动接着连 */
    private Runnable blePermsFollowup;

    void ensureBlePerms(final Runnable go) {
        if (Hr.hasBlePerms()) {
            go.run();
            return;
        }
        blePermsFollowup = go;
        if (Build.VERSION.SDK_INT >= 31) {
            requestPermissions(new String[]{
                    "android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT"}, 7002);
        } else {
            requestPermissions(new String[]{"android.permission.ACCESS_FINE_LOCATION"}, 7002);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == 7002 && blePermsFollowup != null) {
            boolean all = results.length > 0;
            for (int r : results) {
                if (r != android.content.pm.PackageManager.PERMISSION_GRANTED) all = false;
            }
            Runnable go = blePermsFollowup;
            blePermsFollowup = null;
            if (all && go != null) {
                go.run();
            } else {
                toast("没有蓝牙权限，可以先手动记录心率");
            }
        }
    }

    static int autoSeason() {
        int m = Calendar.getInstance().get(Calendar.MONTH) + 1;
        if (m >= 3 && m <= 5) return 0;
        if (m >= 6 && m <= 8) return 1;
        if (m >= 9 && m <= 11) return 2;
        return 3;
    }

    static int toneIndex(String name) {
        for (int i = 0; i < Metronome.TONES.length; i++) {
            if (Metronome.TONES[i].equals(name)) return i;
        }
        return 0;
    }

    private void setupWindow() {
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(0xFFFFFFFF);
        if (Build.VERSION.SDK_INT >= 23) {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            w.setStatusBarColor(Color.TRANSPARENT);
        }
    }

    private void buildRoot() {
        root = new FrameLayout(this);

        bg = new BgView(this);
        root.addView(bg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applyBg();

        content = new FrameLayout(this);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        clp.bottomMargin = U.dp(62);
        root.addView(content, clp);

        nav = buildNav();
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(62), Gravity.BOTTOM);
        root.addView(nav, nlp);

        /* 覆盖层放在导航之后：弹窗、结果页、引导要能盖住底部导航 */
        overlay = new FrameLayout(this);
        overlay.setVisibility(View.GONE);
        /* 导航栏有 elevation，覆盖层必须抬得更高才不会被打回下面 */
        overlay.setElevation(U.dp(30));
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
    }

    void applyBg() {
        if (bg == null) return;
        bg.refreshTheme();
        bg.setBlur(Store.bgBlur);
        bg.setQuality(Store.quality);
        if (Store.bgMode == 1) {
            if (Store.bgPick == 4 && !Store.bgCustom.isEmpty()) {
                bg.setImageFile(Store.bgCustom);
            } else {
                bg.setImageIndex(rotateIndex());
            }
            bg.setDim(Store.bgDim);
        } else {
            bg.setImageIndex(-1);
        }
    }

    /**
     * 内置背景的实际索引。Store.bgRotate：0 固定 / 1 每日随机 / 2 按顺序轮换。
     * 用「天」做种子，所以同一天内反复切页不会跳图，跨天才换。
     */
    private int rotateIndex() {
        int n = BgView.IMGS.length;
        int base = Math.max(0, Math.min(n - 1, Store.bgPick));
        if (Store.bgRotate == 0) return base;
        long day = System.currentTimeMillis() / 86400000L;
        if (Store.bgRotate == 1) {
            /* 乘法散列把连续的天数打散，避免「连着几天都是同一张」 */
            long h = day * 2654435761L + base * 40503L;
            return (int) Math.abs(h % n);
        }
        return (int) ((day + base) % n);
    }

    /* ---------------- 底部导航 ---------------- */

    private LinearLayout buildNav() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        /* 玻璃导航：上方圆角 + 半透明白，浮在内容之上（网页 tabbar 的做法） */
        android.graphics.drawable.GradientDrawable nb =
                new android.graphics.drawable.GradientDrawable();
        nb.setColor(0xF9FFFFFF);
        float rr = U.dp(26);
        nb.setCornerRadii(new float[]{rr, rr, rr, rr, 0, 0, 0, 0});
        nb.setStroke(Math.max(1, U.dp(0.8f)), 0xEFFFFFFF);
        bar.setBackground(nb);
        U.shadow(bar, 18, 0x3D6A548C);
        bar.setPadding(U.dp(6), U.dp(4), U.dp(6), U.dp(2));

        for (int i = 0; i < 5; i++) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1f));

            FrameLayout iconWrap = new FrameLayout(this);
            NavIcon ic = new NavIcon(this);
            iconWrap.addView(ic, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout.LayoutParams iwp = new LinearLayout.LayoutParams(U.dp(44), U.dp(26));
            item.addView(iconWrap, iwp);

            TextView t = new TextView(this);
            t.setText(T.TAB_NAME[i]);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, U.dp(2), 0, 0);
            item.addView(t);

            final int idx = i;
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { selectTab(idx); }
            });

            items[i] = item;
            icons[i] = ic;
            labels[i] = t;
            bar.addView(item);
        }
        paintNav();
        return bar;
    }

    private void paintNav() {
        for (int i = 0; i < 5; i++) {
            boolean on = i == tab;
            int c = on ? T.ACC_INK : T.TX3;
            icons[i].set(i, on, c);
            labels[i].setTextColor(c);
            labels[i].setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            items[i].getChildAt(0).setBackground(on ? U.shape(T.alpha(T.ACC, 0.13f), 14) : null);
        }
    }

    void selectTab(int i) {
        if (i < 0 || i > 4) return;
        tab = i;
        paintNav();
        if (pages[i] == null) pages[i] = buildPage(i);
        content.removeAllViews();
        content.addView(pages[i], new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        /*
         * 离开的页面只是从 content 里摘下，View 本身留在 pages[] 里不销毁 —— 首页和赏花页
         * 各有一个 FlowerView，每个都握着最多 8 帧 × 1024²×4B = 32MB 的 LRU。
         * 两页都逛过之后这两份缓存会同时在内存里（64MB），低端机很容易被系统回收甚至 OOM。
         * 所以切走时把它们的帧缓存缩到 1 帧；页面还留着，回来时 onDraw 自然重新解码。
         */
        for (int k = 0; k < pages.length; k++) {
            if (k == i) continue;
            if (pages[k] instanceof HomeView) ((HomeView) pages[k]).trim();
            else if (pages[k] instanceof GardenView) ((GardenView) pages[k]).trim();
        }
        /* 切页过渡：淡入 + 8dp 上浮，比硬切高级一档 */
        pages[i].setAlpha(0f);
        pages[i].setTranslationY(U.dp(10));
        pages[i].animate().alpha(1f).translationY(0f).setDuration(230).start();
        if (pages[i] instanceof Page) ((Page) pages[i]).onShown();
        /* 切走时暂停节拍器与语音，避免后台还在响 */
        if (i != 2) {
            metro.stop();
            Voice.hardStop();
        }
    }

    private View buildPage(int i) {
        switch (i) {
            case 1: return new GardenView(this, player);
            case 2: return new SportView(this, player, metro);
            case 3: return new MusicView(this, player);
            case 4: return new SettingsView(this, player, bg);
            default: return new HomeView(this, player);
        }
    }

    /** 切季节：换全局主色 → 背景从触发点圆形晕开（Radial Theme Transition）→ 页面整批重建 */
    void setSeason(int si) {
        setSeason(si, -1, -1);
    }

    void setSeason(int si, float x, float y) {
        if (si == T.season) return;
        /* 圆形揭示：先把旧主题的背景色快照进背景层，再换全局色 */
        if (bg != null && x >= 0) bg.prepareReveal();
        Store.season = si;
        Store.save();
        T.setSeason(si);
        applyBg();
        if (bg != null && x >= 0) {
            if (y < 0) y = 0;
            bg.revealFrom(x, y);
        }
        releasePages();
        pages[tab] = buildPage(tab);
        content.removeAllViews();
        content.addView(pages[tab], new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (pages[tab] instanceof Page) ((Page) pages[tab]).onShown();
        paintNav();
    }

    private void releasePages() {
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] instanceof HomeView) ((HomeView) pages[i]).release();
            if (pages[i] instanceof GardenView) ((GardenView) pages[i]).release();
            pages[i] = null;
        }
    }

    /* ---------------- 覆盖层 ---------------- */

    void openOverlay(View v) {
        overlay.removeAllViews();
        overlay.addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.setVisibility(View.VISIBLE);
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(200).start();
    }

    boolean overlayOpen() { return overlay.getVisibility() == View.VISIBLE; }

    void closeOverlay() {
        overlay.animate().alpha(0f).setDuration(160).withEndAction(new Runnable() {
            @Override public void run() {
                overlay.removeAllViews();
                overlay.setVisibility(View.GONE);
            }
        }).start();
    }

    @Override
    public void onBackPressed() {
        if (overlayOpen()) { closeOverlay(); return; }
        if (tab != 0) { selectTab(0); return; }
        super.onBackPressed();
    }

    /* ---------------- 引导 ---------------- */

    private void postGuide() {
        root.postDelayed(new Runnable() {
            @Override public void run() {
                if (isFinishing()) return;
                openOverlay(new GuideView(MainActivity.this, false, new Runnable() {
                    @Override public void run() {
                        Store.guideDone = true;
                        Store.save();
                        closeOverlay();
                    }
                }));
            }
        }, 420);
    }

    void showGuide() {
        openOverlay(new GuideView(this, true, new Runnable() {
            @Override public void run() { closeOverlay(); }
        }));
    }

    /* ---------------- 其他 ---------------- */

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    void refreshHome() {
        if (pages[0] instanceof HomeView) ((HomeView) pages[0]).refreshData();
    }

    /** 画面效果档位变了：把还活着的花朵视图都刷一遍 */
    void applyQuality() {
        if (pages[0] instanceof HomeView) ((HomeView) pages[0]).applyQuality();
        if (pages[1] instanceof GardenView) ((GardenView) pages[1]).applyQuality();
        /* 背景极光层也吃档位：实时=漂移 / 预渲染=静止 / 简洁=隐藏 */
        if (bg != null) bg.setQuality(Store.quality);
    }

    /**
     * 换主题色（预设/色号/从背景取色都走这里）。
     *
     * 颜色在构造时就被写进各页的 TextView / Drawable 里，没法像网页版改 CSS 变量那样
     * 即时生效，只能重建页面。但当前页（就是调用它的设置页）不能重建 —— 会把滚动位置
     * 顶回顶部，用户正在点的色块也会跳走。所以只清掉其余四页，等下次切过去自然重建。
     */
    void applyAccent(String hex) {
        T.setAccent(hex);
        Store.accent = T.customAccent;
        Store.save();
        applyBg();                      /* 背景渐变顶部的季节柔光要跟着换 */
        for (int i = 0; i < pages.length; i++) {
            if (i == tab) continue;
            releasePage(i);
        }
        paintNav();
    }

    private void releasePage(int i) {
        if (pages[i] instanceof HomeView) ((HomeView) pages[i]).release();
        if (pages[i] instanceof GardenView) ((GardenView) pages[i]).release();
        pages[i] = null;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (pages[3] instanceof MusicView) ((MusicView) pages[3]).onPickResult(req, res, data);
        if (pages[4] instanceof SettingsView) ((SettingsView) pages[4]).onPickResult(req, res, data);
    }

    @Override
    protected void onResume() {
        super.onResume();
        /*
         * 挂后台跨月回来时自动换季 —— 但只对「没手动选过季节」的人生效。
         * 手动锁了季节（Store.season >= 0）却因为跨月被悄悄改掉，用户会当成 bug。
         */
        int m = Calendar.getInstance().get(Calendar.MONTH) + 1;
        if (seasonMonth > 0 && seasonMonth != m && Store.season < 0) {
            int si = autoSeason();
            if (si != T.season) setSeason(si);
        }
        seasonMonth = m;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (metro != null) metro.stop();
        Voice.hardStop();
        if (player != null) player.shutdown();
        for (View p : pages) {
            if (p instanceof HomeView) ((HomeView) p).release();
            if (p instanceof GardenView) ((GardenView) p).release();
        }
    }
}
