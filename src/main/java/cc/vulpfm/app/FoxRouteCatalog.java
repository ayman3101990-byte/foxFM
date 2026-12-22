package cc.vulpfm.app;

/** Owner-supplied route order paired with Channels.NAMES. Catalog entries do not grant access. */
final class FoxRouteCatalog {
    private static final String[] SUFFIXES = {
            "live1", "live2", "live3", "live4",
            "1", "2", "3", "4", "5", "6", "7", "8", "9",
            "starzplay1", "starzplay2",
            "shasha1", "shasha2",
            "thmanyah1", "thmanyah2", "thmanyah3", "shahid1", "shahid2",
            "alkass5", "alkass6", "alkass7", "alkass8", "xtra1", "xtra2", "xtra3"
    };
    static String path(int channel) {
        return channel >= 0 && channel < SUFFIXES.length ? "/" + SUFFIXES[channel] : null;
    }
    static boolean isCatalogPath(String path) {
        if (path == null) return false;
        for (String suffix : SUFFIXES) if (path.equals("/" + suffix)) return true;
        return false;
    }
    private FoxRouteCatalog() {}
}
