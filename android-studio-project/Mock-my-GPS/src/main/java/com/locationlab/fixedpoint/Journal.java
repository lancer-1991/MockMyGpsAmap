package com.locationlab.fixedpoint;

import android.content.Context;
import android.os.Build;
import android.util.Log;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class Journal {
    private static File current(Context c) { return new File(c.getFilesDir(), "location-session.jsonl"); }

    static synchronized void event(Context c, String event, JSONObject data) {
        try {
            File file = current(c);
            if (file.length() > 2_000_000) {
                File previous = new File(c.getFilesDir(), "location-previous.jsonl");
                if (previous.exists() && !previous.delete()) throw new IOException("Cannot rotate log");
                if (!file.renameTo(previous)) throw new IOException("Cannot rotate current log");
            }
            JSONObject item = new JSONObject();
            item.put("timeMillis", System.currentTimeMillis());
            item.put("event", event);
            item.put("data", data);
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write((item.toString() + "\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception failure) {
            Log.e("LocationLab", "Cannot write diagnostic journal", failure);
        }
    }

    static synchronized void export(Context c, OutputStream out) throws Exception {
        JSONObject header = new JSONObject();
        header.put("format", "locationlab-jsonl-v1");
        header.put("model", Build.MODEL);
        header.put("android", Build.VERSION.RELEASE);
        header.put("exportedAt", System.currentTimeMillis());
        out.write((header.toString() + "\n").getBytes(StandardCharsets.UTF_8));
        File[] files = {new File(c.getFilesDir(), "location-previous.jsonl"), current(c)};
        byte[] buffer = new byte[8192];
        for (File file : files) {
            if (!file.exists()) continue;
            try (FileInputStream in = new FileInputStream(file)) {
                int n;
                long remaining = file.length();
                while (remaining > 0 && (n = in.read(buffer, 0, (int)Math.min(buffer.length, remaining))) != -1) {
                    out.write(buffer, 0, n);
                    remaining -= n;
                }
            }
        }
    }
}
