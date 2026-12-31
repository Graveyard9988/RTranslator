package org.example.localecheck;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Bundle;
import android.util.Log;
import java.util.Locale;
public class Probe extends Activity {
 public void onCreate(Bundle b) {
  super.onCreate(b);
  String pkg="nie.translator.rtranslator";
  try {
   Context app=createPackageContext(pkg,0);
   int failures=0;
   for(String tag:"ar ar-AE ar-BH ar-EG ar-IQ ar-LB ar-OM ar-QA ar-SA ar-SY az be bn bn-BD de de-AT de-CH de-DE el en en-AU en-CA en-GB en-GB-scotland en-IE en-IN en-NZ en-US es es-AR es-CL es-ES fa fa-IR fr fr-CH fr-FR hi hy id it it-CH ja ka ko ms my ne nl ps pt pt-BR pt-PT ru rw sv tg th tk tr uk ur uz zh zh-CN zh-HK zh-TW".split(" ")) {
    Locale locale=Locale.forLanguageTag(tag);
    Configuration cfg=new Configuration(app.getResources().getConfiguration());
    cfg.setLocale(locale);
    Resources r=app.createConfigurationContext(cfg).getResources();
    StringBuilder line=new StringBuilder(tag);
    for(String name:"title_activity_settings preference_title_models_manager voice_data_title regional_voice table_enter table_exit check_translation check_result models_installed".split(" ")) {
     int id=r.getIdentifier(name,"string",pkg);
     String value=name.equals("check_result")?r.getString(id,"SOURCE","TARGET"):r.getString(id);
     if(value.trim().isEmpty() || (name.equals("check_result") && (!value.contains("SOURCE") || !value.contains("TARGET")))) failures++;
     if(name.equals("title_activity_settings") && (tag.startsWith("fa") && !value.equals("تنظیمات") || !tag.startsWith("en") && value.equals("Settings"))) failures++;
     if(name.equals("table_enter") && !value.contains("⇅")) failures++;
     line.append(" | ").append(value.replace('\n',' '));
    }
    boolean rtl=tag.matches("(fa|ar|ps|ur)(-.*)?");
    if((r.getConfiguration().getLayoutDirection()==1)!=rtl) {failures++;line.append(" BAD_DIRECTION");}
    Log.i("LocaleProbe",line.toString());
   }
   Log.i("LocaleProbe","FINISHED failures="+failures);
  } catch(Exception e) {Log.e("LocaleProbe","FAILED",e);}
  finish();
 }
}