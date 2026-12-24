package cc.vulpfm.app;

import android.annotation.SuppressLint;


import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy;
import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.ts.TsExtractor;
import androidx.media3.session.MediaSession;
import androidx.media3.ui.PlayerNotificationManager;

@SuppressLint("UnsafeOptInUsageError")
public class PlayerService extends Service {

    public interface Listener { void onState(); }

    private static final String CH_ID = "fox_playback";
    private static final int NOTIF_ID = 42;

    public static final String ACTION_W_TOGGLE = "cc.vulpfm.app.W_TOGGLE";
    public static final String ACTION_W_NEXT   = "cc.vulpfm.app.W_NEXT";
    public static final String ACTION_W_PREV   = "cc.vulpfm.app.W_PREV";

    private ExoPlayer player;
    private MediaSession session;
    private PlayerNotificationManager notif;
    private Listener listener;

    private int channel = -1;   // current Fox channel index, -1 = none
    private int anisChannel = -1; // current Anis FM channel index, -1 = none
    private RadioCatalog.Entry external; // Stable identity across remote catalog revisions.
    private int urlTry = 0;     // fallback attempt within the external station
    private String error;       // last playback error text, null when fine
    private final DelayAudioProcessor delayProc = new DelayAudioProcessor();
    private volatile int delayTenths;  // 0..600 tenths of a second of audio delay (10 = 1.0 s)
    // 1.41: sleep timer that pauses playback after the chosen minutes
    private final android.os.Handler sleepHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private long sleepEndAt = 0L;
    private final Runnable sleepTask = new Runnable() {
        @Override public void run() {
            sleepEndAt = 0L;
            try {
                if (player != null && player.isPlaying()) {
                    pausedPosMs = Math.max(0L, player.getCurrentPosition());
                    player.pause();
                }
            } catch (Throwable ignored) { }
            notifyUi();
        }
    };
    // 1.36: pause/resume keeps the exact playback position instead of jumping back to the live edge.
    private long pausedPosMs = -1L;
    private boolean seekingOnResume;
    // 1.6.21: pressing stop ends the stream; play restarts the live edge.
    private boolean wantLive;
    private int retryChannel = -1, retryAnis = -1;
    private RadioCatalog.Entry retryEntry;
    private final android.os.Handler mainH = new android.os.Handler(android.os.Looper.getMainLooper());
    private android.net.ConnectivityManager.NetworkCallback netCb;

    public class LocalBinder extends Binder {
        PlayerService svc() { return PlayerService.this; }
    }
    private final IBinder binder = new LocalBinder();

    @Override public IBinder onBind(Intent i) { return binder; }

