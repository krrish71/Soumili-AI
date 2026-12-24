package com.soumili.ai;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Direct Gemini and OpenAI API client. Each provider uses the key saved on this device. */
public final class AiAssistant {
    private static final String GEMINI_MODEL = "gemini-2.5-flash";
    private static final String OPENAI_MODEL = "gpt-4.1-mini";
    private final ApiKeyStore keys;
    private final Map<String, JSONArray> histories = new HashMap<>();

    public AiAssistant(Context context) {
        keys = new ApiKeyStore(context.getApplicationContext());
        histories.put("gemini", new JSONArray());
        histories.put("openai", new JSONArray());
    }

    public ApiKeyStore getKeyStore() { return keys; }

    public synchronized String ask(String question) throws Exception {
        String provider = keys.getActiveProvider();
        String apiKey = keys.getKey(provider);
        if (apiKey.isEmpty()) {
            throw new Exception(("openai".equals(provider) ? "OpenAI" : "Gemini") +
                " API Key যুক্ত করা হয়নি। AI সেটিংস খুলে Key যুক্ত করুন।");
        }
        if ("openai".equals(provider)) return askOpenAi(question, apiKey);
        return askGemini(question, apiKey);
    }

    private String askGemini(String question, String apiKey) throws Exception {
        JSONArray history = histories.get("gemini");
        history.put(new JSONObject().put("role", "user")
            .put("parts", new JSONArray().put(new JSONObject().put("text", question))));
        trim(history);
        JSONObject body = new JSONObject().put("contents", history)
            .put("systemInstruction", new JSONObject().put("parts",
                new JSONArray().put(new JSONObject().put("text",
                    "তুমি সৌমিলি, একজন বন্ধুসুলভ ব্যক্তিগত সহকারী। স্বাভাবিক, সাবলীল বাংলায় উত্তর দাও; ব্যবহারকারী ইংরেজিতে বললে ইংরেজিতে উত্তর দাও। সংক্ষিপ্ত কিন্তু প্রয়োজনমতো বিস্তারিত হও। আর্থিক অ্যাপ, লেনদেন, OTP, PIN বা পাসওয়ার্ডে সহায়তা করবে না।"))))
            .put("generationConfig", new JSONObject().put("temperature", 0.7).put("maxOutputTokens", 900));
        JSONObject response = post(
            "https://generativelanguage.googleapis.com/v1beta/models/" + GEMINI_MODEL + ":generateContent",
            body, "x-goog-api-key", apiKey);
        JSONArray candidates = response.optJSONArray("candidates");
        String answer = "";
        if (candidates != null && candidates.length() > 0) {
            JSONObject content = candidates.optJSONObject(0).optJSONObject("content");
            JSONArray parts = content == null ? null : content.optJSONArray("parts");
            if (parts != null) {
                StringBuilder out = new StringBuilder();
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject part = parts.optJSONObject(i);
                    if (part != null) out.append(part.optString("text", ""));
                }
                answer = out.toString().trim();
            }
        }
        if (answer.isEmpty()) throw new Exception("Gemini-এর উত্তর পাওয়া যায়নি। Key ও API quota পরীক্ষা করুন।");
        history.put(new JSONObject().put("role", "model")
            .put("parts", new JSONArray().put(new JSONObject().put("text", answer))));
        trim(history);
        return answer;
    }

    private String askOpenAi(String question, String apiKey) throws Exception {
        JSONArray history = histories.get("openai");
        history.put(new JSONObject().put("role", "user").put("content", question));
        trim(history);
        JSONArray messages = new JSONArray();
        messages.put(new JSONObject().put("role", "system").put("content",
            "You are Soumili, a friendly personal assistant. Reply naturally in fluent Bengali unless the user writes in English. Be concise but helpful. Never assist with financial app access, transactions, OTPs, PINs, or passwords."));
        for (int i = 0; i < history.length(); i++) {
            JSONObject item = history.getJSONObject(i);
            String role = item.optString("role");
            messages.put(new JSONObject().put("role", "user".equals(role) ? "user" : "assistant")
                .put("content", item.optString("content", "")));
        }
        JSONObject body = new JSONObject().put("model", OPENAI_MODEL)
            .put("messages", messages).put("temperature", 0.7).put("max_tokens", 900);
        JSONObject response = post("https://api.openai.com/v1/chat/completions",
            body, "Authorization", "Bearer " + apiKey);
        JSONArray choices = response.optJSONArray("choices");
        String answer = "";
        if (choices != null && choices.length() > 0) {
            JSONObject message = choices.optJSONObject(0).optJSONObject("message");
            if (message != null) answer = message.optString("content", "").trim();
        }
        if (answer.isEmpty()) throw new Exception("ChatGPT-এর উত্তর পাওয়া যায়নি। Key, model access ও API billing পরীক্ষা করুন।");
        history.put(new JSONObject().put("role", "assistant").put("content", answer));
        trim(history);
        return answer;
    }

    private JSONObject post(String endpoint, JSONObject body, String authHeader, String apiKey) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(45000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty(authHeader, apiKey);
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = connection.getOutputStream()) { out.write(payload); }
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
            String raw = readAll(stream);
            if (code < 200 || code >= 300) throw new Exception(apiError(code, raw));
            return new JSONObject(raw);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String apiError(int code, String raw) {
        if (code == 401 || code == 403) return "API Key ভুল, নিষ্ক্রিয় অথবা অনুমতি নেই (HTTP " + code + ")।";
        if (code == 429) return "API quota বা billing limit শেষ হয়েছে।";
        if (code == 400) return "API request গ্রহণ করা হয়নি। Model বা API সেটিংস পরীক্ষা করুন।";
        if (code >= 500) return "AI সেবার সার্ভারে সমস্যা (HTTP " + code + ")। পরে চেষ্টা করুন।";
        return "AI request ব্যর্থ হয়েছে (HTTP " + code + ")।";
    }

    private String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder out = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) out.append(line);
        }
        return out.toString();
    }

    private void trim(JSONArray history) {
        while (history.length() > 12) history.remove(0);
    }
}