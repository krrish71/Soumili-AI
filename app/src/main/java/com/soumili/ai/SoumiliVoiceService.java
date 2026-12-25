package com.soumili.ai;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.*;
import android.media.*;
import java.io.*;
import java.io.ByteArrayOutputStream;
import android.speech.tts.*;
import android.speech.SpeechRecognizer;
import android.speech.RecognizerIntent;
import android.speech.RecognitionListener;
import java.util.*;
import java.util.concurrent.*;

public final class SoumiliVoiceService extends Service {
    public static final String ACTION_START="com.soumili.ai.voice.START", ACTION_STOP="com.soumili.ai.voice.STOP";
    private static final String CHANNEL="soumili_voice";
    private final Handler h=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private AudioRecord recorder; private volatile boolean audioLoop=false; private Thread audioThread; private SpeechRecognizer speechRecognizer; private MediaPlayer mediaPlayer; private TextToSpeech tts; private AiAssistant ai; private PowerManager.WakeLock lock;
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
        tts=new TextToSpeech(this,r->{
            if(r!=TextToSpeech.SUCCESS||tts==null)return;
            int status=tts.setLanguage(Locale.forLanguageTag("bn-BD"));
            if(status==TextToSpeech.LANG_MISSING_DATA||status==TextToSpeech.LANG_NOT_SUPPORTED)
                status=tts.setLanguage(Locale.forLanguageTag("bn-IN"));
            ttsReady=status!=TextToSpeech.LANG_MISSING_DATA&&status!=TextToSpeech.LANG_NOT_SUPPORTED;
            // Prefer a Bengali (Bangladesh) female-sounding voice; fall back to Bengali (India).
            try{
                Set<Voice> voices=tts.getVoices();
                Voice best=null;int bestScore=Integer.MIN_VALUE;
                if(voices!=null)for(Voice voice:voices){
                    Locale locale=voice.getLocale();
                    if(locale==null||!"bn".equalsIgnoreCase(locale.getLanguage()))continue;
                    String name=voice.getName()==null?"":voice.getName().toLowerCase(Locale.ROOT);
                    int score=0;
                    if("BD".equalsIgnoreCase(locale.getCountry()))score+=100;
                    else if("IN".equalsIgnoreCase(locale.getCountry()))score+=70;
                    if(name.contains("female")||name.contains("woman")||name.contains("nabanita"))score+=40;
                    if(!voice.isNetworkConnectionRequired())score+=5;
                    if(score>bestScore){best=voice;bestScore=score;}
                }
                if(best!=null){tts.setVoice(best);ttsReady=true;}
            }catch(Exception ignored){}
            // A slightly slower rate and brighter pitch approximate a warm Bengali female voice.
            tts.setSpeechRate(0.88f);
            tts.setPitch(1.10f);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                @Override public void onStart(String id){}
                @Override public void onDone(String id){h.post(()->{speaking=false;if(running&&!busy&&!stopping)listen();});}
                @Override public void onError(String id){h.post(()->{speaking=false;if(running&&!busy&&!stopping)listen();});}
            });
        });
    }
    private void listen(){
        if(!running||speaking||busy||stopping||recorder!=null)return;
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            say("মাইক্রোফোনের অনুমতি প্রয়োজন।");return;
        }
        startGeminiCapture();
    }

    /** Capture one short utterance locally, then send it to Gemini 3.5 Transcribe. */
    private void startGeminiCapture(){
        final int sampleRate=16000;
        final int min=AudioRecord.getMinBufferSize(sampleRate,
            android.media.AudioFormat.CHANNEL_IN_MONO,
            android.media.AudioFormat.ENCODING_PCM_16BIT);
        if(min<=0){h.postDelayed(()->listen(),700);return;}
        final int bufferSize=Math.max(min,6400);
        try{
            final AudioRecord ar=new AudioRecord(
                android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,android.media.AudioFormat.CHANNEL_IN_MONO,
                android.media.AudioFormat.ENCODING_PCM_16BIT,bufferSize);
            if(ar.getState()!=AudioRecord.STATE_INITIALIZED){ar.release();h.postDelayed(()->listen(),700);return;}
            recorder=ar;audioLoop=true;
            audioThread=new Thread(()->{
                ByteArrayOutputStream captured=new ByteArrayOutputStream();
                byte[] frame=new byte[3200]; // 100 ms at 16 kHz, mono, 16-bit
                ArrayDeque<byte[]> preRoll=new ArrayDeque<>();
                boolean detected=false;int speechFrames=0;long lastVoice=0;long started=System.currentTimeMillis();
                try{
                    ar.startRecording();
                    while(audioLoop&&running&&!stopping){
                        int count=ar.read(frame,0,frame.length);
                        if(count<=0)continue;
                        byte[] chunk=Arrays.copyOf(frame,count);
                        long energy=0;int samples=count/2;
                        for(int i=0;i<samples;i++){
                            int lo=chunk[i*2]&0xff,hi=chunk[i*2+1];
                            short v=(short)((hi<<8)|lo);energy+=(long)v*v;
                        }
                        double rms=samples==0?0:Math.sqrt((double)energy/samples);
                        if(!detected){
                            preRoll.addLast(chunk);
                            while(preRoll.size()>3)preRoll.removeFirst();
                            if(rms>520){speechFrames++;}else speechFrames=0;
                            if(speechFrames>=2){
                                detected=true;lastVoice=System.currentTimeMillis();
                                for(byte[] p:preRoll)captured.write(p,0,p.length);
                                preRoll.clear();
                            }
                        }else{
                            captured.write(chunk,0,chunk.length);
                            if(rms>430)lastVoice=System.currentTimeMillis();
                            long now=System.currentTimeMillis();
                            if(now-lastVoice>950)break;
                        }
                        if(detected&&System.currentTimeMillis()-started>18000)break;
                        if(!detected&&System.currentTimeMillis()-started>4500)break;
                    }
                }catch(Exception ignored){
                }finally{
                    try{ar.stop();}catch(Exception ignored){}
                    try{ar.release();}catch(Exception ignored){}
                    if(recorder==ar)recorder=null;
                    audioLoop=false;
                }
                byte[] pcm=captured.toByteArray();
                final boolean speechCaptured=detected;
                h.post(()->{
                    if(!running||stopping)return;
                    if(speechCaptured&&pcm.length>5000)processRecordedAudio(toWav(pcm));
                    else h.postDelayed(()->listen(),250);
                });
            },"Soumili-Gemini-STT");
            audioThread.start();
        }catch(Exception e){
            recorder=null;audioLoop=false;h.postDelayed(()->listen(),800);
        }
    }

    private byte[] toWav(byte[] pcm){
        int dataLength=pcm.length;
        byte[] wav=new byte[44+dataLength];
        wav[0]='R';wav[1]='I';wav[2]='F';wav[3]='F';
        putInt(wav,4,36+dataLength);
        wav[8]='W';wav[9]='A';wav[10]='V';wav[11]='E';
        wav[12]='f';wav[13]='m';wav[14]='t';wav[15]=' ';
        putInt(wav,16,16);putShort(wav,20,(short)1);putShort(wav,22,(short)1);
        putInt(wav,24,16000);putInt(wav,28,32000);putShort(wav,32,(short)2);
        putShort(wav,34,(short)16);wav[36]='d';wav[37]='a';wav[38]='t';wav[39]='a';
        putInt(wav,40,dataLength);System.arraycopy(pcm,0,wav,44,dataLength);return wav;
    }
    private void putInt(byte[] b,int o,int v){b[o]=(byte)v;b[o+1]=(byte)(v>>8);b[o+2]=(byte)(v>>16);b[o+3]=(byte)(v>>24);}
    private void putShort(byte[] b,int o,short v){b[o]=(byte)v;b[o+1]=(byte)(v>>8);}

    private void processRecordedAudio(byte[] wav){
        busy=true;
        worker.execute(()->{
            String transcript=null;String failure=null;
            try{transcript=ai.transcribeAudio(wav);}catch(Exception e){failure=e.getMessage();}
            String spoken=transcript;String error=failure;
            h.post(()->{
                busy=false;
                if(!running)return;
                if(spoken!=null&&!spoken.trim().isEmpty())command(spoken.trim());
                else { if(error!=null&&!error.isEmpty())say("কথা শনাক্ত করা যায়নি। আবার বলো।"); else listen(); }
            });
        });
    }

    private void releaseRecorder(){
        AudioRecord r=recorder;recorder=null;audioLoop=false;
        if(r!=null){try{r.stop();}catch(Exception ignored){}try{r.release();}catch(Exception ignored){}}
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
    private void say(String text){
        if(!running)return;
        speaking=true;
        if(speechRecognizer!=null){try{speechRecognizer.cancel();}catch(Exception ignored){}}
        if(recorder!=null)releaseRecorder();
        if(ttsReady&&tts!=null){
            int result=tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"soumili_reply");
            if(result==TextToSpeech.ERROR){
                speaking=false;
                if(running)h.postDelayed(()->listen(),500);
            }
        }else{
            speaking=false;
            if(running)h.postDelayed(()->listen(),700);
        }
    }
    private void playGeminiAudio(File file){
        if(!running){speaking=false;return;}
        try{
            if(mediaPlayer!=null){mediaPlayer.release();mediaPlayer=null;}
            mediaPlayer=new MediaPlayer();
            mediaPlayer.setDataSource(file.getAbsolutePath());
            mediaPlayer.setOnCompletionListener(mp->{mp.release();if(mediaPlayer==mp)mediaPlayer=null;speaking=false;if(running&&!busy&&!stopping)listen();});
            mediaPlayer.setOnErrorListener((mp,what,extra)->{mp.release();if(mediaPlayer==mp)mediaPlayer=null;speaking=false;if(running&&!busy)listen();return true;});
            mediaPlayer.setOnPreparedListener(MediaPlayer::start);
            mediaPlayer.prepareAsync();
        }catch(Exception e){
            if(mediaPlayer!=null){mediaPlayer.release();mediaPlayer=null;}
            speaking=false;
            if(running)h.postDelayed(()->listen(),500);
        }
    }
    private void sayStop(String text){stopping=true;releaseRecorder();if(ttsReady&&tts!=null){speaking=true;tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"soumili_stop");h.postDelayed(()->stopVoice(),2600);}else stopVoice();}
    private void stopVoice(){
        running=false;h.removeCallbacksAndMessages(null);
        releaseRecorder();
        if(speechRecognizer!=null){try{speechRecognizer.cancel();speechRecognizer.destroy();}catch(Exception ignored){}speechRecognizer=null;}
        if(mediaPlayer!=null){try{mediaPlayer.stop();}catch(Exception ignored){}mediaPlayer.release();mediaPlayer=null;}
        if(tts!=null)try{tts.stop();}catch(Exception ignored){}
        if(lock!=null&&lock.isHeld())try{lock.release();}catch(Exception ignored){}lock=null;
        stopForeground(true);stopSelf();
    }
    @Override public void onDestroy(){running=false;h.removeCallbacksAndMessages(null);releaseRecorder();if(speechRecognizer!=null){try{speechRecognizer.cancel();speechRecognizer.destroy();}catch(Exception ignored){}speechRecognizer=null;}if(mediaPlayer!=null){try{mediaPlayer.stop();}catch(Exception ignored){}mediaPlayer.release();mediaPlayer=null;}if(lock!=null&&lock.isHeld())try{lock.release();}catch(Exception ignored){}if(tts!=null){tts.stop();tts.shutdown();}worker.shutdownNow();super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
