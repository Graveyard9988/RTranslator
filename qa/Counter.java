package org.example.localecheck;
public final class Counter extends nie.translator.rtranslator.voice_translation.neural_networks.voice.Recorder.Callback {
    public volatile int delivered;
    @Override public void onVoice(float[] audio, int size) { delivered++; }
}
