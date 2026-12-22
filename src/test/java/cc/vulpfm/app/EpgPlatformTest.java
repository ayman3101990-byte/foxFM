package cc.vulpfm.app;

import org.junit.Test;
import static org.junit.Assert.*;

/** 1.5.60: platform channels (Shasha/Thmanyah/Shahid) have a guide key and a source. */
public final class EpgPlatformTest {
    @Test public void platformChannelsMapToTheirOwnGuideKey() {
        assertEquals("FoX FM Shasha 1", EpgClient.guideKeyForChannel("FoX FM Shasha 1"));
        assertEquals("FoX FM Shasha 2", EpgClient.guideKeyForChannel("FoX FM Shasha 2"));
        assertEquals("FoX FM Thmanyah 1", EpgClient.guideKeyForChannel("FoX FM Thmanyah 1"));
        assertEquals("FoX FM Thmanyah 2", EpgClient.guideKeyForChannel("FoX FM Thmanyah 2"));
        assertEquals("FoX FM Thmanyah 3", EpgClient.guideKeyForChannel("FoX FM Thmanyah 3"));
        assertEquals("FoX FM Shahid 1", EpgClient.guideKeyForChannel("FoX FM Shahid 1"));
        assertEquals("FoX FM Shahid 2", EpgClient.guideKeyForChannel("FoX FM Shahid 2"));
    }

    @Test public void liveStreamsStillHaveNoGuide() {
        assertNull(EpgClient.guideKeyForChannel("FoX FM Live 1"));
        assertNull(EpgClient.guideKeyForChannel("FoX FM Live 4"));
    }

    @Test public void existingMappingsUnchanged() {
        assertEquals("beIN SPORTS 1", EpgClient.guideKeyForChannel("FoX FM 1"));
        assertEquals("STARZPLAY Sports 1", EpgClient.guideKeyForChannel("FoX FM StarzPlay 1"));
        assertEquals("Alkass 5", EpgClient.guideKeyForChannel("FoX FM Alkass 5"));
        assertEquals("beIN XTRA 1", EpgClient.guideKeyForChannel("FoX FM Xtra 1"));
    }
}
