package com.cory.ltyrun.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** 曲库：内置 4 首 + 用户导入（复制到应用私有目录，卸载才清） */
final class Lib {

    static class Track {
        String name;
        String path;          /* asset 相对路径，或私有目录绝对路径 */
        boolean asset;
        int bpm;
        String src = "";      /* table / manual / ""（待识别） */

        Track(String name, String path, boolean asset) {
            this.name = name;
            this.path = path;
            this.asset = asset;
        }
    }

    static final ArrayList<Track> tracks = new ArrayList<>();
    private static final String PREFS = "lty_lib";

    static File musicDir(Context c) {
        File d = new File(c.getFilesDir(), "music");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static void load(Context c) {
        tracks.clear();
        tracks.add(new Track("越冰船", "music/yuebingchuan.mp3", true));
        tracks.add(new Track("风吹过", "music/fengchuiguo.mp3", true));
        tracks.add(new Track("Monologue", "music/Monologue.mp3", true));
        tracks.add(new Track("风之子", "music/fengzhizi.mp3", true));

        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String js = sp.getString("tracks", "[]");
        try {
            JSONArray arr = new JSONArray(js);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                File f = new File(o.getString("path"));
                if (!f.exists()) continue;
                Track t = new Track(o.getString("name"), f.getAbsolutePath(), false);
                t.bpm = o.optInt("bpm", 0);
                t.src = o.optString("src", "");
                tracks.add(t);
            }
        } catch (Exception e) { }

        /* 表里有的先填上，省得每次都显示「待识别」 */
        for (Track t : tracks) {
            if (t.bpm == 0) {
                int v = BpmTable.lookup(t.name);
                if (v > 0) { t.bpm = v; t.src = "table"; }
            }
        }
    }

    static void save(Context c) {
        JSONArray arr = new JSONArray();
        try {
            for (Track t : tracks) {
                if (t.asset) continue;
                JSONObject o = new JSONObject();
                o.put("name", t.name);
                o.put("path", t.path);
                o.put("bpm", t.bpm);
                o.put("src", t.src);
                arr.put(o);
            }
        } catch (Exception e) { }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString("tracks", arr.toString()).apply();
    }

    /** 把 SAF 选中的音频复制进私有目录，返回新曲目（失败返回 null） */
    static Track importUri(Context c, Uri uri) {
        String name = "导入 " + System.currentTimeMillis();
        String fname = "imp_" + System.currentTimeMillis() + ".mp3";
        try {
            /* 文件名尽量还原，取不到就用时间戳 */
            String disp = null;
            try {
                android.database.Cursor cur = c.getContentResolver().query(uri, null, null, null, null);
                if (cur != null) {
                    int ci = cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (ci >= 0 && cur.moveToFirst()) disp = cur.getString(ci);
                    cur.close();
                }
            } catch (Exception e) { }
            if (disp != null) {
                int dot = disp.lastIndexOf('.');
                String base = dot > 0 ? disp.substring(0, dot) : disp;
                String ext = dot > 0 ? disp.substring(dot) : ".mp3";
                name = base;
                fname = "imp_" + System.currentTimeMillis() + ext;
            }

            File out = new File(musicDir(c), fname);
            InputStream in = c.getContentResolver().openInputStream(uri);
            if (in == null) return null;
            FileOutputStream fos = new FileOutputStream(out);
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            fos.close();
            in.close();

            Track t = new Track(name, out.getAbsolutePath(), false);
            int v = BpmTable.lookup(name);
            if (v > 0) { t.bpm = v; t.src = "table"; }
            tracks.add(t);
            save(c);
            return t;
        } catch (Exception e) {
            return null;
        }
    }

    static void setBpm(Context c, Track t, int bpm, String src) {
        t.bpm = bpm;
        t.src = src;
        save(c);
    }

    static void remove(Context c, Track t) {
        tracks.remove(t);
        if (!t.asset) {
            try { new File(t.path).delete(); } catch (Exception e) { }
        }
        save(c);
    }

    static List<Player.Song> toSongs() {
        List<Player.Song> out = new ArrayList<>();
        for (Track t : tracks) {
            Player.Song s = new Player.Song();
            s.name = t.name;
            s.bpm = t.bpm;
            s.bpmSrc = t.src;
            if (t.asset) s.asset = t.path;
            else s.path = t.path;
            s.id = t.path;
            out.add(s);
        }
        return out;
    }
}
