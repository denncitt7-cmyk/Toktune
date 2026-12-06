package com.daniele.toktune;

import android.content.Context;

import org.json.JSONArray;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Libreria locale: elenco brani salvato in JSON nella memoria privata dell'app. */
public class Library {
    private static List<Track> cache;

    public static synchronized List<Track> all(Context c) {
        if (cache == null) {
            cache = new ArrayList<>();
            File f = new File(c.getFilesDir(), "library.json");
            if (f.exists()) {
                try (FileInputStream in = new FileInputStream(f)) {
                    byte[] b = new byte[(int) f.length()];
                    int r = 0; while (r < b.length) { int n = in.read(b, r, b.length - r); if (n < 0) break; r += n; }
                    JSONArray a = new JSONArray(new String(b, StandardCharsets.UTF_8));
                    for (int i = 0; i < a.length(); i++) {
                        Track t = Track.fromJson(a.getJSONObject(i));
                        if (new File(t.audioPath).exists()) cache.add(t);
                    }
                } catch (Exception ignored) { }
            }
        }
        return new ArrayList<>(cache);
    }

    public static synchronized void add(Context c, Track t) {
        all(c);
        for (int i = cache.size() - 1; i >= 0; i--) if (cache.get(i).id.equals(t.id)) cache.remove(i);
        cache.add(0, t);
        save(c);
    }

    public static synchronized void remove(Context c, Track t) {
        all(c);
        for (int i = cache.size() - 1; i >= 0; i--) if (cache.get(i).id.equals(t.id)) cache.remove(i);
        new File(t.audioPath).delete();
        if (t.coverPath != null) new File(t.coverPath).delete();
        save(c);
    }

    private static void save(Context c) {
        try {
            JSONArray a = new JSONArray();
            for (Track t : cache) a.put(t.toJson());
            File tmp = new File(c.getFilesDir(), "library.json.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(a.toString().getBytes(StandardCharsets.UTF_8)); }
            tmp.renameTo(new File(c.getFilesDir(), "library.json"));
        } catch (Exception ignored) { }
    }
}
