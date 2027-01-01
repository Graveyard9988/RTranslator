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
 float[] fixture(String language) throws Exception {
  byte[] wav;
  try(java.io.InputStream stream=getAssets().open(language+".wav")){wav=stream.readAllBytes();}
  java.nio.ShortBuffer pcm=java.nio.ByteBuffer.wrap(wav,44,wav.length-44).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer();
  float[] samples=new float[pcm.limit()*16000/22050];
  for(int i=0;i<samples.length;i++) samples[i]=pcm.get((int)(i*22050L/16000))/32768f;
  double rms=Math.sqrt(dot(samples,samples)/samples.length);
  for(int i=0;i<samples.length;i++) samples[i]*=0.065/rms;
  return samples;
 }
 static double dot(float[] a,float[] b){
  double sum=0;for(int i=0;i<a.length;i++)sum+=(double)a[i]*b[i];return sum;
 }
 static double score(float[] ref,float[] signal){
  double corr=dot(ref,signal),target=corr*corr/dot(ref,ref);
  return 10*Math.log10(target/(dot(signal,signal)-target));
 }
 void runChecks() throws Exception {
  Log.i("VoiceCheck","Android NoiseSuppressor available="+android.media.audiofx.NoiseSuppressor.isAvailable());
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
  Class<?> filter=loader.loadClass("nie.translator.rtranslator.voice_translation.neural_networks.voice.SpeechDenoiser");
  Method clean=filter.getDeclaredMethod("clean",float[].class);
  clean.setAccessible(true);
  for(String language:new String[]{"fa","en"}) {
   byte[] wav;
   try(java.io.InputStream stream=getAssets().open(language+".wav")){wav=stream.readAllBytes();}
   java.nio.ShortBuffer pcm=java.nio.ByteBuffer.wrap(wav,44,wav.length-44).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer();
   float[] reference=new float[pcm.limit()*16000/22050];
   float[] noisy=new float[reference.length];
   Random random=new Random(87);
   double inputError=0,outputError=0;
   for(int i=0;i<reference.length;i++){
    reference[i]=pcm.get((int)(i*22050L/16000))/32768f;
    double noise=.025*random.nextGaussian();
    noisy[i]=reference[i]+(float)noise;
    inputError+=noise*noise;
   }
   long time=System.nanoTime();
   clean.invoke(null,(Object)noisy);
   long elapsed=(System.nanoTime()-time)/1000000;
   for(int i=0;i<reference.length;i++){
    double error=noisy[i]-reference[i];
    outputError+=error*error;
   }
   Log.i("VoiceCheck",language+" clip "+reference.length+" samples, processing ms="+elapsed+" gain dB="+10*Math.log10(inputError/outputError));
   check(outputError<inputError,"filter");
  }
  for(String language:new String[]{"fa","en"}) {
   float[] reference=fixture(language);
   float[] babble=new float[reference.length];
   Random random=new Random(87);
   for(String speaker:new String[]{"fr","de","it","es","tr","nl","sv","pt"}){
    float[] other=fixture(speaker);
    int offset=random.nextInt(other.length);
    for(int i=0;i<babble.length;i++) babble[i]+=other[(offset+i)%other.length];
   }
   for(int db:new int[]{0,5,10}){
    float[] noisy=reference.clone();
    double scale=Math.sqrt(dot(reference,reference)/dot(babble,babble))*Math.pow(10,-db/20.0);
    for(int i=0;i<reference.length;i++) noisy[i]+=babble[i]*scale;
    double initial=score(reference,noisy);
    long time=System.nanoTime();
    clean.invoke(null,(Object)noisy);
    long elapsed=(System.nanoTime()-time)/1000000;
    double delta=score(reference,noisy)-initial;
    Log.i("VoiceCheck",language+" babble "+db+" dB, processing ms="+elapsed+" SI-SDR gain dB="+delta);
    check(delta>0,"babble");
   }
  }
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