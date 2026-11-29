package com.cory.ltyrun.nativeapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * 设置：个人资料 / 背景 / 声音 / 曲库 / 数据 / 关于。
 *
 * 背景图片用 BgView 那套廉价模糊；这里只负责选图和参数。
 * 版本号连点 7 次开调试面板（网页版同款彩蛋）。
 */
public class SettingsView extends LinearLayout implements MainActivity.Page {

    private static final int REQ_AVATAR = 9201;
    private static final int REQ_BG = 9202;

    private final MainActivity a;
    private final Player player;
    private final BgView bg;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private TextView statLine, nickVal, versionLine;
    private ImageView avatarImg;
    private LinearLayout bgPickRow, dbgCard;
    private final LinearLayout[] fxRows = new LinearLayout[3];
    private final View[] fxDots = new View[3];
    private final FrameLayout[] fxRings = new FrameLayout[3];
    private final TextView[] fxTitles = new TextView[3];
    private int verTap = 0;
    private long verTapT = 0;

    public SettingsView(MainActivity act, Player p, BgView bgView) {
        super(act);
        this.a = act;
        this.player = p;
        this.bg = bgView;
        setOrientation(VERTICAL);
        build();
    }

    private void build() {
        ScrollView sv = new ScrollView(a);
        sv.setClipToPadding(false);
        LinearLayout col = U.col();
        col.setPadding(U.dp(16), U.dp(12), U.dp(16), U.dp(24));
        sv.addView(col);
        addView(sv, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        col.addView(U.title("设置"));
        col.addView(U.sub("曲库 · 声音 · 背景，全部留在本机"));

        /* 个人资料 */
        LinearLayout me = card(col);
        LinearLayout meRow = U.row();
        avatarImg = new ImageView(a);
        avatarImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatarImg.setBackground(U.shape(T.alpha(T.ACC, 0.14f), 99));
        avatarImg.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { pickImage(REQ_AVATAR); }
        });
        meRow.addView(avatarImg, U.lp(U.dp(46), U.dp(46)));

