package cc.vulpfm.app;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public final class AccessUnitTest {
    @Test public void activateReplaceRemoveAndNoListenerCount() {
        FoxAccess.Session s = new FoxAccess.Session(null);
        assertNull(s.grant());
        assertEquals(FoxAccess.Result.REJECTED, s.activate("  "));
        assertEquals(FoxAccess.Result.REJECTED, s.activate("a\r\nb"));
        assertNull(s.grant());
        assertEquals(FoxAccess.Result.ACCEPTED, s.activate(" token-a "));
        assertNull(s.grant().totalListeners());
        int active = s.revision();
        assertEquals(FoxAccess.Result.REJECTED, s.activate(""));
        assertEquals(active, s.revision());
        assertEquals(FoxAccess.Result.ACCEPTED, s.activate("token-a"));
        assertEquals(active, s.revision());
        assertEquals(FoxAccess.Result.ACCEPTED, s.activate("token-b"));
        assertEquals(active + 1, s.revision());
        s.clear();
        assertNull(s.grant());
        assertEquals(active + 2, s.revision());
        assertNull(new FoxAccess.Session("  ").grant());
        assertNotNull(new FoxAccess.Session("token-c").grant());
    }

    @Test public void everyShareableLinkCarriesTheEncodedToken() {
        String[] suffix = ("live1 live2 live3 live4 1 2 3 4 5 6 7 8 9 starzplay1 starzplay2 "
                + "shasha1 shasha2 thmanyah1 thmanyah2 thmanyah3 shahid1 shahid2 "
                + "alkass5 alkass6 alkass7 alkass8 xtra1 xtra2 xtra3").split(" ");
        assertEquals(29, Channels.NAMES.length);
        assertEquals(29, suffix.length);
        FoxAccess.Session s = new FoxAccess.Session("sample token+&");
        assertEquals("foxfm-protected://rdo.vulpfm.cc/hls/live1/playlist.m3u8", s.grant().playback(0));
        assertNull(s.grant().playback(-1));
        assertNull(s.grant().shareable(29));
        // Expected files, byte for byte. CFG mirrors the owner's original FoXFM.CFG layout:
        // "ipaudio: 0|k|" header, one blank line, then "0|<name>|<url>" rows (LF endings).
        StringBuilder m3u = new StringBuilder("#EXTM3U\n");
        StringBuilder cfg = new StringBuilder("ipaudio: 0|k|\n\n");
        StringBuilder txt = new StringBuilder();
        for (int i = 0; i < 29; i++) {
            String url = "https://vulpfm.cc/" + suffix[i] + "?token=sample%20token%2B%26";
            assertEquals(url, s.grant().shareable(i));
            m3u.append("#EXTINF:-1,").append(Channels.NAMES[i]).append('\n').append(url).append('\n');
            cfg.append("0|").append(Channels.NAMES[i]).append('|').append(url).append('\n');
            txt.append(url).append('\n');
        }
        assertEquals(m3u.toString(), new String(FoxAccess.export(s.grant(), FoxAccess.Format.M3U), StandardCharsets.UTF_8));
        assertEquals(cfg.toString(), new String(FoxAccess.export(s.grant(), FoxAccess.Format.CFG), StandardCharsets.UTF_8));
        assertEquals(txt.toString(), new String(FoxAccess.export(s.grant(), FoxAccess.Format.TXT), StandardCharsets.UTF_8));
    }

    @Test public void refusesIncompleteGrant() {
        for (FoxAccess.Format f : FoxAccess.Format.values())
            assertThrows(IllegalStateException.class, () -> FoxAccess.export(null, f));
        FoxAccess.Grant incomplete = new FoxAccess.Grant() {
            @Override public String playback(int channel) { return null; }
            @Override public String shareable(int channel) { return channel == 0 ? "sample\nhttp://bogus.invalid" : null; }
            @Override public Integer totalListeners() { return null; }
        };
        assertThrows(IllegalStateException.class, () -> FoxAccess.export(incomplete, FoxAccess.Format.TXT));
    }
}
