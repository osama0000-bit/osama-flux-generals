/*
 * Command & Conquer Generals Zero Hour(tm) - Generals (Osama build, based on Flux Build)
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package com.generalsx.zerohour;

import android.app.Activity;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * GeneralsX @feature Osama build 25/12/2026 Remote news for the Home section: the maintainer
 * publishes news by editing news.json in his repository, with no new APK. Schema:
 * {"items":[{"title":"...","body":"...","url":"https://..."}]}. An empty items list (or any
 * failure with no cache) means the section stays hidden. The last good response is cached so
 * news still shows offline. The request carries nothing about the player.
 */
final class OsamaNews {
    private static final String NEWS_URL =
        "https://raw.githubusercontent.com/osama0000-bit/osama-flux-generals/v2.0-osama-community/news.json";
    private static final String PREFS = "osama_news";
    private static final String KEY_JSON = "json";
    private static final int MAX_BYTES = 256 * 1024;

    private OsamaNews() {}

    /**
     * Fetches the news off the UI thread and delivers title/body/url triples on the UI thread.
     * Empty list on any failure with no usable cache. Never throws.
     */
    static void loadAsync(final Activity activity, final Consumer<List<String[]>> callback) {
        new Thread(new Runnable() {
            @Override public void run() {
                List<String[]> items = fetch(activity);
                final List<String[]> result = items != null ? items : cached(activity);
                try {
                    activity.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (!activity.isFinishing()) callback.accept(result);
                        }
                    });
                } catch (Exception ignored) {
                    // Activity gone; nothing to deliver to.
                }
            }
        }, "osama-news").start();
    }

    private static List<String[]> fetch(Activity activity) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(NEWS_URL).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("Accept", "application/json");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            String json = readAll(conn.getInputStream());
            List<String[]> items = parse(json);
            if (items == null) return null;
            activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE)
                .edit().putString(KEY_JSON, json).apply();
            return items;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static List<String[]> cached(Activity activity) {
        try {
            SharedPreferences prefs = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE);
            List<String[]> items = parse(prefs.getString(KEY_JSON, ""));
            return items != null ? items : Collections.<String[]>emptyList();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /** Null when the text is not a valid news document; empty list when it validly has no items. */
    private static List<String[]> parse(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        try {
            JSONArray arr = new JSONObject(json).optJSONArray("items");
            if (arr == null) return null;
            List<String[]> out = new ArrayList<>();
            for (int i = 0; i < arr.length() && out.size() < 20; i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item == null) continue;
                String title = item.optString("title", "").trim();
                String body = item.optString("body", "").trim();
                String url = item.optString("url", "").trim();
                if (title.isEmpty() && body.isEmpty()) continue;
                if (!url.startsWith("https://") && !url.startsWith("http://")) url = "";
                out.add(new String[] { title, body, url });
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > MAX_BYTES) throw new Exception("news too large");
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
