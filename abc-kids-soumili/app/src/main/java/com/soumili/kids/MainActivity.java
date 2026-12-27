package com.soumili.kids;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
    private TextToSpeech tts;
    private boolean bengali = false;
    private TextView status;
    private LinearLayout cards;
    private static final int SPEECH_REQUEST = 41;
    private static final int AUDIO_PERMISSION = 42;

    private final String[] enLetters = "A B C D E F G H I J K L M N O P Q R S T U V W X Y Z".split(" ");
    private final String[] enWords = {"Apple","Ball","Cat","Dog","Elephant","Fish","Grapes","House","Ice cream","Juice","Kite","Lion","Monkey","Nest","Orange","Penguin","Queen","Rabbit","Sun","Tiger","Umbrella","Van","Watermelon","Xylophone","Yo-yo","Zebra"};
    private final String[] bnLetters = {"অ","আ","ই","ঈ","উ","ঊ","ঋ","এ","ঐ","ও","ঔ","ক","খ","গ","ঘ","ঙ","চ","ছ","জ","ঝ","ঞ","ট","ঠ","ড","ঢ","ণ","ত","থ","দ","ধ","ন","প","ফ","ব","ভ","ম","য","র","ল","শ","ষ","স","হ","ড়","ঢ়","য়","ৎ","ং","ঃ","ঁ"};
    private final String[] bnWords = {"অজগর","আম","ইলিশ","ঈগল","উট","ঊষা","ঋষি","এক","ঐরাবত","ওল","ঔষধ","কলম","খরগোশ","গরু","ঘড়ি","ঙ","চাঁদ","ছাতা","জাহাজ","ঝর্ণা","ঞ","টমেটো","ঠেলা","ডাল","ঢাক","হাঁস","তরমুজ","থালা","দই","ধনুক","নৌকা","পাখি","ফুল","বই","ভালুক","মাছ","যব","রথ","লিচু","শাপলা","ষাঁড়","সাপ","হাতি","ড়","ঢ়","য়","ৎ","বাংলা","দুঃখ","চাঁদ"};

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.rgb(75, 95, 210));
        getWindow().setNavigationBarColor(Color.rgb(35, 45, 110));
        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                setVoiceLanguage();
                speak("Hello! I am Soumili. Let's learn together!");
            }
        });
        buildScreen();
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER); return t;
    }
    private Button button(String label) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false);
        b.setTextSize(16); return b;
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(24)); root.setBackgroundColor(Color.rgb(248,249,255));
        scroll.addView(root);
        TextView title = text("🌈 Soumili Kids", 29, Color.rgb(64,75,190)); title.setTypeface(null, Typeface.BOLD);
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(58)));
        root.addView(text("Let's learn English & বাংলা together!", 16, Color.DKGRAY), new LinearLayout.LayoutParams(-1, dp(34)));

        LinearLayout language = new LinearLayout(this); language.setGravity(Gravity.CENTER); language.setOrientation(LinearLayout.HORIZONTAL);
        Button english = button("English ABC"); Button bangla = button("বাংলা বর্ণমালা");
        language.addView(english, new LinearLayout.LayoutParams(0, dp(54), 1));
        language.addView(bangla, new LinearLayout.LayoutParams(0, dp(54), 1));
        root.addView(language);
        english.setOnClickListener(v -> { bengali=false; renderCards(); setVoiceLanguage(); });
        bangla.setOnClickListener(v -> { bengali=true; renderCards(); setVoiceLanguage(); });

        status = text("Hi! I am Soumili. Tap a letter to hear it.", 18, Color.rgb(45,55,100));
        status.setPadding(dp(8),dp(12),dp(8),dp(12)); root.addView(status, new LinearLayout.LayoutParams(-1, dp(82)));

        LinearLayout actions = new LinearLayout(this); actions.setGravity(Gravity.CENTER);
        Button listen = button("🎤 কথা বলো"); Button repeat = button("🔊 আবার শোনো");
        actions.addView(listen, new LinearLayout.LayoutParams(0, dp(58), 1));
        actions.addView(repeat, new LinearLayout.LayoutParams(0, dp(58), 1));
        root.addView(actions);
        listen.setOnClickListener(v -> startListening());
        repeat.setOnClickListener(v -> speak(bengali ? "চলো বাংলা বর্ণ শিখি। একটি অক্ষর বেছে নাও।" : "Let's learn English letters. Choose a letter."));

        TextView hint = text("একটি অক্ষরে চাপ দাও — সৌমিলি বলে শোনাবে!", 15, Color.GRAY);
        root.addView(hint, new LinearLayout.LayoutParams(-1, dp(42)));
        cards = new LinearLayout(this); cards.setOrientation(LinearLayout.VERTICAL); root.addView(cards);
        setContentView(scroll);
        renderCards();
    }

    private void renderCards() {
        if (cards == null) return;
        cards.removeAllViews();
        String[] letters = bengali ? bnLetters : enLetters;
        String[] words = bengali ? bnWords : enWords;
        for (int start=0; start<letters.length; start+=3) {
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j=start; j<Math.min(start+3, letters.length); j++) {
                final int index=j;
                Button item=button(letters[j] + "\n" + words[j]);
                item.setTextSize(18); item.setMinHeight(dp(88));
                item.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    new int[]{Color.rgb(226,235,255),Color.rgb(255,235,220),Color.rgb(232,248,235)}[j%3]));
                item.setOnClickListener(v -> {
                    String message = bengali ? letters[index] + "। " + words[index] : letters[index] + " for " + words[index];
                    status.setText("সৌমিলি: " + message);
                    speak(message);
                });
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(92),1);
                lp.setMargins(dp(4),dp(4),dp(4),dp(4)); row.addView(item,lp);
            }
            cards.addView(row);
        }
    }

    private void setVoiceLanguage() {
        if (tts == null) return;
        Locale locale = bengali ? new Locale("bn","BD") : Locale.US;
        int result = tts.setLanguage(locale);
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (bengali) tts.setLanguage(new Locale("bn","IN"));
            else tts.setLanguage(Locale.UK);
        }
        tts.setSpeechRate(0.88f); tts.setPitch(1.08f);
    }

    private void speak(String message) {
        if (tts != null) { setVoiceLanguage(); tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "sou-mili-" + System.currentTimeMillis()); }
    }

    private void startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, AUDIO_PERMISSION); return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition is not available on this device.", Toast.LENGTH_LONG).show(); return;
        }
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, bengali ? "bn-BD" : "en-US");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, bengali ? "সৌমিলিকে বলো" : "Talk to Soumili");
        try { startActivityForResult(intent, SPEECH_REQUEST); }
        catch (Exception e) { Toast.makeText(this, "Voice input could not start.", Toast.LENGTH_SHORT).show(); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode == SPEECH_REQUEST && resultCode == RESULT_OK && data != null) {
            ArrayList<String> results=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results == null || results.isEmpty()) return;
            String said=results.get(0);
            status.setText("You: " + said);
            handleCommand(said);
        }
    }

    private void handleCommand(String said) {
        String q=said.toLowerCase(Locale.ROOT).trim();
        if (q.contains("hello") || q.contains("হ্যালো") || q.contains("সৌমিলি")) {
            speak(bengali ? "হ্যাঁ, বলো! কোন বর্ণ শিখবে?" : "Hi! What would you like to learn?");
        } else if (q.contains("english") || q.contains("ইংরেজি")) {
            bengali=false; renderCards(); speak("Let's learn English ABC!");
        } else if (q.contains("বাংলা") || q.contains("bangla")) {
            bengali=true; renderCards(); speak("চলো বাংলা বর্ণমালা শিখি!");
        } else if (q.contains("apple")) speak("A for Apple. A says ah!");
        else if (q.contains("ball")) speak("B for Ball. B says buh!");
        else if (q.contains("cat")) speak("C for Cat. C says kuh!");
        else if (q.contains("আম")) speak("আ তে আম। খুব ভালো!");
        else if (q.contains("কলম")) speak("ক তে কলম। খুব ভালো!");
        else if (q.contains("আবার") || q.contains("repeat")) speak(bengali ? "চলো আবার বলি। একটি বর্ণে চাপ দাও।" : "Let's say it again. Tap any letter!");
        else speak(bengali ? "দারুণ চেষ্টা! একটি বর্ণে চাপ দিয়ে শিখি।" : "Great try! Tap a letter and let's learn together.");
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if (requestCode==AUDIO_PERMISSION && grantResults.length>0 && grantResults[0]==PackageManager.PERMISSION_GRANTED) startListening();
        else if (requestCode==AUDIO_PERMISSION) Toast.makeText(this,"Microphone permission is needed for voice practice.",Toast.LENGTH_LONG).show();
    }

    @Override protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
