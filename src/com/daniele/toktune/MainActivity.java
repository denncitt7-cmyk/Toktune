package com.daniele.toktune;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity implements PlayerService.Listener {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private PlayerService player;
    private List<Track> tracks = new ArrayList<>();
    private TrackAdapter adapter;
    private boolean busy, seeking;
    private String pendingShared;
    private String shownCoverPath = "\u0000";

    private EditText input;
    private TextView btnConvert, status, empty, miniTitle, miniArtist, nowTitle, nowArtist, tPos, tDur;
    private ProgressBar progress, miniProgress;
    private ImageView bgArt, miniCover, nowBg, nowCover;
    private ImageButton miniPlay, btnPlay, btnShuffle, btnRepeat;
    private View mini, now, nowTint, content, nowContent;
    private ListView list;
    private SeekBar seek;
    private int insetTop, insetBottom;

    private final ServiceConnection conn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            player = ((PlayerService.LocalBinder) b).get();
            player.setListener(MainActivity.this);
            player.syncQueue(tracks);
            onPlayerChanged();
        }
        @Override public void onServiceDisconnected(ComponentName n) { player = null; }
    };

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_main);
        edgeToEdge();
        bind();
        tracks = Library.all(this);
        adapter = new TrackAdapter();
        list.setAdapter(adapter);
        refreshList();

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);

        handleShare(getIntent());
    }

    @Override protected void onStart() {
        super.onStart();
        bindService(new Intent(this, PlayerService.class), conn, BIND_AUTO_CREATE);
        ui.post(ticker);
    }

    @Override protected void onStop() {
        super.onStop();
        ui.removeCallbacks(ticker);
        if (player != null) player.setListener(null);
        try { unbindService(conn); } catch (Exception ignored) { }
        player = null;
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handleShare(i);
    }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        // Se negli appunti c'è un link TikTok, lo propone subito
        if (f && input.getText().length() == 0 && !busy) {
            String clip = clipboardText();
            if (Resolver.extractUrl(clip) != null) input.setHint("Tocca 📋 per incollare il link copiato");
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (now.getVisibility() == View.VISIBLE) closeNow();
        else super.onBackPressed();
    }

    // ---------- Setup ----------

    @SuppressWarnings("deprecation")
    private void edgeToEdge() {
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        View root = findViewById(R.id.root);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            insetTop = ins.getSystemWindowInsetTop();
            insetBottom = ins.getSystemWindowInsetBottom();
            applyInsets();
            return ins;
        });
    }

    private void applyInsets() {
        content.setPadding(content.getPaddingLeft(), insetTop, content.getPaddingRight(), 0);
        nowContent.setPadding(nowContent.getPaddingLeft(), insetTop, nowContent.getPaddingRight(), insetBottom);
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) mini.getLayoutParams();
        lp.bottomMargin = insetBottom + dp(10);
        mini.setLayoutParams(lp);
        int bottomPad = insetBottom + (mini.getVisibility() == View.VISIBLE ? dp(92) : dp(16));
        list.setPadding(0, 0, 0, bottomPad);
    }

    private void bind() {
        input = findViewById(R.id.input);
        btnConvert = findViewById(R.id.btnConvert);
        status = findViewById(R.id.status);
        progress = findViewById(R.id.progress);
        empty = findViewById(R.id.empty);
        list = findViewById(R.id.list);
        bgArt = findViewById(R.id.bgArt);
        content = findViewById(R.id.content);
        mini = findViewById(R.id.mini);
        miniCover = findViewById(R.id.miniCover);
        miniTitle = findViewById(R.id.miniTitle);
        miniArtist = findViewById(R.id.miniArtist);
        miniProgress = findViewById(R.id.miniProgress);
        miniPlay = findViewById(R.id.miniPlay);
        now = findViewById(R.id.now);
        nowBg = findViewById(R.id.nowBg);
        nowTint = findViewById(R.id.nowTint);
        nowContent = findViewById(R.id.nowContent);
        nowCover = findViewById(R.id.nowCover);
        nowTitle = findViewById(R.id.nowTitle);
        nowArtist = findViewById(R.id.nowArtist);
        seek = findViewById(R.id.seek);
        tPos = findViewById(R.id.tPos);
        tDur = findViewById(R.id.tDur);
        btnPlay = findViewById(R.id.btnPlay);
        btnShuffle = findViewById(R.id.btnShuffle);
        btnRepeat = findViewById(R.id.btnRepeat);

        round(miniCover, 12); round(nowCover, 26);
        if (Build.VERSION.SDK_INT >= 31) {
            bgArt.setRenderEffect(RenderEffect.createBlurEffect(80, 80, Shader.TileMode.CLAMP));
            nowBg.setRenderEffect(RenderEffect.createBlurEffect(90, 90, Shader.TileMode.CLAMP));
        }

        findViewById(R.id.btnPaste).setOnClickListener(v -> {
            String c = clipboardText();
            String u = Resolver.extractUrl(c);
            if (u != null) { input.setText(u); convert(); }
            else if (c != null && !c.isEmpty()) input.setText(c);
            else toast("Gli appunti sono vuoti");
        });
        btnConvert.setOnClickListener(v -> convert());
        input.setOnEditorActionListener((v, a, e) -> {
            if (a == EditorInfo.IME_ACTION_GO) { convert(); return true; }
            return false;
        });
        findViewById(R.id.btnShuffleAll).setOnClickListener(v -> {
            if (tracks.isEmpty()) { toast("La libreria è vuota"); return; }
            withPlayer(p -> { p.shuffle = true; p.playQueue(tracks, (int) (Math.random() * tracks.size())); });
        });
        list.setOnItemClickListener((p, v, pos, id) -> withPlayer(pl -> pl.playQueue(tracks, pos)));
        list.setOnItemLongClickListener((p, v, pos, id) -> { menu(v, tracks.get(pos)); return true; });

        mini.setOnClickListener(v -> openNow());
        miniPlay.setOnClickListener(v -> { if (player != null) player.toggle(); });
        findViewById(R.id.btnClose).setOnClickListener(v -> closeNow());
        btnPlay.setOnClickListener(v -> { if (player != null) player.toggle(); });
        findViewById(R.id.btnNext).setOnClickListener(v -> { if (player != null) player.next(); });
        findViewById(R.id.btnPrev).setOnClickListener(v -> { if (player != null) player.prev(); });
        btnShuffle.setOnClickListener(v -> { if (player != null) { player.shuffle = !player.shuffle; onPlayerChanged(); } });
        btnRepeat.setOnClickListener(v -> { if (player != null) { player.repeatOne = !player.repeatOne; onPlayerChanged(); } });
        findViewById(R.id.btnSave).setOnClickListener(v -> { Track t = cur(); if (t != null) exportToMusic(t); });
        findViewById(R.id.btnOpen).setOnClickListener(v -> { Track t = cur(); if (t != null) openSource(t); });
        findViewById(R.id.btnMoreNow).setOnClickListener(v -> { Track t = cur(); if (t != null) menu(v, t); });

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user && player != null) tPos.setText(Track.fmt((long) p * player.getDuration() / 1000));
            }
            @Override public void onStartTrackingTouch(SeekBar s) { seeking = true; }
            @Override public void onStopTrackingTouch(SeekBar s) {
                seeking = false;
                if (player != null) player.seekTo((int) ((long) s.getProgress() * player.getDuration() / 1000));
            }
        });

        // Trascina verso il basso per chiudere il player
        now.setOnTouchListener(new View.OnTouchListener() {
            float y0; boolean drag;
            @Override public boolean onTouch(View v, android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN: y0 = e.getRawY(); drag = true; return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (drag) now.setTranslationY(Math.max(0, e.getRawY() - y0)); return true;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        drag = false;
                        if (now.getTranslationY() > now.getHeight() * 0.22f) closeNow();
                        else now.animate().translationY(0).setDuration(200).start();
                        return true;
                }
                return false;
            }
        });
    }

    private void round(View v, int r) {
        final int px = dp(r);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) { o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), px); }
        });
        v.setClipToOutline(true);
    }

    // ---------- Conversione ----------

    private void handleShare(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        String text = i.getStringExtra(Intent.EXTRA_TEXT);
        i.setAction(Intent.ACTION_MAIN);
        String u = Resolver.extractUrl(text);
        if (u == null) { toast("Nel testo condiviso non c'è un link TikTok"); return; }
        input.setText(u);
        convert();
    }

    private void convert() {
        if (busy) return;
        final String text = input.getText().toString().trim();
        if (Resolver.extractUrl(text) == null) {
            setStatus("Incolla un link di TikTok (tiktok.com o vm.tiktok.com)", false);
            return;
        }
        hideKeyboard();
        busy = true;
        btnConvert.setText("");
        progress.setVisibility(View.VISIBLE);
        setStatus("Cerco il video…", true);
        new Thread(() -> {
            try {
                Track t = Resolver.resolve(getApplicationContext(), text, msg -> ui.post(() -> setStatus(msg, true)));
                ui.post(() -> {
                    done();
                    input.setText("");
                    setStatus("Aggiunto: " + t.title, false);
                    tracks = Library.all(this);
                    refreshList();
                    withPlayer(p -> p.playQueue(tracks, 0));
                    ui.postDelayed(() -> { if (!busy) status.setVisibility(View.GONE); }, 3500);
                });
            } catch (Exception e) {
                ui.post(() -> { done(); setStatus(e.getMessage() != null ? e.getMessage() : "Qualcosa è andato storto", false); });
            }
        }).start();
    }

    private void done() {
        busy = false;
        progress.setVisibility(View.GONE);
        btnConvert.setText("Trasforma in audio");
    }

    private void setStatus(String s, boolean working) {
        status.setVisibility(View.VISIBLE);
        status.setText(s);
        status.setAlpha(working ? 0.75f : 1f);
    }

    // ---------- Player ----------

    private interface PlayerAction { void run(PlayerService p); }

    private void withPlayer(PlayerAction a) {
        if (player != null) { a.run(player); return; }
        startService(new Intent(this, PlayerService.class));
        ui.postDelayed(() -> { if (player != null) a.run(player); }, 300);
    }

    private Track cur() { return player != null ? player.current() : null; }

    @Override public void onPlayerChanged() {
        ui.post(this::renderPlayer);
    }

    private void renderPlayer() {
        Track t = cur();
        boolean show = t != null;
        if ((mini.getVisibility() == View.VISIBLE) != show) {
            mini.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) { mini.setAlpha(0f); mini.setTranslationY(dp(30)); mini.animate().alpha(1f).translationY(0).setDuration(260).start(); }
            applyInsets();
        }
        if (!show) { if (now.getVisibility() == View.VISIBLE) closeNow(); adapter.notifyDataSetChanged(); return; }

        boolean playing = player.isPlaying();
        miniTitle.setText(t.title); miniArtist.setText(t.author);
        nowTitle.setText(t.title); nowTitle.setSelected(true);
        nowArtist.setText(t.author);
        miniPlay.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        btnPlay.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        btnShuffle.setImageTintList(ColorStateList.valueOf(player.shuffle ? 0xFF25F4EE : 0x99FFFFFF));
        btnRepeat.setImageTintList(ColorStateList.valueOf(player.repeatOne ? 0xFF25F4EE : 0x99FFFFFF));
        btnPlay.animate().scaleX(playing ? 1f : 0.94f).scaleY(playing ? 1f : 0.94f).setDuration(180).start();
        nowCover.animate().scaleX(playing ? 1f : 0.9f).scaleY(playing ? 1f : 0.9f)
                .setInterpolator(new PathInterpolator(0.2f, 0.9f, 0.3f, 1.1f)).setDuration(420).start();

        String cp = t.coverPath == null ? "" : t.coverPath;
        if (!cp.equals(shownCoverPath)) {
            shownCoverPath = cp;
            Images.load(t.coverPath, 720, b -> {
                if (!cp.equals(shownCoverPath)) return;
                if (b != null) {
                    nowCover.setImageBitmap(b); miniCover.setImageBitmap(b);
                    Bitmap tiny = Images.tiny(b);
                    crossfade(bgArt, tiny); crossfade(nowBg, tiny);
                    int c = Images.vibrant(b);
                    GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{(c & 0x00FFFFFF) | 0xB0000000, (c & 0x00FFFFFF) | 0x66000000, 0xF207070C});
                    nowTint.setBackground(g);
                } else {
                    nowCover.setImageResource(R.drawable.ic_note); miniCover.setImageResource(R.drawable.ic_note);
                    bgArt.setImageDrawable(null); nowBg.setImageDrawable(null);
                }
            });
        }
        adapter.notifyDataSetChanged();
        tick();
    }

    private void crossfade(ImageView iv, Bitmap b) {
        iv.animate().alpha(0f).setDuration(150).withEndAction(() -> {
            iv.setImageBitmap(b);
            iv.animate().alpha(iv == bgArt ? 0.45f : 0.7f).setDuration(400).start();
        }).start();
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() { tick(); ui.postDelayed(this, 500); }
    };

    private void tick() {
        if (player == null || player.current() == null) return;
        int pos = player.getPosition(), dur = Math.max(1, player.getDuration());
        int p = (int) ((long) pos * 1000 / dur);
        miniProgress.setProgress(p);
        if (!seeking) { seek.setProgress(p); tPos.setText(Track.fmt(pos)); }
        tDur.setText(Track.fmt(dur));
    }

    private void openNow() {
        if (now.getVisibility() == View.VISIBLE) return;
        now.setVisibility(View.VISIBLE);
        now.setTranslationY(getResources().getDisplayMetrics().heightPixels);
        now.animate().translationY(0).setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f)).setDuration(380).start();
    }

    private void closeNow() {
        now.animate().translationY(now.getHeight()).setInterpolator(new PathInterpolator(0.4f, 0f, 1f, 1f))
                .setDuration(260).withEndAction(() -> { now.setVisibility(View.GONE); now.setTranslationY(0); }).start();
    }

    // ---------- Libreria ----------

    private void refreshList() {
        adapter.notifyDataSetChanged();
        empty.setVisibility(tracks.isEmpty() ? View.VISIBLE : View.GONE);
        if (player != null) player.syncQueue(tracks);
    }

    private void menu(View anchor, Track t) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "Salva in Musica");
        m.getMenu().add(0, 2, 1, "Apri il video su TikTok");
        m.getMenu().add(0, 3, 2, "Condividi link");
        m.getMenu().add(0, 4, 3, "Elimina dalla libreria");
        m.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: exportToMusic(t); break;
                case 2: openSource(t); break;
                case 3: startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, t.sourceUrl), "Condividi")); break;
                case 4:
                    Library.remove(this, t);
                    tracks = Library.all(this);
                    refreshList();
                    toast("Eliminato");
                    break;
            }
            return true;
        });
        m.show();
    }

    private void openSource(Track t) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(t.sourceUrl))); }
        catch (Exception e) { toast("Impossibile aprire il link"); }
    }

    /** Copia l'audio nella cartella Musica/TokTune del telefono. */
    private void exportToMusic(Track t) {
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 2);
            toast("Concedi il permesso e riprova");
            return;
        }
        new Thread(() -> {
            String name = (t.author + " - " + t.title).replaceAll("[\\\\/:*?\"<>|\\n]", " ").trim();
            if (name.length() > 90) name = name.substring(0, 90);
            name += ".mp3";
            try (InputStream in = new FileInputStream(t.audioPath)) {
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Audio.Media.DISPLAY_NAME, name);
                    v.put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg");
                    v.put(MediaStore.Audio.Media.TITLE, t.title);
                    v.put(MediaStore.Audio.Media.ARTIST, t.author);
                    v.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/TokTune");
                    v.put(MediaStore.Audio.Media.IS_PENDING, 1);
                    Uri uri = getContentResolver().insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
                    if (uri == null) throw new Exception();
                    try (OutputStream out = getContentResolver().openOutputStream(uri)) { copy(in, out); }
                    v.clear();
                    v.put(MediaStore.Audio.Media.IS_PENDING, 0);
                    getContentResolver().update(uri, v, null, null);
                } else {
                    @SuppressWarnings("deprecation")
                    File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "TokTune");
                    dir.mkdirs();
                    try (OutputStream out = new FileOutputStream(new File(dir, name))) { copy(in, out); }
                }
                ui.post(() -> toast("Salvato in Musica/TokTune"));
            } catch (Exception e) {
                ui.post(() -> toast("Salvataggio non riuscito"));
            }
        }).start();
    }

    private static void copy(InputStream in, OutputStream out) throws java.io.IOException {
        byte[] b = new byte[32768]; int n;
        while ((n = in.read(b)) > 0) out.write(b, 0, n);
    }

    // ---------- Utility ----------

    private String clipboardText() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData d = cm.getPrimaryClip();
            if (d == null || d.getItemCount() == 0) return null;
            CharSequence c = d.getItemAt(0).coerceToText(this);
            return c == null ? null : c.toString();
        } catch (Exception e) { return null; }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ---------- Adapter ----------

    private class TrackAdapter extends BaseAdapter {
        @Override public int getCount() { return tracks.size(); }
        @Override public Track getItem(int i) { return tracks.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View v, ViewGroup parent) {
            if (v == null) {
                v = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_track, parent, false);
                round(v.findViewById(R.id.cover), 12);
            }
            Track t = tracks.get(i);
            Track c = cur();
            boolean isCur = c != null && c.id.equals(t.id);
            TextView title = v.findViewById(R.id.title);
            title.setText(t.title);
            title.setTextColor(isCur ? 0xFF25F4EE : 0xFFFFFFFF);
            ((TextView) v.findViewById(R.id.subtitle)).setText(t.author + (t.durationSec > 0 ? "  ·  " + Track.fmt(t.durationSec * 1000L) : ""));
            v.findViewById(R.id.playing).setVisibility(isCur ? View.VISIBLE : View.GONE);
            Images.into(v.findViewById(R.id.cover), t.coverPath, 160);
            final View anchor = v.findViewById(R.id.more);
            anchor.setOnClickListener(x -> menu(anchor, t));
            return v;
        }
    }
}
