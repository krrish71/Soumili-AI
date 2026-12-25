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
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.ScrollView;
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
    private static final int REQ_NOTIFICATIONS = 1003;
    private TextView status;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean listening = false;
    private final ExecutorService aiExecutor = Executors.newSingleThreadExecutor();
    private AiAssistant ai;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ai = new AiAssistant(this);
        buildScreen();
        initTts();
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private GradientDrawable gradient(int start, int end, int radius, GradientDrawable.Orientation orientation) {
        GradientDrawable drawable = new GradientDrawable(orientation, new int[]{start, end});
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private TextView label(String value, float size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setTextIsSelectable(true);
        view.setLongClickable(true);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView actionCard(String symbol, String heading, String sub, int accent, Runnable action) {
        LinearLayout card = vertical();
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.setBackground(shape(Color.rgb(27, 38, 66), 20));
        TextView icon = label(symbol, 23, accent, true);
        TextView title = label(heading, 15, Color.WHITE, true);
        TextView detail = label(sub, 11, Color.rgb(166, 180, 207), false);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, -2);
        titleParams.topMargin = dp(9);
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(-1, -2);
        detailParams.topMargin = dp(3);
        card.addView(icon);
        card.addView(title, titleParams);
        card.addView(detail, detailParams);
        card.setOnClickListener(v -> action.run());
        card.setClickable(true);
        card.setFocusable(true);
        return wrapCard(card);
    }

    private TextView wrapCard(View view) {
        TextView unused = new TextView(this);
        // Kept as a no-op helper target; action cards are added as their native layouts.
        return unused;
    }

    private void buildScreen() {
        getWindow().setStatusBarColor(Color.rgb(11, 17, 35));
        getWindow().setNavigationBarColor(Color.rgb(11, 17, 35));
        getWindow().getDecorView().setSystemUiVisibility(0);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(11, 17, 35));

        LinearLayout root = vertical();
        root.setPadding(dp(22), dp(20), dp(22), dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = label("S", 21, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(gradient(Color.rgb(39, 212, 226), Color.rgb(83, 105, 255), 17,
            GradientDrawable.Orientation.TL_BR));
        top.addView(logo, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout brand = vertical();
        TextView name = label("SOUMILI AI", 16, Color.WHITE, true);
        TextView tagline = label("YOUR PERSONAL ASSISTANT", 9, Color.rgb(139, 158, 193), true);
        brand.addView(name);
        brand.addView(tagline);
        LinearLayout.LayoutParams brandParams = new LinearLayout.LayoutParams(0, -2, 1);
        brandParams.leftMargin = dp(12);
        top.addView(brand, brandParams);

        TextView ready = label("● প্রস্তুত", 11, Color.rgb(98, 235, 190), true);
        ready.setPadding(dp(11), dp(8), dp(11), dp(8));
        ready.setBackground(shape(Color.rgb(24, 55, 62), 30));
        top.addView(ready);
        root.addView(top);

        TextView aiSettings = label("⚙   AI সেটিংস  •  Gemini / ChatGPT", 14, Color.rgb(91, 220, 255), true);
        aiSettings.setGravity(Gravity.CENTER);
        aiSettings.setPadding(dp(14), dp(13), dp(14), dp(13));
        aiSettings.setBackground(shape(Color.rgb(27, 38, 66), 16));
        LinearLayout.LayoutParams aiSettingsParams = new LinearLayout.LayoutParams(-1, -2);
        aiSettingsParams.topMargin = dp(16);
        root.addView(aiSettings, aiSettingsParams);
        aiSettings.setOnClickListener(v -> showAiSettings());

        LinearLayout hero = vertical();
        hero.setGravity(Gravity.CENTER);
        hero.setPadding(dp(20), dp(24), dp(20), dp(22));
        hero.setBackground(gradient(Color.rgb(31, 61, 111), Color.rgb(28, 35, 78), 28,
            GradientDrawable.Orientation.TL_BR));
        LinearLayout.LayoutParams heroParams = new LinearLayout.LayoutParams(-1, -2);
        heroParams.topMargin = dp(24);

        TextView orb = label("✦", 43, Color.WHITE, true);
        orb.setGravity(Gravity.CENTER);
        orb.setBackground(gradient(Color.rgb(45, 220, 226), Color.rgb(94, 103, 255), 100,
            GradientDrawable.Orientation.TL_BR));
        orb.setElevation(dp(8));
        LinearLayout.LayoutParams orbParams = new LinearLayout.LayoutParams(dp(92), dp(92));
        hero.addView(orb, orbParams);

        TextView ask = label("সৌমিলির সাথে কথা বলো", 19, Color.WHITE, true);
        ask.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams askParams = new LinearLayout.LayoutParams(-1, -2);
        askParams.topMargin = dp(18);
        hero.addView(ask, askParams);

        status = label("আমি প্রস্তুত। নিচের বোতাম চাপলে শুনতে শুরু করব।", 13,
            Color.rgb(194, 211, 239), false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(8), dp(8), dp(8), dp(12));
        hero.addView(status, new LinearLayout.LayoutParams(-1, -2));

        // Direct text command box: users can ask without starting the microphone.
        LinearLayout commandRow = new LinearLayout(this);
        commandRow.setOrientation(LinearLayout.HORIZONTAL);
        commandRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams commandRowParams = new LinearLayout.LayoutParams(-1, -2);
        commandRowParams.topMargin = dp(12);
        EditText commandInput = new EditText(this);
        commandInput.setSingleLine(false);
        commandInput.setMinLines(1);
        commandInput.setMaxLines(4);
        commandInput.setTextSize(15);
        commandInput.setTextColor(Color.WHITE);
        commandInput.setHintTextColor(Color.rgb(164, 180, 210));
        commandInput.setHint("এখানে প্রশ্ন বা কমান্ড লিখুন…");
        commandInput.setPadding(dp(14), dp(12), dp(14), dp(12));
        commandInput.setBackground(shape(Color.rgb(19, 31, 57), 14));
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(0, -2, 1);
        inputParams.rightMargin = dp(8);
        commandRow.addView(commandInput, inputParams);
        Button sendCommand = new Button(this);
        sendCommand.setText("পাঠান");
        sendCommand.setTextSize(13);
        sendCommand.setOnClickListener(v -> {
            String question = commandInput.getText().toString().trim();
            if (question.isEmpty()) { status.setText("আগে প্রশ্ন বা কমান্ড লিখুন।"); return; }
            commandInput.setText("");
            answerWithGemini(question);
        });
        commandRow.addView(sendCommand, new LinearLayout.LayoutParams(-2, dp(52)));
        hero.addView(commandRow, commandRowParams);
        TextView listen = label("🎙   সব অ্যাপের মধ্যেও শুনবে", 16, Color.rgb(9, 24, 48), true);
        listen.setGravity(Gravity.CENTER);
        listen.setPadding(dp(24), dp(15), dp(24), dp(15));
        listen.setBackground(gradient(Color.rgb(71, 231, 220), Color.rgb(106, 174, 255), 18,
            GradientDrawable.Orientation.LEFT_RIGHT));
        listen.setGravity(Gravity.CENTER);
        listen.setMinHeight(dp(56));
        listen.setClickable(true);
        listen.setFocusable(true);
        listen.setOnClickListener(v -> {
            v.setEnabled(false);
            startVoiceService();
            v.postDelayed(() -> v.setEnabled(true), 900);
        });
        hero.addView(listen, new LinearLayout.LayoutParams(-1, -2));

        TextView stopSpeech = label("কথা থামান", 14, Color.rgb(206, 218, 239), true);
        stopSpeech.setGravity(Gravity.CENTER);
        stopSpeech.setPadding(dp(12), dp(12), dp(12), dp(12));
        stopSpeech.setMinHeight(dp(48));
        stopSpeech.setClickable(true);
        stopSpeech.setFocusable(true);
        stopSpeech.setOnClickListener(v -> stopSpeaking());
        hero.addView(stopSpeech, new LinearLayout.LayoutParams(-1, -2));
        root.addView(hero, heroParams);

        TextView footer = label("সৌমিলি AI  •  সহজ, নিরাপদ, তোমার পাশে", 11,
            Color.rgb(112, 130, 163), false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(-1, -2);
        footerParams.topMargin = dp(26);
        root.addView(footer, footerParams);

        setContentView(scroll);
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

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_AUDIO) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startVoiceService();
            } else {
                speak("মাইক্রোফোন অনুমতি ছাড়া সৌমিলি শুনতে পারবে না। Settings থেকে Microphone permission চালু করুন।");
            }
        } else if (requestCode == REQ_NOTIFICATIONS) {
            // Android 13+: start only after the notification permission dialog returns.
            // A denied notification permission does not prevent the microphone FGS itself.
            startVoiceServiceNow();
        }
    }

    private void startVoiceService() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO, "android.permission.POST_NOTIFICATIONS"}, REQ_AUDIO);
            else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED &&
                !getPreferences(0).getBoolean("notification_permission_asked", false)) {
            getPreferences(0).edit().putBoolean("notification_permission_asked", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFICATIONS);
            status.setText("নোটিফিকেশন অনুমতি দিন, তারপর সৌমিলি চালু হবে।");
            return;
        }
        startVoiceServiceNow();
    }

    private void startVoiceServiceNow() {
        try {
            Intent service = new Intent(this, SoumiliVoiceService.class);
            service.setAction(SoumiliVoiceService.ACTION_START);
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(service);
            else startService(service);
            status.setText("সৌমিলির ভয়েস সার্ভিস চালু করার অনুরোধ পাঠানো হয়েছে…");
        } catch (Exception e) {
            status.setText("ভয়েস সার্ভিস চালু হয়নি: " + e.getClass().getSimpleName() + " — " + e.getMessage());
        }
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

        // Answer Soumili's own name locally; do not call the AI API for this simple identity question.
        if (containsAny(n, "তোমার নাম", "আপনার নাম", "তুমি কে", "কে তুমি",
                "তোমাকে কি বলে", "তোমার পরিচয়", "তোমার পরিচয়")) {
            speak("আমার নাম সৌমিলি।");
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
        String compactCommand = n.replaceAll("\\s+", "").replace("য়", "য়");
        boolean mentionsWhatsApp = containsAny(compactCommand,
            "হোয়াটসঅ্যাপ", "হোয়াটসএপ", "হোয়াটসাপ", "whatsapp");
        // Close the current supported app without a confirmation dialog.
        if (containsAny(n, "বন্ধ কর", "বন্ধ করো", "close app", "close this app", "বের হও", "বেরিয়ে যাও")) {
            closeCurrentSupportedApp();
            return;
        }
        if (containsAny(n, "কন্টাক্ট", "contact", "নম্বর খুঁজে", "নাম্বার খুঁজে") &&
            containsAny(n, "খোলো", "দেখাও", "open", "চালু কর", "নম্বর খুঁজে")) {
            pickContact();
            return;
        }
        if (containsAny(n, "কল কর", "ফোন কর", "ডায়াল", "ডায়াল", "call ")) {
            confirmDial(raw);
            return;
        }
        // Launch supported apps directly; do not show an extra confirmation dialog.
        if (containsAny(n, "ইউটিউব", "youtube") &&
            containsAny(n, "খোলো", "চালু কর", "ওপেন", "open", "দেখাও")) {
            launch("com.google.android.youtube", "YouTube");
            return;
        }
        if (mentionsWhatsApp &&
            containsAny(n, "খোলো", "চালু কর", "ওপেন", "open", "দেখাও")) {
            launch("com.whatsapp", "WhatsApp");
            return;
        }
        if (containsAny(compactCommand, "মেসেঞ্জার", "messenger") &&
            containsAny(n, "খোলো", "চালু কর", "ওপেন", "open", "দেখাও")) {
            launch("com.facebook.orca", "Messenger");
            return;
        }
        if (containsAny(n, "ফেসবুক", "facebook") &&
            containsAny(n, "খোলো", "চালু কর", "ওপেন", "open", "দেখাও")) {
            launch("com.facebook.katana", "Facebook");
            return;
        }
        if (containsAny(n, "ফোন", "ডায়ালার", "ডায়ালার", "dialer") &&
            containsAny(n, "খোলো", "চালু কর", "ওপেন", "open", "দেখাও")) {
            openDialer("");
            return;
        }
        // Handle explicit WhatsApp message requests below after app-launch commands.
        if (mentionsWhatsApp &&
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
            launch("com.facebook.orca", "Messenger");
            return;
        }
        if (containsAny(n, "ফেসবুক", "facebook")) {
            launch("com.facebook.katana", "Facebook");
            return;
        }
        if (containsAny(n, "ফোন", "ডায়ালার", "ডায়ালার", "dialer")) {
            openDialer("");
            return;
        }
        answerWithGemini(raw);
    }


    private void showAiSettings() {
        String[] options = {"সক্রিয় AI নির্বাচন", "Gemini API Key যুক্ত / পরিবর্তন",
            "ChatGPT (OpenAI) API Key যুক্ত / পরিবর্তন", "Gemini Key মুছে ফেলুন",
            "ChatGPT Key মুছে ফেলুন"};
        new AlertDialog.Builder(this).setTitle("সৌমিলি AI সেটিংস")
            .setItems(options, (dialog, which) -> {
                if (which == 0) chooseAiProvider();
                else if (which == 1) enterApiKey("gemini");
                else if (which == 2) enterApiKey("openai");
                else if (which == 3) confirmDeleteApiKey("gemini");
                else if (which == 4) confirmDeleteApiKey("openai");
            }).setNegativeButton("বন্ধ", null).show();
    }

    private void chooseAiProvider() {
        String[] names = {"Gemini", "ChatGPT (OpenAI)"};
        String current = ai.getKeyStore().getActiveProvider();
        int selected = "openai".equals(current) ? 1 : 0;
        new AlertDialog.Builder(this).setTitle("কোন AI ব্যবহার করবে?")
            .setSingleChoiceItems(names, selected, (dialog, which) -> {
                String provider = which == 1 ? "openai" : "gemini";
                ai.getKeyStore().setActiveProvider(provider);
                dialog.dismiss();
                try {
                    if (ai.getKeyStore().getKey(provider).isEmpty()) {
                        speak(names[which] + " API Key যুক্ত করুন।");
                        enterApiKey(provider);
                    } else speak(names[which] + " এখন সক্রিয়।");
                } catch (Exception e) {
                    speak("সংরক্ষিত Key পড়া যায়নি। আবার Key যুক্ত করুন।");
                    enterApiKey(provider);
                }
            }).setNegativeButton("বাতিল", null).show();
    }

    private void enterApiKey(String provider) {
        final EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setHint("API Key এখানে পেস্ট করুন");
        field.setPadding(dp(14), dp(12), dp(14), dp(12));
        String title = "openai".equals(provider) ? "ChatGPT / OpenAI API Key" : "Gemini API Key";
        LinearLayout box = vertical();
        box.setPadding(dp(20), dp(8), dp(20), dp(4));
        box.addView(field, new LinearLayout.LayoutParams(-1, -2));
        TextView note = label("Key এই ফোনে Android Keystore দিয়ে এনক্রিপ্ট করে রাখা হবে। কাউকে Key পাঠাবেন না।", 12,
            Color.rgb(166, 180, 207), false);
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, -2);
        noteParams.topMargin = dp(10);
        box.addView(note, noteParams);
        new AlertDialog.Builder(this).setTitle(title).setView(box)
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("নিরাপদে সংরক্ষণ", (dialog, which) -> {
                try {
                    ai.getKeyStore().saveKey(provider, field.getText().toString());
                    ai.getKeyStore().setActiveProvider(provider);
                    speak(("openai".equals(provider) ? "ChatGPT" : "Gemini") + " Key এই ফোনে সংরক্ষিত হয়েছে।");
                } catch (Exception e) {
                    speak("Key সংরক্ষণ করা যায়নি: " + e.getMessage());
                }
            }).show();
    }

    private void confirmDeleteApiKey(String provider) {
        String name = "openai".equals(provider) ? "ChatGPT" : "Gemini";
        new AlertDialog.Builder(this).setTitle(name + " Key মুছবেন?")
            .setMessage("এই ফোন থেকে সংরক্ষিত " + name + " API Key মুছে ফেলা হবে।")
            .setNegativeButton("বাতিল", null)
            .setPositiveButton("মুছুন", (dialog, which) -> {
                ai.getKeyStore().deleteKey(provider);
                speak(name + " Key মুছে ফেলা হয়েছে।");
            }).show();
    }

    private void answerWithGemini(String question) {
        status.setText("সৌমিলি ভাবছে…");
        aiExecutor.execute(() -> {
            try {
                String answer = ai.ask(question);
                runOnUiThread(() -> {
                    if (!isFinishing()) speak(answer);
                });
            } catch (Exception e) {
                String message = e.getMessage() == null ? "" : e.getMessage();
                runOnUiThread(() -> {
                    if (!isFinishing()) {
                        status.setText("AI সংযোগে সমস্যা: " + message);
                        String shortMessage = "দুঃখিত, এই মুহূর্তে উত্তর দিতে পারছি না। AI সেটিংস পরীক্ষা করো।";
                        if (ttsReady && tts != null) {
                            tts.speak(shortMessage, TextToSpeech.QUEUE_FLUSH, null, "soumili_reply");
                        }
                    }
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

    private void openYouTube() {
        try {
            Intent appIntent = getPackageManager().getLaunchIntentForPackage("com.google.android.youtube");
            if (appIntent != null) {
                startActivity(appIntent);
                status.setText("YouTube খোলা হচ্ছে।");
                return;
            }
            Intent webIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"));
            startActivity(webIntent);
            status.setText("YouTube খোলা হচ্ছে।");
        } catch (Exception e) {
            speak("YouTube খোলা যায়নি।");
        }
    }

    private void closeCurrentSupportedApp() {
        try {
            Intent action = new Intent(SoumiliAccessibilityService.ACTION_GO_HOME);
            action.setPackage(getPackageName());
            sendBroadcast(action);
            status.setText("অ্যাপ থেকে বের হওয়ার চেষ্টা করছি।");
        } catch (Exception e) {
            speak("অ্যাপ থেকে বের হওয়া যায়নি।");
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
        try {
            Intent silence = new Intent(this, SoumiliVoiceService.class);
            silence.setAction(SoumiliVoiceService.ACTION_SILENCE);
            startService(silence);
        } catch (Exception ignored) { }
        status.setText("কথা বলা থামানো হয়েছে। সৌমিলি শুনতে থাকবে।");
    }

    // Strip Markdown formatting before TTS so symbols are not spoken aloud.
    private String cleanForSpeech(String message) {
        if (message == null) return "";
        String text = message;
        // Keep link labels, but omit the URL.
        text = text.replaceAll("\\[([^\\]]+)\\]\\((https?://[^)]+)\\)", "$1");
        text = text.replace("```", " ").replace("`", "");
        text = text.replaceAll("\\*{1,3}", "");
        text = text.replaceAll("_{1,3}", "");
        text = text.replace("~~", "");
        text = text.replaceAll("(?m)^\\s{0,3}#{1,6}\\s*", "");
        text = text.replaceAll("(?m)^\\s*>\\s?", "");
        text = text.replaceAll("(?m)^\\s*[-+•]\\s+", "");
        text = text.replaceAll("(?m)^\\s*\\d+[.)]\\s+", "");
        text = text.replaceAll("[ \\t]{2,}", " ");
        text = text.replaceAll("\\n{3,}", "\\n\\n");
        return text.trim();
    }

    private void speak(String message) {
        status.setText(message);
        String spoken = cleanForSpeech(message);
        if (ttsReady && tts != null && !spoken.isEmpty()) {
            tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "soumili_reply");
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
