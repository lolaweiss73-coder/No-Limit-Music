package il.morin.aromaplaylist;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class PlaylistStore {
    private static final String FILE = "aroma_playlist";
    private PlaylistStore() {}
    static synchronized void status(Context context, String message) {
        prefs(context).edit().putString("status", message).apply();
    }
    static String statusText(Context context) {
        return prefs(context).getString("status", "מוכן להאזנה");
    }
    static void setListening(Context context, boolean active) {
        prefs(context).edit().putBoolean("listening", active).apply();
        if (!active) setSpectrum(context, new float[18]);
    }
    static boolean isListening(Context context) {
        return prefs(context).getBoolean("listening", false);
    }
    static void setSpectrum(Context context, float[] bands) {
        StringBuilder encoded = new StringBuilder();
        for (int i = 0; i < bands.length; i++) {
            if (i > 0) encoded.append(',');
            encoded.append(Math.round(Math.max(0f, Math.min(1f, bands[i])) * 100f));
        }
        prefs(context).edit().putString("spectrum", encoded.toString())
                .putLong("spectrum_at", System.currentTimeMillis()).apply();
    }
    static float[] spectrum(Context context) {
        float[] values = new float[18];
        if (!isListening(context) ||
                System.currentTimeMillis() - prefs(context).getLong("spectrum_at", 0L) > 1500L)
            return values;
        String encoded = prefs(context).getString("spectrum", "");
        String[] parts = encoded.split(",");
        for (int i = 0; i < Math.min(values.length, parts.length); i++) {
            try { values[i] = Math.max(0f, Math.min(1f, Integer.parseInt(parts[i]) / 100f)); }
            catch (NumberFormatException ignored) {}
        }
        return values;
    }
    static String lastTitle(Context context) {
        return prefs(context).getString("last_title", "");
    }
    static String lastArtist(Context context) {
        return prefs(context).getString("last_artist", "");
    }
    /** Mark each explicit listening start as a new session, preserving all saved tracks. */
    static synchronized void beginSession(Context context) {
        SharedPreferences p = prefs(context);
        p.edit().putLong("session_id", p.getLong("session_id", 0L) + 1L).apply();
    }

    static synchronized void add(Context context, JSONObject song) throws JSONException {
        String title = song.optString("title", "").trim();
        if (title.isEmpty()) return;
        String artist = song.optString("artist", "").trim();
        String key = song.optString("key", title + ":" + artist);
        long now = System.currentTimeMillis();
        JSONArray list = all(context);
        // Long remixes have no fixed duration; track matching spans the entire
        // listening session. One spurious intervening Shazam hit (A/B/A) is
        // not evidence that the original song started playing again.
        long sessionId = prefs(context).getLong("session_id", 0L);
        int differentSavedSongs = 0;
        for (int i = list.length() - 1; i >= 0; i--) {
            JSONObject previous = list.optJSONObject(i);
            if (previous == null) continue;
            if (previous.optLong("session_id", -1L) != sessionId) break;
            if (SongIdentity.isSameRecording(title, artist, key,
                    previous.optString("title"), previous.optString("artist"),
                    previous.optString("key"))) {
                if (SongIdentity.shouldSuppressRepeat(
                        now, previous.optLong("addedAt"), differentSavedSongs)) {
                    prefs(context).edit()
                            .putString("last_title", previous.optString("title"))
                            .putString("last_artist", previous.optString("artist")).apply();
                    status(context, "כבר נשמר: " + previous.optString("title"));
                    return;
                }
                break;
            }
            differentSavedSongs++;
        }
        JSONObject saved = new JSONObject();
        saved.put("title", title);
        saved.put("artist", artist);
        saved.put("key", key);
        saved.put("url", song.optString("url"));
        saved.put("addedAt", now);
        saved.put("session_id", sessionId);
        list.put(saved);
        prefs(context).edit().putString("tracks", list.toString())
                .putString("last_title", title).putString("last_artist", artist).apply();
        status(context, "זוהה: " + title + " • " + artist);
    }
    static synchronized JSONArray all(Context context) {
        String stored = prefs(context).getString("tracks", "[]");
        try { return new JSONArray(stored); }
        catch (JSONException e) { return new JSONArray(); }
    }
    static synchronized void clear(Context context) {
        prefs(context).edit().putString("tracks", "[]").putString("status", "הרשימה נוקתה")
                .remove("last_title").remove("last_artist").apply();
    }
    static String text(Context context) {
        JSONArray arr = all(context);
        StringBuilder b = new StringBuilder("Aroma Playlist 🎵\n");
        SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
        for (int i = 0; i < arr.length(); i++) {
            JSONObject track = arr.optJSONObject(i);
            if (track == null) continue;
            b.append(i + 1).append(". ").append(track.optString("title"))
             .append(" — ").append(track.optString("artist"))
             .append(" (").append(dateFormat.format(new Date(track.optLong("addedAt")))).append(")\n");
            String url = track.optString("url");
            if (!url.isEmpty()) b.append(url).append("\n");
        }
        return b.toString();
    }
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
