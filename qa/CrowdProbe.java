import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/** Offline QA probe for mono 16 kHz float PCM. */
public final class CrowdProbe {
    private static final int FRAME = 320;

    private static double quantile(double[] sorted, double p) {
        double index = (sorted.length - 1) * p;
        int left = (int) index;
        return sorted[left] + (index - left) * (sorted[(int) Math.ceil(index)] - sorted[left]);
    }

    static void expand(float[] samples) {
        if (samples.length == 0) return;
        int count = 1 + (samples.length - 1) / FRAME;
        double[] rms = new double[count];
        for (int i = 0; i < samples.length; i++) rms[i / FRAME] += samples[i] * samples[i];
        for (int i = 0; i < count; i++) rms[i] = Math.sqrt(rms[i] / FRAME);
        double[] gains = rms.clone();
        Arrays.sort(gains);
        double low = quantile(gains, 0.25);
        double high = quantile(gains, 0.9);
        if (low < 0.001 || high < 1.6 * low) return;
        for (int i = 0; i < count; i++) {
            double peak = 0;
            for (int j = Math.max(0, i - 3); j <= Math.min(count - 1, i + 2); j++) {
                peak = Math.max(peak, rms[j]);
            }
            gains[i] = 0.45 + 0.55 * Math.max(0, Math.min(1, (peak - low) / (high - low)));
        }
        for (int i = 0; i < samples.length; i++) {
            int offset = Math.max(0, i - FRAME / 2);
            int k = offset / FRAME;
            double next = gains[Math.min(count - 1, k + 1)];
            samples[i] *= gains[k] + (next - gains[k]) * (offset % FRAME) / FRAME;
        }
    }

    public static void main(String[] args) throws Exception {
        byte[] bytes = System.in.readAllBytes();
        if (bytes.length % Float.BYTES != 0) throw new IllegalArgumentException("Partial sample");
        var buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
        float[] samples = new float[buffer.capacity()];
        buffer.get(samples);
        expand(samples);
        buffer.rewind();
        buffer.put(samples);
        System.out.write(bytes);
        System.out.flush();
    }
}
