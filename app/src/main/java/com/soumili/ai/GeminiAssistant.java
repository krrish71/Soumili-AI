package com.soumili.ai;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Soumili AI client. The Gemini API key stays on the server. */
public final class GeminiAssistant {
    private static final String ENDPOINT =
        "https://soumili-ai.sojiblohar71.workers.dev/";
    private final JSONArray history = new JSONArray();

    public synchronized String ask(String question) throws Exception {
        if (question == null || question.trim().isEmpty()) {
            throw new Exception("প্রশ্নটি পাওয়া যায়নি।");
        }
        history.put(new JSONObject()
            .put("role", "user")
            .put("parts", new JSONArray().put(new JSONObject().put("text", question.trim()))));

        // Keep the latest 12 messages (6 exchanges) for follow-up context.
        while (history.length() > 12) history.remove(0);

        JSONObject body = new JSONObject().put("contents", history);
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(ENDPOINT).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(60000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("User-Agent", "SoumiliAI-Android/1.0");

            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(payload);
            }

            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream() : connection.getErrorStream();
            String response = readAll(stream);
            if (code < 200 || code >= 300) {
                if (code == 429) {
                    throw new Exception("Gemini ব্যবহারের সীমা আপাতত শেষ হয়েছে। কিছুক্ষণ পরে চেষ্টা করো।");
                }
                if (code == 503) {
                    throw new Exception("সার্ভারে Gemini API Key সেট করা হয়নি।");
                }
                if (code == 413) {
                    throw new Exception("কথোপকথনটি অনেক বড় হয়েছে। নতুন করে কথা শুরু করো।");
                }
                throw new Exception("AI সার্ভার সমস্যা (HTTP " + code + ")।");
            }

            JSONObject json = new JSONObject(response);
            String result = json.optString("answer", "").trim();
            if (result.isEmpty()) {
                throw new Exception("Gemini-এর উত্তর ফাঁকা এসেছে।");
            }

            history.put(new JSONObject()
                .put("role", "model")
                .put("parts", new JSONArray().put(new JSONObject().put("text", result))));
            while (history.length() > 12) history.remove(0);
            return result;
        } catch (Exception e) {
            // Remove the unanswered user turn so the next request has a valid history.
            if (history.length() > 0) history.remove(history.length() - 1);
            throw e;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder out = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) out.append(line);
        }
        return out.toString();
    }
}
