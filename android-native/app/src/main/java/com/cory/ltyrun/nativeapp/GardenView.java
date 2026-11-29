package com.cory.ltyrun.nativeapp;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 赏花页：季节切换 → 花舞台 → 收集 → 绽放轨迹（可拖）→ 去跑步。
 *
 * 时间线是自绘的：拖动时按月份位置预览那一月的绽放度，松手回到当前月。
 */
public class GardenView extends ScrollView implements MainActivity.Page {

    private final MainActivity a;
    private final Player player;

    private FlowerView flower;
    private TextView title, pctTxt, capTxt, name, desc, tlVal, monthLbl;
    private final TextView[] ticks = new TextView[3];
    private LinearLayout seg, collect;
    private Timeline timeline;
    /** 滑杆正在拖动：期间拒绝 refreshData，避免预览被外部刷新打断 */
    private boolean dragGuard = false;

    public GardenView(MainActivity act, Player p) {
        super(act);
        this.a = act;
        this.player = p;
        setFillViewport(true);
        setClipToPadding(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        build();
        refreshData();
    }

    private void build() {
        LinearLayout col = U.col();
        col.setPadding(U.dp(20), U.dp(14), U.dp(20), U.dp(20));
        addView(col, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        /* 顶栏 */
        LinearLayout head = U.row();
        TextView back = U.tv("‹  花历", 12, T.TX2, true);
        back.setBackground(U.shape(T.alpha(0xFF584C7C, 0.06f), 14));
        back.setPadding(U.dp(12), U.dp(7), U.dp(12), U.dp(7));
        U.readable(back);
        back.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.openOverlay(new AtlasView(a)); }
        });
        head.addView(back, U.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        title = U.tv(T.FLOWER_TITLE[T.season], 15, T.TX, true);
        title.setGravity(Gravity.CENTER);
        head.addView(title, U.lpw(1f));
        head.addView(new View(a), U.lp(U.dp(64), U.dp(1)));
        col.addView(head);

        /* 季节段控 */
        seg = U.row();
        seg.setBackground(U.shape(T.alpha(0xFF584C7C, 0.05f), 16));
        seg.setPadding(U.dp(4), U.dp(4), U.dp(4), U.dp(4));
        LinearLayout.LayoutParams slp = U.matchH();
        slp.topMargin = U.dp(14);
        col.addView(seg, slp);
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView b = U.tv(T.FLOWER_NAME[i], 11, T.TX2, false);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, U.dp(9), 0, U.dp(9));
            b.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    int[] loc = new int[2];
                    v.getLocationOnScreen(loc);
                    a.setSeason(idx, loc[0] + v.getWidth() / 2f, loc[1] + v.getHeight() / 2f);
                }
            });
            seg.addView(b, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        paintSeg();

        /* 花舞台。百分比胶囊搬到舞台外面之后总高多了一行，这里收掉 30dp 保住折叠线 */
        FrameLayout stage = new FrameLayout(a);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(240));
        stlp.topMargin = U.dp(8);
        col.addView(stage, stlp);

        flower = new FlowerView(a);
        flower.load(T.FLOWER_KEY[T.season]);
        stage.addView(flower, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        /* 百分比 + 状态：挪到花舞台下沿之外。
           原来是压在舞台里，胶囊正好盖住花茎、下面一行小字又被半透明的茎穿过看不清。 */
        LinearLayout bot = U.row();
        bot.setGravity(Gravity.CENTER);
        pctTxt = U.num("0%", 15, T.ACC_INK, true);
        pctTxt.setGravity(Gravity.CENTER);
        pctTxt.setBackground(U.glass(99));
        pctTxt.setPadding(U.dp(13), U.dp(5), U.dp(13), U.dp(5));
        U.shadow(pctTxt, 6, 0x356A548C);
        capTxt = U.tv("第 2 月 · 绽放中", 9.5f, T.TX2, false);
        capTxt.setGravity(Gravity.CENTER);
        U.readable(capTxt);
        bot.addView(pctTxt);
        LinearLayout.LayoutParams caplp = U.lp(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        caplp.leftMargin = U.dp(9);
        bot.addView(capTxt, caplp);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = U.dp(4);
        col.addView(bot, blp);

        /* 花名 */
        name = U.tv(T.FLOWER_TITLE[T.season], 22, T.TX, true);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = U.matchH();
        nlp.topMargin = U.dp(2);
        col.addView(name, nlp);
        desc = U.tv(T.FLOWER_SUB[T.season], 11, T.TX2, false);
        desc.setGravity(Gravity.CENTER);
        desc.setPadding(0, U.dp(5), 0, 0);
        U.readable(desc);
        col.addView(desc);

        /* 收集 */
        LinearLayout cwrap = U.col();
        cwrap.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams clp = U.matchH();
        clp.topMargin = U.dp(14);
        col.addView(cwrap, clp);
        collect = U.row();
        collect.setGravity(Gravity.CENTER);
        cwrap.addView(collect);
        TextView cnote = U.tv("每季三朵 · 每月开满即收集", 9.5f, T.TX2, false);
        cnote.setGravity(Gravity.CENTER);
        cnote.setPadding(0, U.dp(7), 0, 0);
        U.readable(cnote);
        cwrap.addView(cnote);

        /* 绽放轨迹 */
        LinearLayout tlCard = U.col();
        tlCard.setPadding(U.dp(16), U.dp(14), U.dp(16), U.dp(14));
        tlCard.setBackground(U.glass(22));
        U.shadow(tlCard, 8, 0x2E6A548C);
        LinearLayout.LayoutParams tlp = U.matchH();
        tlp.topMargin = U.dp(14);
        col.addView(tlCard, tlp);

        LinearLayout tHead = U.row();
        tHead.addView(U.tv("绽放轨迹", 12, T.TX, true), U.lpw(1f));
        tlVal = U.num("0%", 13, T.ACC_INK, true);
        tHead.addView(tlVal);
        tlCard.addView(tHead);

        timeline = new Timeline(a);
        LinearLayout.LayoutParams tmlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(46));
        tmlp.topMargin = U.dp(8);
        tlCard.addView(timeline, tmlp);
        timeline.cb = new Timeline.OnDrag() {
            @Override public void onDrag(int pct, boolean released) {
                /* 对齐网页版 patch.js 5d：拖动是「连续 0-100 预览」，不量化到月份。
                   原来按月量化再去查 Store.monthPct，三个月都没打卡时拖到哪都返回 0，
                   滑杆看起来「完全没反应」——这就是 Bug A 的根因。 */
                /* 拖动期间挡住外部来的 refreshData（onShown / 回填数据等），
                   否则预览会被瞬间打回当月值；松手时下面照常 refreshData */
                dragGuard = !released;
                tlVal.setText(pct + "%");
                if (pctTxt != null) pctTxt.setText(pct + "%");   /* 网页版连 phPct 一起刷 */
                int mi = pct <= 33 ? 0 : (pct <= 66 ? 1 : 2);    /* 只用来高亮最近月份标签 */
                monthLbl.setText(T.FLOWER_MONTHS[T.season][mi] + " 月");
                /* 花按 pct 取帧实时预览，松手回到当月 */
                if (flower != null) flower.setProgress(pct);
                paintTicks(mi);
                if (released) refreshData();
            }
        };

        /* 三个月刻度：网页版 tl-months 的三个月份标签 */
        LinearLayout tickRow = U.row();
        LinearLayout.LayoutParams trp = U.matchH();
        trp.topMargin = U.dp(10);
        tlCard.addView(tickRow, trp);
        for (int i = 0; i < 3; i++) {
            ticks[i] = U.tv(T.FLOWER_MONTHS[T.season][i] + " 月", 9, T.TX3, false);
            ticks[i].setGravity(Gravity.CENTER);
            tickRow.addView(ticks[i], new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        LinearLayout mrow = U.row();
        monthLbl = U.tv("", 9, T.TX3, false);
        monthLbl.setVisibility(View.GONE);
        mrow.addView(monthLbl);
        mrow.addView(U.tv("左右拖动，预览整季绽放", 9, T.TX2, false), U.lpw(1f));
        tlCard.addView(mrow);

        /* CTA */
        /* 两行 CTA：主标题 + 一句说明（网页版 .flower-next 是 b + i 两层） */
        LinearLayout cta = U.col();
        cta.setGravity(Gravity.CENTER);
        cta.setBackground(U.accBtn(T.ACC, 24));
        U.glow(cta, 10);
        LinearLayout.LayoutParams ctalp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(56));
        ctalp.topMargin = U.dp(12);
        TextView ctaT = U.tv("开始今天的绽放", 13, 0xFFFFFFFF, true);
        ctaT.setGravity(Gravity.CENTER);
        TextView ctaS = U.tv("点这里进跑步 · 跑完这朵花会再开一点", 9, 0xC9FFFFFF, false);
        ctaS.setGravity(Gravity.CENTER);
        ctaS.setPadding(0, U.dp(3), 0, 0);
        cta.addView(ctaT);
        cta.addView(ctaS);
        cta.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { a.selectTab(2); }
        });
        col.addView(cta, ctalp);
    }

    private void paintSeg() {
        for (int i = 0; i < seg.getChildCount(); i++) {
            TextView b = (TextView) seg.getChildAt(i);
            boolean on = i == T.season;
            b.setTextColor(on ? T.ACC_INK : T.TX2);
            b.setTypeface(on ? android.graphics.Typeface.DEFAULT_BOLD
                    : android.graphics.Typeface.DEFAULT);
            b.setBackground(on ? U.shape(0xFFFFFFFF, 13) : null);
            if (on) U.shadow(b, 4, 0x2E6A548C);
        }
    }

    private void paintCollect() {
        collect.removeAllViews();
        int cur = Store.monthIdx();
        for (int i = 0; i < 3; i++) {
            int v = Store.monthPct(T.season, i);
            boolean full = v >= 100;
            boolean now = i == cur;
            FrameLayout box = new FrameLayout(a);
            View dot = new View(a);
            if (full) {
                dot.setBackground(U.shape(T.ACC, 99));
            } else if (now) {
                android.graphics.drawable.GradientDrawable g =
                        U.shape(T.alpha(T.ACC, 0.16f), 99);
                g.setStroke(U.dp(1.4f), T.alpha(T.ACC, 0.55f));
                dot.setBackground(g);
            } else {
                dot.setBackground(U.shape(T.alpha(0xFF584C7C, 0.08f), 99));
            }
            box.addView(dot, new FrameLayout.LayoutParams(U.dp(28), U.dp(28)));
            TextView n;
            if (full) {
                n = U.tv("✓", 11, 0xFFFFFFFF, true);
            } else {
                n = U.tv(String.valueOf(T.FLOWER_MONTHS[T.season][i]),
                        8.5f, now ? T.ACC_INK : T.TX3, true);
            }
            n.setGravity(Gravity.CENTER);
            box.addView(n, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(U.dp(28), U.dp(28));
            lp.leftMargin = U.dp(8);
            lp.rightMargin = U.dp(8);
            collect.addView(box, lp);
        }
    }

    private void paintTicks(int cur) {
        for (int i = 0; i < 3; i++) {
            if (ticks[i] == null) continue;
            ticks[i].setTextColor(i == cur ? T.ACC_INK : T.TX3);
            ticks[i].setTypeface(i == cur ? U.TF800 : android.graphics.Typeface.DEFAULT);
        }
    }

    @Override public void onShown() { refreshData(); paintSeg(); }

    void refreshData() {
        if (pctTxt == null) return;
        /* 双保险：滑杆拖到一半时不要被外部刷新打断（会把 tlVal 和花一起打回当月值）。
           Timeline 在 ACTION_UP 里先 drag=false 再回调，所以松手那次不受影响。 */
        if (dragGuard || (timeline != null && timeline.dragging())) return;
        if (flower != null) flower.setQuality(Store.quality);
        int pct = Store.curPct();
        pctTxt.setText(pct + "%");
        int mi = Store.monthIdx();
        capTxt.setText("第 " + (mi + 1) + " 月 · " + word(pct));
        name.setText(T.FLOWER_TITLE[T.season]);
        desc.setText(T.FLOWER_SUB[T.season]);
        title.setText(T.FLOWER_TITLE[T.season]);
        tlVal.setText(pct + "%");
        monthLbl.setText(T.FLOWER_MONTHS[T.season][mi] + " 月");
        paintCollect();
        paintTicks(mi);
        /* 花按当月绽放度定格（网页版就是按天数静态取帧） */
        if (flower != null) flower.setProgress(pct);

        int[] vals = new int[3];
        for (int i = 0; i < 3; i++) vals[i] = Store.monthPct(T.season, i);
        timeline.setData(vals, mi);
        if (flower != null) flower.refreshTheme();
    }

    private String word(int pct) {
        if (pct <= 0) return "还没开";
        if (pct < 30) return "含苞";
        if (pct < 70) return "绽放中";
        if (pct < 100) return "将满";
        return "开满了";
    }

    void release() {
        if (flower != null) flower.release();
    }

    /**
     * 切页离开时把花房帧缓存缩到 1 帧。
     * 赏花页 View 会一直留在 MainActivity.pages[1] 里（不销毁），不缩就是和首页双份 32MB。
     */
    void trim() {
        if (flower != null) flower.trimMemory();
    }

    /** 设置页切了画面效果档位 */
    void applyQuality() {
        if (flower != null) flower.setQuality(Store.quality);
    }

    /* ================= 时间线 ================= */

    static class Timeline extends View {
        /** pct = 连续 0-100 的预览百分比（不按月量化）；released = 松手 */
        interface OnDrag { void onDrag(int pct, boolean released); }

        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF track = new RectF();
        private final RectF fill = new RectF();
        private int[] vals = {0, 0, 0};
        private int cur = 1;
        private float pos = 0.5f;
        OnDrag cb;
        private boolean drag;
        /** 只有按下时那根手指能拖把手；第二根手指一律忽略 */
        private int activeId = -1;
        private Shader sh;

        Timeline(android.content.Context c) {
            super(c);
            setWillNotDraw(false);
            /* 明确标成可点：自绘 View 默认 clickable=false，事件虽然照样能进 onTouchEvent，
               但 clickable 后 ViewGroup 的分发/按压态更稳，不会出现「按住不放被当空白区」的边角情况 */
            setClickable(true);
        }

        void setData(int[] v, int curIdx) {
            vals = v;
            cur = curIdx;
            pos = (curIdx + 1) / 4f;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float cy = h * 0.46f;
            float l = U.dp(10), r = w - U.dp(10);
            float th = U.dp(4);

            track.set(l, cy - th / 2, r, cy + th / 2);
            p.setColor(T.alpha(0xFF584C7C, 0.12f));
            c.drawRoundRect(track, th / 2, th / 2, p);

            float x = l + (r - l) * pos;
            fill.set(l, cy - th / 2, Math.max(l + th, x), cy + th / 2);
            if (sh == null) {
                sh = new LinearGradient(l, cy, r, cy,
                        new int[]{T.ACC, T.ACC_D}, null, Shader.TileMode.CLAMP);
            }
            p.setShader(sh);
            c.drawRoundRect(fill, th / 2, th / 2, p);
            p.setShader(null);

            /* 三个月份刻度 */
            for (int i = 0; i < 3; i++) {
                float mx = l + (r - l) * ((i + 1) / 4f);
                p.setColor(vals[i] >= 100 ? T.ACC : T.alpha(0xFF584C7C, 0.22f));
                c.drawCircle(mx, cy, U.dp(3), p);
            }

            /* 把手 */
            p.setColor(0x25000000);
            c.drawCircle(x, cy + U.dp(1.5f), U.dp(10), p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x, cy, U.dp(10), p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(U.dp(2.4f));
            p.setColor(T.ACC);
            c.drawCircle(x, cy, U.dp(8.6f), p);
            p.setStyle(Paint.Style.FILL);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float l = U.dp(10), r = getWidth() - U.dp(10);
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                /* 第一件事就把父级滚动锁掉：只要手指落在滑杆上，ScrollView 就别想抢事件。
                   原来是先算 pos / 触发回调再去请求，虽然同一帧内也能生效，
                   但一旦哪天回调里抛异常或被重入，disallow 就漏了 —— 挪到最前面最稳。 */
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                /* 多点触控：ACTION_MOVE 里 e.getX() 取的是「第 0 号指针」，第二根手指按下后
                   第 0 号指针会变，把手会瞬间跳到另一根手指的位置上。这里锁定按下时的指针 id，
                   之后只跟随它，其它手指不参与。 */
                if (act == MotionEvent.ACTION_DOWN) activeId = e.getPointerId(0);
                int pi = activeId < 0 ? 0 : e.findPointerIndex(activeId);
                if (pi < 0) return true;
                drag = true;
                pos = Math.max(0, Math.min(1, (e.getX(pi) - l) / Math.max(1, r - l)));
                invalidate();
                /* 连续百分比：press/move 都即时预览（网页版 moveTo 就是每次 pointermove 都刷） */
                if (cb != null) cb.onDrag(Math.round(pos * 100f), false);
                return true;
            }
            if (act == MotionEvent.ACTION_POINTER_UP
                    && e.getPointerId(e.getActionIndex()) == activeId) {
                /* 正在拖的那根手指先抬起：按「松手」结束这次手势，剩下那根手指不再接管把手 */
                drag = false;
                activeId = -1;
                if (cb != null) cb.onDrag(Math.round(pos * 100f), true);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            if (act == MotionEvent.ACTION_POINTER_DOWN
                    || act == MotionEvent.ACTION_POINTER_UP) {
                /* 额外的手指按下/抬起：吃掉事件，不改 drag / 不改 pos，也不让父级 ScrollView 接管 */
                return true;
            }
            if (act == MotionEvent.ACTION_UP) {
                drag = false;
                activeId = -1;
                if (cb != null) cb.onDrag(Math.round(pos * 100f), true);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            if (act == MotionEvent.ACTION_CANCEL) {
                /* 系统把事件收走了（来电、弹窗、父容器抢焦点…）：只结束手势，不当成「松手」。
                   以前 CANCEL 也走 released=true，会立刻 refreshData 把预览打回当月值，
                   手指看着还在杆上、数字却跳回去 —— QA 报的「长拖到一半掉回 0%」就是这个观感。
                   现在保留预览值，等下一次 onShown / 切页时再和真实数据对齐。 */
                drag = false;
                activeId = -1;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            return super.onTouchEvent(e);
        }

        boolean dragging() { return drag; }
    }
}
