package cc.vulpfm.app;

/** Fox FM's 33 channels exactly as in the owner's "FoXFM (3).m3u" (received 9 Dec 2026):
 *  same names, same order (EN1/EN2/FR1/FR2 removed in 1.5.58). No stream URLs or tokens are bundled: playback and links are
 *  authorized per listener token at runtime (FoxRouteCatalog + FoxTokenPath). */
public final class Channels {
    public static final String[] NAMES = {
        "FoX FM Live 1", "FoX FM Live 2", "FoX FM Live 3", "FoX FM Live 4",
        "FoX FM 1", "FoX FM 2", "FoX FM 3", "FoX FM 4", "FoX FM 5",
        "FoX FM 6", "FoX FM 7", "FoX FM 8", "FoX FM 9",
        "FoX FM StarzPlay 1", "FoX FM StarzPlay 2",
        "FoX FM Shasha 1", "FoX FM Shasha 2",
        "FoX FM Thmanyah 1", "FoX FM Thmanyah 2", "FoX FM Thmanyah 3",
        "FoX FM Shahid 1", "FoX FM Shahid 2",
        "FoX FM Alkass 5", "FoX FM Alkass 6", "FoX FM Alkass 7", "FoX FM Alkass 8",
        "FoX FM Xtra 1", "FoX FM Xtra 2", "FoX FM Xtra 3",
    };
    private Channels() {}
}
