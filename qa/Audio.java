package org.example.localecheck;
import android.app.Activity;
import android.content.Context;
import android.media.*;
import android.os.Bundle;
import android.speech.tts.*;
import android.util.Log;
import java.util.*;
import java.util.concurrent.*;
import java.lang.reflect.*;

public class Audio extends Activity {
 static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
 public void onCreate(Bundle b){
  super.onCreate(b);
  new Thread(()->{
   try{runChecks();Log.i("VoiceCheck","PASS");}
   catch(Throwable e){Log.e("VoiceCheck","FAILED",e);}
   finally{runOnUiThread(this::finish);}
  }).start();
 }
 void runChecks() throws Exception {
  int rate=16000, channel=AudioFormat.CHANNEL_IN_MONO, format=AudioFormat.ENCODING_PCM_16BIT;
  int min=AudioRecord.getMinBufferSize(rate,channel,format);
  check(min>0,"minimum");
  AudioRecord recorder=new AudioRecord(MediaRecorder.AudioSource.MIC,rate,channel,format,Math.max(min*2,8192));
  try{
   for(int i=0;i<2;i++){
    recorder.startRecording();
    short[] samples=new short[1600];
    int count=recorder.read(samples,0,samples.length);
    recorder.stop();
    check(count==samples.length,"audio capture");
    Log.i("VoiceCheck","read "+count+" samples at "+rate);
   }
  }finally{recorder.release();}
  Context apk=createPackageContext("nie.translator.rtranslator",CONTEXT_INCLUDE_CODE|CONTEXT_IGNORE_SECURITY);
  ClassLoader loader=apk.getClassLoader();
  String prefix="nie.translator.rtranslator.tools.";
  Class<?> tts=loader.loadClass(prefix+"TTS"),loc=loader.loadClass(prefix+"CustomLocale"),init=loader.loadClass(prefix+"TTS$InitListener");
  CountDownLatch ready=new CountDownLatch(1);
  Object listener=Proxy.newProxyInstance(loader,new Class[]{init},(p,m,a)->{Log.i("VoiceCheck",m.getName());if(m.getName().equals("onInit"))ready.countDown();return null;});
  Object wrapper=tts.getConstructor(Context.class,init).newInstance(this,listener);
  try{
   check(ready.await(15,TimeUnit.SECONDS),"init");
   BlockingQueue<String> events=new LinkedBlockingQueue<>();
   tts.getMethod("setOnUtteranceProgressListener",UtteranceProgressListener.class).invoke(wrapper,new UtteranceProgressListener(){
    public void onStart(String s){Log.i("VoiceCheck","start "+s);}
    public void onDone(String s){events.add(s);}
    public void onError(String s){events.add("failure "+s);}
   });
   getSharedPreferences("offlineVoices",0).edit().putString("eng","british").putString("fas","missing").commit();
   for(String code:new String[]{"fas","eng","fas"}){
    Object locale=loc.getConstructor(Context.class,String.class).newInstance(this,code);
    tts.getMethod("setLanguage",loc,Context.class).invoke(wrapper,locale,this);
    Voice v=(Voice)tts.getMethod("getVoice").invoke(wrapper);
    Log.i("VoiceCheck","selected "+v.getName());
    check((code.equals("fas")?"local-ir":"british").equals(v.getName()),"selection");
    String text=code.equals("fas")?"سلام، حال شما چطور است؟":"Hello, how are you?";
    Object result=tts.getMethod("speak",CharSequence.class,int.class,Bundle.class,String.class).invoke(wrapper,text,0,null,code);
    check(Integer.valueOf(0).equals(result),"speak");
    check(code.equals(events.poll(15,TimeUnit.SECONDS)),"completion");
    Log.i("VoiceCheck","done "+code);
   }
  }finally{tts.getMethod("shutdown").invoke(wrapper);}
 }
}