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

/** Lightweight Gemini REST client. Conversation history is kept in memory only. */
public final class GeminiAssistant {
    private static final String MODEL = "gemini-3.8-flash";
    private static final String ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent";
    private final JSONArray history = new JSONArray();

    public synchronized String ask(String apiKey, String question) throws Exception {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new Exception("API key দেওয়া হয়নি।");
        }
        history.put(new JSONObject()
            .put("role", "user")
            .put("parts", new JSONArray().put(new JSONObject().put("text", question))));

        // Keep the latest 12 messages (6 user/assistant exchanges) for context.
        while (history.length() > 12) history.remove(0);

        JSONObject systemInstruction = new JSONObject().put("parts",
            new JSONArray().put(new JSONObject().put("text",
                "তোমার নাম সৌমিলি। তুমি ব্যবহারকারীর ব্যক্তিগত বাংলা AI সহকারী। " +
                "স্বাভাবিক, বন্ধুত্বপূর্ণ ও পরিষ্কার বাংলায় উত্তর দেবে। প্রশ্ন যে ভাষায় করা হয়, " +
                "প্রয়োজনে সেই ভাষায় উত্তর দেবে। অজানা তথ্য বানিয়ে বলবে না; নিশ্চিত না হলে তা জানাবে। " +
                "উত্তর সংক্ষিপ্ত কিন্তু প্রয়োজনমতো বিস্তারিত হবে। তুমি নিজে থেকে ফোনে কোনো কাজ " +
                "সম্পন্ন হয়েছে বলে দাবি করবে না। আর্থিক অ্যাপ, ব্যাংক লেনদেন, OTP, PIN বা পাসওয়ার্ড " +
                "সংক্রান্ত কাজ বা তথ্য সংগ্রহ করবে না।")));

        JSONObject body = new JSONObject()
            .put("systemInstruction", systemInstruction)
            .put("contents", history)
            .put("generationConfig", new JSONObject()
                .put("temperature", 0.7)
                .put("maxOutputTokens", 1200));

        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(ENDPOINT).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(60000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("x-goog-api-key", apiKey.trim());

            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(payload);
            }

            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream() : connection.getErrorStream();
            String response = readAll(stream);
            if (code < 200 || code >= 300) {
                if (code == 400 || code == 403) {
                    throw new Exception("API key বা Gemini API অনুমতি যাচাই করো (HTTP " + code + ")।");
                }
                if (code == 429) {
                    throw new Exception("আজকের/বর্তমান ফ্রি কোটা বা request limit শেষ হয়েছে (HTTP 429)।");
                }
                throw new Exception("Gemini সার্ভার সমস্যা (HTTP " + code + ")।");
            }

            JSONObject json = new JSONObject(response);
            JSONArray candidates = json.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) {
                throw new Exception("Gemini কোনো উত্তর দেয়নি।");
            }
            JSONObject candidate = candidates.getJSONObject(0);
            JSONObject candidateContent = candidate.optJSONObject("content");
            JSONArray parts = candidateContent == null ? null : candidateContent.optJSONArray("parts");
            StringBuilder answer = new StringBuilder();
            if (parts != null) {
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject part = parts.optJSONObject(i);
                    if (part != null) {
                        String text = part.optString("text", "");
                        if (!text.isEmpty()) {
                            if (answer.length() > 0) answer.append("\n");
                            answer.append(text);
                        }
                    }
                }
            }
            String result = answer.toString().trim();
            if (result.isEmpty()) throw new Exception("Gemini-এর উত্তর ফাঁকা এসেছে।");

            history.put(new JSONObject()
                .put("role", "model")
                .put("parts", new JSONArray().put(new JSONObject().put("text", result))));
            while (history.length() > 12) history.remove(0);
            return result;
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
