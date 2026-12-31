package org.example.localecheck;
import android.media.AudioFormat;
import android.speech.tts.*;
import android.util.Log;
import java.util.*;
import java.io.*;
public class Engine extends TextToSpeechService {
 public static Voice voice(String name,String tag,int quality,boolean network,boolean missing){
  return new Voice(name,Locale.forLanguageTag(tag),quality,100,network,missing?Collections.singleton(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED):Collections.emptySet());
 }
 public List<Voice> onGetVoices(){
  return Arrays.asList(voice("local-ir","fa-IR",300,false,false),voice("online","fa-IR",500,true,false),voice("missing","fa-IR",500,false,true),voice("other","fa-AF",400,false,false),voice("american","en-US",300,false,false),voice("british","en-GB",300,false,false));
 }
 protected int onIsLanguageAvailable(String lang,String country,String variant){
  return ("eng".equals(lang)||"fas".equals(lang))?TextToSpeech.LANG_COUNTRY_AVAILABLE:TextToSpeech.LANG_NOT_SUPPORTED;
 }
 public int onIsValidVoiceName(String name){
  for(Voice v:onGetVoices()) if(v.getName().equals(name))return 0;
  return -1;
 }
 public int onLoadVoice(String name){return onIsValidVoiceName(name);}
 public String onGetDefaultVoiceNameFor(String lang,String country,String variant){return "fas".equals(lang)?"online":"american";}
 protected int onLoadLanguage(String l,String c,String v){return onIsLanguageAvailable(l,c,v);}
 protected String[] onGetLanguage(){return new String[]{"eng","USA",""};}
 protected void onStop(){}
 protected void onSynthesizeText(SynthesisRequest r,SynthesisCallback cb){
  String name=r.getVoiceName();
  boolean fa=r.getCharSequenceText().toString().contains("سلام");
  Log.i("VoiceCheck","engine voice="+name+" fa="+fa);
  if(!(fa?"local-ir":"british").equals(name)){cb.error();return;}
  try(InputStream in=getAssets().open(fa?"fa.wav":"en.wav")){
   if(in.skip(44)!=44)throw new IOException();
   cb.start(22050,AudioFormat.ENCODING_PCM_16BIT,1);
   byte[] buf=new byte[cb.getMaxBufferSize()];
   int n,total=0;
   while((n=in.read(buf))>0){if(cb.audioAvailable(buf,0,n)!=0)return;total+=n;}
   Log.i("VoiceCheck","PCM bytes "+total);
   if(total<1000)cb.error();else cb.done();
  }catch(Exception e){Log.e("VoiceCheck","fixture",e);cb.error();}
 }
}