package com.soumili.ai;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.media.AudioManager;
import android.os.*;
import android.util.Log;
import android.speech.tts.*;
import android.speech.SpeechRecognizer;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;
import java.util.*;
import java.util.concurrent.*;

public final class SoumiliVoiceService extends Service {
    public static final String ACTION_START="com.soumili.ai.voice.START", ACTION_STOP="com.soumili.ai.voice.STOP", ACTION_SILENCE="com.soumili.ai.voice.SILENCE";
    private static final String CHANNEL="soumili_voice";
    private final Handler h=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private SpeechRecognizer speechRecognizer; private Intent recognitionIntent; private TextToSpeech tts; private AiAssistant ai; private PowerManager.WakeLock lock;
    private boolean running=false, speaking=false, busy=false, ttsReady=false, activated=false, stopping=false, suppressNextReply=false;
    private static final String MITHI_ENGINE_PACKAGE="com.nekospeak.tts";
    private static final String MITHI_AHANA_VOICE="mithi:bn:ahana";
    private boolean usingMithiEngine=false, mithiEngineRejected=false;
    private String pendingSpeech=null;
    private AudioManager audioManager;
    private int originalRingerMode=AudioManager.RINGER_MODE_NORMAL;
    private boolean ringerModeCaptured=false;
    private final Runnable restoreRingerMode=()->{restoreOriginalRingerMode();};

