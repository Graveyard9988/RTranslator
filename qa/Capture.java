package org.example.localecheck;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.media.AudioRecord;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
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

    private static void send(Activity host, android.os.Handler.Callback handler,
                             Class<?> service, String command) throws Exception {
        Class<?> type = (command.equals("START_MIC") || command.equals("STOP_MIC")) ? service.getSuperclass() : service;
        int code = field(type,command).getInt(null);
        FutureTask<Void> task = new FutureTask<>(() -> {
            android.os.Message msg = android.os.Message.obtain();
            msg.getData().putInt("command", code);
            if (command.equals("STOP_MIC")) msg.getData().putBoolean("permanent",true);
            handler.handleMessage(msg);
            msg.recycle();
            return null;
        });
        host.runOnUiThread(task);
        task.get(5, TimeUnit.SECONDS);
    }

    private static void waitStopped(Class<?> rec, Object recorder, AudioRecord mic) throws Exception {
        for (int j=0; j<80 && field(rec,"mThread").get(recorder)!=null; j++) Thread.sleep(25);
        check(field(rec,"mThread").get(recorder)==null,"thread still running");
        check(mic.getRecordingState()==AudioRecord.RECORDSTATE_STOPPED,"mic restarted");
    }

    static void run(Activity host, Context apk) throws Exception {
        exercise(host, apk, false, false);
        exercise(host, apk, true, false);
        exercise(host, apk, true, true);
    }

    // Use an emulator input only as a device identity. No physical SCO transport is involved.
    private static void routeChange(Activity host, Class<?> rec, Object recorder,
                                    AudioDeviceCallback listener, boolean released) throws Exception {
        FutureTask<Void> event = new FutureTask<>(() -> {
            AudioManager audio = host.getSystemService(AudioManager.class);
            AudioDeviceInfo[] inputs = audio.getDevices(AudioManager.GET_DEVICES_INPUTS);
            check(inputs.length > 0, "missing emulator input");
            Field route = field(rec, "connectedBleHeadset");
            if (!released) {
                route.set(recorder, inputs[0]);
                listener.onAudioDevicesRemoved(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS));
                check(route.get(recorder) == inputs[0], "unrelated removal cleared route");
            }
            listener.onAudioDevicesRemoved(inputs);
            listener.onAudioDevicesRemoved(inputs);
            listener.onAudioDevicesAdded(inputs);
            check(!(boolean)rec.getMethod("isOnHeadsetSco").invoke(recorder), "phantom headset");
            return null;
        });
        host.runOnUiThread(event);
        event.get(5, TimeUnit.SECONDS);
    }

    private static void exercise(Activity host, Context apk, boolean monitor, boolean conversation) throws Exception {
        ClassLoader loader = apk.getClassLoader();
        Class<?> service = loader.loadClass(VOICE + (conversation ? "_conversation_mode._conversation.ConversationService" : "_walkie_talkie_mode._walkie_talkie.WalkieTalkieService"));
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
            Method attach = android.content.ContextWrapper.class.getDeclaredMethod("attachBaseContext",Context.class);
            attach.setAccessible(true);
            attach.invoke(owner,host.getApplicationContext());
            Object handler;
            if (conversation) {
                Method execute = base.getDeclaredMethod("executeCommand",int.class,android.os.Bundle.class);
                execute.setAccessible(true);
                handler = (android.os.Handler.Callback) msg -> {
                    try {
                        return (boolean)execute.invoke(owner,msg.getData().getInt("command"),msg.getData());
                    } catch (ReflectiveOperationException error) {
                        throw new AssertionError(error);
                    }
                };
            } else {
            Constructor<?> constructor = loader.loadClass(service.getName()+"$1").getDeclaredConstructor(service);
            constructor.setAccessible(true);
            handler = constructor.newInstance(owner);
            }
            Object recorder = rec.getConstructors()[0].newInstance(global,monitor,counter,null,vad(loader,apk));
            field(base,"mVoiceRecorder").set(owner, recorder);
            return new Object[]{owner,recorder,handler};
        });
        host.runOnUiThread(create);
        Object[] objects = create.get(25, TimeUnit.SECONDS);
        Object owner = objects[0], recorder = objects[1];
        AudioDeviceCallback listener = (AudioDeviceCallback)field(rec,"audioDeviceCallback").get(recorder);
        try {
            check((listener != null) == monitor, "unexpected route monitoring");
            AudioRecord mic = (AudioRecord)field(rec,"mAudioRecord").get(recorder);
            android.os.Handler.Callback handler = (android.os.Handler.Callback)objects[2];
            if (conversation) {
                for (int turn=0; turn<2; turn++) {
                    send(host,handler,service,"START_MIC");
                    routeChange(host,rec,recorder,listener,false);
                    Thread.sleep(200);
                    check(mic.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING,"conversation start");
                    send(host,handler,service,"STOP_MIC");
                    waitStopped(rec,recorder,mic);
                    routeChange(host,rec,recorder,listener,false);
                    service.getMethod("startVoiceRecorder").invoke(owner);
                    waitStopped(rec,recorder,mic);
                    check(field(base,"isMicMute").getBoolean(owner),"conversation mute lost");
                }
                Log.i("VoiceCheck","Conversation mute survived input changes and automatic restart; explicit restart OK");
                return;
            }
            String[] modes = {"FIRST_LANGUAGE","SECOND_LANGUAGE","AUTO_LANGUAGE"};
            String[] flags = {"manualRecognizingFirstLanguage","manualRecognizingSecondLanguage","manualRecognizingAutoLanguage"};
            Field deliveries = callback.getField("delivered");
            for (int n=-1; n<modes.length; n++) {
                boolean manual = n>=0;
                if (n==0) send(host,handler,service,"START_MANUAL_RECOGNITION");
                String start = manual ? "START_RECOGNIZING_"+modes[n] : "START_MIC";
                int before = deliveries.getInt(counter);
                for (int turn=0; turn<2; turn++) {
                    if (turn==1) {
                        // Any stale PCM leaking from the previous session will be non-finite.
                        java.util.Arrays.fill((float[])field(rec,"mBuffer").get(recorder),Float.NaN);
                    }
                    send(host,handler,service,start);
                    for (int j=0; j<80 && manual && !(boolean)rec.getMethod("isRecording").invoke(recorder); j++)
                        Thread.sleep(25);
                    if (monitor) routeChange(host,rec,recorder,listener,false);
                    Thread.sleep(200);
                    check(mic.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING,"start failed "+start);
                    check(!field(service,"externalPause").getBoolean(owner),"still paused");
                    check(!field(base,"isMicMute").getBoolean(owner),"still muted");
                    if (manual) {
                        check((boolean)rec.getMethod("isRecording").invoke(recorder),"missing utterance");
                        check(field(base,flags[n]).getBoolean(owner),"wrong manual mode");
                    }
                    if (turn==1 && manual) {
                        send(host,handler,service,"STOP_RECOGNIZING_"+modes[n]);
                        waitStopped(rec,recorder,mic);
                        check(deliveries.getInt(counter)==before+1,"expected one fresh recording");
                        check(callback.getField("valid").getBoolean(counter),"stale or empty samples");
                        send(host,handler,service,"PAUSE_FOR_EXTERNAL_APP");
                    } else {
                        send(host,handler,service,"PAUSE_FOR_EXTERNAL_APP");
                        send(host,handler,service,"PAUSE_FOR_EXTERNAL_APP");
                        service.getMethod("startVoiceRecorder").invoke(owner);
                        waitStopped(rec,recorder,mic);
                        check(deliveries.getInt(counter)==before,"delivered unfinished audio");
                    }
                    if (monitor) {
                        routeChange(host,rec,recorder,listener,false);
                        waitStopped(rec,recorder,mic);
                        check(field(service,"externalPause").getBoolean(owner),"lost external pause");
                    }
                    check(field(base,"isMicMute").getBoolean(owner),"not muted");
                    for(String f : flags) check(!field(base,f).getBoolean(owner),"stale mode");
                }
                Log.i("VoiceCheck","One-command restart checked: "+start+" monitor="+monitor+" fresh="+(deliveries.getInt(counter)-before));
            }
        } finally {
            rec.getMethod("destroy").invoke(recorder);
        }
        if (monitor) {
            routeChange(host,rec,recorder,listener,true);
            check(field(rec,"mThread").get(recorder)==null,"late restart after destroy");
            Log.i("VoiceCheck","Route callbacks checked through release");
        }
    }
}