        LinearLayout meTxt = U.col();
        meTxt.setPadding(U.dp(12), 0, 0, 0);
        meTxt.addView(U.tv("昵称", 9.5f, T.TX3, false));
        nickVal = U.tv(Store.nick, 14, T.TX, true);
        nickVal.setPadding(0, U.dp(3), 0, 0);
        meTxt.addView(nickVal);
        meRow.addView(meTxt, U.lpw(1f));
        TextView edit = U.tv("修改", 10.5f, T.ACC_INK, true);
        edit.setBackground(U.shape(T.alpha(T.ACC, 0.12f), 12));
        edit.setPadding(U.dp(12), U.dp(7), U.dp(12), U.dp(7));
        edit.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { editNick(); }
        });
        meRow.addView(edit);
        me.addView(meRow);

        /* 画面效果（网页版 v1.3 三档：实时渲染 / 预渲染 / 简洁模式） */
        LinearLayout fxCard = card(col);
        fxCard.addView(sectionTitle("画面效果"));
        String[] fxName = {"实时渲染", "预渲染", "简洁模式"};
        String[] fxDesc = {"辉光 + 落影 + 呼吸全开，最好看", "省掉落影，呼吸减半", "两层阴影都不画，只留花本体"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout r = U.row();
            r.setPadding(U.dp(10), U.dp(9), U.dp(10), U.dp(9));
            LinearLayout.LayoutParams rlp = U.matchH();
            rlp.topMargin = U.dp(6);
            fxCard.addView(r, rlp);

            FrameLayout ring = new FrameLayout(a);
            ring.setBackground(U.shape(0x00000000, 99));
            View dot = new View(a);
            dot.setBackground(U.shape(T.ACC, 99));
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(U.dp(9), U.dp(9));
            dlp.gravity = Gravity.CENTER;
            ring.addView(dot, dlp);
            r.addView(ring, U.lp(U.dp(19), U.dp(19)));

            LinearLayout txt = U.col();
            txt.setPadding(U.dp(10), 0, 0, 0);
            TextView nm = U.tv(fxName[i], 12.5f, T.TX, true);
            TextView ds = U.tv(fxDesc[i], 9.5f, T.TX3, false);
            ds.setPadding(0, U.dp(2), 0, 0);
            txt.addView(nm);
            txt.addView(ds);
            r.addView(txt, U.lpw(1f));

            r.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    Store.quality = idx;
                    Store.save();
                    paintFx();
                    a.applyQuality();
                    /* 切档要有一句明确反馈：效果是柔和的，不给提示用户会以为没生效 */
                    a.toast("已切到" + fxName[idx]);
                }
            });
            fxRows[i] = r;
            fxDots[i] = dot;
            fxRings[i] = ring;
            fxTitles[i] = nm;
        }
        paintFx();

        /* 背景 */
        LinearLayout bgCard = card(col);
        bgCard.addView(sectionTitle("背景"));

        LinearLayout seg = U.row();
        seg.setBackground(U.shape(T.alpha(0xFF584C7C, 0.05f), 13));
        seg.setPadding(U.dp(4), U.dp(4), U.dp(4), U.dp(4));
        LinearLayout.LayoutParams seglp = U.matchH();
        seglp.topMargin = U.dp(9);
        bgCard.addView(seg, seglp);
        final TextView m0 = segBtn("季节渐变");
        final TextView m1 = segBtn("图片");
        seg.addView(m0, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seg.addView(m1, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        m0.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                Store.bgMode = 0;
                Store.save();
                bg.setImageIndex(-1);
                paintBgPick(seg, m0, m1);
            }
        });
        m1.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                Store.bgMode = 1;
                Store.save();
                applyBgImage();
                bg.setDim(Store.bgDim);
                paintBgPick(seg, m0, m1);
            }
        });

        bgPickRow = U.row();
        LinearLayout.LayoutParams bprlp = U.matchH();
        bprlp.topMargin = U.dp(10);
        /* 缩略图横排会超出屏宽（6 张 × 59dp），必须能横向滑，否则后两张被裁掉 */
        HorizontalScrollView bpHs = new HorizontalScrollView(a);
        bpHs.setHorizontalScrollBarEnabled(false);
        bpHs.setClipToPadding(false);
        bpHs.addView(bgPickRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bgCard.addView(bpHs, bprlp);
        buildBgPick();

        LinearLayout bgTools = U.row();
        LinearLayout.LayoutParams btlp = U.matchH();
        btlp.topMargin = U.dp(8);
        bgCard.addView(bgTools, btlp);
        TextView addBg = U.tv("添加图片", 10.5f, T.ACC_INK, true);
        addBg.setBackground(U.shape(T.alpha(T.ACC, 0.12f), 12));
        addBg.setPadding(U.dp(12), U.dp(7), U.dp(12), U.dp(7));
        addBg.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { pickImage(REQ_BG); }
        });
        bgTools.addView(addBg);
        TextView clearBg = U.tv("清空背景", 10.5f, T.TX3, true);
        clearBg.setPadding(U.dp(12), U.dp(7), 0, U.dp(7));
        clearBg.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                Store.bgMode = 0;
                Store.bgPick = 0;
                Store.save();
                bg.setImageIndex(-1);
                paintBgPick(seg, m0, m1);
                a.toast("已回到季节渐变");
            }
        });
        bgTools.addView(clearBg);

        /*
         * 切换方式：Store.bgRotate 这个字段从网页版搬过来后一直是个死字段 ——
         * 只有读写没有 UI，也没有任何地方真的按它换图。这里把入口和生效逻辑一起补上。
         */
        final String[] rotOpts = {"固定一张", "每日随机", "按顺序轮换"};
        pickRow(bgCard, "切换方式",
                rotOpts[Math.max(0, Math.min(2, Store.bgRotate))], rotOpts, new Pick() {
                    @Override public void onPick(String v) {
                        int idx = 0;
                        for (int i = 0; i < rotOpts.length; i++) {
                            if (rotOpts[i].equals(v)) { idx = i; break; }
                        }
                        Store.bgRotate = idx;
                        Store.save();
                        a.applyBg();
                        buildBgPick();
                    }
                });

        sliderRow(bgCard, "模糊", 0, 30, Store.bgBlur, new U.Slider.OnChange() {
            @Override public void onChange(int v, boolean fromUser) {
                Store.bgBlur = v;
                Store.save();
                /*
                 * 原来只存了值，从没通知背景层 —— 滑杆拖到底画面纹丝不动，
                 * 用户直接判定「模糊不能用」。必须把值送进绘制管线。
                 */
                bg.setBlur(v);
            }
        });
        sliderRow(bgCard, "遮罩", 0, 80, Store.bgDim, new U.Slider.OnChange() {
            @Override public void onChange(int v, boolean fromUser) {
                Store.bgDim = v;
                Store.save();
                bg.setDim(v);
            }
        });

        /* 主题色（网页版 ⑪：预设色板 / 手输色号 / 从当前背景取色） */
        buildAccentCard(col);

        /* 声音 */
        LinearLayout voiceCard = card(col);
        voiceCard.addView(sectionTitle("声音与节拍"));
        switchRow(voiceCard, "节拍器", Store.metro, new U.Toggle.OnChange() {
            @Override public void onChange(boolean on) {
                Store.metro = on;
                Store.save();
            }
        });
        pickRow(voiceCard, "节拍音色", Store.tone, Metronome.TONES, new Pick() {
            @Override public void onPick(String v) {
                Store.tone = v;
                Store.save();
            }
        });
        switchRow(voiceCard, "洛天依语音", Store.voice, new U.Toggle.OnChange() {
            @Override public void onChange(boolean on) {
                Store.voice = on;
                Store.save();
                Voice.enabled = on;
                if (!on) Voice.hardStop();
            }
        });
        pickRow(voiceCard, "语音频率", Store.voiceRate, new String[]{"安静", "标准", "频繁"}, new Pick() {
            @Override public void onPick(String v) {
                Store.voiceRate = v;
                Store.save();
            }
        });

        /* 曲库 */
        LinearLayout libCard = card(col);
        libCard.addView(sectionTitle("曲库"));
        statLine = U.tv("", 11, T.TX2, false);
        statLine.setLineSpacing(U.dp(4), 1f);
        statLine.setPadding(0, U.dp(8), 0, 0);
        libCard.addView(statLine);
        LinearLayout libBtns = U.row();
        LinearLayout.LayoutParams lblp = U.matchH();
        lblp.topMargin = U.dp(10);
        libCard.addView(libBtns, lblp);
        TextView clr = U.tv("清空导入的歌曲", 10.5f, T.DANGER, true);
        clr.setBackground(U.shape(T.alpha(T.DANGER, 0.10f), 12));
        clr.setPadding(U.dp(12), U.dp(7), U.dp(12), U.dp(7));
        clr.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { confirmClearSongs(); }
        });
        libBtns.addView(clr);
        TextView openMusic = U.tv("去音乐页管理 ›", 10.5f, T.ACC_INK, true);
        openMusic.setPadding(U.dp(14), U.dp(7), 0, U.dp(7));
        openMusic.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.selectTab(3); }
        });
        libBtns.addView(openMusic);

        /* 数据 */
        LinearLayout dataCard = card(col);
        dataCard.addView(sectionTitle("本机数据"));
        TextView reset = U.tv("清除本机数据（打卡 / 昵称 / 背景 / 歌单）", 10.5f, T.DANGER, true);
        reset.setPadding(0, U.dp(9), 0, 0);
        reset.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { confirmReset(); }
        });
        dataCard.addView(reset);

        /* 关于 */
        LinearLayout about = card(col);
        about.addView(sectionTitle("关于"));
        versionLine = infoRow(about, "版本", "2.1.0-native");
        /* 彩蛋：连点版本号 7 次开调试面板。
           点击同时绑到「值 TextView」和它所在的整行容器上 —— 之前只给值绑，
           文字窄、旁边一片空白点不动，QA 表现为「点 2.1.0-native 没反应」 */
        OnClickListener verTap = new OnClickListener() {
            @Override public void onClick(View v) { tapVersion(); }
        };
        View verRow = (View) versionLine.getParent();
        if (verRow != null) {
            verRow.setOnClickListener(verTap);
            verRow.setClickable(true);
            verRow.setFocusable(true);
        }
        versionLine.setOnClickListener(verTap);
        versionLine.setClickable(true);
        versionLine.setFocusable(true);
        infoRow(about, "构建", "Java + 系统 View · 无 WebView");
        infoRow(about, "开发者", "Cory · B 站「本人内心十分开朗」");
        infoRow(about, "声明", "粉丝同人作品，非官方");
        TextView replay = U.tv("重看使用说明", 10.5f, T.ACC_INK, true);
        replay.setPadding(0, U.dp(10), 0, 0);
        replay.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.showGuide(); }
        });
        about.addView(replay);

        /* 调试（隐藏） */
        LinearLayout dbg = card(col);
        dbg.setVisibility(View.GONE);
        dbgCard = dbg;
        dbg.addView(sectionTitle("调试"));
        TextView dbgTxt = U.tv("今日打卡 " + Store.todayCount() + " 次 · 本月绽放 "
                + Store.curPct() + "%", 10.5f, T.TX2, false);
        dbgTxt.setPadding(0, U.dp(8), 0, 0);
        dbg.addView(dbgTxt);
        TextView dbgReset = U.tv("重置本机打卡记录", 10.5f, T.DANGER, true);
        dbgReset.setPadding(0, U.dp(8), 0, 0);
        dbgReset.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                for (String k : new String[]{"days", "months"}) {
                    a.getSharedPreferences("lty_store_v1", 0).edit().remove(k).apply();
                }
                Store.days.clear();
                Store.totalMin = 0;
                Store.save();
                Store.load(a);
                refresh();
                a.toast("打卡记录已重置");
            }
        });
        dbg.addView(dbgReset);
    }

    /* ---------------- 小工具 ---------------- */

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c = U.col();
        c.setPadding(U.dp(16), U.dp(14), U.dp(16), U.dp(15));
        c.setBackground(U.glass(22));
        U.shadow(c, 8, 0x2E6A548C);
        LinearLayout.LayoutParams lp = U.matchH();
        lp.topMargin = U.dp(12);
        parent.addView(c, lp);
        return c;
    }

    private TextView sectionTitle(String s) {
        return U.section(s);
    }

    private TextView infoRow(LinearLayout parent, String k, String v) {
        LinearLayout line = U.row();
        line.setPadding(0, U.dp(8), 0, 0);
        TextView kk = U.tv(k, 10.5f, T.TX3, false);
        kk.setWidth(U.dp(56));
        line.addView(kk);
        TextView vv = U.tv(v, 11, T.TX, false);
        line.addView(vv, U.lpw(1f));
        parent.addView(line);
        return vv;
    }

    private TextView segBtn(String s) {
        TextView t = U.tv(s, 11, T.TX2, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, U.dp(8), 0, U.dp(8));
        return t;
    }

    /* ---------------- 主题色（网页版 ⑪ 自定义主题色 + 从背景取色） ---------------- */

    private final java.util.List<TextView> accSw = new java.util.ArrayList<>();
    private final java.util.List<String> accHex = new java.util.ArrayList<>();
    private LinearLayout accPickRow;

    /** 预设色板 + 手输色号 + 从当前背景取色；色块一行 6 个 */
    private void buildAccentCard(LinearLayout col) {
        LinearLayout card = card(col);
        card.addView(sectionTitle("主题色"));
        TextView tip = U.tv("默认跟着季节走。点色块直接换，也可以输入色号（如 66CCFF）。",
                9.5f, T.TX3, false);
        tip.setPadding(0, U.dp(6), 0, U.dp(2));
        card.addView(tip);

        /* 第一格「跟随季节」用空串占位，后面是预设色 */
        String[] cells = new String[T.PRESETS.length + 1];
        cells[0] = "";
        System.arraycopy(T.PRESETS, 0, cells, 1, T.PRESETS.length);

        LinearLayout row = null;
        for (int i = 0; i < cells.length; i++) {
            if (i % 6 == 0) {
                row = U.row();
                LinearLayout.LayoutParams rlp = U.matchH();
                rlp.topMargin = U.dp(6);
                card.addView(row, rlp);
            }
            final String hex = cells[i];
            TextView sw = new TextView(a);
            sw.setGravity(Gravity.CENTER);
            sw.setTextSize(11);
            sw.setTypeface(Typeface.DEFAULT_BOLD);
            sw.setShadowLayer(U.dp(2), 0, U.dp(1), 0x99000000);   /* 浅色块上白勾也看得见 */
            if (hex.isEmpty()) {
                GradientDrawable g = new GradientDrawable(
                        GradientDrawable.Orientation.TL_BR, new int[]{0xFFF8BE93, 0xFF7FC9F5});
                g.setCornerRadius(U.dp(10));
                sw.setBackground(g);
            } else {
                sw.setBackground(U.shape(Color.parseColor(hex), 10));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, U.dp(34), 1f);
            lp.rightMargin = U.dp(6);
            row.addView(sw, lp);
            sw.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) { pickAccent(hex); }
            });
            accSw.add(sw);
            accHex.add(hex);
        }

        /* 手输色号 */
        LinearLayout hexRow = U.row();
        hexRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp = U.matchH();
        hlp.topMargin = U.dp(10);
        card.addView(hexRow, hlp);

        final EditText hexIn = new EditText(a);
        hexIn.setHint("66CCFF");
        hexIn.setTextSize(12f);
        hexIn.setSingleLine(true);
        hexIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        hexIn.setPadding(U.dp(12), U.dp(8), U.dp(12), U.dp(8));
        hexIn.setBackground(U.shape(0xFFFFFFFF, 12));
        hexIn.setHintTextColor(T.TX3);
        hexIn.setTextColor(T.TX);
        hexRow.addView(hexIn, U.lpw(1f));

        TextView applyHex = U.tv("应用", 11, T.ACC_INK, true);
        applyHex.setBackground(U.shape(T.alpha(T.ACC, 0.12f), 12));
        applyHex.setPadding(U.dp(16), U.dp(9), U.dp(16), U.dp(9));
        LinearLayout.LayoutParams alp = U.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.leftMargin = U.dp(8);
        hexRow.addView(applyHex, alp);
        applyHex.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                String hex = T.normalizeHex(hexIn.getText().toString());
                if (hex.length() != 7) { a.toast("色号要是 6 位，比如 66CCFF"); return; }
                pickAccent(hex);
                hexIn.setText("");
            }
        });

        /* 从当前背景取色 */
        TextView fromBg = U.tv("从当前背景取色", 11, T.ACC_INK, true);
        fromBg.setGravity(Gravity.CENTER);
        fromBg.setPadding(0, U.dp(10), 0, U.dp(10));
        fromBg.setBackground(U.shape(T.alpha(T.ACC, 0.12f), 12));
        LinearLayout.LayoutParams flp = U.matchH();
        flp.topMargin = U.dp(10);
        card.addView(fromBg, flp);
        fromBg.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { pickFromBg(); }
        });

        accPickRow = U.row();
        accPickRow.setVisibility(View.GONE);
        LinearLayout.LayoutParams plp = U.matchH();
        plp.topMargin = U.dp(8);
        card.addView(accPickRow, plp);

        paintAccentDots();
    }

    /** hex 为空 = 回到跟随季节 */
    private void pickAccent(String hex) {
        Store.accent = T.normalizeHex(hex);
        Store.save();
        a.applyAccent(Store.accent);
        paintAccentDots();
        a.toast(Store.accent.isEmpty() ? "主题色跟随季节" : ("主题色 " + Store.accent));
    }

    private void paintAccentDots() {
        String cur = Store.accent == null ? "" : Store.accent;
        for (int i = 0; i < accSw.size(); i++) {
            String h = accHex.get(i);
            boolean on = h.isEmpty() ? cur.isEmpty() : h.equalsIgnoreCase(cur);
            TextView v = accSw.get(i);
            v.setText(on ? "✓" : (h.isEmpty() ? "季" : ""));
            v.setTextColor(0xFFFFFFFF);
        }
    }

    /** 从当前生效的背景图里挑 6 个候选主题色，首个直接应用（与网页版行为一致） */
    private void pickFromBg() {
        String path;
        boolean isAsset;
        if (Store.bgMode == 1 && Store.bgPick == 4 && !Store.bgCustom.isEmpty()
                && new File(Store.bgCustom).exists()) {
            path = Store.bgCustom;
            isAsset = false;
        } else if (Store.bgMode == 1) {
            int idx = Math.max(0, Math.min(BgView.IMGS.length - 1, Store.bgPick));
            path = BgView.IMGS[idx];
            isAsset = true;
        } else {
            a.toast("先在下面选一张背景图，再取色");
            return;
        }
        String[] cols = ColorPick.from(a, path, isAsset, 6);
        if (cols.length == 0) {
            a.toast("这张图颜色太素，取不出合适的主题色");
            return;
        }
        accPickRow.removeAllViews();
        accPickRow.setVisibility(View.VISIBLE);
        for (final String hex : cols) {
            TextView sw = new TextView(a);
            sw.setBackground(U.shape(Color.parseColor(hex), 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, U.dp(30), 1f);
            lp.rightMargin = U.dp(6);
            accPickRow.addView(sw, lp);
            sw.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) { pickAccent(hex); }
            });
        }
        pickAccent(cols[0]);
        a.toast("取到 " + cols.length + " 个颜色，点色块可换");
    }

    /** bgMode=1 时按 bgPick 应用背景：4=自定义文件，0..3=内置立绘 */
    private void applyBgImage() {
        if (Store.bgPick == 4 && !Store.bgCustom.isEmpty()) {
            bg.setImageFile(Store.bgCustom);
        } else {
            bg.setImageIndex(Store.bgPick);
        }
    }

    private void paintBgPick(LinearLayout seg, TextView m0, TextView m1) {
        for (int i = 0; i < 2; i++) {
            TextView t = (TextView) seg.getChildAt(i);
            boolean on = i == Store.bgMode;
            t.setTextColor(on ? T.ACC_INK : T.TX2);
            t.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            t.setBackground(on ? U.shape(0xFFFFFFFF, 10) : null);
            if (on) U.shadow(t, 3, 0x2E6A548C);
        }
        buildBgPick();
    }

    private void paintFx() {
        for (int i = 0; i < 3; i++) {
            if (fxRows[i] == null) continue;
            boolean on = Store.quality == i;
            fxRows[i].setBackground(on ? U.shape(T.alpha(T.ACC, 0.10f), 14)
                    : U.shape(0x00000000, 14));
            GradientDrawable ring = U.shape(0x00000000, 99);
            ring.setStroke(U.dp(1.6f), on ? T.ACC : T.alpha(0xFF584C7C, 0.26f));
            fxRings[i].setBackground(ring);
            fxDots[i].setVisibility(on ? View.VISIBLE : View.INVISIBLE);
            fxTitles[i].setTextColor(on ? T.ACC_INK : T.TX);
        }
    }

    private void buildBgPick() {
        bgPickRow.removeAllViews();
        for (int i = 0; i < BgView.IMGS.length; i++) {
            final int idx = i;
            FrameLayout box = new FrameLayout(a);
            box.setBackground(U.shape(Store.bgMode == 1 && Store.bgPick == i
                    ? T.ACC : T.alpha(0xFF584C7C, 0.06f), 12));
            box.setPadding(U.dp(2), U.dp(2), U.dp(2), U.dp(2));
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(thumb(BgView.IMGS[i]));
            box.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            box.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    Store.bgMode = 1;
                    Store.bgPick = idx;
                    /* 手动点了一张 = 明确要这张，轮换模式要退回「固定」，
                       否则 daily/sequence 会把它换成今天轮到的那张，用户会以为点错了 */
                    Store.bgRotate = 0;
                    Store.save();
                    a.applyBg();
                    buildBgPick();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    U.dp(52), U.dp(68));
            lp.rightMargin = U.dp(7);
            bgPickRow.addView(box, lp);
        }
        /* 自定义图（添加图片导入的）：有就追加一张缩略图，点击应用文件背景 */
        if (!Store.bgCustom.isEmpty() && new java.io.File(Store.bgCustom).exists()) {
            FrameLayout box = new FrameLayout(a);
            box.setBackground(U.shape(Store.bgMode == 1 && Store.bgPick == 4
                    ? T.ACC : T.alpha(0xFF584C7C, 0.06f), 12));
            box.setPadding(U.dp(2), U.dp(2), U.dp(2), U.dp(2));
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(thumbFile(Store.bgCustom));
            box.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            box.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    Store.bgMode = 1;
                    Store.bgPick = 4;
                    Store.bgRotate = 0;
                    Store.save();
                    a.applyBg();
                    buildBgPick();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    U.dp(52), U.dp(68));
            lp.rightMargin = U.dp(7);
            bgPickRow.addView(box, lp);
        }
    }

    private Bitmap thumb(String asset) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 16;
            InputStream in = a.getAssets().open(asset);
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            in.close();
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    private Bitmap thumbFile(String path) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 16;
            InputStream in = new java.io.FileInputStream(path);
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            in.close();
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    private void sliderRow(LinearLayout parent, String name, int min, int max, int val,
                           U.Slider.OnChange cb) {
        LinearLayout row = U.row();
        LinearLayout.LayoutParams lp = U.matchH();
        lp.topMargin = U.dp(6);
        parent.addView(row, lp);
        TextView n = U.tv(name, 10.5f, T.TX3, false);
        n.setWidth(U.dp(30));
        row.addView(n);
        U.Slider s = new U.Slider(a);
        s.setAccent(T.ACC);
        s.set(min, max, 1, val);
        s.cb = cb;
        row.addView(s, U.lpw(1f));
    }

    private void switchRow(LinearLayout parent, String name, boolean on,
                           final U.Toggle.OnChange cb) {
        LinearLayout row = U.row();
        LinearLayout.LayoutParams lp = U.matchH();
        lp.topMargin = U.dp(8);
        parent.addView(row, lp);
        row.addView(U.tv(name, 11.5f, T.TX, false), U.lpw(1f));
        U.Toggle t = new U.Toggle(a);
        t.setAccent(T.ACC);
        t.set(on);
        t.cb = cb;
        row.addView(t, U.lp(U.dp(46), U.dp(27)));
    }

    interface Pick { void onPick(String v); }

    private void pickRow(LinearLayout parent, String name, String val, final String[] opts,
                         final Pick cb) {
        LinearLayout row = U.row();
        LinearLayout.LayoutParams lp = U.matchH();
        lp.topMargin = U.dp(8);
        parent.addView(row, lp);
        row.addView(U.tv(name, 11.5f, T.TX, false), U.lpw(1f));
        /* 值 + 自绘三角组成一枚药丸；三角单独画，避免系统字体缺「▾」退化成逗号 */
        LinearLayout pill = U.row();
        pill.setGravity(Gravity.CENTER);
        pill.setBackground(U.shape(T.alpha(T.ACC, 0.10f), 12));
        pill.setPadding(U.dp(11), U.dp(6), U.dp(9), U.dp(6));
        final TextView v = U.tv(val, 10.5f, T.ACC_INK, true);
        pill.addView(v);
        U.Caret caret = new U.Caret(a).color(T.ACC_INK);
        LinearLayout.LayoutParams clp = U.lp(U.dp(9), U.dp(6));
        clp.leftMargin = U.dp(5);
        pill.addView(caret, clp);
        pill.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View view) {
                new AlertDialog.Builder(a)
                        .setTitle("选择")
                        .setItems(opts, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                v.setText(opts[w]);
                                cb.onPick(opts[w]);
                            }
                        })
                        .show();
            }
        });
        row.addView(pill);
    }

    /* ---------------- 交互 ---------------- */

    private void editNick() {
        final EditText et = new EditText(a);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setText(Store.nick);
        et.setHint("最多 12 个字");
        new AlertDialog.Builder(a)
                .setTitle("昵称")
                .setView(et)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String s = et.getText().toString().trim();
                        if (s.length() == 0) s = "跑者";
                        if (s.length() > 12) s = s.substring(0, 12);
                        Store.nick = s;
                        Store.save();
                        nickVal.setText(s);
                        a.refreshHome();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void pickImage(int req) {
        Intent it = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        it.addCategory(Intent.CATEGORY_OPENABLE);
        it.setType("image/*");
        try {
            a.startActivityForResult(it, req);
        } catch (Exception e) {
            a.toast("没有可用的图片选择器");
        }
    }

    void onPickResult(int req, int res, Intent data) {
        if (res != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        if (req == REQ_AVATAR) {
            try {
                InputStream in = a.getContentResolver().openInputStream(u);
                File out = new File(a.getFilesDir(), "avatar.jpg");
                FileOutputStream fos = new FileOutputStream(out);
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                fos.close();
                in.close();
                Store.avatar = out.getAbsolutePath();
                Store.save();
                loadAvatar();
                a.toast("头像已更新");
            } catch (Exception e) {
                a.toast("设置头像失败");
            }
        } else if (req == REQ_BG) {
            try {
                /* 先解码出适合屏幕的尺寸再落盘，避免原图占满私有空间 */
                BitmapFactory.Options probe = new BitmapFactory.Options();
                probe.inJustDecodeBounds = true;
                InputStream i0 = a.getContentResolver().openInputStream(u);
                BitmapFactory.decodeStream(i0, null, probe);
                if (i0 != null) i0.close();
                int sample = 1;
                if (probe.outWidth > 0) {
                    while (probe.outWidth / (sample * 2) >= 1080) sample *= 2;
                } else {
                    /* 探测失败（outWidth = -1）时原循环不执行 → inSampleSize=1 按原图解码。
                       6000×4000 的图 = 96MB(A_8888)，必 OOM，而且 OOM 是 Error 抓不到。 */
                    sample = 8;
                }

                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = sample;
                InputStream in = a.getContentResolver().openInputStream(u);
                Bitmap b = BitmapFactory.decodeStream(in, null, o);
                if (in != null) in.close();
                if (b == null) throw new IllegalStateException("decode failed");

                File out = new File(a.getFilesDir(), "bg_custom.jpg");
                FileOutputStream fos = new FileOutputStream(out);
                b.compress(Bitmap.CompressFormat.JPEG, 88, fos);
                fos.close();
                b.recycle();

                Store.bgMode = 1;
                Store.bgPick = 4;
                Store.bgCustom = out.getAbsolutePath();
                Store.save();
                bg.setImageFile(Store.bgCustom);
                bg.setDim(Store.bgDim);
                buildBgPick();
                a.toast("自定义背景已生效");
            } catch (OutOfMemoryError e) {
                /* 超大图解码失败是 Error 不是 Exception，原 catch(Exception) 兜不住 → 直接崩。
                   这里必须明确提示，不能让用户以为「点了一下没反应」。 */
                a.toast("图片太大，换一张小一点的");
            } catch (Exception e) {
                a.toast("导入背景失败");
            }
        }
    }

    private void loadAvatar() {
        if (Store.avatar == null || Store.avatar.length() == 0) return;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            Bitmap b = BitmapFactory.decodeFile(Store.avatar, o);
            if (b != null) avatarImg.setImageBitmap(b);
        } catch (Exception e) { }
    }

    private void tapVersion() {
        long now = System.currentTimeMillis();
        if (now - verTapT > 1200) verTap = 0;
        verTapT = now;
        verTap++;
        if (verTap >= 7) {
            verTap = 0;
            boolean show = dbgCard.getVisibility() != View.VISIBLE;
            dbgCard.setVisibility(show ? View.VISIBLE : View.GONE);
            a.toast(show ? "调试面板已打开" : "调试面板已关闭");
        } else if (verTap >= 4) {
            a.toast("再点 " + (7 - verTap) + " 次");
        }
    }

    private void confirmClearSongs() {
        new AlertDialog.Builder(a)
                .setTitle("清空导入的歌曲")
                .setMessage("只删你导入的歌，内置 4 首不动。此操作不可恢复。")
                .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        for (int i = Lib.tracks.size() - 1; i >= 0; i--) {
                            Lib.Track t = Lib.tracks.get(i);
                            if (!t.asset) Lib.remove(a, t);
                        }
                        Lib.save(a);
                        player.setList(Lib.toSongs());
                        refresh();
                        a.toast("已清空导入的歌曲");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmReset() {
        new AlertDialog.Builder(a)
                .setTitle("清除本机数据")
                .setMessage("打卡、绽放、昵称、背景、歌单全部清空，曲库保留。不可恢复。")
                .setPositiveButton("全部清除", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Store.resetAll(a);
                        Store.load(a);
                        a.applyBg();
                        a.refreshHome();
                        a.toast("已清除");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /* ---------------- 刷新 ---------------- */

    @Override public void onShown() { refresh(); loadAvatar(); }

    private void refresh() {
        if (statLine == null) return;
        int imp = 0;
        long size = 0;
        int withBpm = 0;
        for (Lib.Track t : Lib.tracks) {
            if (!t.asset) {
                imp++;
                File f = new File(t.path);
                if (f.exists()) size += f.length();
            }
            if (t.bpm > 0) withBpm++;
        }
        statLine.setText("曲库 " + Lib.tracks.size() + " 首（内置 4 · 导入 " + imp + "）\n"
                + "已识别 BPM " + withBpm + " 首 · 预制表 " + BpmTable.size() + " 首\n"
                + "导入文件 " + String.format("%.1f", size / 1048576f) + " MB\n"
                + "打卡 " + Store.days.size() + " 天 · 累计 " + Store.totalMin + " 分钟");
        nickVal.setText(Store.nick);
    }
}
