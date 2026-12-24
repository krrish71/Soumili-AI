package com.soumili.ai;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import java.util.*;
import java.util.concurrent.*;

public final class SoumiliVoiceService extends Service {
    public static final String ACTION_START="com.soumili.ai.voice.START", ACTION_STOP="com.soumili.ai.voice.STOP";
    private static final String CHANNEL="soumili_voice";
    private final Handler h=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private SpeechRecognizer sr; private TextToSpeech tts; private AiAssistant ai; private PowerManager.WakeLock lock;
    private boolean running=false, speaking=false, busy=false, ttsReady=false, sleeping=false, stopping=false;

    @Override public void onCreate(){super.onCreate(); ai=new AiAssistant(getApplicationContext()); createChannel(); initTts();}
    @Override public int onStartCommand(Intent in,int flags,int id){
        if(in!=null && ACTION_STOP.equals(in.getAction())){stopVoice();return START_NOT_STICKY;}
        if(!running) try {
            Notification n=notification();
            if(Build.VERSION.SDK_INT>=29) startForeground(7102,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(7102,n);
            running=true;
            PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
            if(pm!=null){lock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"SoumiliAI:Voice");lock.acquire();}
            listen();
        }catch(Exception e){stopSelf();}
        return START_NOT_STICKY;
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
    private void initTts(){
        tts=new TextToSpeech(this,r->{if(r==TextToSpeech.SUCCESS&&tts!=null){
            int v=tts.setLanguage(new Locale("bn","BD"));if(v==TextToSpeech.LANG_MISSING_DATA||v==TextToSpeech.LANG_NOT_SUPPORTED)v=tts.setLanguage(new Locale("bn","IN"));
            ttsReady=v!=TextToSpeech.LANG_MISSING_DATA&&v!=TextToSpeech.LANG_NOT_SUPPORTED;tts.setSpeechRate(.9f);tts.setPitch(1.08f);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                @Override public void onStart(String id){}
                @Override public void onDone(String id){h.post(()->{speaking=false;if(running&&!busy&&!stopping)listen();});}
                @Override public void onError(String id){h.post(()->{speaking=false;if(running&&!busy)listen();});}
            });
        }});
    }
    private void listen(){
        if(!running||speaking||busy)return;
        if(!SpeechRecognizer.isRecognitionAvailable(this)){say("এই ফোনে Speech Recognition পাওয়া যাচ্ছে না।");return;}
        try{
            if(sr==null){sr=SpeechRecognizer.createSpeechRecognizer(this);sr.setRecognitionListener(new RecognitionListener(){
                @Override public void onReadyForSpeech(Bundle b){}
                @Override public void onBeginningOfSpeech(){}
                @Override public void onRmsChanged(float v){}
                @Override public void onBufferReceived(byte[] b){}
                @Override public void onEndOfSpeech(){}
                @Override public void onError(int e){if(running&&!speaking&&!busy)h.postDelayed(()->listen(),e==SpeechRecognizer.ERROR_RECOGNIZER_BUSY?900:500);}
                @Override public void onResults(Bundle b){ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(a!=null&&!a.isEmpty())command(a.get(0));else h.postDelayed(()->listen(),350);}
                @Override public void onPartialResults(Bundle b){}
                @Override public void onEvent(int e,Bundle b){}
            });}
            Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"bn-BD");i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"bn-BD");i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,3);sr.startListening(i);
        }catch(Exception e){h.postDelayed(()->listen(),900);}
    }
    private void command(String raw){
        String n=raw==null?"":raw.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}\\s]+"," ").trim();
        if(n.isEmpty()){h.postDelayed(()->listen(),300);return;}
        if(has(n,"bye soumili","বাই সৌমিলি","বিদায় সৌমিলি","বিদায় সৌমিলি","সৌমিলি বন্ধ কর","পুরোপুরি বন্ধ")){sayStop("ঠিক আছে। সৌমিলি সম্পূর্ণ বন্ধ হচ্ছে।");return;}
        if(has(n,"bye","বাই","ঘুমাও","শোনা বন্ধ কর")){sleeping=true;say("ঠিক আছে। আবার সৌমিলি বলে ডাকলে শুনব।");return;}
        if(sleeping){
            if(has(n,"সৌমিলি","সৌমিলী","সুমিলি","soumili","soumi")){sleeping=false;say("হ্যাঁ, বলো। আমি শুনছি।");}
            else h.postDelayed(()->listen(),300);
            return;
        }
        if(n.equals("সৌমিলি")||n.equals("সৌমিলী")||n.equals("soumili")||n.equals("soumi")){say("হ্যাঁ, বলো। আমি শুনছি।");return;}
        if(n.startsWith("সৌমিলি "))n=raw.substring(Math.min(raw.length(),"সৌমিলি".length())).trim().toLowerCase(Locale.ROOT);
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
        busy=true;worker.execute(()->{String ans;try{ans=ai.ask(raw);}catch(Exception e){ans="দুঃখিত, এই মুহূর্তে উত্তর দিতে পারছি না। AI সেটিংস পরীক্ষা করো。";}String out=ans;h.post(()->{busy=false;say(out);});});
    }
    private boolean has(String s,String... terms){for(String t:terms)if(s.contains(t.toLowerCase(Locale.ROOT)))return true;return false;}
    private void launch(String pkg,String name){try{Intent i=getPackageManager().getLaunchIntentForPackage(pkg);if(i==null){say(name+" ফোনে ইনস্টল করা নেই।");return;}i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);say(name+" খুলছি।");}catch(Exception e){say(name+" খোলা যায়নি।");}}
    private void say(String text){if(!running)return;speaking=true;if(ttsReady&&tts!=null)tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"soumili_reply");else{speaking=false;h.postDelayed(()->listen(),700);}}
    private void sayStop(String text){stopping=true;if(ttsReady&&tts!=null){speaking=true;tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"soumili_stop");h.postDelayed(()->stopVoice(),2600);}else stopVoice();}
    private void stopVoice(){
        running=false;h.removeCallbacksAndMessages(null);
        if(sr!=null){try{sr.cancel();sr.destroy();}catch(Exception ignored){}sr=null;}
        if(tts!=null)try{tts.stop();}catch(Exception ignored){}
        if(lock!=null&&lock.isHeld())try{lock.release();}catch(Exception ignored){}lock=null;
        stopForeground(true);stopSelf();
    }
    @Override public void onDestroy(){running=false;h.removeCallbacksAndMessages(null);if(sr!=null){try{sr.cancel();sr.destroy();}catch(Exception ignored){}}if(lock!=null&&lock.isHeld())try{lock.release();}catch(Exception ignored){}if(tts!=null){tts.stop();tts.shutdown();}worker.shutdownNow();super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
