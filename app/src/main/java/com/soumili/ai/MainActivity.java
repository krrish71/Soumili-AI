package com.soumili.ai;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.provider.Settings;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.RecognitionListener;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.Typeface;
import android.graphics.Color;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_AUDIO = 1001;
    private TextView status;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean ttsReady = false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        initTts();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(28, 36, 28, 36);
        root.setBackgroundColor(Color.rgb(248, 247, 252));
        TextView title = new TextView(this);
        title.setText("Soumili AI");
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setTextColor(Color.rgb(55, 45, 85));
        title.setGravity(Gravity.CENTER);
        status = new TextView(this);
        status.setText("আমি প্রস্তুত। কথা বলার জন্য নিচের বোতাম চাপুন।");
        status.setTextSize(17);
        status.setTextColor(Color.DKGRAY);
        status.setGravity(Gravity.CENTER);
        status.setPadding(8, 28, 8, 28);
        Button listen = new Button(this);
        listen.setText("কথা বলুন");
        listen.setOnClickListener(v -> startListening());
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));
        root.addView(listen, new LinearLayout.LayoutParams(-1, -2));
        Button accessibility = new Button(this);
        accessibility.setText("অ্যাপ নিয়ন্ত্রণের অনুমতি দিন");
        accessibility.setOnClickListener(v -> openAccessibilitySettings());
        root.addView(accessibility, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
    }

    private void initTts() {
        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                int language = tts.setLanguage(new Locale("bn", "BD"));
                if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED)
                    language = tts.setLanguage(new Locale("bn", "IN"));
                ttsReady = language != TextToSpeech.LANG_MISSING_DATA && language != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });
    }

    private void startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.setText("এই ফোনে Speech Recognition service পাওয়া যায়নি।");
            return;
        }
        if (recognizer != null) recognizer.destroy();
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle p) { status.setText("আমি শুনছি…"); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rms) {}
            @Override public void onBufferReceived(byte[] b) {}
            @Override public void onEndOfSpeech() { status.setText("কথা বুঝছি…"); }
            @Override public void onError(int e) { status.setText("শোনা যায়নি। আবার চেষ্টা করুন।"); }
            @Override public void onResults(Bundle b) {
                ArrayList<String> m = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (m != null && !m.isEmpty()) handleCommand(m.get(0));
                else status.setText("কথাটি বুঝতে পারিনি।");
            }
            @Override public void onPartialResults(Bundle b) {}
            @Override public void onEvent(int e, Bundle b) {}
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD");
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        recognizer.startListening(i);
    }

    private void handleCommand(String command) {
        status.setText("তুমি বলেছ: " + command);
        String n = command.toLowerCase(Locale.ROOT);
        if (n.contains("অ্যাপ নিয়ন্ত্রণ") || n.contains("accessibility")) { openAccessibilitySettings(); return; }
        if (n.contains("ফোন") || n.contains("ডায়ালার") || n.contains("dialer")) { openSystemApp("android.intent.action.DIAL", "Phone"); return; }
        if (n.contains("কন্টাক্ট") || n.contains("contact")) { openSystemApp("android.intent.action.VIEW", "Contacts"); return; }
        if (n.contains("ফেসবুক") || n.contains("facebook")) { launch("com.facebook.katana", "Facebook"); return; }
        if (n.contains("হোয়াটসঅ্যাপ") || n.contains("হোয়াটসঅ্যাপ") || n.contains("whatsapp")) { launch("com.whatsapp", "WhatsApp"); return; }
        if (n.contains("মেসেঞ্জার") || n.contains("messenger")) { launch("com.facebook.orca", "Messenger"); return; }
        speak("তোমার নির্দেশটি পেয়েছি। এই কাজটি পরবর্তী ধাপে যুক্ত করা হবে।");
    }

    private void openAccessibilitySettings() {
        try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
        catch (Exception e) { speak("Accessibility Settings খোলা যায়নি।"); }
    }

    private void openSystemApp(String action, String name) {
        try {
            Intent i = new Intent(action);
            if ("android.intent.action.VIEW".equals(action)) i.setType("vnd.android.cursor.dir/contact");
            startActivity(i);
        } catch (Exception e) { speak(name + " খোলা যায়নি।"); }
    }

    private void launch(String pkg, String name) {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i == null) { speak(name + " অ্যাপটি ফোনে ইনস্টল করা নেই।"); return; }
            startActivity(i);
            status.setText(name + " খোলা হচ্ছে।");
        } catch (Exception e) { status.setText(name + " খোলা যায়নি।"); }
    }

    private void speak(String s) {
        status.setText(s);
        if (ttsReady && tts != null) tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "soumili_reply");
    }

    @Override protected void onDestroy() {
        if (recognizer != null) { recognizer.cancel(); recognizer.destroy(); recognizer = null; }
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
        super.onDestroy();
    }
}