    /** Android 15/16: modern stopForeground without the deprecated boolean flag. */
    private void stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
            else stopForeground(true);
        } catch (Throwable ignored) { }
    }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            nm.createNotificationChannel(new NotificationChannel(
                    CH_ID, Lang.t(this, "notifChannel"), NotificationManager.IMPORTANCE_LOW));
        }

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(5000)
                .setReadTimeoutMs(6000)
                .setUserAgent(Urls.PLAYER_UA);
        DefaultRenderersFactory renderers = new DefaultRenderersFactory(this) {
            @Override protected AudioSink buildAudioSink(android.content.Context context,
                    boolean enableFloatOutput, boolean enableAudioTrackPlaybackParams) {
                return new DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(false)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .setAudioProcessors(new AudioProcessor[]{ delayProc })
                        .build();
            }
        };
        player = new ExoPlayer.Builder(this, renderers)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                // 1.5.53: faster start — begin playback as soon as a small buffer is ready
                .setLoadControl(new DefaultLoadControl.Builder()
                        .setBufferDurationsMs(12000, 25000, 150, 300)
                        .setPrioritizeTimeOverSizeThresholds(true)
                        .build())
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(), true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setHandleAudioBecomingNoisy(true)
                .build();
        player.addListener(new Player.Listener() {
            @Override public void onIsPlayingChanged(boolean p) { notifyUi(); }
            @Override public void onPlayWhenReadyChanged(boolean ready, int reason) {
                if (!ready && !seekingOnResume && player != null
                        && player.getPlaybackState() != Player.STATE_IDLE
                        && player.getPlaybackState() != Player.STATE_ENDED) {
                    pausedPosMs = Math.max(0L, player.getCurrentPosition());
                }
                notifyUi();
            }
            @Override public void onPlaybackStateChanged(int s) {
                if (s == Player.STATE_ENDED) { channel = -1; anisChannel = -1; external = null; pausedPosMs = -1L; }
                notifyUi();
            }
            @Override public void onPlayerError(PlaybackException e) {
                if (anisChannel >= 0) {
                    String state = "playUnavailable";
                    for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                        if (cause instanceof AnisTokenPath.Failure) {
                            AnisTokenPath.State failure = ((AnisTokenPath.Failure) cause).state;
                            if (failure == AnisTokenPath.State.DENIED) state = "playDenied";
                            if (failure == AnisTokenPath.State.REDIRECT_BLOCKED) state = "playRedirect";
                            break;
                        }
                    }
                    if ("playUnavailable".equals(state) && !anisHls) {
                        // 1.5.14: try the HLS container too before giving up.
                        anisHls = true;
                        final int retryIdx = anisChannel;
                        try { playAnis(retryIdx); return; } catch (Throwable ignored) { anisHls = false; }
                    }
                    error = Lang.t(PlayerService.this, state);
                    retryAnis = anisChannel;
                    anisChannel = -1;
                    channel = -1;
                    external = null;
                    pausedPosMs = -1L;
                    player.stop();
                    player.clearMediaItems();
                    stopForegroundCompat();
                    notifyUi();
                    return;
                }
                if (channel >= 0) {
                    // A protected Fox channel fails closed: no retry, redirect or public fallback.
                    String state = "playUnavailable";
                    for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                        if (cause instanceof FoxTokenPath.Failure) {
                            FoxTokenPath.State failure = ((FoxTokenPath.Failure) cause).state;
                            if (failure == FoxTokenPath.State.DENIED) state = "playDenied";
                            if (failure == FoxTokenPath.State.REDIRECT_BLOCKED) state = "playRedirect";
                            break;
                        }
                    }
                    if ("playUnavailable".equals(state) && foxAttempt < 2) {
                        // 1.5.17: plain http first, then protected progressive, then protected HLS.
                        foxAttempt++;
                        final int retryIdx = channel;
                        try { play(retryIdx); return; } catch (Throwable ignored) { foxAttempt = 0; }
                    }
                    error = Lang.t(PlayerService.this, state);
                    retryChannel = channel;
                    channel = -1;
                    external = null;
                    pausedPosMs = -1L;
                    player.stop();
                    player.clearMediaItems();
                    stopForegroundCompat();
                    notifyUi();
                    return;
                }
                // 1.40: another link (or a clean message) instead of a crash when playback fails.
                if (!startNextExternalUrl()) failRadioPlayback();
                else notifyUi();
            }
        });

        session = new MediaSession.Builder(this, player).build();

        notif = new PlayerNotificationManager.Builder(this, NOTIF_ID, CH_ID)
                .build();
        notif.setUsePlayPauseActions(true);
        notif.setUseStopAction(true);
        notif.setSmallIcon(R.drawable.ic_stat);
        notif.setMediaSessionToken(session.getSessionCompatToken());
        notif.setPlayer(player);
        registerNetCallback();
    }

    private void registerNetCallback() {
        if (Build.VERSION.SDK_INT < 24 || netCb != null) return;
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return;
            android.net.ConnectivityManager.NetworkCallback cb = new android.net.ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(android.net.Network n) { mainH.post(() -> maybeResumeLive()); }
            };
            cm.registerDefaultNetworkCallback(cb);
            netCb = cb;
        } catch (Throwable ignored) { }
    }

    private void maybeResumeLive() {
        if (!wantLive) return;
        try {
            if (player != null && (player.getPlayWhenReady() || player.isPlaying()
                    || player.getPlaybackState() == Player.STATE_BUFFERING)) return;
        } catch (Throwable ignored) { }
        try {
            if (retryChannel >= 0) play(retryChannel);
            else if (retryAnis >= 0) playAnis(retryAnis);
            else if (retryEntry != null) playRadio(retryEntry);
        } catch (Throwable ignored) { }
    }

    private void stopLive() {
        wantLive = false;
        retryChannel = -1; retryAnis = -1; retryEntry = null;
        pausedPosMs = -1L;
        seekingOnResume = false;
        try { player.stop(); player.clearMediaItems(); } catch (Throwable ignored) { }
        try { stopForegroundCompat(); } catch (Throwable ignored) { }
        notifyUi();
    }

    public void setListener(Listener l) { listener = l; }

    /** 1.6.16: cut the current source at once so switching between audio and radio starts instantly. */
    private void stopCurrentNow() {
        try {
            if (player != null) {
                player.stop();
                player.clearMediaItems();
            }
        } catch (Throwable ignored) { }
    }

    private MediaItem item(String title, String url) {
        androidx.media3.common.MediaMetadata md = new androidx.media3.common.MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(getString(R.string.app_name))
                .build();
        return new MediaItem.Builder().setUri(url).setMediaMetadata(md).build();
    }

    /** Display name of whatever is loaded now (Fox channel or external radio), else null. */
    public String nowName() {
        if (channel >= 0) return Channels.NAMES[channel];
        if (anisChannel >= 0) return AnisChannels.name(anisChannel);
        if (external != null) return external.displayName(Lang.isEn(this));
        return null;
    }

    private String[] currentUrls() {
        if (external != null) {
            String[] out = new String[external.urls.size()];
            for (int i = 0; i < out.length; i++) {
                // 1.6.16 security: keep every link's own scheme — never convert an https link to
                // http, and never force https on an original http link.
                String u = external.urls.get(i);
                out[i] = u == null ? "" : u.trim();
            }
            return out;
        }
        return null;
    }

    private void notifyUi() {
        String title = nowName();
        getSharedPreferences("fox_widget", MODE_PRIVATE).edit()
                .putInt("ch", channel)
                .putString("title", title)
                .putBoolean("playing", player != null && player.isPlaying())
                .putBoolean("buf", player != null && player.getPlayWhenReady() && player.getPlaybackState() == Player.STATE_BUFFERING)
                .putInt("delay", delayTenths)
                .putString("err", error)
                .apply();
        FoxWidget.refresh(this);
        if (listener != null) listener.onState();
        if (player != null && (player.isPlaying() || player.getPlaybackState() == Player.STATE_BUFFERING)) {
            Intent i = new Intent(this, PlayerService.class);
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    startForegroundService(i);
                } else {
                    startService(i);
                }
            } catch (Exception ignored) {}
        }
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        // API 26+: a startForegroundService() start must call startForeground() within 5 seconds.
        if (Build.VERSION.SDK_INT >= 26) {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, buildStub(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, buildStub());
            }
        }
        if (i != null && i.getAction() != null) {
            // Widget buttons can arrive as foreground-service starts, including Pause.
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, buildStub(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else if (Build.VERSION.SDK_INT >= 26) {
                startForeground(NOTIF_ID, buildStub());
            }
            switch (i.getAction()) {
                case ACTION_W_TOGGLE:
                    if (channel >= 0) {
                        play(channel);
                    } else if (anisChannel >= 0) {
                        playAnis(anisChannel);
                    } else if (external != null) {
                        playRadio(external);
                    } else {
                        int last = getSharedPreferences("fox", MODE_PRIVATE).getInt("lastCh", 0);
                        if (last < 0 || last >= Channels.NAMES.length) last = 0;
                        play(last);
                    }
                    break;
                case ACTION_W_NEXT:
                    next();
                    break;
                case ACTION_W_PREV:
                    prev();
                    break;
            }
        }
        if (player != null && (player.isPlaying() || player.getPlaybackState() == Player.STATE_BUFFERING)) {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, buildStub(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, buildStub());
            }
        } else {
            stopForeground(false);
        }
        return START_STICKY;
    }

    private android.app.Notification buildStub() {
        return (Build.VERSION.SDK_INT >= 26
                ? new android.app.Notification.Builder(this, CH_ID)
                : new android.app.Notification.Builder(this))
                .setContentTitle(getString(R.string.app_name))
                .setContentText(Lang.t(this, "notifText"))
                .setSmallIcon(R.drawable.ic_stat)
                .setOngoing(true)
                .build();
    }

    private static LoadErrorHandlingPolicy noRetry() {
        return new DefaultLoadErrorHandlingPolicy(0) {
            @Override public long getRetryDelayMsFor(LoadErrorHandlingPolicy.LoadErrorInfo ignored) {
                return C.TIME_UNSET;
            }
        };
    }

    // 1.5.14: both stream kinds are accepted — HLS (m3u8) and progressive MPEG-TS/AAC —
    // with an automatic retry on the other one when the first fails.
    private volatile boolean anisHls;
    // 1.5.17: FoX playback attempt — 0 plain http MPEG-TS/AAC (fastest, what worked),
    // 1 = protected progressive, 2 = protected HLS.
    private volatile int foxAttempt = 0;

    /** 1.5.02: Fox channels are HLS playlists behind the token-protected redirect; the opaque
     *  protected URI keeps the token URL out of Media3 metadata and logs. */
    private MediaSource protectedSource(final int idx, FoxAccess.Grant grant) {
        final ProtectedFoxDataSource.Credential credential =
                new ProtectedFoxDataSource.Credential(((FoxAccess.TokenGrant) grant).tokenCopy(), idx);
        if (foxAttempt == 0) {
            // 1.5.16: last resort — play the plain http token URL exactly as the exported playlist
            // and the Anis app do (http://vulpfm.cc/<route>?token=…), Progressive MPEG-TS/AAC.
            String share = grant.shareable(idx);
            DataSource.Factory plain = new DefaultHttpDataSource.Factory()
                    .setUserAgent(Urls.PLAYER_UA)
                    .setAllowCrossProtocolRedirects(false)
                    .setConnectTimeoutMs(8000)
                    .setReadTimeoutMs(12000);
            return new ProgressiveMediaSource.Factory(plain)
                    .setLoadErrorHandlingPolicy(noRetry())
                    .createMediaSource(item(Channels.NAMES[idx], share));
        }
        DataSource.Factory factory = () -> new ProtectedFoxDataSource(credential, FoxTokenPath.HTTPS, idx);
        if (foxAttempt == 1) {
            return new ProgressiveMediaSource.Factory(factory)
                    .setLoadErrorHandlingPolicy(noRetry())
                    .createMediaSource(item(Channels.NAMES[idx], ProtectedFoxDataSource.uriFor(idx).toString()));
        }
        return new HlsMediaSource.Factory(factory)
                .setAllowChunklessPreparation(true)
                .setLoadErrorHandlingPolicy(noRetry())
                .createMediaSource(item(Channels.NAMES[idx], ProtectedFoxDataSource.uriFor(idx).toString()));
    }

    /** Protected Anis FM source: token stays at the transport boundary. */
    private MediaSource protectedAnisSource(final int idx, AnisAccess.Grant grant) {
        final ProtectedAnisDataSource.Credential credential =
                new ProtectedAnisDataSource.Credential(((AnisAccess.TokenGrant) grant).tokenCopy(), idx);
        DataSource.Factory factory = () -> new ProtectedAnisDataSource(credential, AnisTokenPath.HTTP, idx);
        if (anisHls) {
            return new HlsMediaSource.Factory(factory)
                    .setAllowChunklessPreparation(true)
                        .setLoadErrorHandlingPolicy(noRetry())
                    .createMediaSource(item(AnisChannels.name(idx), ProtectedAnisDataSource.uriFor(idx).toString()));
        }
        return new ProgressiveMediaSource.Factory(factory)
                .setLoadErrorHandlingPolicy(noRetry())
                .createMediaSource(item(AnisChannels.name(idx), ProtectedAnisDataSource.uriFor(idx).toString()));
    }

    /** 1.5.05: resuming after a pause restarts the live stream (a fresh connection to the live
     *  edge) instead of seeking back to where playback stopped. */
    private void resumeFromPause() {
        pausedPosMs = -1L;
        seekingOnResume = false;
        try {
            if (channel >= 0) {
                FoxAccess.Grant grant = FoxSession.get(this).access.grant();
                if (grant == null || grant.playback(channel) == null) {
                    error = Lang.t(this, "tokenActivate");
                    notifyUi();
                    return;
                }
                stopCurrentNow();
                player.setMediaSource(protectedSource(channel, grant), true);
                player.prepare();
                player.play();
            } else if (anisChannel >= 0) {
                AnisAccess.Grant grant = AnisSession.get(this).access.grant();
                if (grant == null || grant.playback(anisChannel) == null) {
                    error = Lang.t(this, "tokenActivate");
                    notifyUi();
                    return;
                }
                stopCurrentNow();
                player.setMediaSource(protectedAnisSource(anisChannel, grant), true);
                player.prepare();
                player.play();
            } else if (external != null) {
                if (!startExternalFrom(urlTry)) failRadioPlayback();
            } else {
                try { player.play(); } catch (Throwable ignored) { }
            }
        } catch (Throwable t) {
            if (external != null) failRadioPlayback();
            else {
                error = Lang.t(this, "playUnavailable");
                channel = -1;
                anisChannel = -1;
                notifyUi();
            }
        }
    }

    public void play(int idx) {
        if (idx != channel) foxAttempt = 0;
        error = null;
        wantLive = true; retryChannel = -1; retryAnis = -1; retryEntry = null;
        if (idx == channel && anisChannel < 0 && external == null && player.getPlaybackState() != Player.STATE_IDLE) {
            if (player.getPlayWhenReady()) {
                stopLive();
                return;
            } else {
                resumeFromPause();
            }
            notifyUi();
            return;
        }
        FoxAccess.Grant grant = FoxSession.get(this).access.grant();
        if (grant == null || grant.playback(idx) == null) {
            error = Lang.t(this, "tokenActivate");
            notifyUi();
            return;
        }
        channel = idx;
        anisChannel = -1;
        external = null;
        urlTry = 0;
        pausedPosMs = -1L;
        getSharedPreferences("fox", MODE_PRIVATE).edit().putInt("lastCh", idx).apply();
        try {
            stopCurrentNow();
            player.setMediaSource(protectedSource(idx, grant), true);
            player.setPlayWhenReady(true);
            player.prepare();
        } catch (Throwable t) {
            // 1.40: never let a player failure close the app.
            error = Lang.t(this, "playUnavailable");
            channel = -1;
            pausedPosMs = -1L;
            try { player.stop(); player.clearMediaItems(); } catch (Throwable ignored) {}
        }
        notifyUi();
    }

    /** 1.5.02: plays an Anis FM audio with its own stored token (separate from Fox). */
    public void playAnis(int idx) {
        error = null;
        wantLive = true; retryChannel = -1; retryAnis = -1; retryEntry = null;
        if (AnisChannels.url(idx) == null) return;
        if (idx == anisChannel && channel < 0 && external == null && player.getPlaybackState() != Player.STATE_IDLE) {
            if (player.getPlayWhenReady()) {
                stopLive();
                return;
            } else {
                resumeFromPause();
            }
            notifyUi();
            return;
        }
        AnisAccess.Grant grant = AnisSession.get(this).access.grant();
        if (grant == null || grant.playback(idx) == null) {
            error = Lang.t(this, "tokenActivate");
            notifyUi();
            return;
        }
        anisChannel = idx;
        channel = -1;
        external = null;
        urlTry = 0;
        pausedPosMs = -1L;
        getSharedPreferences("fox", MODE_PRIVATE).edit().putInt("lastAnis", idx).apply();
        try {
            stopCurrentNow();
            player.setMediaSource(protectedAnisSource(idx, grant), true);
            player.prepare();
            player.play();
        } catch (Throwable t) {
            error = Lang.t(this, "playUnavailable");
            anisChannel = -1;
            pausedPosMs = -1L;
            try { player.stop(); player.clearMediaItems(); } catch (Throwable ignored) {}
        }
        notifyUi();
    }

    /** Plays a catalog station without a Fox playback token. */
    public void playRadio(RadioCatalog.Entry entry) {
        if (entry == null || !entry.stream) return;
        error = null;
        wantLive = true; retryChannel = -1; retryAnis = -1; retryEntry = null;
        if (isRadioPlaying(entry.id) && external.urls.equals(entry.urls) && player.getPlaybackState() != Player.STATE_IDLE) {
            if (player.getPlayWhenReady()) {
                stopLive();
                return;
            } else {
                resumeFromPause();
            }
            notifyUi();
            return;
        }
        channel = -1;
        anisChannel = -1;
        external = entry;
        urlTry = 0;
        pausedPosMs = -1L;
        // 1.40: build/start the source inside try/catch (HLS streams used to throw here).
        try {
            if (!startExternalFrom(0)) failRadioPlayback();
        } catch (Throwable t) {
            failRadioPlayback();
        }
        notifyUi();
    }

    /** Starts the station's link at index start (tries the remaining links on a synchronous failure). */
    private boolean startExternalFrom(int start) {
        String[] urls = currentUrls();
        if (urls == null || urls.length == 0 || external == null) return false;
        for (int i = Math.max(0, start); i < urls.length; i++) {
            try {
                urlTry = i;
                stopCurrentNow();
                player.setMediaItem(item(external.displayName(Lang.isEn(this)), urls[i]));
                player.prepare();
                player.play();
                return true;
            } catch (Throwable ignored) {
                try { player.stop(); player.clearMediaItems(); } catch (Throwable ignored2) {}
            }
        }
        return false;
    }

    /** Next catalog link after urlTry, used when playback reports an error. */
    private boolean startNextExternalUrl() {
        String[] urls = currentUrls();
        if (urls == null || urlTry + 1 >= urls.length || external == null) return false;
        pausedPosMs = -1L;
        return startExternalFrom(urlTry + 1);
    }

    /** Shows a message and stops playback instead of letting a failure close the app. */
    private void failRadioPlayback() {
        error = Lang.t(this, "radioError");
        retryEntry = external;
        urlTry = 0;
        pausedPosMs = -1L;
        try { if (player != null) { player.stop(); player.clearMediaItems(); } } catch (Throwable ignored) {}
        try { stopForegroundCompat(); } catch (Throwable ignored) {}
        notifyUi();
    }

    public boolean isRadioPlaying(String id) { return external != null && external.id.equals(id); }

    public boolean hasExternalStation() { return external != null; }
    public boolean hasAnisStation() { return anisChannel >= 0; }

    /** A token change or removal stops any protected Fox playback. */
    void stopFoxForGrantChange() {
        if (channel >= 0) stopAll();
    }

    /** An Anis token change or removal stops protected Anis playback. */
    void stopAnisForGrantChange() {
        if (anisChannel >= 0) stopAll();
    }

    /** Toggles whatever is loaded now (Fox channel or external radio); starts Fox 1 when idle. */
    public void toggle() {
        if (channel >= 0) play(channel);
        else if (anisChannel >= 0) playAnis(anisChannel);
        else if (external != null) playRadio(external);
        else play(0);
    }

    public void stopAll() {
        error = null;
        wantLive = false; retryChannel = -1; retryAnis = -1; retryEntry = null;
        channel = -1;
        anisChannel = -1;
        external = null;
        pausedPosMs = -1L;
        player.stop();
        player.clearMediaItems();
        stopForegroundCompat();
        stopSelf();
        notifyUi();
    }

    /** Adds audio delay in tenths of a second (10 = 1.0 s, max 60 s); applies to the live pipeline. */
    public void setDelay(int tenths) {
        if (tenths < 0) tenths = 0;
        if (tenths > DelayAudioProcessor.MAX_DELAY_SEC * 10) tenths = DelayAudioProcessor.MAX_DELAY_SEC * 10;
        delayTenths = tenths;
        delayProc.setDelayTenths(tenths);
        notifyUi();
    }

    public int getDelay() { return delayTenths; }

    /** 1.41: sleep timer — pauses playback after the given minutes; 0 cancels it. */
    public void setSleepTimerMinutes(int minutes) {
        sleepHandler.removeCallbacks(sleepTask);
        if (minutes <= 0) {
            sleepEndAt = 0L;
            notifyUi();
            return;
        }
        sleepEndAt = System.currentTimeMillis() + minutes * 60_000L;
        sleepHandler.postDelayed(sleepTask, minutes * 60_000L);
        notifyUi();
    }

    /** Epoch millis when the sleep timer fires, or 0 when no timer is armed. */
    public long getSleepEndAt() { return sleepEndAt; }
    public boolean isDelayFilling() { return delayProc.isFilling(); }
    public boolean isPaused() { return (channel >= 0 || anisChannel >= 0 || external != null)
            && !player.getPlayWhenReady()
            && player.getPlaybackState() != Player.STATE_IDLE; }

    /** Cancels the delay: stored audio is dropped and playback returns to the live edge. */
    public void goLive() {
        setDelay(0);
        pausedPosMs = -1L;
        if (channel >= 0) {
            // A fresh connection also clears audio already queued outside the PCM delay.
            FoxAccess.Grant grant = FoxSession.get(this).access.grant();
            if (grant == null) { stopAll(); return; }
            try {
                stopCurrentNow();
                player.setMediaSource(protectedSource(channel, grant), true);
                player.prepare();
                player.play();
            } catch (Throwable t) {
                error = Lang.t(this, "playUnavailable");
                channel = -1;
                try { player.stop(); player.clearMediaItems(); } catch (Throwable ignored) {}
            }
            notifyUi();
            return;
        }
        if (anisChannel >= 0) {
            AnisAccess.Grant grant = AnisSession.get(this).access.grant();
            if (grant == null) { stopAll(); return; }
            try {
                stopCurrentNow();
                player.setMediaSource(protectedAnisSource(anisChannel, grant), true);
                player.prepare();
                player.play();
            } catch (Throwable t) {
                error = Lang.t(this, "playUnavailable");
                anisChannel = -1;
                try { player.stop(); player.clearMediaItems(); } catch (Throwable ignored) {}
            }
            notifyUi();
            return;
        }
        String[] urls = currentUrls();
        if (urls != null && urlTry < urls.length) {
            try {
                stopCurrentNow();
                player.setMediaItem(item(nowName(), urls[urlTry]));
                player.prepare();
                player.play();
            } catch (Throwable t) {
                failRadioPlayback();
            }
        }
    }

    /** Next item: cycles Fox channels, or the current radio sub-tab when a radio is playing. */
    public void next() {
        if (channel >= 0) play((channel + 1) % Channels.NAMES.length);
        else if (anisChannel >= 0) playAnis((anisChannel + 1) % AnisChannels.count());
        else if (external != null) stepRadio(1);
        else play(0);
    }

    /** Previous item, same scoping as next(). */
    public void prev() {
        if (channel >= 0) play((channel + Channels.NAMES.length - 1) % Channels.NAMES.length);
        else if (anisChannel >= 0) playAnis((anisChannel + AnisChannels.count() - 1) % AnisChannels.count());
        else if (external != null) stepRadio(-1);
        else play(0);
    }

    private void stepRadio(int by) {
        java.util.List<RadioCatalog.Entry> playable = new java.util.ArrayList<>();
        for (RadioCatalog.Entry e : RadioCatalog.get(this).current().category(external.category)) if (e.stream) playable.add(e);
        if (playable.isEmpty()) return;
        int cursor = -1;
        for (int i=0;i<playable.size();i++) if (playable.get(i).id.equals(external.id)) cursor=i;
        int next = cursor<0 ? (by>0?0:playable.size()-1) : (cursor+by+playable.size())%playable.size();
        playRadio(playable.get(next));
    }

    public int getChannel() { return channel; }
    public int getAnisChannel() { return anisChannel; }
    public int getRadioCat() { return external == null ? -1 : external.category; }
    public boolean isPlaying() { return player != null && player.isPlaying(); }
    public boolean isBuffering() { return player != null && player.getPlaybackState() == Player.STATE_BUFFERING; }
    public String getError() { return error; }
    public void clearError() { error = null; }
    public void setVol(float v) { if (player != null) player.setVolume(v); }

    /** 1.5.63: real audio level from the PCM processor — no microphone or permission needed. */
    public float amplitude() { return delayProc.amplitude(); }

    @Override public void onDestroy() {
        sleepHandler.removeCallbacks(sleepTask);
        if (netCb != null) {
            try {
                android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
                if (cm != null) cm.unregisterNetworkCallback(netCb);
            } catch (Throwable ignored) { }
            netCb = null;
        }
        getSharedPreferences("fox_widget", MODE_PRIVATE).edit()
                .putBoolean("playing", false)
                .putBoolean("buf", false)
                .apply();
        FoxWidget.refresh(this);
        if (notif != null) { notif.setPlayer(null); }
        if (session != null) { session.release(); }
        if (player != null) { player.release(); }
        super.onDestroy();
    }
}
