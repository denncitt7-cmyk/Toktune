package com.daniele.toktune;

import org.json.JSONException;
import org.json.JSONObject;

public class Track {
    public String id, title, author, coverPath, audioPath, sourceUrl;
    public int durationSec;
    public long addedAt;

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id); o.put("title", title); o.put("author", author);
        o.put("cover", coverPath); o.put("audio", audioPath); o.put("src", sourceUrl);
        o.put("dur", durationSec); o.put("added", addedAt);
        return o;
    }

    public static Track fromJson(JSONObject o) {
        Track t = new Track();
        t.id = o.optString("id"); t.title = o.optString("title"); t.author = o.optString("author");
        t.coverPath = o.optString("cover"); t.audioPath = o.optString("audio"); t.sourceUrl = o.optString("src");
        t.durationSec = o.optInt("dur"); t.addedAt = o.optLong("added");
        return t;
    }

    public static String fmt(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }
}
