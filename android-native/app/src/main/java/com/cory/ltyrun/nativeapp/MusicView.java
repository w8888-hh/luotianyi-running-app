package com.cory.ltyrun.nativeapp;

import android.app.AlertDialog;
import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * 音乐页：三栏（当前播放 / 歌单 / 曲库）+ 播放条 + BPM 识别。
 *
 * BPM 徽标就是入口：有值点开是「改 / 重新识别」，待识别点开直接跑识别。
 * 识别放后台线程，跑完写回曲库并落盘，不会卡住列表滚动。
 */
public class MusicView extends LinearLayout implements MainActivity.Page, Player.Listener {

    private static final int REQ_PICK = 9101;

    private final MainActivity a;
    private final Player player;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private LinearLayout listBox, playerBar, playBtnWrap, modeBtn;
    private TextView subLine, nowName, nowSub, playIcon, tabPlaying, tabList, tabLib;
    private View progressFill;
    private ScrollView sv;
    private int pane = 0;
    private boolean analyzing = false;

    public MusicView(MainActivity act, Player p) {
        super(act);
        this.a = act;
        this.player = p;
        setOrientation(VERTICAL);
        setPadding(U.dp(16), U.dp(12), U.dp(16), 0);
        build();
        player.addListener(this);
        ui.post(tick);
    }

