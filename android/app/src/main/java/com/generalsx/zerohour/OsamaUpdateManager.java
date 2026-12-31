/*
 * Command & Conquer Generals Zero Hour(tm) - Generals (Osama build, based on Flux Build)
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package com.generalsx.zerohour;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * GeneralsX @feature Osama build 25/12/2026 In-app updates for this build: update-osama.json in
 * the maintainer's repository carries {"build": <int>, "version": "20017", "apk_url": "...",
 * "notes": "..."}. The Flux versionCode must stay mirrored for online compatibility, so updates
 * are compared on this build's own OSAMA_BUILD number instead. The APK downloads to the cache
 * dir and installs through the existing FileProvider; Android still asks the player to confirm
 * the install, and to allow installs from this app once. Any network failure is silent unless
 * the player asked manually. The request carries nothing about the player.
 */
final class OsamaUpdateManager {
    /** This build's own number; bump on every Osama release, whatever the Flux version is. */
    static final int OSAMA_BUILD = 4;

    private static final String UPDATE_URL =
        "https://raw.githubusercontent.com/osama0000-bit/osama-flux-generals/v2.0-osama-community/update-osama.json";
    private static final int MAX_JSON_BYTES = 64 * 1024;

    private OsamaUpdateManager() {}

    /**
     * Checks for a newer Osama build off the UI thread. Automatic checks (manual=false) stay
     * silent unless an update exists; manual checks also toast "up to date" or the failure.
     */
    static void checkAsync(final Activity activity, final boolean manual) {
        new Thread(new Runnable() {
            @Override public void run() {
                final JSONObject remote = fetch();
                try {
                    activity.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            if (activity.isFinishing()) return;
                            handle(activity, manual, remote);
                        }
                    });
                } catch (Exception ignored) {
                    // Activity gone; nothing to show.
                }
            }
        }, "osama-update-check").start();
    }

    private static JSONObject fetch() {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(UPDATE_URL).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("Accept", "application/json");
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            InputStream in = conn.getInputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > MAX_JSON_BYTES) return null;
            }
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void handle(final Activity activity, boolean manual, JSONObject remote) {
        boolean ar = LocaleHelper.isArabic(activity);
        if (remote == null) {
            if (manual) toast(activity, ar
                ? "تعذّر التحقق من التحديثات. تحقق من الاتصال وحاول مجدداً."
                : "Could not check for updates. Check your connection and try again.");
            return;
        }
        int build = remote.optInt("build", OSAMA_BUILD);
        final String apkUrl = remote.optString("apk_url", "").trim();
        if (build <= OSAMA_BUILD || !apkUrl.startsWith("https://")) {
            if (manual) toast(activity, ar
                ? "أنت تستخدم أحدث إصدار."
                : "You are on the latest version.");
            return;
        }
        String version = remote.optString("version", "").trim();
        String notes = remote.optString("notes", "").trim();
        String message = (ar ? "يتوفر إصدار جديد" : "A new version is available")
            + (version.isEmpty() ? "" : " (" + version + ")")
            + (notes.isEmpty() ? "" : "\n\n" + notes);
        new AlertDialog.Builder(activity)
            .setTitle(ar ? "تحديث جديد" : "Update available")
            .setMessage(message)
            .setPositiveButton(ar ? "تحديث الآن" : "Update now",
                new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        downloadAndInstall(activity, apkUrl);
                    }
                })
            .setNegativeButton(ar ? "لاحقاً" : "Later", null)
            .show();
    }

    private static void downloadAndInstall(final Activity activity, final String apkUrl) {
        final boolean ar = LocaleHelper.isArabic(activity);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            toast(activity, ar
                ? "اسمح بتثبيت التطبيقات من هذا التطبيق ثم حاول مجدداً."
                : "Allow installing apps from this app, then try again.");
            try {
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())));
            } catch (Exception ignored) {
                // No settings screen for it on this device; the toast already explained.
            }
            return;
        }
        final ProgressBar bar = new ProgressBar(activity, null,
            android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        final AlertDialog progress = new AlertDialog.Builder(activity)
            .setTitle(ar ? "جارٍ تنزيل التحديث" : "Downloading update")
            .setView(bar)
            .setCancelable(false)
            .create();
        progress.show();
        new Thread(new Runnable() {
            @Override public void run() {
                final File apk = download(activity, apkUrl, bar);
                try {
                    activity.runOnUiThread(new Runnable() {
                        @Override public void run() {
                            try { progress.dismiss(); } catch (Exception ignored) {}
                            if (activity.isFinishing()) return;
                            if (apk == null) {
                                toast(activity, ar
                                    ? "فشل تنزيل التحديث. حاول مجدداً."
                                    : "Update download failed. Please try again.");
                            } else {
                                install(activity, apk, ar);
                            }
                        }
                    });
                } catch (Exception ignored) {
                    // Activity gone; the downloaded file stays in cache for next time.
                }
            }
        }, "osama-update-download").start();
    }

    private static File download(Activity activity, String apkUrl, final ProgressBar bar) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(apkUrl).openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(true);
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            long total = conn.getContentLength();
            File out = new File(activity.getCacheDir(), "generals-update.apk");
            InputStream in = conn.getInputStream();
            FileOutputStream fos = new FileOutputStream(out);
            byte[] buf = new byte[64 * 1024];
            long done = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                fos.write(buf, 0, n);
                done += n;
                if (total > 0) {
                    final int pct = (int) (done * 100 / total);
                    bar.post(new Runnable() {
                        @Override public void run() { bar.setProgress(pct); }
                    });
                }
            }
            fos.close();
            in.close();
            return out.length() > 0 ? out : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void install(Activity activity, File apk, boolean ar) {
        try {
            Uri uri = FileProvider.getUriForFile(activity,
                activity.getPackageName() + ".fileprovider", apk);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (Exception e) {
            toast(activity, ar
                ? "تعذّر بدء التثبيت."
                : "Could not start the installer.");
        }
    }

    private static void toast(Activity activity, String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }
}
