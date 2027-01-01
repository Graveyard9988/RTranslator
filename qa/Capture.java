package org.example.localecheck;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.media.AudioRecord;
import android.util.Log;
import java.lang.reflect.*;
import java.util.concurrent.*;

final class Capture {
    static final String APP = "nie.translator.rtranslator.";
    static final String VOICE = APP + "voice_translation.";

    static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
    static Method method(Class<?> type, String name) throws Exception {
        Method m = type.getDeclaredMethod(name);
        m.setAccessible(true);
        return m;
    }
    static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
    static Object vad(ClassLoader loader, Context apk) throws Exception {
        String root = "com.konovalov.vad.silero.";
        Object builder = loader.loadClass(root + "Vad").getMethod("builder").invoke(null);
        Class<?> type = builder.getClass();
        type.getMethod("setContext", Context.class).invoke(builder, apk);
        String[][] options = {{"SampleRate","SAMPLE_RATE_16K"},{"FrameSize","FRAME_SIZE_512"},{"Mode","NORMAL"}};
        for (String[] option : options) {
            Class<?> config = loader.loadClass(root + "config." + option[0]);
            type.getMethod("set" + option[0], config).invoke(builder, config.getField(option[1]).get(null));
        }
        type.getMethod("setSilenceDurationMs", int.class).invoke(builder, 300);
        type.getMethod("setSpeechDurationMs", int.class).invoke(builder, 50);
        return type.getMethod("build").invoke(builder);
    }

    static void run(Activity host, Context apk) throws Exception {
        ClassLoader loader = apk.getClassLoader();
        Class<?> service = loader.loadClass(VOICE + "_walkie_talkie_mode._walkie_talkie.WalkieTalkieService");
        Class<?> base = service.getSuperclass();
        Class<?> rec = loader.loadClass(VOICE + "neural_networks.voice.Recorder");
        // Resolve our counter against the actual installed Recorder.Callback, never the build stub.
        ClassLoader tests = new dalvik.system.PathClassLoader(host.getPackageCodePath(), loader);
        Class<?> callback = tests.loadClass("org.example.localecheck.Counter");
        check(callback.getSuperclass() == loader.loadClass(rec.getName()+"$Callback"), "wrong callback");
        Object counter = callback.getConstructor().newInstance();
        FutureTask<Object[]> create = new FutureTask<>(() -> {
            Object global = Instrumentation.newApplication(loader.loadClass(APP+"Global"), host.getApplicationContext());
            Object owner = service.getConstructor().newInstance();
            Object recorder = rec.getConstructors()[0].newInstance(global,false,counter,null,vad(loader,apk));
            field(base,"mVoiceRecorder").set(owner, recorder);
            return new Object[]{owner,recorder};
        });
        host.runOnUiThread(create);
        Object[] objects = create.get(25, TimeUnit.SECONDS);
        Object owner = objects[0], recorder = objects[1];
        try {
            AudioRecord mic = (AudioRecord)field(rec,"mAudioRecord").get(recorder);
            rec.getMethod("setManualMode",boolean.class).invoke(recorder,true);
            rec.getMethod("startRecording").invoke(recorder);
            for (int j=0; j<80 && !(boolean)rec.getMethod("isRecording").invoke(recorder); j++)
                Thread.sleep(25);
            check(mic.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING,"mic did not start");
            check((boolean)rec.getMethod("isRecording").invoke(recorder),"missing utterance");
            rec.getMethod("stopRecording").invoke(recorder);
            for (int j=0; j<80 && field(rec,"mThread").get(recorder)!=null; j++) Thread.sleep(25);
            int delivered = callback.getField("delivered").getInt(counter);
            Log.i("VoiceCheck","Baseline manual stop delivered callbacks="+delivered);
            check(delivered==1,"baseline should submit unfinished speech");
        } finally {
            rec.getMethod("destroy").invoke(recorder);
        }
    }
}
