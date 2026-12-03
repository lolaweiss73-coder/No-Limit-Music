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
                "Old fixed window has expired");
        check(SongIdentity.shouldSuppressRepeat(now, now - 2_100_000L, 0),
                "35-minute remix should not be duplicated");
        check(SongIdentity.shouldSuppressRepeat(now, now - 2_100_000L, 1),
                "A/B/A false recognition should not duplicate A");
        check(SongIdentity.shouldSuppressRepeat(now, now - 120_000L, 2),
                "Short repeats should still be suppressed");
        check(!SongIdentity.shouldSuppressRepeat(now, now - 900_000L, 2),
                "Real repeat after two different tracks and elapsed guard should be allowed");
        check(!SongIdentity.shouldSuppressRepeat(now, now - 900_000L, 4),
                "Repeat after four different songs should be allowed");

        java.util.List<String[]> input = java.util.Arrays.asList(
                new String[]{"Heroes", "David Bowie", "a"},
                new String[]{"Other", "Artist", "b"},
                new String[]{"Heroes (Remix)", "David Bowie", "c"},
                new String[]{"Heroes", "The Wallflowers", "d"},
                new String[]{"Heroes", "David Bowie", "a"});
        PlaylistDeduplicator.Identity<String[]> identity = new PlaylistDeduplicator.Identity<String[]>() {
            public String title(String[] a) { return a[0]; }
            public String artist(String[] a) { return a[1]; }
            public String key(String[] a) { return a[2]; }
        };
        PlaylistDeduplicator.Result<String[]> cleanup = PlaylistDeduplicator.clean(input, identity);
        check(cleanup.kept.size() == 3 && cleanup.removed.size() == 2, "Cleanup must remove separated duplicates and preserve covers");
        check(cleanup.kept.get(0) == input.get(0) && cleanup.kept.get(1) == input.get(1)
                && cleanup.kept.get(2) == input.get(3), "Cleanup must retain original order and first occurrence");
        check(input.size() == 5, "Preview must not mutate source");
        check(PlaylistDeduplicator.cleanList(input, identity).size() == 3, "Public list-in/list-out API");
        check(PlaylistDeduplicator.clean(cleanup.kept, identity).removed.isEmpty(), "Cleanup must be idempotent");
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
        System.out.println("PASS: long-remix deduplication, A/B/A handling, confirmed replays and frequency meter");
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
