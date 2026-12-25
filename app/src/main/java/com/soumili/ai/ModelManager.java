package com.soumili.ai;

import android.app.DownloadManager;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import java.io.File;

/** Downloads and tracks the single on-device Qwen3 GGUF model. */
public final class ModelManager {
    public static final String MODEL_FILE = "Qwen3-1.7B-Q4_K_M.gguf";
    private static final String PREFS = "soumili_local_model";
    private static final String DOWNLOAD_ID = "download_id";
    private static final String MODEL_URL =
        "https://huggingface.co/ggml-org/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf?download=true";

    private ModelManager() { }

    public static File getModelFile(Context context) {
        File folder = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (folder == null) folder = context.getFilesDir();
        return new File(folder, MODEL_FILE);
    }

    public static boolean isModelReady(Context context) {
        File file = getModelFile(context);
        return file.isFile() && file.length() > 100_000_000L;
    }

    public static synchronized long startDownload(Context context) {
        Context app = context.getApplicationContext();
        if (isModelReady(app)) return -1L;
        long existing = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(DOWNLOAD_ID, -1L);
        if (existing >= 0 && getStatus(app) == DownloadManager.STATUS_RUNNING) return existing;

        DownloadManager manager = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
        if (manager == null) throw new IllegalStateException("Android Download Manager পাওয়া যায়নি।");
        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(MODEL_URL));
        request.setTitle("Soumili AI — Qwen3 মডেল");
        request.setDescription("অফলাইন AI চালানোর জন্য মডেল ডাউনলোড হচ্ছে (প্রায় ১.২ GB)।");
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        request.setAllowedOverMetered(true);
        request.setAllowedOverRoaming(false);
        request.setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, MODEL_FILE);
        long id = manager.enqueue(request);
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(DOWNLOAD_ID, id).apply();
        return id;
    }

    public static int getStatus(Context context) {
        Context app = context.getApplicationContext();
        long id = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(DOWNLOAD_ID, -1L);
        if (id < 0) return -1;
        DownloadManager manager = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
        if (manager == null) return -1;
        Cursor cursor = null;
        try {
            cursor = manager.query(new DownloadManager.Query().setFilterById(id));
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return -1;
    }

    public static int getProgress(Context context) {
        Context app = context.getApplicationContext();
        long id = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(DOWNLOAD_ID, -1L);
        if (id < 0) return 0;
        DownloadManager manager = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
        if (manager == null) return 0;
        Cursor cursor = null;
        try {
            cursor = manager.query(new DownloadManager.Query().setFilterById(id));
            if (cursor != null && cursor.moveToFirst()) {
                long total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                long done = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                return total > 0 ? (int) Math.min(100, (done * 100L) / total) : 0;
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return 0;
    }

    public static String statusText(Context context) {
        if (isModelReady(context)) return "Qwen3 মডেল প্রস্তুত • অফলাইন AI চালু";
        int status = getStatus(context);
        if (status == DownloadManager.STATUS_RUNNING || status == DownloadManager.STATUS_PENDING) {
            return "মডেল ডাউনলোড হচ্ছে… " + getProgress(context) + "%";
        }
        if (status == DownloadManager.STATUS_PAUSED) return "মডেল ডাউনলোড সাময়িক থেমে আছে।";
        if (status == DownloadManager.STATUS_FAILED) return "মডেল ডাউনলোড ব্যর্থ হয়েছে। আবার চেষ্টা করুন।";
        return "অফলাইন AI মডেল এখনো ডাউনলোড হয়নি।";
    }
}
