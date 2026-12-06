package com.daniele.toktune;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Trasforma un link TikTok in un brano audio salvato in locale. */
public class Resolver {
    public interface Progress { void step(String msg); }

    private static final String UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";
    private static final Pattern URL_RX = Pattern.compile("https?://[^\\s]*tiktok\\.com/[^\\s]*", Pattern.CASE_INSENSITIVE);

    /** Estrae il primo link TikTok da un testo (es. il messaggio di "Condividi"). */
    public static String extractUrl(String text) {
        if (text == null) return null;
        Matcher m = URL_RX.matcher(text);
        return m.find() ? m.group() : null;
    }

    public static Track resolve(Context c, String input, Progress p) throws Exception {
        String url = extractUrl(input);
        if (url == null) throw new Exception("Non sembra un link TikTok valido");

        p.step("Cerco il video…");
        JSONObject root = new JSONObject(get("https://www.tikwm.com/api/?hd=1&url=" + URLEncoder.encode(url, "UTF-8")));
        if (root.optInt("code", -1) != 0) {
            String msg = root.optString("msg", "");
            throw new Exception(msg.isEmpty() ? "Video non trovato" : "Errore: " + msg);
        }
        JSONObject d = root.getJSONObject("data");
        JSONObject mi = d.optJSONObject("music_info");
        JSONObject au = d.optJSONObject("author");

        String audio = abs(mi != null ? mi.optString("play", "") : "");
        if (audio.isEmpty()) audio = abs(d.optString("music", ""));
        if (audio.isEmpty()) throw new Exception("Questo video non ha un audio scaricabile");

        Track t = new Track();
        t.id = d.optString("id", String.valueOf(System.currentTimeMillis()));
        t.sourceUrl = url;
        t.addedAt = System.currentTimeMillis();
        String nick = au != null ? au.optString("nickname", "") : "";
        boolean original = mi == null || mi.optBoolean("original", false)
                || mi.optString("title", "").toLowerCase().startsWith("original sound")
                || mi.optString("title", "").toLowerCase().startsWith("suono originale");
        String cover;
        if (original) {
            // Suono originale: usa la didascalia del video come titolo e la sua copertina
            t.title = clean(d.optString("title", ""));
            if (t.title.isEmpty()) t.title = "Suono originale";
            t.author = nick.isEmpty() && mi != null ? mi.optString("author", "TikTok") : nick;
            cover = abs(d.optString("origin_cover", d.optString("cover", "")));
        } else {
            t.title = mi.optString("title", "Senza titolo");
            t.author = mi.optString("author", nick);
            cover = abs(mi.optString("cover", d.optString("cover", "")));
        }
        if (t.author == null || t.author.isEmpty()) t.author = "TikTok";
        t.durationSec = mi != null && mi.optInt("duration") > 0 ? mi.optInt("duration") : d.optInt("duration");

        p.step("Scarico l'audio…");
        File aDir = new File(c.getFilesDir(), "audio"); aDir.mkdirs();
        File aFile = new File(aDir, t.id + ".mp3");
        download(audio, aFile);
        if (aFile.length() < 1024) { aFile.delete(); throw new Exception("Audio vuoto, riprova"); }
        t.audioPath = aFile.getAbsolutePath();

        if (!cover.isEmpty()) {
            p.step("Preparo la copertina…");
            File cDir = new File(c.getFilesDir(), "covers"); cDir.mkdirs();
            File cFile = new File(cDir, t.id + ".img");
            try { download(cover, cFile); t.coverPath = cFile.getAbsolutePath(); } catch (Exception ignored) { }
        }
        Library.add(c, t);
        return t;
    }

    private static String abs(String u) {
        if (u == null) return "";
        u = u.trim();
        if (u.startsWith("/")) return "https://www.tikwm.com" + u;
        return u;
    }

    /** Toglie hashtag e spazi in eccesso dalla didascalia. */
    private static String clean(String s) {
        s = s.replaceAll("#\\S+", "").replaceAll("@\\S+", "").replaceAll("\\s+", " ").trim();
        if (s.length() > 70) s = s.substring(0, 67).trim() + "…";
        return s;
    }

    private static HttpURLConnection open(String u) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setInstanceFollowRedirects(true);
        h.setRequestProperty("User-Agent", UA);
        h.setRequestProperty("Referer", "https://www.tiktok.com/");
        return h;
    }

    private static String get(String u) throws IOException {
        HttpURLConnection h = open(u);
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[16384]; int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return new String(bo.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IOException("Connessione non riuscita, controlla internet");
        } finally { h.disconnect(); }
    }

    private static void download(String u, File out) throws IOException {
        HttpURLConnection h = open(u);
        int code = h.getResponseCode();
        if (code >= 400) { h.disconnect(); throw new IOException("Download fallito (" + code + ")"); }
        File tmp = new File(out.getPath() + ".part");
        try (InputStream in = h.getInputStream(); FileOutputStream fo = new FileOutputStream(tmp)) {
            byte[] b = new byte[32768]; int n;
            while ((n = in.read(b)) > 0) fo.write(b, 0, n);
        } finally { h.disconnect(); }
        if (!tmp.renameTo(out)) throw new IOException("Impossibile salvare il file");
    }
}
