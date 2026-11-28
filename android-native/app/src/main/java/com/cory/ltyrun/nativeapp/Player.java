package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 播放器：模式与洗牌规则和网页版一致。
 *   顺序播放 → 到头停
 *   列表循环 → 接回第一首
 *   单曲循环 → 一直重播
 *   随机播放 → 洗牌队列，一轮之内不重复
 */
public class Player {

    public static final int ORDER = 0, LIST_LOOP = 1, SINGLE = 2, SHUFFLE = 3;
    public static final String[] MODE_NAME = {"顺序播放", "列表循环", "单曲循环", "随机播放"};

    public static class Song {
        public String id;
        public String name;
        public String asset;      /* assets 下的相对路径，例如 music/yuebingchuan.mp3 */
        public String path;       /* 导入歌曲的绝对路径 */
        public int bpm;
        public String bpmSrc = "";

        public boolean isAsset() { return asset != null; }
    }

    public interface Listener {
        void onSong(int index);

        void onState();

        void onMode(int mode);
    }

    private final Context ctx;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Song> list = new ArrayList<>();
    private final List<Integer> queue = new ArrayList<>();
    private MediaPlayer mp;
    private int idx = 0;
    private int mode = LIST_LOOP;
    private int qpos = 0;
    private boolean wantPlay = false;
    private final List<Listener> listeners = new ArrayList<>();
    private int seekOnPrepared = -1;
    private float vol = 0.80f;
    private float duckMul = 1f;

    public Player(Context c) {
        this.ctx = c.getApplicationContext();
        try {
            mode = ctx.getSharedPreferences("lty_store_v1", Context.MODE_PRIVATE)
                    .getInt("pmode", LIST_LOOP);
        } catch (Exception e) { }
    }

    /** 语音插话时压低音乐；播完恢复 */
    public void setDuckVolume(float mul) {
        duckMul = Math.max(0f, Math.min(1f, mul));
        applyVol();
    }

    public void setVolume(float v) {
        vol = Math.max(0f, Math.min(1f, v));
        applyVol();
    }

    private void applyVol() {
        try {
            if (mp != null) mp.setVolume(vol * duckMul, vol * duckMul);
        } catch (Exception e) { }
    }