    @Override public void onCreate(){super.onCreate(); audioManager=(AudioManager)getSystemService(AUDIO_SERVICE); ai=new AiAssistant(getApplicationContext()); createChannel(); initTts();}
    @Override public int onStartCommand(Intent in,int flags,int id){
        if(in!=null && ACTION_STOP.equals(in.getAction())){stopVoice();return START_NOT_STICKY;}
        if(in!=null && ACTION_SILENCE.equals(in.getAction())){
            pendingSpeech=null;
            suppressNextReply=busy;
            if(tts!=null)try{tts.stop();}catch(Exception ignored){}
            speaking=false;
            if(running){h.removeCallbacks(restartRecognition);h.post(restartRecognition);}
            return START_NOT_STICKY;
        }
        if(!running) try {
            captureOriginalRingerMode();
            Notification n=notification();
            if(Build.VERSION.SDK_INT>=29) startForeground(7102,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(7102,n);
            running=true;
            PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
            if(pm!=null){lock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"SoumiliAI:Voice");lock.acquire();}
            // Wait for TextToSpeech initialization before starting recognition.
            // This avoids the microphone and TTS trying to start at the same time.
            if(ttsReady) say("সৌমিলি চালু হয়েছে। আমাকে ডাকলে শুনব।");
            else if(tts==null) listen();
            h.removeCallbacks(restoreRingerMode);
            h.postDelayed(restoreRingerMode,700);
        }catch(Exception e){stopSelf();}
        return START_NOT_STICKY;
    }
    private void captureOriginalRingerMode(){
        if(audioManager==null)return;
        try{originalRingerMode=audioManager.getRingerMode();ringerModeCaptured=true;}catch(Exception ignored){}
    }
    private void restoreOriginalRingerMode(){
        if(!ringerModeCaptured||audioManager==null)return;
        try{if(audioManager.getRingerMode()!=originalRingerMode)audioManager.setRingerMode(originalRingerMode);}catch(Exception ignored){}
    }
    private void createChannel(){
        if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"Soumili voice listening",NotificationManager.IMPORTANCE_LOW);c.setDescription("সৌমিলি অন্য অ্যাপেও ভয়েস কমান্ড শুনবে");getSystemService(NotificationManager.class).createNotificationChannel(c);}
    }
    private Notification notification(){
        Intent stop=new Intent(this,SoumiliVoiceService.class);stop.setAction(ACTION_STOP);
        PendingIntent p=PendingIntent.getService(this,7103,stop,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent open=new Intent(this,MainActivity.class);
        PendingIntent op=PendingIntent.getActivity(this,7104,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("সৌমিলি শুনছে").setContentText("অন্য অ্যাপ ব্যবহার করলেও ভয়েস কমান্ড শুনবে").setContentIntent(op).setOngoing(true).addAction(android.R.drawable.ic_media_pause,"শোনা বন্ধ",p).build();
    }
    private boolean shouldUseMithiEngine(){
        if(mithiEngineRejected)return false;
        try{getPackageManager().getPackageInfo(MITHI_ENGINE_PACKAGE,0);return true;}catch(Exception ignored){return false;}
    }
    private void initTts(){
        usingMithiEngine=shouldUseMithiEngine();
        TextToSpeech.OnInitListener listener=r->{
            if(r!=TextToSpeech.SUCCESS||tts==null){
                // TTS may be missing or fail to initialize on some Android builds.
                // Voice recognition must still start instead of leaving the service idle.
                ttsReady=false;
                h.post(()->{if(running&&!stopping){speaking=false;listen();}});
                return;
            }
            if(usingMithiEngine){
                Voice selected=null;
                try{
                    Set<Voice> available=tts.getVoices();
                    if(available!=null)for(Voice voice:available)
                        if(MITHI_AHANA_VOICE.equalsIgnoreCase(voice.getName())){selected=voice;break;}
                }catch(Exception ignored){}
                if(selected!=null)try{tts.setVoice(selected);ttsReady=true;}catch(Exception ignored){ttsReady=false;}
                if(!ttsReady){
                    try{tts.shutdown();}catch(Exception ignored){}
                    tts=null;usingMithiEngine=false;mithiEngineRejected=true;initTts();return;
                }
            }
            Locale india=Locale.forLanguageTag("bn-IN");
            Locale bangladesh=Locale.forLanguageTag("bn-BD");
            int status=TextToSpeech.SUCCESS;
            boolean selectedIndia=true;
            if(!usingMithiEngine){
                status=tts.setLanguage(india);
                selectedIndia=status!=TextToSpeech.LANG_MISSING_DATA
                        &&status!=TextToSpeech.LANG_NOT_SUPPORTED;
                if(!selectedIndia)status=tts.setLanguage(bangladesh);
                ttsReady=status!=TextToSpeech.LANG_MISSING_DATA
                        &&status!=TextToSpeech.LANG_NOT_SUPPORTED;
            }
            try{
                Set<Voice> voices=tts.getVoices();
                Voice best=null;
                int bestScore=Integer.MIN_VALUE;
                String wantedCountry=selectedIndia?"IN":"BD";
                if(!usingMithiEngine&&voices!=null)for(Voice voice:voices){
                    Locale locale=voice.getLocale();
                    if(locale==null||!"bn".equalsIgnoreCase(locale.getLanguage())
                            ||!wantedCountry.equalsIgnoreCase(locale.getCountry()))continue;
                    String name=voice.getName()==null?"":voice.getName().toLowerCase(Locale.ROOT);
                    int score=0;
                    // Prefer an explicitly female voice when the engine exposes that metadata.
                    if(name.contains("female")||name.contains("woman")||name.contains("fem")
                            ||name.contains("aisha")||name.contains("heera")
                            ||name.contains("priya"))score+=100;
                    // Prefer a network voice when internet is available; prefer a local voice offline.
                    // If the preferred type is unavailable, the highest-scoring Bengali voice remains the fallback.
                    boolean preferNetwork=isNetworkAvailable();
                    if(voice.isNetworkConnectionRequired()==preferNetwork)score+=20;
                    if(voice.getQuality()==Voice.QUALITY_VERY_HIGH)score+=5;
                    if(score>bestScore){best=voice;bestScore=score;}
                }
                if(best!=null){tts.setVoice(best);ttsReady=true;}
                else if(!selectedIndia){
                    // Keep the Bangladesh locale as the explicit fallback.
                    int bd=tts.setLanguage(bangladesh);
                    ttsReady=bd!=TextToSpeech.LANG_MISSING_DATA&&bd!=TextToSpeech.LANG_NOT_SUPPORTED;
                }
            }catch(Exception ignored){}
            // Fast speech output with a slightly higher pitch.
            tts.setSpeechRate(1.12f);
            tts.setPitch(1.10f);

            // Register callbacks BEFORE speaking. Otherwise the first welcome
            // utterance can finish before onDone is observed, leaving speaking=true
            // forever and preventing the microphone listener from restarting.
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                @Override public void onStart(String id){}
                @Override public void onDone(String id){h.post(()->{speaking=false;if(running&&!busy&&!stopping)listen();});}
                @Override public void onError(String id){h.post(()->{speaking=false;if(running&&!busy&&!stopping)listen();});}
            });

            if(running){
                if(ttsReady){
                    String queued=pendingSpeech;
                    pendingSpeech=null;
                    say(queued!=null?queued:"সৌমিলি চালু হয়েছে। আমাকে ডাকলে শুনব।");
                }else{
                    // TTS is unavailable on this device; keep voice recognition usable.
                    speaking=false;
                    listen();
                }
            }
        };
        try{
            tts=usingMithiEngine
                    ?new TextToSpeech(this,listener,MITHI_ENGINE_PACKAGE)
                    :new TextToSpeech(this,listener);
        }catch(Exception e){
            if(usingMithiEngine){usingMithiEngine=false;mithiEngineRejected=true;initTts();}
            else{ttsReady=false;tts=null;}
        }
    }
    private void listen(){
        if(!running||speaking||busy||stopping)return;
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            say("মাইক্রোফোনের অনুমতি প্রয়োজন।");return;
        }
        if(!SpeechRecognizer.isRecognitionAvailable(this)){
            h.postDelayed(()->listen(),2000);return;
        }
        try{
            if(speechRecognizer==null){
                speechRecognizer=SpeechRecognizer.createSpeechRecognizer(getApplicationContext());
                speechRecognizer.setRecognitionListener(new RecognitionListener(){
                    @Override public void onReadyForSpeech(Bundle params){}
                    @Override public void onBeginningOfSpeech(){}
                    @Override public void onRmsChanged(float rms){}
                    @Override public void onBufferReceived(byte[] buffer){}
                    @Override public void onEndOfSpeech(){}
                    @Override public void onError(int error){
                        if(!running||stopping||speaking||busy)return;
                        h.removeCallbacks(restartRecognition);
                        // Give the recognizer a little recovery time; do not rapidly reopen the mic on ambient-noise errors.
                        h.postDelayed(restartRecognition, error==SpeechRecognizer.ERROR_RECOGNIZER_BUSY?1200:700);
                    }
                    @Override public void onResults(Bundle results){
                        if(!running||stopping)return;
                        ArrayList<String> matches=results==null?null:results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        String spoken=(matches==null||matches.isEmpty())?"":matches.get(0);
                        if(!spoken.trim().isEmpty())command(spoken.trim());
                        else h.postDelayed(restartRecognition,500);
                    }
                    @Override public void onPartialResults(Bundle partialResults){}
                    @Override public void onEvent(int eventType,Bundle params){}
                });
            }
            if(recognitionIntent==null){
                recognitionIntent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                recognitionIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                recognitionIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"bn-BD");
                recognitionIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"bn-BD");
                // Do not force offline recognition: many Android Bengali recognizers
                // only provide Bengali speech recognition through their online service.
                recognitionIntent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,false);
                recognitionIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,false);
                recognitionIntent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,3);
                recognitionIntent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE,getPackageName());
            }
            speechRecognizer.startListening(recognitionIntent);
            h.removeCallbacks(restoreRingerMode);
            h.postDelayed(restoreRingerMode,500);
        }catch(Exception e){
            h.postDelayed(restartRecognition,900);
        }
    }
    private final Runnable restartRecognition=()->{
        if(running&&!speaking&&!busy&&!stopping)listen();
    };

    private void command(String raw){
        String n=raw==null?"":raw.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}\\s]+"," ").trim();
        if(n.isEmpty()){h.postDelayed(restartRecognition,500);return;}

        // While idle, accept ONLY a wake word as the first recognized word.
        // This prevents ordinary background speech that merely contains a similar
        // syllable from activating the assistant or triggering any command.
        if(!activated){
            String first=n.split("\\s+",2)[0];
            if(isWakeWord(first)){
                activated=true;
                String remainder=raw==null?"":raw.trim().replaceFirst(
                    "(?iu)^(?:সৌমিলি|সৌমিলী|সুমিলি|সৌমিল|সৃজা|সিজা|শিজা|শ্রীজা|সেজা|soumili|soumi|soomili|srija|shrija|seja|sija)(?:\\s+|[,।.!?]+\\s*|$)",""
                ).trim();
                if(remainder.isEmpty())say("হ্যাঁ, বলো। আমি শুনছি।");
                else command(remainder);
            }else{
                // Stay silent on all non-wake speech and avoid rapid recognizer restarts.
                h.postDelayed(restartRecognition,700);
            }
            return;
        }

        if(has(n,"bye soumili","বাই সৌমিলি","বিদায় সৌমিলি","বিদায় সৌমিলি","সৌমিলি বন্ধ কর","পুরোপুরি বন্ধ")){sayStop("ঠিক আছে। সৌমিলি সম্পূর্ণ বন্ধ হচ্ছে।");return;}
        if(has(n,"bye","বাই","ঘুমাও","শোনা বন্ধ কর")){
            activated=false;say("ঠিক আছে। আবার সৌমিলি বলে ডাকলে শুনব।");return;
        }
        if(has(n,"বিকাশ","নগদ","রকেট","ব্যাংক","bank","bkash","nagad","rocket","otp","ওটিপি","পিন","পাসওয়ার্ড","পাসওয়ার্ড","password")){say("নিরাপত্তার জন্য আর্থিক অ্যাপ, লেনদেন, OTP, PIN বা পাসওয়ার্ডে আমি কাজ করি না।");return;}
        if(has(n,"বন্ধ কর","বন্ধ করো","close app","close this app","বের হও","বেরিয়ে যাও","বেরিয়ে যাও")){
            Intent i=new Intent(SoumiliAccessibilityService.ACTION_GO_HOME);i.setPackage(getPackageName());sendBroadcast(i);say("অ্যাপ থেকে বের হচ্ছি।");return;
        }
        boolean open=has(n,"খোলো","খুলে দাও","চালু কর","ওপেন","open","দেখাও");
        if(open&&has(n,"ইউটিউব","youtube")){launch("com.google.android.youtube","YouTube");return;}
        if(open&&has(n,"হোয়াটসঅ্যাপ","হোয়াটসঅ্যাপ","হোয়াটসএপ","whatsapp")){launch("com.whatsapp","WhatsApp");return;}
        if(open&&has(n,"মেসেঞ্জার","messenger")){launch("com.facebook.orca","Messenger");return;}
        if(open&&has(n,"ফেসবুক","facebook")){launch("com.facebook.katana","Facebook");return;}
        if(open&&has(n,"ফোন","ডায়ালার","ডায়ালার","dialer")){try{startActivity(new Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));say("ফোন খুলছি।");}catch(Exception e){say("ফোনের ডায়ালার খোলা যায়নি।");}return;}
        if(open&&has(n,"কন্টাক্ট","contact")){try{Intent i=new Intent(Intent.ACTION_PICK,Uri.parse("content://contacts/people")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);say("কন্টাক্ট খুলছি।");}catch(Exception e){say("কন্টাক্ট খোলা যায়নি।");}return;}
        busy=true;worker.execute(()->{String ans;try{ans=ai.ask(raw);}catch(Exception e){Log.e("SoumiliAI","Online AI request failed",e);String diagnostic=errorForSpeech(e);getSharedPreferences("soumili_diagnostics",MODE_PRIVATE).edit().putString("last_error",diagnostic).putLong("last_error_time",System.currentTimeMillis()).apply();ans="অনলাইন AI সংযোগে সমস্যা হয়েছে: "+diagnostic;}String out=ans;h.post(()->{busy=false;if(suppressNextReply){suppressNextReply=false;listen();}else say(out);});});
    }
    /** Returns a short native/model error for speech without logging or exposing the user prompt. */
    private String errorForSpeech(Throwable error){
        Throwable current=error;
        for(int depth=0;current!=null&&depth<4;depth++,current=current.getCause()){
            String message=current.getMessage();
            if(message!=null&&!message.trim().isEmpty()){
                message=message.replaceAll("(?i)(/data/user/0/[^\\s:]+|/storage/emulated/0/[^\\s:]+)","[ফোনের ফাইল]");
                if(message.length()>160)message=message.substring(0,160);
                return current.getClass().getSimpleName()+": "+message;
            }
        }
        return error.getClass().getSimpleName()+" (বিস্তারিত পাওয়া যায়নি)";
    }
    private boolean isNetworkAvailable(){
        try{
            ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
            if(cm==null)return false;
            Network active=cm.getActiveNetwork();
            if(active==null)return false;
            NetworkCapabilities caps=cm.getNetworkCapabilities(active);
            return caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    &&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        }catch(Exception ignored){return false;}
    }
    private boolean isWakeWord(String first){
        return "সৌমিলি".equals(first)||"সৌমিলী".equals(first)
            ||"সুমিলি".equals(first)||"সৌমিল".equals(first)
            ||"সৃজা".equals(first)||"সিজা".equals(first)||"শিজা".equals(first)
            ||"শ্রীজা".equals(first)||"সেজা".equals(first)
            ||"soumili".equals(first)||"soumi".equals(first)||"soomili".equals(first)
            ||"srija".equals(first)||"shrija".equals(first)||"seja".equals(first)||"sija".equals(first);
    }
    private boolean has(String s,String... terms){for(String t:terms)if(s.contains(t.toLowerCase(Locale.ROOT)))return true;return false;}
    private void launch(String pkg,String name){try{Intent i=getPackageManager().getLaunchIntentForPackage(pkg);if(i==null){say(name+" ফোনে ইনস্টল করা নেই।");return;}i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);say(name+" খুলছি।");}catch(Exception e){say(name+" খোলা যায়নি।");}}
    private void say(String text){
        if(!running)return;
        boolean desiredMithi=shouldUseMithiEngine();
        if(desiredMithi!=usingMithiEngine){
            pendingSpeech=text;
            speaking=true;
            if(tts!=null){try{tts.stop();tts.shutdown();}catch(Exception ignored){}}
            tts=null;ttsReady=false;
            initTts();
            return;
        }
        if(speechRecognizer!=null){try{speechRecognizer.cancel();}catch(Exception ignored){}}
        if(!ttsReady||tts==null){
            pendingSpeech=text;
            speaking=true;
            return;
        }
        speaking=true;
        int result=tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"soumili_reply");
        if(result==TextToSpeech.ERROR){
            speaking=false;
            pendingSpeech=text;
            h.postDelayed(()->{
                if(running&&ttsReady&&tts!=null&&pendingSpeech!=null){
                    String queued=pendingSpeech;pendingSpeech=null;say(queued);
                }else if(running)listen();
            },700);
        }
    }
    private void sayStop(String text){stopping=true;if(speechRecognizer!=null){try{speechRecognizer.cancel();}catch(Exception ignored){}}if(ttsReady&&tts!=null){speaking=true;tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"soumili_stop");h.postDelayed(()->stopVoice(),1800);}else stopVoice();}
    private void stopVoice(){
        running=false;h.removeCallbacksAndMessages(null);
        if(speechRecognizer!=null){try{speechRecognizer.cancel();speechRecognizer.destroy();}catch(Exception ignored){}speechRecognizer=null;}
        if(tts!=null)try{tts.stop();}catch(Exception ignored){}
        if(lock!=null&&lock.isHeld())try{lock.release();}catch(Exception ignored){}lock=null;
        stopForeground(true);stopSelf();
    }
    @Override public void onDestroy(){running=false;h.removeCallbacksAndMessages(null);if(speechRecognizer!=null){try{speechRecognizer.cancel();speechRecognizer.destroy();}catch(Exception ignored){}speechRecognizer=null;}if(lock!=null&&lock.isHeld())try{lock.release();}catch(Exception ignored){}if(tts!=null){tts.stop();tts.shutdown();}worker.shutdownNow();super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
