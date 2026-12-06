package com.daniele.toktune;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Riproduzione in background con notifica multimediale e controlli dalla schermata di blocco. */
public class PlayerService extends Service implements MediaPlayer.OnPreparedListener,
        MediaPlayer.OnCompletionListener, MediaPlayer.OnErrorListener, AudioManager.OnAudioFocusChangeListener {

    public static final String ACT_TOGGLE = "toktune.TOGGLE", ACT_NEXT = "toktune.NEXT",
            ACT_PREV = "toktune.PREV", ACT_STOP = "toktune.STOP";
    private static final String CH = "playback";
    private static final int NID = 7;

    public interface Listener { void onPlayerChanged(); }

    public class LocalBinder extends Binder { PlayerService get() { return PlayerService.this; } }

    private final IBinder binder = new LocalBinder();
    private MediaPlayer mp;
    private boolean prepared;
    private List<Track> queue = new ArrayList<>();
    private int index = -1;
    public boolean shuffle, repeatOne;
    private MediaSession session;
    private AudioManager am;
    private AudioFocusRequest focusReq;
    private Listener listener;
    private Bitmap art;
    private boolean foreground;
    private final Random rnd = new Random();

    @Override public void onCreate() {
        super.onCreate();
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        NotificationChannel ch = new NotificationChannel(CH, "Riproduzione", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        session = new MediaSession(this, "TokTune");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { play(); }
            @Override public void onPause() { pause(); }
            @Override public void onSkipToNext() { next(); }
            @Override public void onSkipToPrevious() { prev(); }
            @Override public void onSeekTo(long pos) { seekTo((int) pos); }
            @Override public void onStop() { stopAll(); }
        });
        session.setActive(true);
    }

    @Override public IBinder onBind(Intent i) { return binder; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && i.getAction() != null) {
            switch (i.getAction()) {
                case ACT_TOGGLE: toggle(); break;
                case ACT_NEXT: next(); break;
                case ACT_PREV: prev(); break;
                case ACT_STOP: stopAll(); break;
            }
        }
        return START_NOT_STICKY;
    }

    public void setListener(Listener l) { listener = l; }

    public void playQueue(List<Track> q, int start) {
        queue = new ArrayList<>(q);
        startService(new Intent(this, PlayerService.class));
        playIndex(start);
    }

    /** Aggiorna la coda quando la libreria cambia, mantenendo il brano attuale. */
    public void syncQueue(List<Track> lib) {
        Track cur = current();
        queue = new ArrayList<>(lib);
        if (cur == null) return;
        index = -1;
        for (int i = 0; i < queue.size(); i++) if (queue.get(i).id.equals(cur.id)) index = i;
        if (index < 0) stopAll();
    }

    private void playIndex(int i) {
        if (queue.isEmpty()) return;
        index = ((i % queue.size()) + queue.size()) % queue.size();
        Track t = queue.get(index);
        releasePlayer();
        mp = new MediaPlayer();
        mp.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
        mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        mp.setOnPreparedListener(this);
        mp.setOnCompletionListener(this);
        mp.setOnErrorListener(this);
        prepared = false;
        try {
            mp.setDataSource(t.audioPath);
            mp.prepareAsync();
        } catch (Exception e) {
            releasePlayer();
        }
        art = Images.decode(t.coverPath, 512);
        updateMetadata(t);
        changed();
    }

    @Override public void onPrepared(MediaPlayer p) { prepared = true; play(); }

    @Override public void onCompletion(MediaPlayer p) {
        if (repeatOne) { p.seekTo(0); p.start(); return; }
        next();
    }

    @Override public boolean onError(MediaPlayer p, int what, int extra) {
        releasePlayer(); changed(); return true;
    }

    public void play() {
        if (mp == null || !prepared) return;
        if (!requestFocus()) return;
        mp.start();
        changed();
    }

    public void pause() {
        if (mp != null && prepared && mp.isPlaying()) mp.pause();
        changed();
    }

    public void toggle() { if (isPlaying()) pause(); else play(); }

    public void next() {
        if (queue.isEmpty()) return;
        if (shuffle && queue.size() > 1) {
            int n; do { n = rnd.nextInt(queue.size()); } while (n == index);
            playIndex(n);
        } else playIndex(index + 1);
    }

    public void prev() {
        if (queue.isEmpty()) return;
        if (getPosition() > 3000) { seekTo(0); return; }
        playIndex(index - 1);
    }

    public void seekTo(int ms) { if (mp != null && prepared) { mp.seekTo(ms); changed(); } }

    public boolean isPlaying() { return mp != null && prepared && mp.isPlaying(); }
    public int getPosition() { return mp != null && prepared ? mp.getCurrentPosition() : 0; }
    public int getDuration() {
        if (mp != null && prepared) return mp.getDuration();
        Track t = current(); return t != null ? t.durationSec * 1000 : 0;
    }
    public Track current() { return index >= 0 && index < queue.size() ? queue.get(index) : null; }

    public void stopAll() {
        releasePlayer();
        index = -1;
        abandonFocus();
        stopForeground(STOP_FOREGROUND_REMOVE);
        foreground = false;
        session.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED, 0, 1f).build());
        if (listener != null) listener.onPlayerChanged();
        stopSelf();
    }

    private void releasePlayer() {
        if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; }
        prepared = false;
    }

    private boolean requestFocus() {
        if (focusReq == null) {
            focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setOnAudioFocusChangeListener(this).build();
        }
        return am.requestAudioFocus(focusReq) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    private void abandonFocus() { if (focusReq != null) am.abandonAudioFocusRequest(focusReq); }

    private boolean pausedByFocus;
    @Override public void onAudioFocusChange(int f) {
        if (f == AudioManager.AUDIOFOCUS_LOSS) { pause(); }
        else if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { if (isPlaying()) { pausedByFocus = true; pause(); } }
        else if (f == AudioManager.AUDIOFOCUS_GAIN && pausedByFocus) { pausedByFocus = false; play(); }
    }

    private void updateMetadata(Track t) {
        MediaMetadata.Builder m = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, t.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, t.author)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, t.durationSec * 1000L);
        if (art != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
        session.setMetadata(m.build());
    }

    private void changed() {
        Track t = current();
        if (t != null) {
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                            | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                            | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP)
                    .setState(isPlaying() ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                            getPosition(), 1f).build());
            Notification n = buildNotification(t);
            if (!foreground) {
                try {
                    if (Build.VERSION.SDK_INT >= 29)
                        startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
                    else startForeground(NID, n);
                    foreground = true;
                } catch (Exception e) {
                    getSystemService(NotificationManager.class).notify(NID, n);
                }
            } else {
                getSystemService(NotificationManager.class).notify(NID, n);
            }
        }
        if (listener != null) listener.onPlayerChanged();
    }

    private PendingIntent pi(String action) {
        return PendingIntent.getService(this, action.hashCode(),
                new Intent(this, PlayerService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification.Action act(int icon, String label, String action) {
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), label, pi(action)).build();
    }

    private Notification buildNotification(Track t) {
        Notification.Builder b = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_note)
                .setContentTitle(t.title)
                .setContentText(t.author)
                .setLargeIcon(art)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(isPlaying())
                .setShowWhen(false)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .setDeleteIntent(pi(ACT_STOP))
                .addAction(act(R.drawable.ic_prev, "Precedente", ACT_PREV))
                .addAction(act(isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play, isPlaying() ? "Pausa" : "Play", ACT_TOGGLE))
                .addAction(act(R.drawable.ic_next, "Successivo", ACT_NEXT))
                .addAction(act(R.drawable.ic_close, "Chiudi", ACT_STOP))
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));
        return b.build();
    }

    @Override public void onDestroy() {
        releasePlayer();
        abandonFocus();
        session.release();
        super.onDestroy();
    }
}
