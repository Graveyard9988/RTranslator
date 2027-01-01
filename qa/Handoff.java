package org.example.localecheck;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

/** Calls the installed debug APK's public confirmation flow. No network permissions. */
public class Handoff extends Activity {
    private Resources resources;
    private Resources.Theme theme;
    private String scenario;
    private int pauses;
    private boolean departed;

    @Override public Resources getResources() {
        return resources == null ? super.getResources() : resources;
    }

    @Override public Resources.Theme getTheme() {
        return theme == null ? super.getTheme() : theme;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            scenario = getIntent().getStringExtra("scenario");
            Context apk = createPackageContext("nie.translator.rtranslator",
                    CONTEXT_INCLUDE_CODE | CONTEXT_IGNORE_SECURITY);
            resources = apk.getResources();
            theme = resources.newTheme();
            theme.applyStyle(android.R.style.Theme_Material_Light, true);
            TextView label = new TextView(this);
            label.setText("Probe " + scenario);
            setContentView(label);
            Class<?> bridge = apk.getClassLoader().loadClass(
                    "nie.translator.rtranslator.voice_translation.online.GoogleTranslateHandoff");
            Runnable pause = () -> Log.i("Handoff", "pause " + (++pauses));
            bridge.getMethod("confirm", Activity.class, Runnable.class).invoke(null, this, pause);
            Log.i("Handoff", "confirm " + scenario);
        } catch (Exception failure) {
            Log.e("Handoff", "FAILED", failure);
            finish();
        }
    }

    @Override public void startActivity(Intent intent) {
        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            if (!"https://play.google.com/store/apps/details?id=com.google.android.apps.translate"
                    .equals(intent.getDataString())) throw new AssertionError("Unexpected store target");
            Log.i("Handoff", "listing");
            throw new android.content.ActivityNotFoundException();
        }
        if (!"com.google.android.apps.translate".equals(intent.getPackage())
                || intent.getExtras() != null || intent.getData() != null || intent.getClipData() != null)
            throw new AssertionError("Unexpected handoff");
        Log.i("Handoff", "attempt");
        if ("blocked".equals(scenario)) throw new SecurityException();
        if ("success".equals(scenario)) {
            super.startActivity(new Intent(this, Receiver.class));
        } else {
            // Let the Android resolver report the missing package on a clean AOSP image.
            super.startActivity(intent);
        }
    }

    @Override protected void onPause() {
        departed = true;
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (departed) Log.i("Handoff", "returned " + pauses);
    }

    public static class Receiver extends Activity {
        @Override public void onCreate(Bundle state) {
            super.onCreate(state);
            TextView label = new TextView(this);
            label.setText("Local stand-in");
            setContentView(label);
        }
    }
}
