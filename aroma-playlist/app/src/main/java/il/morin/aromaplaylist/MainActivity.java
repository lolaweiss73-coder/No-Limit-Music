package il.morin.aromaplaylist;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.Toast;
import java.util.ArrayList;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A lightweight RTL recording dashboard. The whole screen remains usable on
 * smaller/older Android phones and while the microphone runs in the background.
 */
public class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(9, 22, 35);
    private static final int CARD = Color.rgb(20, 39, 56);
    private static final int TEXT = Color.rgb(239, 249, 253);
    private static final int MUTED = Color.rgb(161, 184, 200);
    private static final int AQUA = Color.rgb(78, 222, 197);

    private TextView statusView;
    private TextView lastTitleView;
    private TextView lastArtistView;
    private TextView countView;
    private TextView listView;
    private Button toggleButton, selectButton, newButton, manageButton, cleanupButton;
    private AudioMeterView meter;
    private boolean previousActive;
    private int lastCount = -1;
    private String lastPlaylistId = "", lastPlaylistName = "";
    private String lastDisplayedStatus = "";
    private String lastDisplayedTitle = "";
    private String lastDisplayedArtist = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable updater = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 180L);
        }
    };

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(BACKGROUND);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(20), dp(26), dp(20), dp(34));
        scroll.addView(root);
        setContentView(scroll);

        TextView header = text("♫  MusiMine", 27, TEXT, true);
        root.addView(header);
        root.addView(space(6));
        root.addView(text("המוזיקה שמסביבך הופכת לפלייליסט", 14, MUTED, false));
        root.addView(space(18));

        statusView = text("מוכן להאזנה", 14, AQUA, false);
        statusView.setMinHeight(dp(37));
        statusView.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(statusView);

        toggleButton = button("▶  התחל האזנה", AQUA, BACKGROUND);
        toggleButton.setTextSize(19f);
        toggleButton.setTypeface(null, Typeface.BOLD);
        root.addView(toggleButton, fullWidth(58));
        toggleButton.setOnClickListener(v -> {
            if (PlaylistStore.isListening(this)) stopListening();
            else startListening();
        });
        root.addView(space(12));

        selectButton = button("בחירת פלייליסט", CARD, TEXT);
        root.addView(selectButton, fullWidth(48));
        selectButton.setOnClickListener(v -> choosePlaylist());
        LinearLayout playlistActions = new LinearLayout(this);
        playlistActions.setOrientation(LinearLayout.HORIZONTAL);
        newButton = button("＋ פלייליסט חדש", CARD, AQUA);
        manageButton = button("ניהול רשימה", CARD, TEXT);
        playlistActions.addView(newButton, new LinearLayout.LayoutParams(0, dp(45), 1));
        playlistActions.addView(manageButton, new LinearLayout.LayoutParams(0, dp(45), 1));
        root.addView(playlistActions);
        newButton.setOnClickListener(v -> editName(false));
        manageButton.setOnClickListener(v -> managePlaylist());
        cleanupButton = button("הסר כפילויות", CARD, AQUA);
        root.addView(cleanupButton, fullWidth(45));
        cleanupButton.setOnClickListener(v -> previewCleanup());
        root.addView(space(14));

        LinearLayout meterCard = card();
        meterCard.addView(text("עוצמת הצליל הנקלט", 16, TEXT, true));
        meterCard.addView(space(6));
        meterCard.addView(text("מד תדרים חי מהמיקרופון", 12, MUTED, false));
        meterCard.addView(space(8));
        meter = new AudioMeterView(this);
        meterCard.addView(meter, fullWidth(114));
        root.addView(meterCard);
        root.addView(space(14));

        LinearLayout recognizedCard = card();
        recognizedCard.addView(text("♪  השיר האחרון שזוהה", 15, AQUA, true));
        recognizedCard.addView(space(10));
        lastTitleView = text("עדיין לא זוהה שיר", 21, TEXT, true);
        recognizedCard.addView(lastTitleView);
        recognizedCard.addView(space(5));
        lastArtistView = text("התחל האזנה והשמע מוזיקה בסביבה", 14, MUTED, false);
        recognizedCard.addView(lastArtistView);
        root.addView(recognizedCard);
        root.addView(space(22));

        countView = text("הפלייליסט שלי", 19, TEXT, true);
        root.addView(countView);
        root.addView(space(10));
        listView = text("השירים שתזהה יופיעו כאן לפי הסדר", 15, MUTED, false);
        listView.setLineSpacing(dp(5), 1.14f);
        root.addView(listView);
        root.addView(space(18));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        Button share = button("שתף פלייליסט", CARD, TEXT);
        Button clear = button("נקה רשימה", CARD, MUTED);
        LinearLayout.LayoutParams shareParams = new LinearLayout.LayoutParams(0, dp(49), 1);
        shareParams.setMarginEnd(dp(8));
        actions.addView(share, shareParams);
        actions.addView(clear, new LinearLayout.LayoutParams(0, dp(49), 1));
        root.addView(actions);
        share.setOnClickListener(v -> sharePlaylist());
        clear.setOnClickListener(v -> {
            if (PlaylistStore.isListening(this)) { toast("יש לעצור האזנה לפני ניקוי"); return; }
            new AlertDialog.Builder(this).setTitle("ניקוי פלייליסט")
                    .setMessage("למחוק את השירים ב־" + PlaylistStore.name(this) + "?")
                    .setNegativeButton("ביטול", null).setPositiveButton("נקה", (d, w) -> {
                        PlaylistStore.clear(this); lastCount = -1; refresh();
                    }).show();
        });
        root.addView(space(15));
        root.addView(text("הקלטות לא נשמרות. רק שמות השירים המזוהים נשמרים במכשיר.",
                12, MUTED, false));
        refresh();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void choosePlaylist() {
        ArrayList<PlaylistStore.Playlist> lists = PlaylistStore.playlists(this);
        String[] names = new String[lists.size()];
        int checked = 0;
        for (int i = 0; i < lists.size(); i++) {
            names[i] = lists.get(i).name;
            if (lists.get(i).id.equals(PlaylistStore.selectedId(this))) checked = i;
        }
        new AlertDialog.Builder(this).setTitle("בחירת פלייליסט")
                .setSingleChoiceItems(names, checked, (dialog, which) -> {
                    if (PlaylistStore.select(this, lists.get(which).id)) {
                        lastCount = -1; refresh(); dialog.dismiss();
                    } else toast("יש לעצור האזנה לפני מעבר");
                }).setNegativeButton("ביטול", null).show();
    }

    private void editName(boolean rename) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        input.setHint("למשל ארומה חולון");
        if (rename) { input.setText(PlaylistStore.name(this)); input.selectAll(); }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(rename ? "שינוי שם" : "פלייליסט חדש").setView(input)
                .setNegativeButton("ביטול", null).setPositiveButton("שמור", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String name = input.getText().toString();
                    boolean ok = rename ? PlaylistStore.rename(this, name) : PlaylistStore.create(this, name);
                    if (!ok) { input.setError("שם ריק או קיים, או שהאזנה עדיין פעילה"); return; }
                    lastCount = -1; refresh(); dialog.dismiss();
                }));
        dialog.show();
    }

    private void previewCleanup() {
        if (PlaylistStore.isListening(this)) { toast("יש לעצור האזנה לפני ניקוי"); return; }
        PlaylistStore.Cleanup plan = PlaylistStore.previewCleanup(this);
        if (plan == null) { toast("לא ניתן לקרוא את הפלייליסט"); return; }
        if (plan.removed.isEmpty()) { toast("לא נמצאו כפילויות"); return; }
        String[] names = plan.removed.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("נמצאו " + names.length + " כפילויות")
                .setItems(names, null)
                .setNegativeButton("ביטול", null)
                .setPositiveButton("הסר כפילויות", (d, w) -> {
                    if (PlaylistStore.applyCleanup(this, plan)) {
                        lastCount = -1; refresh();
                        toast("הוסרו " + names.length + " כפילויות");
                    } else toast("הרשימה השתנתה; יש לסרוק שוב");
                }).show();
    }

    private void managePlaylist() {
        new AlertDialog.Builder(this).setTitle(PlaylistStore.name(this))
                .setItems(new String[]{"שינוי שם", "ייצוא הרשימה", "בטל ניקוי כפילויות אחרון", "מחיקת פלייליסט"}, (d, which) -> {
                    if (which == 0) editName(true);
                    else if (which == 1) sharePlaylist();
                    else if (which == 2) {
                        if (PlaylistStore.undoCleanup(this)) { lastCount = -1; refresh(); }
                        else toast("אין ניקוי לביטול או שהרשימה השתנתה מאז");
                    }
                    else new AlertDialog.Builder(this).setTitle("מחיקת פלייליסט")
                            .setMessage("למחוק לצמיתות את " + PlaylistStore.name(this) + "?")
                            .setNegativeButton("ביטול", null).setPositiveButton("מחק", (dd, w) -> {
                                if (PlaylistStore.delete(this)) { lastCount = -1; refresh(); }
                            }).show();
                }).setNegativeButton("ביטול", null).show();
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(15), dp(16), dp(15));
        c.setBackground(round(CARD, 17));
        return c;
    }

    private TextView text(String label, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.START);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private View space(int pixelsDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(pixelsDp)));
        return v;
    }

    private LinearLayout.LayoutParams fullWidth(int heightDp) {
        return new LinearLayout.LayoutParams(-1, dp(heightDp));
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private Button button(String label, int background, int foreground) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14f);
        b.setTextColor(foreground);
        b.setBackground(round(background, 15));
        return b;
    }

    private int dp(float n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    @Override protected void onResume() {
        super.onResume();
        handler.removeCallbacks(updater);
        handler.post(updater);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(updater);
        super.onPause();
    }

    private void refresh() {
        boolean active = PlaylistStore.isListening(this);
        if (active != previousActive || toggleButton.getText().length() == 0) {
            toggleButton.setText(active ? "■  עצור האזנה" : "▶  התחל האזנה");
            toggleButton.setTextColor(active ? TEXT : BACKGROUND);
            toggleButton.setBackground(round(active ? Color.rgb(156, 69, 88) : AQUA, 15));
            previousActive = active;
        }
        selectButton.setEnabled(!active);
        newButton.setEnabled(!active);
        manageButton.setEnabled(!active);
        cleanupButton.setEnabled(!active);
        String playlistId = PlaylistStore.selectedId(this);
        String playlistName = PlaylistStore.name(this);
        if (!playlistId.equals(lastPlaylistId) || !playlistName.equals(lastPlaylistName)) {
            lastPlaylistId = playlistId;
            lastPlaylistName = playlistName;
            selectButton.setText("פלייליסט נבחר: " + playlistName + " ▾");
            lastCount = -1;
        }
        meter.update(PlaylistStore.spectrum(this), active);
        String status = PlaylistStore.statusText(this);
        if (!status.equals(lastDisplayedStatus)) {
            statusView.setText(status);
            lastDisplayedStatus = status;
        }

        String title = PlaylistStore.lastTitle(this);
        String artist = PlaylistStore.lastArtist(this);
        if (!title.equals(lastDisplayedTitle) || !artist.equals(lastDisplayedArtist)) {
            lastTitleView.setText(title.isEmpty() ? "עדיין לא זוהה שיר" : title);
            lastArtistView.setText(title.isEmpty() ? "התחל האזנה והשמע מוזיקה בסביבה"
                    : (artist.isEmpty() ? "אמן לא ידוע" : artist));
            lastDisplayedTitle = title;
            lastDisplayedArtist = artist;
        }

        JSONArray tracks = PlaylistStore.all(this);
        if (tracks.length() == lastCount) return;
        lastCount = tracks.length();
        countView.setText(playlistName + "  •  " + lastCount + " שירים");
        if (lastCount == 0) {
            listView.setText("השירים שתזהה יופיעו כאן לפי הסדר");
            return;
        }
        StringBuilder b = new StringBuilder();
        int first = Math.max(0, tracks.length() - 50);
        if (first > 0) b.append("50 השירים האחרונים. כל הרשימה זמינה בשיתוף.\n\n");
        for (int i = tracks.length() - 1; i >= first; i--) {
            JSONObject song = tracks.optJSONObject(i);
            if (song == null) continue;
            b.append(i + 1).append(". ").append(song.optString("title"))
                    .append("\n   ").append(song.optString("artist")).append("\n\n");
        }
        listView.setText(b.toString());
    }

    private void startListening() {
        if (Build.VERSION.SDK_INT >= 23 &&
                checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED) {
            PlaylistStore.status(this, "אנא אפשר גישה למיקרופון");
            refresh();
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 42);
            return;
        }
        PlaylistStore.status(this, "מפעילה מיקרופון…");
        try {
            Intent service = new Intent(this, ListenService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service);
            else startService(service);
            PlaylistStore.setListening(this, true);
        } catch (RuntimeException exception) {
            PlaylistStore.setListening(this, false);
            PlaylistStore.status(this, "לא ניתן להתחיל: " + exception.getClass().getSimpleName());
        }
        refresh();
    }

    private void stopListening() {
        PlaylistStore.setListening(this, false);
        stopService(new Intent(this, ListenService.class));
        PlaylistStore.status(this, "ההאזנה נעצרה");
        refresh();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                                      int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != 42) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startListening();
        } else {
            PlaylistStore.status(this, "נדרשת הרשאת מיקרופון. אפשר להעניק אותה בהגדרות.");
            refresh();
        }
    }

    private void sharePlaylist() {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, PlaylistStore.name(this));
        intent.putExtra(Intent.EXTRA_TEXT, PlaylistStore.text(this));
        startActivity(Intent.createChooser(intent, "ייצוא הפלייליסט"));
    }
}
