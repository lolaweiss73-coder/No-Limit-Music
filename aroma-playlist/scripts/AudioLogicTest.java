package il.morin.aromaplaylist;

/** Standalone JVM assertions, run before building a release APK. */
public final class AudioLogicTest {
    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    public static void main(String[] args) {
        check(SongIdentity.isSameRecording(
                "Heroes (2017 Remaster)", "David Bowie", "id-a",
                "Heroes - Radio Edit", "David Bowie", "id-b"),
                "Two Shazam versions of a track must be deduplicated");
        check(SongIdentity.isSameRecording(
                "השיר שלי (Live)", "זמר ישראלי", "id-c",
                "השיר שלי", "זמר ישראלי", "id-d"),
                "Hebrew title with version suffix must match");
        check(SongIdentity.isSameRecording(
                "Take On Me", "a-ha", "id-e",
                "Take On Me (Acoustic Version)", "a-ha", "id-f"),
                "Acoustic version is same song for a single playback");
        check(!SongIdentity.isSameRecording(
                "Heroes", "David Bowie", "id-x",
                "Heroes", "The Wallflowers", "id-y"),
                "Different performers must remain distinct");
        check(!SongIdentity.isSameRecording(
                "Yellow", "Coldplay", "id-1",
                "Viva La Vida", "Coldplay", "id-2"),
                "Different songs must remain distinct");
        long now = 1_000_000L;
        check(SongIdentity.isWithinRepeatWindow(now, now - 200_000L),
                "Recently recognized item should deduplicate");
        check(!SongIdentity.isWithinRepeatWindow(now, now - 400_000L),
                "A song replayed much later should be saved again");

        byte[] silence = new byte[4096];
        float[] silent = AudioSpectrum.analyze(silence, silence.length);
        check(silent.length == AudioSpectrum.BARS, "Expected 18 frequency bars");
        for (float f : silent) check(f == 0f, "Silence must not animate the meter");

        float[] low = AudioSpectrum.analyze(sine(430), 4096);
        float[] high = AudioSpectrum.analyze(sine(5100), 4096);
        check(avg(low, 0, 9) > avg(low, 13, 18),
                "Low-frequency audio should excite lower spectrum bands");
        check(avg(high, 13, 18) > avg(high, 0, 9),
                "High-frequency audio should excite higher spectrum bands");
        System.out.println("PASS: version deduplication and live frequency-meter logic");
    }

    private static byte[] sine(double frequency) {
        byte[] samples = new byte[4096];
        for (int i = 0; i < 2048; i++) {
            int sample = (int) (12000d * Math.sin(2d * Math.PI * i * frequency / 16000d));
            samples[i * 2] = (byte) sample;
            samples[i * 2 + 1] = (byte) (sample >>> 8);
        }
        return samples;
    }

    private static double avg(float[] samples, int from, int to) {
        double sum = 0d;
        for (int i = from; i < to; i++) sum += samples[i];
        return sum / (to - from);
    }
}
