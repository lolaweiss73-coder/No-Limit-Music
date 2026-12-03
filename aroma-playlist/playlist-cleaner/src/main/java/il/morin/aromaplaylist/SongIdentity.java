package il.morin.aromaplaylist;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Compare a song independently of Shazam's recording/version-specific IDs. */
final class SongIdentity {
    private static final long REPEAT_WINDOW_MS = 270_000L;
    /**
     * Do not use elapsed time alone to end duplicate protection for long remixes.
     * Require two distinct recognized intervening tracks, plus the short guard.
     * A replay immediately following the original may be intentionally omitted.
     */
    static boolean shouldSuppressRepeat(long now, long savedAt, int differentSongsAfter) {
        return differentSongsAfter < 2 || isWithinRepeatWindow(now, savedAt);
    }

    // Only remove editorial descriptions of recordings, not arbitrary title brackets.
    private static final Pattern VERSION_WORDS = Pattern.compile(
            "\\b(?:remaster(?:ed)?|remix|mix|live|radio|edit|acoustic|instrumental|demo|" +
            "extended|original|version|karaoke|mono|stereo|deluxe|anniversary|" +
            "sped\\s+up|slowed|session|recording|feat|ft|featuring)\\b");
    private static final Pattern BRACKET_SUFFIX = Pattern.compile(
            "\\s*[\\(\\[]([^\\)\\]]+)[\\)\\]]\\s*$");
    private static final Pattern DASH_VERSION_SUFFIX = Pattern.compile(
            "\\s*[-\\u2013\\u2014]\\s*[^-\\u2013\\u2014]*\\b(?:remaster(?:ed)?|remix|mix|live|" +
            "radio|edit|acoustic|instrumental|demo|version|karaoke|mono|stereo|" +
            "sped\\s+up|slowed|session)\\b[^-\\u2013\\u2014]*$");
    private static final Pattern FEAT_SUFFIX = Pattern.compile(
            "\\s+(?:feat\\.?|ft\\.?|featuring)\\s+.*$");
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern PUNCT = Pattern.compile("[^\\p{L}\\p{N}]+");

    private SongIdentity() {}

    static boolean isWithinRepeatWindow(long now, long savedAt) {
        return savedAt > 0 && now >= savedAt && now - savedAt < REPEAT_WINDOW_MS;
    }

    static boolean isSameRecording(String titleA, String artistA, String keyA,
                                   String titleB, String artistB, String keyB) {
        if (!blank(keyA) && keyA.equals(keyB)) return true;
        String normalizedA = normalizedTitle(titleA);
        String normalizedB = normalizedTitle(titleB);
        if (normalizedA.isEmpty() || normalizedB.isEmpty() || !normalizedA.equals(normalizedB))
            return false;
        String artist1 = normalizedArtist(artistA);
        String artist2 = normalizedArtist(artistB);
        return !artist1.isEmpty() && artist1.equals(artist2);
    }

    static String normalizedTitle(String title) {
        String value = normalizeUnicode(title);
        if (value.isEmpty()) return "";
        // Examples: Song (2011 Remaster), Song [Live at Wembley].
        while (true) {
            java.util.regex.Matcher m = BRACKET_SUFFIX.matcher(value);
            if (!m.find() || !VERSION_WORDS.matcher(m.group(1)).find()) break;
            value = value.substring(0, m.start()).trim();
        }
        // Examples: Song - 2011 Remastered, Song - Radio Edit.
        value = DASH_VERSION_SUFFIX.matcher(value).replaceFirst("").trim();
        value = FEAT_SUFFIX.matcher(value).replaceFirst("").trim();
        return PUNCT.matcher(value).replaceAll(" ").trim();
    }

    static String normalizedArtist(String artist) {
        String value = normalizeUnicode(artist);
        value = FEAT_SUFFIX.matcher(value).replaceFirst("");
        return PUNCT.matcher(value).replaceAll(" ").trim();
    }

    private static String normalizeUnicode(String input) {
        if (input == null) return "";
        String value = Normalizer.normalize(input, Normalizer.Form.NFKD)
                .toLowerCase(Locale.ROOT);
        value = MARKS.matcher(value).replaceAll("");
        return value.replace('\u2019', '\'').replace('\u2018', '\'').trim();
    }

    private static boolean blank(String s) { return s == null || s.trim().isEmpty(); }
}
