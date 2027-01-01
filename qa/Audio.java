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

 static class Fake extends javax.net.ssl.HttpsURLConnection {
    java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
    boolean released;
    Fake() throws Exception { super(new java.net.URL("https://example.invalid/v1/chat/completions")); }
    public void disconnect(){released=true;}
    public boolean usingProxy(){return false;}
    public void connect(){}
    public String getCipherSuite(){return "";}
    public java.security.cert.Certificate[] getLocalCertificates(){return null;}
    public java.security.cert.Certificate[] getServerCertificates(){return null;}
    public java.io.OutputStream getOutputStream(){return body;}
    public int getResponseCode(){return 200;}
    public java.io.InputStream getInputStream(){
      String json="{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"سلام\"}}]}";
      return new java.io.ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
 }
 void runChecks() throws Exception {
   Context apk=createPackageContext("nie.translator.rtranslator",CONTEXT_INCLUDE_CODE|CONTEXT_IGNORE_SECURITY);
   Capture.run(this,apk);
   ClassLoader loader=apk.getClassLoader();
   String root="nie.translator.rtranslator.voice_translation.online.";
   Class<?> api=loader.loadClass(root+"ChatTranslation");
   Constructor<?> ctor=api.getDeclaredConstructor(String.class,String.class,String.class);
   ctor.setAccessible(true);
   Object client=ctor.newInstance("https://example.invalid/v1/chat/completions","fixture","test-key");
   Method request=api.getDeclaredMethod("request",String.class,String.class,String.class);
   Method send=api.getDeclaredMethod("send",javax.net.ssl.HttpsURLConnection.class,String.class);
   request.setAccessible(true);send.setAccessible(true);
   Class<?> route=loader.loadClass(root+"OnlineTranslation");
   Field session=route.getDeclaredField("session");
   session.setAccessible(true);
   Object walkie=route.getField("WALKIE").get(null),conversation=route.getField("CONVERSATION").get(null);
   check(session.get(walkie)==null && session.get(conversation)==null,"offline by default");
   session.set(walkie,client);
   check(session.get(conversation)==null,"independent options");
   session.set(walkie,null);
   Class<?> bridge=loader.loadClass(root+"GoogleTranslateHandoff");
   Method launcher=bridge.getDeclaredMethod("launcher");
   launcher.setAccessible(true);
   android.content.Intent intent=(android.content.Intent)launcher.invoke(null);
   check("com.google.android.apps.translate".equals(intent.getPackage()),"package");
   check(android.content.Intent.ACTION_MAIN.equals(intent.getAction())
           && intent.hasCategory(android.content.Intent.CATEGORY_LAUNCHER),"launcher");
   check(intent.getExtras()==null && intent.getData()==null && intent.getClipData()==null,"no conversation payload");
   Log.i("VoiceCheck","External launcher checked with no payload");
   String[] locales="fa-IR en-US en-GB en-AU en-CA en-NZ en-GB-x-scotland en-IE zh-TW zh-CN zh-HK ja-JP ko-KR tr-TR hy-AM ka-GE tk-TM ps-AF ur-PK hi-IN bn-BD az-AZ el-GR uk-UA be-BY tg-TJ uz-UZ pt-BR pt-PT es-ES es-AR es-CL it-IT fr-FR fr-CH de-CH it-CH nl-NL sv-SE de-AT rw-RW id-ID ms-MY my-MM th-TH ne-NP ar-OM ar-IQ ar-EG ar-AE ar-SA ar-QA ar-BH ar-SY ar-LB".split(" ");
   int count=0;
   for(String tag:locales){
     android.content.res.Configuration config=new android.content.res.Configuration(apk.getResources().getConfiguration());
     config.setLocale(Locale.forLanguageTag(tag));
     android.content.res.Resources res=apk.createConfigurationContext(config).getResources();
     check(!res.getString(res.getIdentifier("google_translate_hint","string","nie.translator.rtranslator")).isEmpty(),"hint");
     for(String name:new String[]{"translation","model","key","notice","invalid","fallback"}){
       int id=res.getIdentifier("remote_"+name,"string","nie.translator.rtranslator");
       check(id!=0 && !res.getString(id).isEmpty(),tag+" "+name);
     }
     for(String pivot:new String[]{"fa-IR","en-US"})for(String[] pair:new String[][]{{tag,pivot},{pivot,tag}}){
        if(pair[0].equals(pair[1]))continue;
        String body=(String)request.invoke(client,"سلام 東京",pair[0],pair[1]);
        check(!body.contains("test-key") && body.contains("from "+pair[0]+" to "+pair[1]),"language pair");
        Fake fake=new Fake();
        check("سلام".equals(send.invoke(client,fake,body)) && fake.released && !fake.getInstanceFollowRedirects(),"response");
        count++;
     }
   }
   Class<?> req=loader.loadClass(root+"OnlineTranslation$Request");
   Constructor<?> make=req.getDeclaredConstructor(route,api,String.class,String.class,String.class,
           Runnable.class,java.util.function.Consumer.class);
   make.setAccessible(true);
   Field pending=route.getDeclaredField("pending");
   pending.setAccessible(true);
   Method finish=req.getDeclaredMethod("finish",String.class);
   finish.setAccessible(true);
   Method leave=route.getMethod("leaveForExternalApp",loader.loadClass("androidx.fragment.app.Fragment"));
   java.util.concurrent.atomic.AtomicInteger local=new java.util.concurrent.atomic.AtomicInteger();
   java.util.concurrent.atomic.AtomicInteger remote=new java.util.concurrent.atomic.AtomicInteger();
   Runnable fallback=()->local.incrementAndGet();
   java.util.function.Consumer<String> success=v->remote.incrementAndGet();
   FutureTask<Void> verify=new FutureTask<>(()->{
     java.util.ArrayDeque<Object> q=(java.util.ArrayDeque<Object>)pending.get(walkie);
     for(boolean handoff:new boolean[]{false,true}){
       Object test=ctor.newInstance("https://example.invalid/v1/chat/completions","fixture","test-key");
       session.set(walkie,test);
       Object first=make.newInstance(walkie,test,"one","fa","en",fallback,success);
       Object second=make.newInstance(walkie,test,"two","en","fa",fallback,success);
       q.add(first);
       q.add(second);
       if(handoff)leave.invoke(walkie,new Object[]{null});
       else ((Runnable)first).run();
       ((Runnable)second).run();
       finish.invoke(first,"late");
       check(q.isEmpty() && session.get(walkie)==null,"released session");
       check(local.get()==2 && remote.get()==0,"single fallback or explicit cancellation");
     }
     return null;
   });
   runOnUiThread(verify);
   verify.get(10,TimeUnit.SECONDS);
   Log.i("VoiceCheck","Timeout callback, handoff and late response checked");
   Log.i("VoiceCheck","tags="+locales.length+" directed requests="+count);
 }
}
