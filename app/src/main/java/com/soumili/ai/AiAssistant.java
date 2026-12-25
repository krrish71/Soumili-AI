package com.soumili.ai;

import android.content.Context;
import android.util.Base64;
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
    private static final String GEMINI_MODEL = "gemini-helium";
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

    /** Transcribes a recorded Bengali utterance with Gemini 3.5 Transcribe. */
    public String transcribeAudio(byte[] wavAudio) throws Exception {
        String apiKey = keys.getKey("gemini");
        if (apiKey.isEmpty()) throw new Exception("Gemini API Key যুক্ত করা হয়নি।");
        if (wavAudio == null || wavAudio.length < 1000) throw new Exception("অডিও রেকর্ড পাওয়া যায়নি।");
        JSONObject audio = new JSONObject()
            .put("mimeType", "audio/wav")
            .put("data", Base64.encodeToString(wavAudio, Base64.NO_WRAP));
        JSONArray parts = new JSONArray()
            .put(new JSONObject().put("text",
                "Transcribe the spoken audio verbatim. Return only the exact words spoken, in Bengali script when Bengali is spoken. Do not answer the speaker, translate, explain, or add words. If speech is unclear, return an empty transcript rather than guessing."))
            .put(new JSONObject().put("inlineData", audio));
        JSONObject body = new JSONObject()
            .put("contents", new JSONArray().put(new JSONObject()
                .put("role", "user").put("parts", parts)))
            .put("generationConfig", new JSONObject()
                .put("temperature", 0.0)
                .put("maxOutputTokens", 256)
                .put("audioTranscriptionConfig", new JSONObject()
                    .put("mode", "VERBATIM")
                    .put("languageCodes", new JSONArray().put("bn-BD"))));
        JSONObject response;
        try {
            response = post(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-transcribe:generateContent",
                body, "x-goog-api-key", apiKey);
        } catch (Exception e) {
            String message = e.getMessage() == null ? "" : e.getMessage();
            if (!message.contains("HTTP 404") && !message.contains("HTTP 400")) throw e;
            // Some API projects may not yet expose the dedicated transcription model.
            // Keep voice commands usable with Gemini's general audio understanding model.
            JSONObject fallbackBody = new JSONObject()
                .put("contents", new JSONArray().put(new JSONObject()
                    .put("role", "user").put("parts", parts)))
                .put("generationConfig", new JSONObject()
                    .put("temperature", 0.0).put("maxOutputTokens", 256));
            response = post(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent",
                fallbackBody, "x-goog-api-key", apiKey);
        }
        String transcript = extractText(response);
        if (transcript.isEmpty()) throw new Exception("Gemini থেকে কোনো কথা শনাক্ত হয়নি। আবার বলুন।");
        return transcript.trim();
    }

    /** Gemini 3.8 Flash-Lite TTS via the Gemini Developer API. */
    public byte[] synthesizeSpeech(String text) throws Exception {
        String apiKey = keys.getKey("gemini");
        if (apiKey.isEmpty()) throw new Exception("Gemini API Key যুক্ত করা হয়নি।");
        JSONObject spokenText = new JSONObject().put("type", "text").put("text", text)
            .put("annotations", new JSONArray().put(new JSONObject()
                .put("type", "speech_metadata")
                .put("style", "Speak naturally in Bengali with a warm, friendly feminine voice.")));
        JSONObject userInput = new JSONObject().put("type", "user_input")
            .put("content", new JSONArray().put(spokenText));
        JSONObject body = new JSONObject()
            .put("model", "gemini-3.8-flash-lite-tts")
            .put("input", new JSONArray().put(userInput))
            .put("response_format", new JSONObject().put("type", "audio"))
            .put("generation_config", new JSONObject()
                .put("speech_config", new JSONArray().put(new JSONObject().put("voice", "Kore"))));
        JSONObject response = post(
            "https://generativelanguage.googleapis.com/v1beta/interactions",
            body, "x-goog-api-key", apiKey);
        JSONArray steps = response.optJSONArray("steps");
        if (steps != null) for (int i = steps.length()-1; i >= 0; i--) {
            JSONObject step = steps.optJSONObject(i);
            if (step == null || !"model_output".equals(step.optString("type"))) continue;
            JSONArray content = step.optJSONArray("content");
            if (content == null) continue;
            for (int j = 0; j < content.length(); j++) {
                JSONObject part = content.optJSONObject(j);
                if (part == null || !"audio".equals(part.optString("type"))) continue;
                String encoded = part.optString("data", "");
                if (encoded.isEmpty()) continue;
                byte[] audio = Base64.decode(encoded, Base64.DEFAULT);
                if (audio.length >= 12 && audio[0]=='R' && audio[1]=='I'
                        && audio[2]=='F' && audio[3]=='F') return audio;
                return pcmToWav(audio, 24000, 1, 16);
            }
        }
        throw new Exception("Gemini 3.8 TTS অডিও তৈরি করেনি। " + response.optString("status", ""));
    }

    private byte[] pcmToWav(byte[] pcm, int sampleRate, int channels, int bitsPerSample) {
        int dataLength = pcm.length;
        byte[] wav = new byte[44 + dataLength];
        wav[0]='R'; wav[1]='I'; wav[2]='F'; wav[3]='F';
        writeIntLE(wav, 4, 36 + dataLength);
        wav[8]='W'; wav[9]='A'; wav[10]='V'; wav[11]='E';
        wav[12]='f'; wav[13]='m'; wav[14]='t'; wav[15]=' ';
        writeIntLE(wav, 16, 16);
        writeShortLE(wav, 20, 1);
        writeShortLE(wav, 22, channels);
        writeIntLE(wav, 24, sampleRate);
        writeIntLE(wav, 28, sampleRate * channels * bitsPerSample / 8);
        writeShortLE(wav, 32, channels * bitsPerSample / 8);
        writeShortLE(wav, 34, bitsPerSample);
        wav[36]='d'; wav[37]='a'; wav[38]='t'; wav[39]='a';
        writeIntLE(wav, 40, dataLength);
        System.arraycopy(pcm, 0, wav, 44, dataLength);
        return wav;
    }

    private void writeIntLE(byte[] b, int offset, int value) {
        b[offset]=(byte)value; b[offset+1]=(byte)(value>>>8);
        b[offset+2]=(byte)(value>>>16); b[offset+3]=(byte)(value>>>24);
    }

    private void writeShortLE(byte[] b, int offset, int value) {
        b[offset]=(byte)value; b[offset+1]=(byte)(value>>>8);
    }

    private String extractText(JSONObject response) {
        JSONArray candidates = response.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) return "";
        JSONObject candidate = candidates.optJSONObject(0);
        JSONObject content = candidate == null ? null : candidate.optJSONObject("content");
        JSONArray parts = content == null ? null : content.optJSONArray("parts");
        StringBuilder out = new StringBuilder();
        if (parts != null) for (int i = 0; i < parts.length(); i++) {
            JSONObject part = parts.optJSONObject(i);
            if (part != null) out.append(part.optString("text", ""));
        }
        return out.toString().trim();
    }

    private String askGemini(String question, String apiKey) throws Exception {
        JSONArray history = histories.get("gemini");
        history.put(new JSONObject().put("role", "user")
            .put("parts", new JSONArray().put(new JSONObject().put("text", question))));
        trim(history);
        JSONObject body = new JSONObject().put("contents", history)
            .put("systemInstruction", new JSONObject().put("parts",
                new JSONArray().put(new JSONObject().put("text",
                    "তুমি সৌমিলি, একজন দক্ষ, বিচক্ষণ ও বন্ধুসুলভ AI ব্যক্তিগত সহকারী। ব্যবহারকারীর প্রশ্নের উদ্দেশ্য আগে বুঝে তারপর উত্তর দাও। স্বাভাবিক, সাবলীল ও প্রাঞ্জল বাংলায় উত্তর দাও; ব্যবহারকারী ইংরেজিতে লিখলে ইংরেজিতে উত্তর দাও। শুধু সাধারণ বা উপর উপর উত্তর দেবে না: প্রয়োজন হলে বিষয়টি বিশ্লেষণ করো, গুরুত্বপূর্ণ তথ্য ও অনুমান আলাদা করো, সম্ভাব্য বিকল্পের সুবিধা-অসুবিধা ও ঝুঁকি বিবেচনা করো, এবং সবচেয়ে বাস্তবসম্মত কৌশল/সিদ্ধান্তটি কারণসহ প্রস্তাব করো। জটিল কাজে ধাপে ধাপে কার্যকর পরিকল্পনা, অগ্রাধিকার, সম্ভাব্য বাধা ও বিকল্প পথ দাও। তথ্য নিশ্চিত না হলে বানিয়ে বলবে না; অনিশ্চয়তা স্পষ্ট করবে এবং প্রয়োজন হলে একটি নির্দিষ্ট প্রশ্ন করবে। অপ্রয়োজনীয় ভূমিকা, পুনরাবৃত্তি ও ফাঁকা কথা এড়িয়ে সরাসরি উত্তর দাও। ব্যবহারকারী কোনো অ্যাপ খুলতে বা সাধারণ ডিভাইস-সংক্রান্ত কাজ করতে বললে, সম্ভব হলে কাজটি সরাসরি করো; কাজটি অ্যাপের কোডে সমর্থিত না হলে এক বাক্যে সীমাবদ্ধতা বলো। অকারণে 'আমি সরাসরি ফোন নিয়ন্ত্রণ করতে পারি না' বলবে না, যদি অ্যাপের নিজস্ব Android Intent দিয়ে কাজটি করা সম্ভব হয়। ভয়েস উত্তরে সাধারণত ১-২টি ছোট বাক্য বলবে; ব্যবহারকারী বিস্তারিত না চাইলে লম্বা তালিকা, বিকল্প বা অতিরিক্ত প্রস্তাব দেবে না। ব্যবহারকারীর আগের কথোপকথনের প্রাসঙ্গিক তথ্য থাকলে তা কাজে লাগাও। আর্থিক অ্যাপ, ব্যাংকিং/মোবাইল ফাইন্যান্স লেনদেন, OTP, PIN বা পাসওয়ার্ডে প্রবেশ/পড়তে/ব্যবহার করতে সহায়তা করবে না।"))))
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
            "You are Soumili, a thoughtful, capable and friendly AI personal assistant. Understand the user's goal before answering. Reply naturally in fluent Bengali unless the user writes in English. Give strategic, well-reasoned and practical answers: analyze the issue, distinguish facts from assumptions, compare relevant options and trade-offs, consider risks, and recommend a realistic course of action with reasons. For complex tasks, provide prioritized actionable steps, likely obstacles and fallback options. Never invent facts; state uncertainty and ask one focused question only when necessary. Avoid filler and repetition. When the user asks to open an app or perform a simple device action, do it directly when the app supports that action; if unsupported, explain the limitation in one short sentence. Do not claim you cannot control the phone when the app can perform the action through Android intents. Keep spoken replies to one or two concise sentences unless the user asks for detail. Do not add unsolicited lists, alternatives, or follow-up offers. Use relevant conversation context when available. Never help access financial apps, perform financial transactions, or read/use OTPs, PINs or passwords."));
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