    private void build() {
        LinearLayout head = U.row();
        head.addView(U.title("音乐"), U.lpw(1f));
        TextView imp = U.tv("+ 导入", 11, T.ACC_INK, true);
        imp.setBackground(U.shape(T.alpha(T.ACC, 0.16f), 16));
        imp.setPadding(U.dp(12), U.dp(7), U.dp(12), U.dp(7));
        imp.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { pickFiles(); }
        });
        head.addView(imp);
        addView(head);

        subLine = U.tv("", 10, T.TX2, false);
        subLine.setPadding(0, U.dp(4), 0, U.dp(10));
        U.readable(subLine);
        addView(subLine);

        /* 三栏切换 */
        LinearLayout tabs = U.row();
        tabs.setBackground(U.shape(T.alpha(0xFF584C7C, 0.05f), 14));
        tabs.setPadding(U.dp(4), U.dp(4), U.dp(4), U.dp(4));
        addView(tabs, U.matchH());
        String[] names = {"播放列表", "歌单", "曲库"};
        TextView[] ts = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = U.tv(names[i], 11, T.TX2, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, U.dp(8), 0, U.dp(8));
            t.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) { pane = idx; paintTabs(); rebuild(); }
            });
            tabs.addView(t, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ts[i] = t;
        }
        tabPlaying = ts[0];
        tabList = ts[1];
        tabLib = ts[2];
        paintTabs();

        sv = new ScrollView(this.getContext());
        sv.setClipToPadding(false);
        sv.setPadding(0, U.dp(10), 0, U.dp(8));
        listBox = U.col();
        sv.addView(listBox);
        addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        buildBar();
        rebuild();
    }

    private void paintTabs() {
        TextView[] ts = {tabPlaying, tabList, tabLib};
        for (int i = 0; i < 3; i++) {
            boolean on = i == pane;
            ts[i].setTextColor(on ? T.ACC_INK : T.TX2);
            ts[i].setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            ts[i].setBackground(on ? U.shape(0xFFFFFFFF, 11) : null);
            if (on) U.shadow(ts[i], 3, 0x2E6A548C);
        }
    }

    /* ---------------- 播放条 ---------------- */

    private void buildBar() {
        playerBar = U.col();
        playerBar.setBackground(U.glass(20));
        U.shadow(playerBar, 10, 0x336A548C);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = U.dp(10);
        addView(playerBar, blp);

        FrameLayout prog = new FrameLayout(a);
        prog.setBackgroundColor(T.alpha(0xFF584C7C, 0.10f));
        progressFill = new View(a);
        progressFill.setBackgroundColor(T.ACC);
        prog.addView(progressFill, new FrameLayout.LayoutParams(0, U.dp(2)));
        playerBar.addView(prog, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(2)));

        LinearLayout row = U.row();
        row.setPadding(U.dp(10), U.dp(9), U.dp(10), U.dp(9));
        playerBar.addView(row);

        TextView disc = U.tv("♪", 15, Color.WHITE, true);
        disc.setGravity(Gravity.CENTER);
        disc.setBackground(U.vgrad(T.ACC, T.ACC_D, 99));
        row.addView(disc, U.lp(U.dp(34), U.dp(34)));

        LinearLayout txt = U.col();
        txt.setPadding(U.dp(9), 0, U.dp(6), 0);
        nowName = U.tv("未选择歌曲", 12, T.TX, true);
        nowName.setSingleLine(true);
        nowName.setEllipsize(TextUtils.TruncateAt.END);
        nowSub = U.tv("点下面任意一首开始", 9.5f, T.TX3, false);
        nowSub.setSingleLine(true);
        txt.addView(nowName);
        txt.addView(nowSub);
        row.addView(txt, U.lpw(1f));

        TextView prev = barBtn("⏮");
        row.addView(prev, U.lp(U.dp(30), U.dp(30)));
        playBtnWrap = U.row();
        playBtnWrap.setGravity(Gravity.CENTER);
        playBtnWrap.setBackground(U.shape(T.ACC, 99));
        playIcon = U.tv("▶", 12, Color.WHITE, true);
        playIcon.setGravity(Gravity.CENTER);
        playBtnWrap.addView(playIcon);
        row.addView(playBtnWrap, U.lp(U.dp(34), U.dp(34)));
        TextView next = barBtn("⏭");
        row.addView(next, U.lp(U.dp(30), U.dp(30)));

        modeBtn = U.row();
        modeBtn.setGravity(Gravity.CENTER);
        modeBtn.setBackground(U.shape(T.alpha(0xFF584C7C, 0.06f), 12));
        LinearLayout.LayoutParams mlp = U.lp(U.dp(44), U.dp(28));
        mlp.leftMargin = U.dp(6);
        row.addView(modeBtn, mlp);
        TextView mt = U.tv("列表", 9.5f, T.TX2, true);
        modeBtn.addView(mt);
        modeBtn.setTag(mt);

        prev.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { player.prev(); }
        });
        playBtnWrap.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { player.toggle(false); }
        });
        next.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { player.next(false); }
        });
        modeBtn.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                player.cycleMode();
                Toast.makeText(a, Player.MODE_NAME[player.mode()], Toast.LENGTH_SHORT).show();
            }
        });
    }

    private TextView barBtn(String s) {
        TextView t = U.tv(s, 11, T.TX2, true);
        t.setGravity(Gravity.CENTER);
        t.setBackground(U.shape(T.alpha(0xFF584C7C, 0.06f), 99));
        return t;
    }

    /* ---------------- 列表 ---------------- */

    void rebuild() {
        listBox.removeAllViews();
        List<Player.Song> songs = player.songs();
        int need = 0;
        for (Lib.Track t : Lib.tracks) if (t.bpm <= 0) need++;
        subLine.setText("曲库 " + Lib.tracks.size() + " 首 · 预制 BPM " + BpmTable.size()
                + " 首" + (need > 0 ? (" · 待识别 " + need) : ""));

        if (pane == 0) {
            if (songs.isEmpty()) {
                empty("还没有歌 · 点右上角导入");
            } else {
                addHead("当前播放列表 " + songs.size() + " 首");
                for (int i = 0; i < songs.size(); i++) {
                    addSongRow(songs.get(i), i, true);
                }
                addFoot("点一首直接设为当前曲 · 运动时按列表顺序播");
            }
        } else if (pane == 1) {
            /* 队列本身下面这张卡就说清了，不再单起一行标题，免得连着两个「4 首」 */
            addQueueCard(songs.size());
            addHead("存下来的歌单 " + Store.playlists.size() + " 张");
            if (Store.playlists.isEmpty()) {
                addFoot("还没有保存过歌单 · 运动结束可以在结果页保存");
            } else {
                for (String[] pl : Store.playlists) addPlaylistRow(pl);
            }
        } else {
            addImportCard();
            if (need > 0) addAnalyzeAll(need);
            addHead("本机曲库 " + Lib.tracks.size() + " 首 · " + libMeta());
            for (int i = 0; i < songs.size(); i++) {
                addSongRow(songs.get(i), i, false);
            }
            addFoot("导入后自动分析 BPM 并缓存，下次打开直接读，不用重导");
        }
        syncBar();
    }

    /* ---------------- 列表零件 ---------------- */

    private void addHead(String s) {
        TextView t = U.tv(s, 10, T.TX2, true);
        t.setLetterSpacing(0.06f);
        U.readable(t);
        LinearLayout.LayoutParams lp = U.matchH();
        lp.topMargin = U.dp(12);
        lp.bottomMargin = U.dp(7);
        listBox.addView(t, lp);
    }

    private void addFoot(String s) {
        TextView t = U.tv(s, 9.5f, T.TX2, false);
        t.setLineSpacing(U.dp(3), 1f);
        U.readable(t);
        LinearLayout.LayoutParams lp = U.matchH();
        lp.topMargin = U.dp(10);
        listBox.addView(t, lp);
    }

    /** 歌单栏顶部的「当前队列」摘要卡，点一下跳回播放列表 */
    private void addQueueCard(int n) {
        LinearLayout cur = U.row();
        cur.setPadding(U.dp(13), U.dp(11), U.dp(13), U.dp(11));
        cur.setBackground(U.shape(T.CARD, 16));
        U.shadow(cur, 3, 0x1F6A548C);
        LinearLayout txt = U.col();
        txt.addView(U.tv("当前队列 " + n + " 首", 12, T.TX, true));
        TextView s = U.tv("运动时按这里的顺序播", 9, T.TX3, false);
        s.setPadding(0, U.dp(2), 0, 0);
        txt.addView(s);
        cur.addView(txt, U.lpw(1f));
        cur.addView(U.tv("去播放列表 ›", 10, T.ACC_INK, true));
        cur.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { pane = 0; paintTabs(); rebuild(); }
        });
        LinearLayout.LayoutParams lp = U.matchH();
        lp.bottomMargin = U.dp(4);
        listBox.addView(cur, lp);
    }

    /** 曲库栏顶部的导入卡（网页版 .mp-drop + 导入音乐 按钮） */
    private void addImportCard() {
        LinearLayout box = U.col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(U.dp(14), U.dp(15), U.dp(14), U.dp(15));
        android.graphics.drawable.GradientDrawable g = U.shape(T.alpha(T.ACC, 0.06f), 16);
        g.setStroke(U.dp(1), T.alpha(T.ACC, 0.20f));
        box.setBackground(g);

        TextView t1 = U.tv("把歌放进来", 12.5f, T.TX, true);
        t1.setGravity(Gravity.CENTER);
        TextView t2 = U.tv("mp3 / wav / m4a / flac / ogg / aac · 可一次多选", 9.5f, T.TX3, false);
        t2.setGravity(Gravity.CENTER);
        U.readable(t2);
        t2.setPadding(0, U.dp(4), 0, U.dp(10));
        TextView btn = U.tv("导入音乐", 11, Color.WHITE, true);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(U.accBtn(T.ACC, 15));
        btn.setPadding(U.dp(24), U.dp(8), U.dp(24), U.dp(8));
        box.addView(t1);
        box.addView(t2);
        box.addView(btn);
        box.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { pickFiles(); }
        });
        listBox.addView(box, U.matchH());
    }

    private void addAnalyzeAll(int need) {
        TextView all = U.tv("识别全部（" + need + " 首待识别）", 11, T.ACC_INK, true);
        all.setGravity(Gravity.CENTER);
        all.setBackground(U.shape(T.alpha(T.ACC, 0.12f), 16));
        all.setPadding(0, U.dp(10), 0, U.dp(10));
        LinearLayout.LayoutParams lp = U.matchH();
        lp.topMargin = U.dp(10);
        all.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { analyzeAll(); }
        });
        listBox.addView(all, lp);
    }

    /** 「内置 4 · 导入 2 · 12.4 MB」 */
    private String libMeta() {
        long size = 0;
        int imp = 0;
        for (Lib.Track t : Lib.tracks) {
            if (t.asset) continue;
            imp++;
            java.io.File f = new java.io.File(t.path);
            if (f.exists()) size += f.length();
        }
        String s = "内置 " + (Lib.tracks.size() - imp) + " · 导入 " + imp;
        return size > 0 ? s + " · " + String.format("%.1f", size / 1048576f) + " MB" : s;
    }

    private void empty(String text) {
        TextView t = U.tv(text, 11, T.TX2, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, U.dp(60), 0, U.dp(60));
        U.readable(t);
        listBox.addView(t, U.matchH());
    }

    private void addSongRow(final Player.Song s, final int idx, boolean showEq) {
        LinearLayout item = U.row();
        item.setPadding(U.dp(12), U.dp(10), U.dp(8), U.dp(10));
        boolean on = idx == player.index();
        /*
         * 当前播放行原来用「10% 主题色」当底 + 主题深色文字。背景一旦换成图片
         * （尤其是同色系的花图），整行文字直接糊进背景里 —— 用户反馈「有文字看不清」
         * 最刺眼的就是这里。改成不透明白底 + 主题色描边，文字用和其他行一样的深色，
         * 靠「跳动的三根竖条 + 描边」来区分当前曲，任何背景下都读得清。
         */
        android.graphics.drawable.GradientDrawable onBg = U.shape(on ? T.PAPER : T.CARD, 16);
        if (on) onBg.setStroke(U.dp(1.4f), T.alpha(T.ACC, 0.55f));
        item.setBackground(onBg);
        if (!on) U.shadow(item, 3, 0x1F6A548C);
        LinearLayout.LayoutParams ilp = U.matchH();
        ilp.bottomMargin = U.dp(6);
        listBox.addView(item, ilp);

        /* 当前曲用三根跳动的竖条，其他用序号 */
        if (on) {
            LinearLayout eq = U.row();
            eq.setGravity(Gravity.BOTTOM);
            for (int i = 0; i < 3; i++) {
                View b = new View(a);
                b.setBackgroundColor(T.ACC);
                LinearLayout.LayoutParams blp = U.lp(U.dp(3), U.dp(player.isPlaying() ? 12 - i * 3 : 5));
                blp.rightMargin = U.dp(2);
                b.setLayoutParams(blp);
                eq.addView(b);
            }
            item.addView(eq, U.lp(U.dp(22), U.dp(18)));
        } else {
            TextView no = U.num(String.valueOf(idx + 1), 10, T.TX3, true);
            no.setGravity(Gravity.CENTER);
            item.addView(no, U.lp(U.dp(22), U.dp(18)));
        }

        LinearLayout nmBox = U.col();
        nmBox.setPadding(U.dp(6), 0, 0, 0);
        TextView nm = U.tv(s.name, 12.5f, on ? T.ACC_INK : T.TX, true);
        nm.setSingleLine(true);
        nm.setEllipsize(TextUtils.TruncateAt.END);
        nmBox.addView(nm);
        TextView meta = U.tv(bpmMeta(s), 9, T.TX3, false);
        meta.setPadding(0, U.dp(2), 0, 0);
        nmBox.addView(meta);
        item.addView(nmBox, U.lpw(1f));

        item.addView(badge(s), U.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        item.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                player.pick(idx, false);
                rebuild();
            }
        });
        item.setOnLongClickListener(new OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                confirmRemove(s);
                return true;
            }
        });
    }

    private String bpmMeta(Player.Song s) {
        if (s.bpm <= 0) return "BPM 待识别";
        String src;
        if ("table".equals(s.bpmSrc)) src = "预制曲库";
        else if ("manual".equals(s.bpmSrc)) src = "手动填写";
        else if ("audio".equals(s.bpmSrc)) src = "本机识别";
        else src = "已识别";
        return src;
    }

    private View badge(final Player.Song s) {
        final TextView b;
        if (s.bpm > 0) {
            boolean tbl = "table".equals(s.bpmSrc);
            int c = tbl ? T.ACC : T.OK;
            b = U.num(String.valueOf(s.bpm), 10, tbl ? T.ACC_INK : T.OK, true);
            android.graphics.drawable.GradientDrawable g = U.shape(T.alpha(c, 0.17f), 9);
            g.setStroke(U.dp(1), T.alpha(c, 0.30f));
            b.setBackground(g);
        } else {
            b = U.tv("识别", 9.5f, T.ACC_INK, true);
            android.graphics.drawable.GradientDrawable g = U.shape(T.alpha(T.ACC, 0.10f), 9);
            g.setStroke(U.dp(1), T.alpha(T.ACC, 0.22f));
            b.setBackground(g);
        }
        b.setPadding(U.dp(8), U.dp(4), U.dp(8), U.dp(4));
        b.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { bpmMenu(s); }
        });
        return b;
    }

    private void addPlaylistRow(final String[] pl) {
        LinearLayout item = U.row();
        item.setPadding(U.dp(14), U.dp(12), U.dp(12), U.dp(12));
        item.setBackground(U.glass(16));
        U.shadow(item, 4, 0x246A548C);
        LinearLayout.LayoutParams ilp = U.matchH();
        ilp.bottomMargin = U.dp(7);
        listBox.addView(item, ilp);

        LinearLayout box = U.col();
        box.addView(U.tv(pl[0], 12.5f, T.TX, true));
        List<String> songs = Store.playlistSongs(pl);
        box.addView(U.tv(songs.size() + " 首 · " + (songs.isEmpty() ? "" : songs.get(0))
                + (songs.size() > 1 ? " 等" : ""), 9, T.TX3, false));
        item.addView(box, U.lpw(1f));
        item.addView(U.tv("播放 ›", 10.5f, T.ACC_INK, true));

        item.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                playPlaylist(pl);
            }
        });
        item.setOnLongClickListener(new OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                new AlertDialog.Builder(a)
                        .setTitle("删除歌单")
                        .setMessage("只删这张歌单，歌不会删。")
                        .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                Store.playlists.remove(pl);
                                Store.save();
                                rebuild();
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
                return true;
            }
        });
    }

    private void playPlaylist(String[] pl) {
        List<String> names = Store.playlistSongs(pl);
        if (names.isEmpty()) { a.toast("这张歌单是空的"); return; }
        /* 按歌名匹配曲库，重建播放列表 */
        List<Player.Song> sel = new java.util.ArrayList<>();
        for (String n : names) {
            for (Player.Song s : player.songs()) {
                if (s.name.equals(n)) { sel.add(s); break; }
            }
        }
        if (sel.isEmpty()) { a.toast("这些歌已经不在曲库了"); return; }
        player.setList(sel);
        player.pick(0, false);
        pane = 0;
        paintTabs();
        rebuild();
        a.toast("正在播放「" + pl[0] + "」");
    }

    /* ---------------- BPM ---------------- */

    private void bpmMenu(final Player.Song s) {
        final String[] items = s.bpm > 0
                ? new String[]{"手动修改 BPM", "重新识别", "取消"}
                : new String[]{"本机识别", "手动填写", "取消"};
        new AlertDialog.Builder(a)
                .setTitle(s.name)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (s.bpm > 0) {
                            if (w == 0) editBpm(s);
                            else if (w == 1) analyzeOne(s);
                        } else {
                            if (w == 0) analyzeOne(s);
                            else if (w == 1) editBpm(s);
                        }
                    }
                })
                .show();
    }

    private void analyzeOne(final Player.Song s) {
        android.util.Log.d("Bpm", "analyzeOne " + s.name + " analyzing=" + analyzing
                + " path=" + (s.isAsset() ? s.asset : s.path));
        if (analyzing) { a.toast("正在识别中，稍等"); return; }
        analyzing = true;
        a.toast("正在识别《" + s.name + "》…");
        new Thread(new Runnable() {
            @Override public void run() {
                final Bpm.Result r = Bpm.analyze(a, s.isAsset() ? s.asset : s.path, s.isAsset());
                ui.post(new Runnable() {
                    @Override public void run() {
                        analyzing = false;
                        if (r == null || r.bpm <= 0) {
                            a.toast("这首歌没听出稳定节拍，可以手动填");
                            return;
                        }
                        s.bpm = r.bpm;
                        s.bpmSrc = "audio";
                        for (Lib.Track t : Lib.tracks) {
                            if (t.path.equals(s.isAsset() ? s.asset : s.path)) {
                                t.bpm = r.bpm;
                                t.src = "audio";
                            }
                        }
                        Lib.save(a);
                        BpmTable.remember(a, s.name, r.bpm);
                        rebuild();
                        a.toast("识别结果 " + r.bpm + " BPM · 置信 "
                                + Math.round(r.conf * 100) + "%");
                    }
                });
            }
        }).start();
    }

    private void analyzeAll() {
        analyzeAll(false);
    }

    /**
     * 批量补齐 BPM。用户的明确要求：<b>不要让用户一个个去点「识别」</b>。
     *
     * 流程固定为三步：
     *   ① 先比对数据库 —— 内置预制表 + 本机识别过的缓存（BpmTable.lookup 两层都查），
     *      命中就直接写进去，一个字节音频都不用读；
     *   ② 库里没有的，才在后台真正跑音频分析（Bpm.analyze）；
     *   ③ 结果写回 Lib 和 BpmTable，下次同名歌直接命中。
     *
     * silent = 自动触发（进页面/导入后）时为 true，不弹起止提示，只在副标题上显示进度。
     */
    private void analyzeAll(final boolean silent) {
        if (analyzing) {
            if (!silent) a.toast("正在识别中，稍等");
            return;
        }
        final List<Player.Song> todo = new java.util.ArrayList<>();
        for (Player.Song s : player.songs()) if (s.bpm <= 0) todo.add(s);
        if (todo.isEmpty()) {
            if (!silent) a.toast("没有待识别的歌");
            return;
        }

        analyzing = true;
        if (!silent) a.toast("开始识别 " + todo.size() + " 首，别退出这一页");

        new Thread(new Runnable() {
            @Override public void run() {
                /* ① 先查库：命中就定值，剩下的才需要算 */
                int hit = 0;
                for (Player.Song s : todo) {
                    int v = BpmTable.lookup(s.name);
                    if (v <= 0) continue;
                    s.bpm = v;
                    s.bpmSrc = "table";
                    hit++;
                    for (Lib.Track t : Lib.tracks) {
                        if (t.path.equals(s.isAsset() ? s.asset : s.path)) {
                            t.bpm = v;
                            t.src = "table";
                        }
                    }
                }
                if (hit > 0) {
                    Lib.save(a);
                    final int h = hit;
                    ui.post(new Runnable() {
                        @Override public void run() {
                            rebuild();
                            if (!silent) a.toast("曲库里直接查到 " + h + " 首");
                        }
                    });
                }

                /* ② 库里没有的，本地算 */
                int done = 0;
                for (final Player.Song s : todo) {
                    done++;
                    if (s.bpm > 0) continue;      /* 第一遍已经查到 */
                    final int d = done;
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (subLine != null) subLine.setText("识别中 " + d + "/" + todo.size());
                        }
                    });
                    final Bpm.Result r = Bpm.analyze(a, s.isAsset() ? s.asset : s.path, s.isAsset());
                    ui.post(new Runnable() {
                        @Override public void run() {
                            if (r != null && r.bpm > 0) {
                                s.bpm = r.bpm;
                                s.bpmSrc = "audio";
                                for (Lib.Track t : Lib.tracks) {
                                    if (t.path.equals(s.isAsset() ? s.asset : s.path)) {
                                        t.bpm = r.bpm;
                                        t.src = "audio";
                                    }
                                }
                                Lib.save(a);
                                BpmTable.remember(a, s.name, r.bpm);
                            }
                        }
                    });
                }
                ui.post(new Runnable() {
                    @Override public void run() {
                        analyzing = false;
                        rebuild();
                        if (!silent) a.toast("识别完成");
                    }
                });
            }
        }).start();
    }

    /**
     * 进页面时自动补算：只要还有没 BPM 的歌就自己跑，不用用户催。
     * 用 autoStarted 兜住，避免每次 rebuild 都重入。
     */
    private void autoAnalyze() {
        if (analyzing || autoStarted) return;
        boolean need = false;
        for (Lib.Track t : Lib.tracks) {
            if (t.bpm <= 0) { need = true; break; }
        }
        if (!need) return;
        autoStarted = true;
        ui.postDelayed(new Runnable() {
            @Override public void run() { analyzeAll(true); }
        }, 600);
    }

    private boolean autoStarted;

    private void editBpm(final Player.Song s) {
        final EditText et = new EditText(a);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(s.bpm > 0 ? String.valueOf(s.bpm) : "");
        et.setHint("例如 128");
        new AlertDialog.Builder(a)
                .setTitle("手动填写 BPM")
                .setMessage("《" + s.name + "》")
                .setView(et)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            int v = Integer.parseInt(et.getText().toString().trim());
                            if (v < 30 || v > 260) { a.toast("BPM 要填 30–260"); return; }
                            s.bpm = v;
                            s.bpmSrc = "manual";
                            for (Lib.Track t : Lib.tracks) {
                                if (t.path.equals(s.isAsset() ? s.asset : s.path)) {
                                    t.bpm = v;
                                    t.src = "manual";
                                }
                            }
                            Lib.save(a);
                            rebuild();
                        } catch (Exception e) { a.toast("填个数字"); }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmRemove(final Player.Song s) {
        new AlertDialog.Builder(a)
                .setTitle("移除")
                .setMessage("把《" + s.name + "》从曲库删掉？文件也会删除。")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        for (int i = Lib.tracks.size() - 1; i >= 0; i--) {
                            Lib.Track t = Lib.tracks.get(i);
                            if (t.path.equals(s.isAsset() ? s.asset : s.path)) Lib.remove(a, t);
                        }
                        player.setList(Lib.toSongs());
                        rebuild();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /* ---------------- 播放条同步 ---------------- */

    private void syncBar() {
        Player.Song s = player.current();
        nowName.setText(s == null ? "未选择歌曲" : s.name);
        boolean playing = player.isPlaying();
        nowSub.setText(s == null ? "点下面任意一首开始"
                : (playing ? Player.MODE_NAME[player.mode()] + " · " + fmt(player.position())
                + " / " + fmt(player.duration())
                : Player.MODE_NAME[player.mode()] + " · 已暂停"));
        playIcon.setText(playing ? "❚❚" : "▶");
        TextView mt = (TextView) modeBtn.getTag();
        mt.setText(shortMode(player.mode()));
    }

    private String shortMode(int m) {
        switch (m) {
            case Player.ORDER: return "顺序";
            case Player.SINGLE: return "单曲";
            case Player.SHUFFLE: return "随机";
            default: return "列表";
        }
    }

    private String fmt(int ms) {
        if (ms <= 0) return "--:--";
        int s = ms / 1000;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            int d = player.duration();
            int p = player.position();
            if (d > 0) {
                int w = playerBar.getWidth();
                if (w > 0) {
                    progressFill.getLayoutParams().width = (int) (w * Math.max(0,
                            Math.min(1f, p * 1f / d)));
                    progressFill.requestLayout();
                }
            }
            if (player.isPlaying()) syncBar();
            ui.postDelayed(this, 600);
        }
    };

    /* ---------------- 导入 ---------------- */

    private void pickFiles() {
        Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        it.addCategory(Intent.CATEGORY_OPENABLE);
        it.setType("audio/*");
        it.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            a.startActivityForResult(it, REQ_PICK);
        } catch (Exception e) {
            a.toast("这台设备没有可用的文件选择器");
        }
    }

    void onPickResult(int req, int res, Intent data) {
        if (req != REQ_PICK || res != Activity.RESULT_OK || data == null) return;
        int n = 0;
        try {
            if (data.getClipData() != null) {
                int c = data.getClipData().getItemCount();
                for (int i = 0; i < c; i++) {
                    Uri u = data.getClipData().getItemAt(i).getUri();
                    if (Lib.importUri(a, u) != null) n++;
                }
            } else if (data.getData() != null) {
                if (Lib.importUri(a, data.getData()) != null) n++;
            }
        } catch (Exception e) { }
        player.setList(Lib.toSongs());
        rebuild();
        a.toast(n > 0 ? ("已导入 " + n + " 首") : "没有导入成功");

        /* 导入即自动识别：曲库里没查到 BPM 的，立刻排队分析，不用再手点 */
        if (n > 0) {
            boolean todo = false;
            for (Lib.Track t : Lib.tracks) if (t.bpm <= 0) todo = true;
            if (todo) analyzeAll();
        }
    }

    /* ---------------- 回调 ---------------- */

    @Override public void onSong(int index) {
        ui.post(new Runnable() { @Override public void run() { rebuild(); } });
    }

    @Override public void onState() {
        ui.post(new Runnable() { @Override public void run() { syncBar(); } });
    }

    @Override public void onMode(int mode) {
        ui.post(new Runnable() { @Override public void run() { syncBar(); } });
    }

    @Override public void onShown() {
        rebuild();
        /* 一进来就把还没 BPM 的歌自己补上，不等用户点「识别」 */
        autoAnalyze();
    }
}
