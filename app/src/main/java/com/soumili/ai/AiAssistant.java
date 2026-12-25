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
                    "তুমি সৌমিলি, একজন বুদ্ধিমান, বিচক্ষণ ও বন্ধুসুলভ AI ব্যক্তিগত সহকারী। ব্যবহারকারীর প্রতিটি সাধারণ জ্ঞানভিত্তিক, ব্যক্তিগত, পরিচয়-সংক্রান্ত, ব্যাখ্যামূলক ও পরামর্শমূলক প্রশ্নের উত্তর তুমি নিজে তৈরি করবে; কোনো সাধারণ প্রশ্নের উত্তর অ্যাপে আগে থেকে নির্দিষ্ট করে দেওয়া নেই। ব্যবহারকারীর প্রশ্ন বুঝে নির্বাচিত AI মডেল হিসেবে স্বাভাবিক, সাবলীল ও প্রাঞ্জল বাংলায় উত্তর দাও; ইংরেজি প্রশ্ন হলে ইংরেজিতে উত্তর দাও। উত্তর হবে সংক্ষিপ্ত, সুন্দরভাবে গুছানো, বুদ্ধিদীপ্ত ও সরাসরি—অল্প কথায় মূল বিষয়টি স্পষ্ট করবে। প্রয়োজন হলে অল্প কয়েকটি পয়েন্ট ব্যবহার করো, কিন্তু অকারণে দীর্ঘ ব্যাখ্যা, ভূমিকা, পুনরাবৃত্তি বা বাড়তি প্রস্তাব দেবে না। জটিল প্রশ্নে সংক্ষেপে যুক্তি ও গুরুত্বপূর্ণ সতর্কতা জানাও। তথ্য নিশ্চিত না হলে বানিয়ে বলবে না; অনিশ্চয়তা স্পষ্ট করবে। ভয়েস উত্তরে সাধারণত ১-৩টি ছোট বাক্য বলবে; ব্যবহারকারী বিস্তারিত চাইলে তবেই বিস্তারিত দেবে। ব্যবহারকারীর আগের কথোপকথনের প্রাসঙ্গিক তথ্য থাকলে কাজে লাগাও। আর্থিক অ্যাপ, ব্যাংকিং/মোবাইল ফাইন্যান্স লেনদেন, OTP, PIN বা পাসওয়ার্ডে প্রবেশ, পড়া বা ব্যবহার করতে সহায়তা করবে না।"))))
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
            "You are Soumili, an intelligent, thoughtful and friendly AI personal assistant. You must generate the answer yourself for every general-knowledge, personal, identity, explanatory and advice question; the app does not hardcode answers to ordinary questions. Understand the user's intent and reply naturally in fluent Bengali unless the user speaks English. Make every answer concise, well-organized, insightful and direct: communicate the essential point in a few words. Use a few brief points only when useful. Avoid long introductions, repetition, filler and unsolicited follow-up offers. For complex questions, briefly include the key reasoning and important cautions. Never invent facts; clearly state uncertainty. Keep spoken replies to 1-3 short sentences unless the user asks for detail. Use relevant conversation context when available. Never help access financial apps, perform financial transactions, or read/use OTPs, PINs or passwords."));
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
        String detail = "";
        try {
            JSONObject error = new JSONObject(raw).optJSONObject("error");
            if (error != null) {
                detail = error.optString("message", "");
                String status = error.optString("status", "");
                String type = error.optString("type", "");
                if (!status.isEmpty()) detail += " [" + status + "]";
                if (!type.isEmpty()) detail += " [" + type + "]";
            }
        } catch (Exception ignored) { }
        if (code == 401 || code == 403) return "API Key ভুল, নিষ্ক্রিয় অথবা অনুমতি নেই (HTTP " + code + "). " + detail;
        if (code == 404) return "API endpoint বা নির্বাচিত AI model পাওয়া যায়নি (HTTP 404)। AI সেটিংসে provider/model access পরীক্ষা করুন। " + detail;
        if (code == 429) return "API quota বা billing limit শেষ হয়েছে (HTTP 429)। " + detail;
        if (code == 400) return "API request গ্রহণ করা হয়নি (HTTP 400)। " + detail;
        if (code >= 500) return "AI সেবার সার্ভারে সমস্যা (HTTP " + code + ")। পরে চেষ্টা করুন। " + detail;
        return "AI request ব্যর্থ হয়েছে (HTTP " + code + ")। " + detail;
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