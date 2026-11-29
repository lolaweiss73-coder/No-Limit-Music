package il.morin.aromaplaylist;

/**
 * Lightweight, genuinely frequency-sensitive level display from the same
 * microphone PCM which is sent to the fingerprint generator.
 * This is only a visual meter. It never uploads or saves additional audio.
 */
final class AudioSpectrum {
    static final int BARS = 18;
    private static final int RATE = 16000;
    private static final int FRAME = 2048;
    private static final double[] CENTERS = {
            80, 110, 155, 210, 290, 385, 510, 670, 880,
            1160, 1510, 1960, 2520, 3260, 4170, 5300, 6500, 7550
    };
    private static final double[] COEFF = new double[BARS];
    private static final double[] WINDOW = new double[FRAME];

    static {
        for (int i = 0; i < BARS; i++) {
            COEFF[i] = 2d * Math.cos(2d * Math.PI * CENTERS[i] / RATE);
        }
        for (int i = 0; i < FRAME; i++) {
            WINDOW[i] = 0.5d - 0.5d * Math.cos(2d * Math.PI * i / (FRAME - 1d));
        }
    }

    private AudioSpectrum() {}

    static float[] analyze(byte[] pcm, int bytes) {
        float[] result = new float[BARS];
        int count = Math.min(FRAME, Math.min(bytes, pcm.length) / 2);
        if (count < 512) return result;

        int offset = Math.min(bytes, pcm.length) - count * 2;
        offset &= ~1;
        double[] samples = new double[count];
        double sumSquares = 0;
        for (int j = 0; j < count; j++) {
            int k = offset + j * 2;
            int sample = (short) ((pcm[k] & 0xff) | (pcm[k + 1] << 8));
            sumSquares += (double) sample * sample;
            // Fixed Hann window, correctly scaled also for shorter buffers.
            samples[j] = sample * WINDOW[(j * (FRAME - 1)) / Math.max(1, count - 1)];
        }
        double rms = Math.sqrt(sumSquares / count);
        if (rms < 100) return result;

        double[] magnitude = new double[BARS];
        double strongest = 1d;
        for (int i = 0; i < BARS; i++) {
            double coeff = COEFF[i], q1 = 0d, q2 = 0d;
            for (int j = 0; j < count; j++) {
                double q0 = samples[j] + coeff * q1 - q2;
                q2 = q1;
                q1 = q0;
            }
            double power = q1 * q1 + q2 * q2 - coeff * q1 * q2;
            magnitude[i] = Math.sqrt(Math.max(0d, power)) / Math.max(1d, count / 2d);
            strongest = Math.max(strongest, magnitude[i]);
        }
        // The overall height is determined by volume; the shape by actual
        // frequency content. Silence stays silent.
        double volume = Math.min(1d, Math.sqrt(rms / 5500d));
        for (int i = 0; i < BARS; i++) {
            double shape = Math.sqrt(magnitude[i] / strongest);
            result[i] = (float) Math.min(1d, volume * (0.12d + 0.88d * shape));
        }
        return result;
    }
}
