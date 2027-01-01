package org.example.localecheck;
public final class Counter extends nie.translator.rtranslator.voice_translation.neural_networks.voice.Recorder.Callback {
    public volatile int delivered;
    public volatile boolean valid = true;
    @Override public void onVoice(float[] audio, int size) {
        valid &= size>0 && size==audio.length;
        for(float sample:audio) valid &= Float.isFinite(sample);
        delivered++;
    }
}
