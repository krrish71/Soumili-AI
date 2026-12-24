package com.soumili.ai;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.text.InputType;
import android.content.SharedPreferences;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private static final int REQ_AUDIO = 1001;
    private static final int REQ_CONTACT = 1002;
    private TextView status;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean listening = false;
    private SharedPreferences preferences;
    private final ExecutorService aiExecutor = Executors.newSingleThreadExecutor();
    private GeminiAssistant gemini;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("soumili_private", MODE_PRIVATE);
        gemini = new GeminiAssistant();
        buildScreen();
        initTts();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(28, 36, 28, 36);
        root.setBackgroundColor(Color.rgb(248, 247, 252));

        TextView title = new TextView(this);
        title.setText("সৌমিলি AI");
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setTextColor(Color.rgb(55, 45, 85));
        title.setGravity(Gravity.CENTER);
        title.setTextIsSelectable(true);

        status = new TextView(this);
        status.setText("আমি প্রস্তুত। কথা বলার জন্য নিচের বোতাম চাপুন।");
        status.setTextSize(17);
        status.setTextColor(Color.DKGRAY);
        status.setGravity(Gravity.CENTER);
        status.setPadding(8, 28, 8, 28);
        status.setTextIsSelectable(true);

        Button listen = new Button(this);
        listen.setText("কথা বলুন");
        listen.setOnClickListener(v -> startListening());

        Button stopSpeech = new Button(this);
        stopSpeech.setText("কথা থামান");
        stopSpeech.setOnClickListener(v -> stopSpeaking());

        Button contacts = new Button(this);
        contacts.setText("কন্টাক্ট নির্বাচন করুন");
        contacts.setOnClickListener(v -> pickContact());

        Button aiSettings = new Button(this);
        aiSettings.setText("Gemini AI সেটআপ");
        aiSettings.setOnClickListener(v -> showGeminiKeyDialog());

        Button accessibility = new Button(this);
        accessibility.setText("অ্যাপ নিয়ন্ত্রণ সেটিংস");
        accessibility.setOnClickListener(v -> openAccessibilitySettings());

        root.addView(title, new LinearLayout.LayoutParams(-1, -2));
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));
        root.addView(listen, new LinearLayout.LayoutParams(-1, -2));
        root.addView(stopSpeech, new LinearLayout.LayoutParams(-1, -2));
        root.addView(contacts, new LinearLayout.LayoutParams(-1, -2));
        root.addView(aiSettings, new LinearLayout.LayoutParams(-1, -2));
        root.addView(accessibility, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
    }

    private void initTts() {
        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS && tts != null) {
                boolean femaleVoiceSelected = false;
                try {
                    if (tts.getVoices() != null) {
                        for (android.speech.tts.Voice voice : tts.getVoices()) {
                            String voiceName = voice.getName().toLowerCase(Locale.ROOT);
                            Locale voiceLocale = voice.getLocale();
                            boolean bengali = "bn".equalsIgnoreCase(voiceLocale.getLanguage());
                            boolean female = voiceName.contains("female") ||
                                voiceName.contains("woman") ||
                                voiceName.contains("-bnf") ||
                                voiceName.contains("nabanita");
                            if (bengali && female) {
                                tts.setVoice(voice);
                                femaleVoiceSelected = true;
                                break;
                            }
                        }
                    }
                } catch (Exception ignored) { }

                int language;
                if (femaleVoiceSelected) {
                    language = tts.setLanguage(tts.getVoice().getLocale());
                } else {
                    language = tts.setLanguage(new Locale("bn", "BD"));
                    if (language == TextToSpeech.LANG_MISSING_DATA ||
                        language == TextToSpeech.LANG_NOT_SUPPORTED) {
                        language = tts.setLanguage(new Locale("bn", "IN"));
                    }
                }
                ttsReady = language != TextToSpeech.LANG_MISSING_DATA &&
                    language != TextToSpeech.LANG_NOT_SUPPORTED;
                // A gentle pace and slightly brighter pitch for a soft feminine sound.
                tts.setSpeechRate(0.88f);
                tts.setPitch(1.12f);
            }
        });
    }

    private void startListening() {
        if (listening) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speak("এই ফোনে Speech Recognition পাওয়া যাচ্ছে না।");
            return;
        }
        stopRecognizer();
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                listening = true;
                status.setText("আমি শুনছি…");
            }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float rmsdB) { }
            @Override public void onBufferReceived(byte[] buffer) { }
            @Override public void onEndOfSpeech() {
                listening = false;
                status.setText("কথা বুঝছি…");
            }
            @Override public void onError(int error) {
                listening = false;
                status.setText("শোনা যায়নি। আবার কথা বলুন।");
                stopRecognizer();
            }
            @Override public void onResults(Bundle results) {
                listening = false;
                ArrayList<String> matches =
                    results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                stopRecognizer();
                if (matches != null && !matches.isEmpty()) handleCommand(matches.get(0));
                else speak("কথাটি বুঝতে পারিনি।");
            }
            @Override public void onPartialResults(Bundle partialResults) { }
            @Override public void onEvent(int eventType, Bundle params) { }
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD");
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        try {
            recognizer.startListening(intent);
        } catch (Exception e) {
            listening = false;
            stopRecognizer();
            speak("ভয়েস ইনপুট চালু করা যায়নি।");
        }
    }

    private void stopRecognizer() {
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Exception ignored) { }
            try { recognizer.destroy(); } catch (Exception ignored) { }
            recognizer = null;
        }
        listening = false;
    }

    private void handleCommand(String command) {
        String raw = command == null ? "" : command.trim();
        String n = raw.toLowerCase(Locale.ROOT).replaceAll("[\\\\p{Punct}\\\\s]+", " ").trim();
        status.setText("তুমি বলেছ: " + raw);

        // Calling Soumili by name is a supported conversational greeting.
        // If a command follows the name, continue parsing that command.
        String[] wakeNames = {"সৌমিলি", "সৌমিলী", "সুমিলি", "soumili", "soumi"};
        boolean addressedToSoumili = false;
        for (String wakeName : wakeNames) {
            if (n.equals(wakeName)) {
                speak("হ্যাঁ, বলো। আমি শুনছি।");
                return;
            }
            if (n.startsWith(wakeName + " ")) {
                raw = raw.substring(Math.min(raw.length(), wakeName.length())).trim();
                n = raw.toLowerCase(Locale.ROOT);
                addressedToSoumili = true;
                break;
            }
        }
        if (addressedToSoumili && n.isEmpty()) {
            speak("হ্যাঁ, বলো। আমি শুনছি।");
            return;
        }

        // Financial and credential-related actions are intentionally unsupported.
        if (containsAny(n, "বিকাশ", "বিকাশে", "নগদ", "রকেট", "ব্যাংক", "bank",
                "bkash", "bKash", "nagad", "rocket", "otp", "পিন", "পাসওয়ার্ড")) {
            speak("নিরাপত্তার জন্য আর্থিক অ্যাপ, লেনদেন, OTP, PIN বা পাসওয়ার্ডে আমি কাজ করি না।");
            return;
        }

        if (containsAny(n, "স্ক্রিনে", "বোতাম চাপো", "ক্লিক করো", "click")) {
            String label = extractClickLabel(raw);
            if (!label.isEmpty()) {
                confirmVisibleClick(label);
                return;
            }
        }
        if (containsAny(n, "অ্যাপ নিয়ন্ত্রণ", "accessibility", "অনুমতি সেটিং")) {
            openAccessibilitySettings();
            return;
        }
        if (containsAny(n, "কন্টাক্ট", "contact", "নম্বর খুঁজে", "নাম্বার খুঁজে")) {
            pickContact();
            return;
        }
        if (containsAny(n, "কল কর", "ফোন কর", "ডায়াল", "ডায়াল", "call ")) {
            confirmDial(raw);
            return;
        }
        if (containsAny(n, "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "whatsapp") &&
            containsAny(n, "পাঠাও", "মেসেজ", "লিখে দাও", "send")) {
            String message = extractMessage(raw);
            if (message.isEmpty()) {
                confirmOpenApp("com.whatsapp", "WhatsApp");
            } else {
                confirmShare("com.whatsapp", "WhatsApp", message,
                    "WhatsApp-এ এই বার্তাটি শেয়ার করার পরবর্তী ধাপে যাব?");
            }
            return;
        }
        if (containsAny(n, "ফেসবুক", "facebook") &&
            containsAny(n, "পোস্ট", "লিখে দাও", "publish")) {
            String message = extractMessage(raw);
            if (message.isEmpty()) {
                confirmOpenApp("com.facebook.katana", "Facebook");
            } else {
                confirmShare("com.facebook.katana", "Facebook", message,
                    "Facebook-এ পোস্ট তৈরির জন্য এই লেখাটি শেয়ার করব?");
            }
            return;
        }
        if (containsAny(n, "মেসেঞ্জার", "messenger")) {
            confirmOpenApp("com.facebook.orca", "Messenger");
            return;
        }
        if (containsAny(n, "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "whatsapp")) {
            confirmOpenApp("com.whatsapp", "WhatsApp");
            return;
        }
        if (containsAny(n, "ফেসবুক", "facebook")) {
            confirmOpenApp("com.facebook.katana", "Facebook");
            return;
        }
        if (containsAny(n, "ফোন", "ডায়ালার", "ডায়ালার", "dialer")) {
            openDialer("");
            return;
        }
        answerWithGemini(raw);
    }

    private void showGeminiKeyDialog() {
        EditText keyInput = new EditText(this);
        keyInput.setSingleLine(true);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyInput.setHint("Google AI Studio API Key");
        String saved = preferences.getString("gemini_api_key", "");
        if (!saved.isEmpty()) keyInput.setText(saved);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 8, 24, 0);
        TextView note = new TextView(this);
        note.setText("API key শুধু এই ফোনের অ্যাপের private storage-এ থাকবে; GitHub-এ যাবে না। কাউকে key পাঠাবে না।");
        note.setTextIsSelectable(true);
        layout.addView(note);
        layout.addView(keyInput);
        new AlertDialog.Builder(this)
            .setTitle("Gemini AI সংযোগ")
            .setView(layout)
            .setNegativeButton("বাতিল", null)
            .setNeutralButton("Key মুছুন", (d, w) -> {
                preferences.edit().remove("gemini_api_key").apply();
                speak("Gemini API key মুছে ফেলা হয়েছে।");
            })
            .setPositiveButton("সংরক্ষণ", (d, w) -> {
                String key = keyInput.getText().toString().trim();
                if (key.isEmpty()) {
                    preferences.edit().remove("gemini_api_key").apply();
                    speak("API key সরানো হয়েছে।");
                } else {
                    preferences.edit().putString("gemini_api_key", key).apply();
                    speak("Gemini AI সংযোগের key সংরক্ষণ করা হয়েছে।");
                }
            }).show();
    }

    private void answerWithGemini(String question) {
        String apiKey = preferences.getString("gemini_api_key", "");
        if (apiKey.isEmpty()) {
            speak("সাধারণ প্রশ্নের উত্তর দিতে Gemini AI সংযোগ প্রয়োজন। Gemini AI সেটআপ বোতামে গিয়ে API key যোগ করো।");
            return;
        }
        status.setText("সৌমিলি ভাবছে…");
        aiExecutor.execute(() -> {
            try {
                String answer = gemini.ask(apiKey, question);
                runOnUiThread(() -> {
                    if (!isFinishing()) speak(answer);
                });
            } catch (Exception e) {
                String message = e.getMessage() == null ? "" : e.getMessage();
                runOnUiThread(() -> {
                    if (!isFinishing()) speak("Gemini থেকে উত্তর পাওয়া যায়নি। " + message);
                });
            }
        });
    }

    private boolean containsAny(String value, String... words) {
        for (String word : words) if (value.contains(word.toLowerCase(Locale.ROOT))) return true;
        return false;
    }

    private String extractMessage(String command) {
        String[] markers = {"বলো", "লিখো", "লিখে দাও", "পাঠাও", "মেসেজ", "পোস্ট", "send"};
        String lower = command.toLowerCase(Locale.ROOT);
        int start = -1;
        int markerLength = 0;
        for (String marker : markers) {
            int at = lower.lastIndexOf(marker);
            if (at >= 0 && at + marker.length() < command.length() &&
                at + marker.length() > start) {
                start = at + marker.length();
                markerLength = marker.length();
            }
        }
        if (start < 0 || start >= command.length()) return "";
        String message = command.substring(start).trim();
        message = message.replaceFirst("^[\\s:：,，]+", "");
        return message;
    }

    private String extractClickLabel(String command) {
        String value = command.trim();
        int start = value.indexOf("স্ক্রিনে");
        if (start >= 0) value = value.substring(start + "স্ক্রিনে".length()).trim();
        String[] endings = {"বোতাম চাপো", "চাপো", "ক্লিক করো", "ক্লিক", "click"};
        String lower = value.toLowerCase(Locale.ROOT);
        for (String ending : endings) {
            int at = lower.lastIndexOf(ending);
            if (at >= 0) value = value.substring(0, at).trim();
        }
        return value.replaceAll("^[\\s:：,，]+|[\\s:：,，]+$", "");
    }

    private void confirmVisibleClick(String label) {
        if (label.length() > 80) {
            speak("বোতামের নামটি অনেক বড়।");
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("স্ক্রিনের বোতাম চাপব?")
            .setMessage("শুধু অনুমোদিত অ্যাপের দৃশ্যমান স্ক্রিনে এই সঠিক লেখার বোতামটি খোঁজা হবে:\\n" +
                label + "\\n\\nআর্থিক অ্যাপ ও অন্য অ্যাপে এই নিয়ন্ত্রণ কাজ করবে না।")
            .setNegativeButton("বাতিল", (d, w) -> speak("বাতিল করা হয়েছে।"))
            .setPositiveButton("চাপুন", (d, w) -> {
                Intent action = new Intent(SoumiliAccessibilityService.ACTION_CLICK_VISIBLE_TEXT);
                action.setPackage(getPackageName());
                action.putExtra(SoumiliAccessibilityService.EXTRA_LABEL, label);
                sendBroadcast(action);
                speak("অনুমোদিত অ্যাপে বোতামটি খোঁজার চেষ্টা করছি।");
            })
            .show();
    }

    private void confirmOpenApp(String packageName, String appName) {
        new AlertDialog.Builder(this)
            .setTitle(appName + " খুলব?")
            .setMessage(appName + " অ্যাপটি খুলতে সম্মতি দাও।")
            .setNegativeButton("বাতিল", (d, w) -> speak("ঠিক আছে, বাতিল করা হলো।"))
            .setPositiveButton("খুলুন", (d, w) -> launch(packageName, appName))
            .show();
    }

    private void confirmShare(String packageName, String appName, String message, String prompt) {
        new AlertDialog.Builder(this)
            .setTitle("বার্তা যাচাই")
            .setMessage(prompt + "\n\n" + message +
                "\n\nআমি নিজে থেকে পাঠাব না। পরের অ্যাপে তুমি প্রাপক ও Send বোতাম নিশ্চিত করবে।")
            .setNegativeButton("বাতিল", (d, w) -> speak("বার্তা শেয়ার বাতিল করা হয়েছে।"))
            .setPositiveButton("এগিয়ে যাও", (d, w) -> {
                try {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_TEXT, message);
                    share.setPackage(packageName);
                    startActivity(share);
                } catch (ActivityNotFoundException e) {
                    speak(appName + " অ্যাপে শেয়ার করা যাচ্ছে না।");
                } catch (Exception e) {
                    speak("শেয়ার স্ক্রিন খোলা যায়নি।");
                }
            })
            .show();
    }

    private void confirmDial(String command) {
        Matcher matcher = Pattern.compile("[+]?[- 0-9]{6,}").matcher(command);
        String number = matcher.find() ? matcher.group().trim() : "";
        if (number.isEmpty()) {
            openDialer("");
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("কল করার আগে নিশ্চিত করুন")
            .setMessage("এই নম্বরটি ডায়ালারে খুলব?\n" + number +
                "\n\nকলটি তুমি নিজে ডায়ালার থেকে শুরু করবে।")
            .setNegativeButton("বাতিল", (d, w) -> speak("কল বাতিল করা হয়েছে।"))
            .setPositiveButton("ডায়ালার খুলুন", (d, w) -> openDialer(number))
            .show();
    }

    private void openDialer(String number) {
        try {
            Intent intent = new Intent(Intent.ACTION_DIAL);
            if (!number.isEmpty()) intent.setData(Uri.parse("tel:" + Uri.encode(number)));
            startActivity(intent);
        } catch (Exception e) {
            speak("ফোনের ডায়ালার খোলা যায়নি।");
        }
    }

    private void pickContact() {
        try {
            Intent intent = new Intent(Intent.ACTION_PICK,
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
            startActivityForResult(intent, REQ_CONTACT);
        } catch (Exception e) {
            speak("কন্টাক্ট তালিকা খোলা যায়নি।");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CONTACT || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER},
                null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                String number = cursor.getString(1);
                speak((name == null ? "নির্বাচিত কন্টাক্ট" : name) +
                    "। নম্বর " + (number == null ? "পাওয়া যায়নি" : number));
            }
        } catch (Exception e) {
            speak("নির্বাচিত কন্টাক্ট পড়া যায়নি।");
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    private void launch(String packageName, String appName) {
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage(packageName);
            if (intent == null) {
                speak(appName + " ফোনে ইনস্টল করা নেই।");
                return;
            }
            startActivity(intent);
            status.setText(appName + " খোলা হচ্ছে।");
        } catch (Exception e) {
            speak(appName + " খোলা যায়নি।");
        }
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Exception e) {
            speak("Accessibility Settings খোলা যায়নি।");
        }
    }

    private void stopSpeaking() {
        if (tts != null) tts.stop();
        status.setText("কথা বলা থামানো হয়েছে।");
    }

    private void speak(String message) {
        status.setText(message);
        if (ttsReady && tts != null) {
            tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "soumili_reply");
        }
    }

    @Override protected void onDestroy() {
        stopRecognizer();
        aiExecutor.shutdownNow();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        super.onDestroy();
    }
}
