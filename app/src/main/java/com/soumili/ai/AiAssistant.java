package com.soumili.ai;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Online-only assistant backed by the Soumili Cloudflare Worker. */
public final class AiAssistant {
    private static final String ENDPOINT =
        "https://soumili-ai.sojiblohar71.workers.dev/";
    private final Context context;

    public AiAssistant(Context context) {
        this.context = context.getApplicationContext();
    }

    public String ask(String question) throws Exception {
        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("প্রশ্ন বলুন।");
        }

        JSONObject part = new JSONObject().put("text", question.trim());
        JSONArray parts = new JSONArray().put(part);
        JSONObject message = new JSONObject().put("role", "user").put("parts", parts);
        JSONArray contents = new JSONArray().put(message);
        JSONObject payload = new JSONObject().put("contents", contents);

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(ENDPOINT).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(35000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(bytes);
            }

            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                ? connection.getInputStream() : connection.getErrorStream();
            String response = readAll(stream);
            JSONObject data = response.isEmpty() ? new JSONObject() : new JSONObject(response);

            if (status < 200 || status >= 300) {
                String error = data.optString("error", "অনলাইন AI সংযোগ ব্যর্থ");
                String detail = data.optString("detail", "");
                throw new Exception(error + (detail.isEmpty() ? " (HTTP " + status + ")" : ": " + detail));
            }

            String answer = data.optString("answer", "").trim();
            if (answer.isEmpty()) throw new Exception("AI থেকে উত্তর পাওয়া যায়নি।");
            return answer;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
