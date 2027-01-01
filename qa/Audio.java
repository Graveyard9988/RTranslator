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
   String[] locales="fa-IR en-US en-GB en-AU en-CA en-NZ en-GB-x-scotland en-IE zh-TW zh-CN zh-HK ja-JP ko-KR tr-TR hy-AM ka-GE tk-TM ps-AF ur-PK hi-IN bn-BD az-AZ el-GR uk-UA be-BY tg-TJ uz-UZ pt-BR pt-PT es-ES es-AR es-CL it-IT fr-FR fr-CH de-CH it-CH nl-NL sv-SE de-AT rw-RW id-ID ms-MY my-MM th-TH ne-NP ar-OM ar-IQ ar-EG ar-AE ar-SA ar-QA ar-BH ar-SY ar-LB".split(" ");
   int count=0;
   for(String tag:locales){
     android.content.res.Configuration config=new android.content.res.Configuration(apk.getResources().getConfiguration());
     config.setLocale(Locale.forLanguageTag(tag));
     android.content.res.Resources res=apk.createConfigurationContext(config).getResources();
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
   Log.i("VoiceCheck","tags="+locales.length+" directed requests="+count);
 }
}
