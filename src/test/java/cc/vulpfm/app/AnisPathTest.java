package cc.vulpfm.app;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static cc.vulpfm.app.AnisTokenPath.State.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class AnisPathTest {
    private static final String TOKEN = "H7K6+&";

    @Test public void catalogHasAllEntriesWithoutAnyEmbeddedToken() {
        assertEquals(54, AnisChannels.count());
        for (int i = 0; i < AnisChannels.count(); i++) {
            String name = AnisChannels.name(i);
            String url = AnisChannels.url(i);
            assertNotNull(name);
            assertNotNull(url);
            assertFalse(url.contains("token"));
            assertFalse(url.contains("#"));
            assertTrue(url.startsWith("http://") || url.startsWith("https://"));
        }
    }

    @Test public void preparesTokenOnlyAtTransport() throws Exception {
        URL url = AnisTokenPath.prepare(0, TOKEN);
        assertEquals("http://radio.anisfm.vip/live/mx/1?token=H7K6%2B%26", url.toExternalForm());
        assertThrows(IOException.class, () -> AnisTokenPath.prepare(999, TOKEN));
        assertThrows(IOException.class, () -> AnisTokenPath.prepare(0, ""));
        assertThrows(IOException.class, () -> AnisTokenPath.prepare(0, "a\nb"));
    }

    @Test public void probeAcceptsAudioAndRejectsHtmlAndDenied() throws Exception {
        URL url = AnisTokenPath.prepare(0, TOKEN);
        Fake ok = new Fake(url, 200, "audio/mpeg");
        assertEquals(AUDIO_RESPONSE, AnisTokenPath.probe(TOKEN, 0, request -> {
            assertEquals(url.toExternalForm(), request.toExternalForm());
            return ok;
        }));
        assertEquals(1, ok.statusReads);
        assertTrue(ok.disconnected);
        Fake denied = new Fake(url, 403, "text/html");
        assertEquals(DENIED, AnisTokenPath.probe(TOKEN, 0, request -> denied));
        Fake html = new Fake(url, 200, "text/html");
        assertEquals(UNAVAILABLE, AnisTokenPath.probe(TOKEN, 0, request -> html));
        assertEquals(UNAVAILABLE, AnisTokenPath.probe(TOKEN, 999, request -> {
            throw new AssertionError("No request for an unknown route");
        }));
    }

    @Test public void followsRedirectOnlyInsideAnisHosts() throws Exception {
        URL url = AnisTokenPath.prepare(0, TOKEN);
        Fake redirect = new Fake(url, 302, "text/html");
        redirect.location = "https://s2.anisfm.vip/B1?other=1";
        URL expected = new URL("https://s2.anisfm.vip/B1?token=H7K6%2B%26");
        Fake ok = new Fake(expected, 200, "audio/aac");
        AtomicInteger calls = new AtomicInteger();
        try (AnisTokenPath.Stream ignored = AnisTokenPath.open(url, request -> {
            calls.incrementAndGet();
            return "radio.anisfm.vip".equals(request.getHost()) ? redirect : ok;
        })) { }
        assertEquals(2, calls.get());
        assertTrue(redirect.disconnected);
        assertTrue(ok.disconnected);

        for (String bad : new String[]{"https://evil.invalid/B1", "http://radio.anisfm.vip.evil.invalid/1", "file:///etc/passwd"}) {
            Fake r = new Fake(url, 302, "text/html");
            r.location = bad;
            AtomicInteger n = new AtomicInteger();
            assertEquals(REDIRECT_BLOCKED, assertThrows(AnisTokenPath.Failure.class,
                    () -> AnisTokenPath.open(url, request -> { n.incrementAndGet(); return r; })).state);
            assertEquals(1, n.get());
            assertTrue(r.disconnected);
        }
    }

    @Test public void protectedAnisDataSourceHidesUrlAndWipesCredential() throws Exception {
        char[] input = "anis +&token".toCharArray();
        ProtectedAnisDataSource.Credential credential = new ProtectedAnisDataSource.Credential(input, 0);
        ProtectedAnisDataSource d = new ProtectedAnisDataSource(credential, request -> {
            assertEquals("http://radio.anisfm.vip/live/mx/1?token=anis%20%2B%26token", request.toExternalForm());
            return new Fake(request, 200, "audio/mpeg");
        }, 0);
        assertThrows(AnisTokenPath.Failure.class,
                () -> d.open(new androidx.media3.datasource.DataSpec(android.net.Uri.parse("http://radio.anisfm.vip/live/mx/1"))));
        assertThrows(AnisTokenPath.Failure.class,
                () -> d.open(new androidx.media3.datasource.DataSpec(ProtectedAnisDataSource.uriFor(1))));
        androidx.media3.datasource.DataSpec spec = new androidx.media3.datasource.DataSpec(ProtectedAnisDataSource.uriFor(0));
        assertEquals(-1L, d.open(spec));
        assertEquals(ProtectedAnisDataSource.uriFor(0), d.getUri());
        assertEquals(3, d.read(new byte[4], 0, 4));
        d.close();
        credential.clear();
        for (char ch : input) assertEquals(0, ch);
        assertThrows(AnisTokenPath.Failure.class, () -> d.open(spec));
    }

    static final class Fake extends HttpURLConnection {
        final int status;
        final String mime;
        String location;
        int statusReads, bodyReads;
        boolean disconnected;
        Fake(URL url, int status, String mime) { super(url); this.status = status; this.mime = mime; }
        @Override public int getResponseCode() {
            statusReads++;
            assertFalse(getInstanceFollowRedirects());
            assertFalse(getUseCaches());
            String accept = getRequestProperty("Accept");
            assertNotNull(accept);
            assertTrue(accept.contains("audio/mpeg"));
            assertEquals("FoX FM", getRequestProperty("User-Agent"));
            assertNotNull(getRequestProperty("Referer"));
            return status;
        }
        @Override public String getContentType() { return mime; }
        @Override public String getHeaderField(String name) {
            if ("Location".equalsIgnoreCase(name)) return location;
            return null;
        }
        @Override public long getContentLengthLong() { return -1L; }
        @Override public InputStream getInputStream() {
            bodyReads++; return new ByteArrayInputStream(new byte[]{0x47, 0x00, 0x00});
        }
        @Override public void connect() { throw new AssertionError("No real transport"); }
        @Override public void disconnect() { disconnected = true; }
        @Override public boolean usingProxy() { return false; }
    }
}
