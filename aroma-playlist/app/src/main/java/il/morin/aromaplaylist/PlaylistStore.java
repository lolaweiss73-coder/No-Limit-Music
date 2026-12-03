package il.morin.aromaplaylist;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;
import java.util.ArrayList;

final class PlaylistStore {
    private static final String FILE = "aroma_playlist";
    private PlaylistStore() {}
    private static final String LEGACY = "legacy";
    static final class Playlist {
        final String id, name;
        Playlist(String id, String name) { this.id = id; this.name = name; }
    }
    // The original tracks key remains the first playlist. Migration never copies,
    // clears or rewrites the user's existing tracks, even if interrupted.
    private static JSONArray index(Context c) {
        SharedPreferences p = prefs(c);
        try {
            JSONArray a = new JSONArray(p.getString("playlist_index", "[]"));
            if (a.length() > 0) return a;
        } catch (JSONException ignored) {}
        JSONArray a = new JSONArray();
        a.put(entry(LEGACY, "הפלייליסט שלי"));
        return a;
    }
    private static JSONObject entry(String id, String name) {
        JSONObject o = new JSONObject();
        try { o.put("id", id); o.put("name", name); }
        catch (JSONException e) { throw new IllegalStateException(e); }
        return o;
    }
    private static String tracksKey(String id) {
        return LEGACY.equals(id) ? "tracks" : "tracks_" + id;
    }
    static synchronized ArrayList<Playlist> playlists(Context c) {
        JSONArray a = index(c);
        ArrayList<Playlist> result = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) result.add(new Playlist(o.optString("id"), o.optString("name")));
        }
        return result;
    }
    static synchronized String selectedId(Context c) {
        String id = prefs(c).getString("selected_playlist", LEGACY);
        for (Playlist p : playlists(c)) if (p.id.equals(id)) return id;
        return playlists(c).get(0).id;
    }
    static synchronized String name(Context c) {
        String id = selectedId(c);
        for (Playlist p : playlists(c)) if (p.id.equals(id)) return p.name;
        return "הפלייליסט שלי";
    }
    private static boolean validName(Context c, String name, String exceptId) {
        if (name.trim().isEmpty() || name.length() > 80) return false;
        for (Playlist p : playlists(c))
            if (!p.id.equals(exceptId) && p.name.equalsIgnoreCase(name.trim())) return false;
        return true;
    }
    private static void resetLast(SharedPreferences.Editor e) {
        e.remove("last_title").remove("last_artist");
    }
    static synchronized boolean create(Context c, String name) {
        name = name.trim();
        if (isListening(c) || !validName(c, name, "")) return false;
        JSONArray a = index(c);
        String id = UUID.randomUUID().toString();
        a.put(entry(id, name));
        SharedPreferences.Editor e = prefs(c).edit().putString("playlist_index", a.toString())
                .putString("selected_playlist", id);
        resetLast(e);
        e.apply();
        return true;
    }
    static synchronized boolean select(Context c, String id) {
        if (isListening(c)) return false;
        for (Playlist p : playlists(c)) {
            if (!p.id.equals(id)) continue;
            if (id.equals(selectedId(c))) return true;
            SharedPreferences.Editor e = prefs(c).edit().putString("selected_playlist", id);
            resetLast(e); e.apply(); return true;
        }
        return false;
    }
    static synchronized boolean rename(Context c, String name) {
        name = name.trim();
        String id = selectedId(c);
        if (isListening(c) || !validName(c, name, id)) return false;
        JSONArray updated = new JSONArray();
        for (Playlist p : playlists(c))
            updated.put(entry(p.id, p.id.equals(id) ? name : p.name));
        prefs(c).edit().putString("playlist_index", updated.toString()).apply();
        return true;
    }
    static synchronized boolean delete(Context c) {
        if (isListening(c)) return false;
        String id = selectedId(c);
        JSONArray updated = new JSONArray();
        for (Playlist p : playlists(c)) if (!p.id.equals(id)) updated.put(entry(p.id, p.name));
        if (updated.length() == 0)
            updated.put(entry(UUID.randomUUID().toString(), "הפלייליסט שלי"));
        String next = updated.optJSONObject(0).optString("id");
        SharedPreferences.Editor e = prefs(c).edit().putString("playlist_index", updated.toString())
                .putString("selected_playlist", next).remove(tracksKey(id))
                .remove("cleanup_backup_" + id).remove("cleanup_result_" + id);
        resetLast(e); e.apply(); return true;
    }
    static synchronized void status(Context context, String message) {
        prefs(context).edit().putString("status", message).apply();
    }
    static String statusText(Context context) {
        return prefs(context).getString("status", "מוכן להאזנה");
    }
    static synchronized void setListening(Context context, boolean active) {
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
    static synchronized long beginSession(Context context) {
        SharedPreferences p = prefs(context);
        long session = p.getLong("session_id", 0L) + 1L;
        p.edit().putLong("session_id", session).apply();
        return session;
    }

    static synchronized void add(Context context, JSONObject song, long expectedSession,
                                 String playlistId) throws JSONException {
        if (!isListening(context) || prefs(context).getLong("session_id", 0L) != expectedSession
                || !selectedId(context).equals(playlistId)) return;
        String title = song.optString("title", "").trim();
        if (title.isEmpty()) return;
        String artist = song.optString("artist", "").trim();
        String key = song.optString("key", title + ":" + artist);
        long now = System.currentTimeMillis();
        JSONArray list = all(context);
        // Deduplicate across the whole selected playlist, including earlier sessions.
        // The same song may be independently saved in another playlist.
        long sessionId = expectedSession;
        for (int i = list.length() - 1; i >= 0; i--) {
            JSONObject previous = list.optJSONObject(i);
            if (previous == null) continue;
            if (SongIdentity.isSameRecording(title, artist, key,
                    previous.optString("title"), previous.optString("artist"),
                    previous.optString("key"))) {
                prefs(context).edit().putString("last_title", previous.optString("title"))
                        .putString("last_artist", previous.optString("artist")).apply();
                status(context, "כבר נשמר: " + previous.optString("title"));
                return;
            }
        }
        JSONObject saved = new JSONObject();
        saved.put("title", title);
        saved.put("artist", artist);
        saved.put("key", key);
        saved.put("url", song.optString("url"));
        saved.put("addedAt", now);
        saved.put("session_id", sessionId);
        list.put(saved);
        prefs(context).edit().putString(tracksKey(playlistId), list.toString())
                .putString("last_title", title).putString("last_artist", artist).apply();
        status(context, "זוהה: " + title + " • " + artist);
    }
    static synchronized JSONArray all(Context context) {
        String stored = prefs(context).getString(tracksKey(selectedId(context)), "[]");
        try { return new JSONArray(stored); }
        catch (JSONException e) { return new JSONArray(); }
    }
    static final class Cleanup {
        final String id, original, cleaned;
        final ArrayList<String> removed;
        Cleanup(String id, String original, String cleaned, ArrayList<String> removed) {
            this.id = id; this.original = original; this.cleaned = cleaned; this.removed = removed;
        }
    }
    static synchronized Cleanup previewCleanup(Context c) {
        String id = selectedId(c);
        String original = prefs(c).getString(tracksKey(id), "[]");
        JSONArray source;
        try { source = new JSONArray(original); }
        catch (JSONException e) { return null; }
        ArrayList<Object> items = new ArrayList<>();
        for (int i = 0; i < source.length(); i++) items.add(source.opt(i));
        PlaylistDeduplicator.Result<Object> result = PlaylistDeduplicator.clean(items,
            new PlaylistDeduplicator.Identity<Object>() {
                public String title(Object o) { return o instanceof JSONObject ? ((JSONObject)o).optString("title") : ""; }
                public String artist(Object o) { return o instanceof JSONObject ? ((JSONObject)o).optString("artist") : ""; }
                public String key(Object o) { return o instanceof JSONObject ? ((JSONObject)o).optString("key") : ""; }
            });
        JSONArray cleaned = new JSONArray();
        for (Object o : result.kept) cleaned.put(o);
        ArrayList<String> names = new ArrayList<>();
        for (Object o : result.removed) {
            JSONObject song = (JSONObject)o;
            names.add(song.optString("title") + " • " + song.optString("artist"));
        }
        return new Cleanup(id, original, cleaned.toString(), names);
    }
    static synchronized boolean applyCleanup(Context c, Cleanup plan) {
        if (plan == null || isListening(c) || !selectedId(c).equals(plan.id)
                || !prefs(c).getString(tracksKey(plan.id), "[]").equals(plan.original)) return false;
        if (plan.removed.isEmpty()) return true;
        return prefs(c).edit().putString(tracksKey(plan.id), plan.cleaned)
                .putString("cleanup_backup_" + plan.id, plan.original)
                .putString("cleanup_result_" + plan.id, plan.cleaned)
                .putString("status", "הוסרו " + plan.removed.size() + " כפילויות").commit();
    }
    static synchronized boolean undoCleanup(Context c) {
        String id = selectedId(c);
        SharedPreferences p = prefs(c);
        String before = p.getString("cleanup_backup_" + id, null);
        String after = p.getString("cleanup_result_" + id, null);
        if (isListening(c) || before == null || !p.getString(tracksKey(id), "[]").equals(after)) return false;
        return p.edit().putString(tracksKey(id), before).remove("cleanup_backup_" + id)
                .remove("cleanup_result_" + id).putString("status", "הניקוי בוטל").commit();
    }
    static synchronized void clear(Context context) {
        if (isListening(context)) return;
        prefs(context).edit().putString(tracksKey(selectedId(context)), "[]").putString("status", "הרשימה נוקתה")
                .remove("cleanup_backup_" + selectedId(context)).remove("cleanup_result_" + selectedId(context))
                .remove("last_title").remove("last_artist").apply();
    }
    static synchronized String text(Context context) {
        JSONArray arr = all(context);
        StringBuilder b = new StringBuilder(name(context)).append("\n");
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