    public void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }

    public void removeListener(Listener l) { listeners.remove(l); }

    public void setList(List<Song> songs) {
        int cur = idx;
        list.clear();
        list.addAll(songs);
        if (cur >= list.size()) cur = 0;
        idx = cur;
        buildQueue();
        notifySong();
    }

    public List<Song> songs() { return list; }

    public int index() { return idx; }

    public Song current() {
        if (list.isEmpty()) return null;
        if (idx < 0) idx = 0;
        if (idx >= list.size()) idx = list.size() - 1;
        return list.get(idx);
    }

    public int mode() { return mode; }

    public void setMode(int m) {
        mode = m;
        if (m == SHUFFLE) buildQueue();
        try {
            ctx.getSharedPreferences("lty_store_v1", Context.MODE_PRIVATE)
                    .edit().putInt("pmode", m).apply();
        } catch (Exception e) { }
        for (Listener l : new ArrayList<>(listeners)) l.onMode(m);
        notifyState();
    }

    public void cycleMode() { setMode((mode + 1) % 4); }

    public boolean isPlaying() {
        try { return mp != null && mp.isPlaying(); } catch (Exception e) { return false; }
    }

    public boolean isPrepared() { return mp != null; }

    public int position() {
        try { return mp != null ? mp.getCurrentPosition() : 0; } catch (Exception e) { return 0; }
    }

    public int duration() {
        try { return mp != null ? mp.getDuration() : 0; } catch (Exception e) { return 0; }
    }

    public void seekTo(int ms) {
        try {
            if (mp == null) return;
            if (mp.isPlaying() || position() > 0) mp.seekTo(ms);
            else seekOnPrepared = ms;
        } catch (Exception e) { }
    }

    private void buildQueue() {
        queue.clear();
        int n = list.size();
        for (int i = 0; i < n; i++) if (i != idx) queue.add(i);
        Collections.shuffle(queue);
        queue.add(0, Math.max(0, Math.min(idx, n - 1)));
        if (queue.isEmpty() && n > 0) queue.add(0);
        qpos = 0;
    }

    private int queuePosOf(int i) {
        for (int k = 0; k < queue.size(); k++) if (queue.get(k) == i) return k;
        return -1;
    }

    /** 点列表里的某首：未在运动时点同一首 = 播放/暂停 */
    public void pick(int i, boolean running) {
        if (list.isEmpty()) return;
        if (i < 0 || i >= list.size()) i = 0;

        if (i == idx && mp != null) {
            if (!running) { toggle(running); return; }
            /* 运动中点同一首不暂停，交给运动页的按钮 */
            return;
        }
        int wasPlaying = isPlaying() ? 1 : 0;
        idx = i;
        if (mode == SHUFFLE) {
            int p = queuePosOf(i);
            if (p < 0) buildQueue(); else qpos = p;
        }
        /* 运动中：在放就继续放，没在放就只切不播；未运动：点了就播 */
        boolean play = !running || wasPlaying == 1;
        open(play);
        notifySong();
    }

    public void toggle(boolean running) {
        if (list.isEmpty()) return;
        if (mp == null) { open(true); notifySong(); return; }
        try {
            if (mp.isPlaying()) {
                mp.pause();
            } else {
                if (wantPlay) mp.seekTo(Math.max(0, mp.getCurrentPosition()));
                mp.start();
            }
        } catch (Exception e) { }
        notifyState();
    }

    public void play() {
        if (list.isEmpty()) return;
        if (mp == null) { open(true); return; }
        try { mp.start(); } catch (Exception e) { }
        notifyState();
    }

    public void pause() {
        try { if (mp != null && mp.isPlaying()) mp.pause(); } catch (Exception e) { }
        notifyState();
    }

    public void next(boolean auto) {
        if (list.isEmpty()) return;
        int n = list.size();
        int ni;
        if (mode == SINGLE) {
            if (auto) { open(true); return; }
            ni = (idx + 1) % n;
        } else if (mode == SHUFFLE) {
            if (qpos + 1 >= queue.size()) {
                int last = queue.get(queue.size() - 1);
                idx = -1;
                buildQueue();
                if (queue.size() > 1 && queue.get(0) == last) {
                    Collections.swap(queue, 0, 1 + (int) (Math.random() * (queue.size() - 1)));
                }
                qpos = 0;
                ni = queue.get(0);
            } else {
                qpos++;
                ni = queue.get(qpos);
            }
        } else if (mode == ORDER) {
            if (idx + 1 >= n) {
                if (auto) { pause(); seekTo(0); notifyState(); return; }
                return;
            }
            ni = idx + 1;
        } else {
            ni = (idx + 1) % n;
        }
        idx = ni;
        open(true);
        notifySong();
    }

    public void prev() {
        if (list.isEmpty()) return;
        int n = list.size();
        int ni;
        if (mode == SHUFFLE) {
            if (qpos > 0) { qpos--; ni = queue.get(qpos); }
            else ni = idx;
        } else {
            ni = (idx - 1 + n) % n;
        }
        idx = ni;
        open(isPlaying() || wantPlay);
        notifySong();
    }

    private void open(final boolean play) {
        final Song s = current();
        if (s == null) return;
        release();
        wantPlay = play;
        seekOnPrepared = -1;
        mp = new MediaPlayer();
        mp.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
        mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mediaPlayer) {
                applyVol();
                if (seekOnPrepared > 0) {
                    mediaPlayer.seekTo(seekOnPrepared);
                    seekOnPrepared = -1;
                }
                if (play) {
                    try { mediaPlayer.start(); } catch (Exception e) { }
                }
                notifyState();
            }
        });
        mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mediaPlayer) {
                ui.post(new Runnable() {
                    @Override
                    public void run() { next(true); }
                });
            }
        });
        mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mediaPlayer, int what, int extra) {
                notifyState();
                return true;
            }
        });
        try {
            if (s.isAsset()) {
                AssetFileDescriptor afd = ctx.getAssets().openFd(s.asset);
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            } else {
                mp.setDataSource(s.path);
            }
            mp.prepareAsync();
        } catch (Exception e) {
            notifyState();
        }
    }

    private void release() {
        if (mp != null) {
            try { mp.reset(); } catch (Exception e) { }
            try { mp.release(); } catch (Exception e) { }
            mp = null;
        }
    }

    public void shutdown() { release(); }

    private void notifySong() {
        for (Listener l : new ArrayList<>(listeners)) l.onSong(idx);
        notifyState();
    }

    private void notifyState() {
        for (Listener l : new ArrayList<>(listeners)) l.onState();
    }

    /** 全局进度心跳（1 秒一次），给播放条刷进度用 */
    public void startTicker(final Runnable r) {
        ui.post(new Runnable() {
            @Override
            public void run() {
                r.run();
                ui.postDelayed(this, 500);
            }
        });
    }
}
