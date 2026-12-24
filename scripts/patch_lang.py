p='src/main/java/cc/vulpfm/app/PlayerService.java'
s=open(p,encoding='utf-8').read()
fails=[]
def rep(old,new,cnt=1):
    global s
    n=s.count(old)
    if n<cnt:
        fails.append(old[:70].replace('\n',' | '))
        return
    s=s.replace(old,new,cnt)

rep("    private long pausedPosMs = -1L;\n    private boolean seekingOnResume;\n",
    "    private long pausedPosMs = -1L;\n    private boolean seekingOnResume;\n"
    "    // 1.6.21: pressing stop ends the stream; play restarts the live edge.\n"
    "    private boolean wantLive;\n"
    "    private int retryChannel = -1, retryAnis = -1;\n"
    "    private RadioCatalog.Entry retryEntry;\n"
    "    private final android.os.Handler mainH = new android.os.Handler(android.os.Looper.getMainLooper());\n"
    "    private android.net.ConnectivityManager.NetworkCallback netCb;\n")

rep("        notif.setPlayer(player);\n    }",
    "        notif.setPlayer(player);\n"
    "        registerNetCallback();\n    }\n\n"
    "    private void registerNetCallback() {\n"
    "        if (Build.VERSION.SDK_INT < 24 || netCb != null) return;\n"
    "        try {\n"
    "            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);\n"
    "            if (cm == null) return;\n"
    "            android.net.ConnectivityManager.NetworkCallback cb = new android.net.ConnectivityManager.NetworkCallback() {\n"
    "                @Override public void onAvailable(android.net.Network n) { mainH.post(() -> maybeResumeLive()); }\n"
    "            };\n"
    "            cm.registerDefaultNetworkCallback(cb);\n"
    "            netCb = cb;\n"
    "        } catch (Throwable ignored) { }\n"
    "    }\n\n"
    "    private void maybeResumeLive() {\n"
    "        if (!wantLive) return;\n"
    "        try {\n"
    "            if (player != null && (player.getPlayWhenReady() || player.isPlaying()\n"
    "                    || player.getPlaybackState() == Player.STATE_BUFFERING)) return;\n"
    "        } catch (Throwable ignored) { }\n"
    "        try {\n"
    "            if (retryChannel >= 0) play(retryChannel);\n"
    "            else if (retryAnis >= 0) playAnis(retryAnis);\n"
    "            else if (retryEntry != null) playRadio(retryEntry);\n"
    "        } catch (Throwable ignored) { }\n"
    "    }\n\n"
    "    private void stopLive() {\n"
    "        wantLive = false;\n"
    "        retryChannel = -1; retryAnis = -1; retryEntry = null;\n"
    "        pausedPosMs = -1L;\n"
    "        seekingOnResume = false;\n"
    "        try { player.stop(); player.clearMediaItems(); } catch (Throwable ignored) { }\n"
    "        try { stopForegroundCompat(); } catch (Throwable ignored) { }\n"
    "        notifyUi();\n"
    "    }")

rep("    public void play(int idx) {\n        if (idx != channel) foxAttempt = 0;\n        error = null;",
    "    public void play(int idx) {\n        if (idx != channel) foxAttempt = 0;\n        error = null;\n        wantLive = true; retryChannel = -1; retryAnis = -1; retryEntry = null;")
rep("    public void playAnis(int idx) {\n        error = null;",
    "    public void playAnis(int idx) {\n        error = null;\n        wantLive = true; retryChannel = -1; retryAnis = -1; retryEntry = null;")
rep("    public void playRadio(RadioCatalog.Entry entry) {\n        if (entry == null || !entry.stream) return;\n        error = null;",
    "    public void playRadio(RadioCatalog.Entry entry) {\n        if (entry == null || !entry.stream) return;\n        error = null;\n        wantLive = true; retryChannel = -1; retryAnis = -1; retryEntry = null;")

rep("            if (player.getPlayWhenReady()) {\n                pausedPosMs = Math.max(0L, player.getCurrentPosition());\n                player.pause();\n            } else {",
    "            if (player.getPlayWhenReady()) {\n                stopLive();\n                return;\n            } else {", 2)
rep("            if (player.getPlayWhenReady()) {\n                pausedPosMs = Math.max(0L, player.getCurrentPosition());\n                try { player.pause(); } catch (Throwable ignored) {}\n            } else {",
    "            if (player.getPlayWhenReady()) {\n                stopLive();\n                return;\n            } else {")

rep("                    error = Lang.t(this, state);\n                    anisChannel = -1;\n                    channel = -1;",
    "                    error = Lang.t(this, state);\n                    retryAnis = anisChannel; anisChannel = -1;\n                    channel = -1;")
rep("                    error = Lang.t(PlayerService.this, state);\n                    anisChannel = -1;\n                    channel = -1;",
    "                    error = Lang.t(PlayerService.this, state);\n                    retryAnis = anisChannel;\n                    anisChannel = -1;\n                    channel = -1;")
rep("                    error = Lang.t(PlayerService.this, state);\n                    channel = -1;\n                    external = null;",
    "                    error = Lang.t(PlayerService.this, state);\n                    retryChannel = channel;\n                    channel = -1;\n                    external = null;")
rep("    private void failRadioPlayback() {\n        error = Lang.t(this, \"radioError\");",
    "    private void failRadioPlayback() {\n        error = Lang.t(this, \"radioError\");\n        retryEntry = external;")

rep("    public void stopAll() {\n        error = null;\n        channel = -1;",
    "    public void stopAll() {\n        error = null;\n        wantLive = false; retryChannel = -1; retryAnis = -1; retryEntry = null;\n        channel = -1;")

rep("    @Override public void onDestroy() {\n        sleepHandler.removeCallbacks(sleepTask);",
    "    @Override public void onDestroy() {\n        sleepHandler.removeCallbacks(sleepTask);\n        if (netCb != null) {\n            try {\n                android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);\n                if (cm != null) cm.unregisterNetworkCallback(netCb);\n            } catch (Throwable ignored) { }\n            netCb = null;\n        }")

open('scripts/_diag.txt','w',encoding='utf-8').write('fails=%d\n'%len(fails)+'\n'.join(fails))
if not fails:
    open(p,'w',encoding='utf-8').write(s)
