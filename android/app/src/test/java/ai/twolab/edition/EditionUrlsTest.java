package ai.twolab.edition;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import ai.twolab.edition.EditionUrls.Address;
import ai.twolab.edition.EditionUrls.Problem;
import ai.twolab.edition.EditionUrls.Route;

import org.junit.Test;

public final class EditionUrlsTest {
    private static final String SERVER = "https://edition.example.com/";
    private static final String PAGE = "https://edition.example.com/topics/3";
    private static final String SIGN_IN = "https://login.example.org/authorize?x=1";
    private static final String ARTICLE = "https://news.example.net/story";

    private static void accepts(String input, String url) {
        Address address = EditionUrls.parseServer(input);
        assertEquals(input, Problem.NONE, address.problem);
        assertEquals(input, url, address.url);
    }

    private static void refuses(String input, Problem problem) {
        Address address = EditionUrls.parseServer(input);
        assertEquals(input, problem, address.problem);
        assertNull(input, address.url);
    }

    @Test
    public void missingSchemeBecomesHttps() {
        accepts("edition.example.com", "https://edition.example.com/");
        accepts("  edition.example.com:8443 \n", "https://edition.example.com:8443/");
        accepts("localhost:8080", "https://localhost:8080/");
        accepts("192.168.0.5", "https://192.168.0.5/");
    }

    @Test
    public void addressIsReducedToTheOrigin() {
        accepts("https://edition.example.com/topics/3?q=http://x#top", "https://edition.example.com/");
        accepts("edition.example.com/?next=http://x", "https://edition.example.com/");
        accepts("HTTPS://Edition.Example.COM", "https://edition.example.com/");
        accepts("https://edition.example.com:443", "https://edition.example.com/");
        accepts("http://localhost:80/", "http://localhost/");
        accepts("https://my_box.tail1234.ts.net", "https://my_box.tail1234.ts.net/");
        accepts("https://[fd7a:115c::1]:8443/", "https://[fd7a:115c::1]:8443/");
        accepts("https://b\u00fccher.example", "https://xn--bcher-kva.example/");
    }

    @Test
    public void plainHttpIsOnlyForThisDeviceOrTheEmulatorHost() {
        accepts("http://localhost:8080", "http://localhost:8080/");
        accepts("http://127.0.0.1:8080", "http://127.0.0.1:8080/");
        accepts("http://10.0.2.2:8080", "http://10.0.2.2:8080/");
        refuses("http://192.168.0.5:8080", Problem.NEEDS_HTTPS);
        refuses("http://edition.example.com", Problem.NEEDS_HTTPS);
        refuses("http://localhost.evil.example", Problem.NEEDS_HTTPS);
        refuses("http://127.0.0.1.nip.io", Problem.NEEDS_HTTPS);
        refuses("http://10.0.2.20", Problem.NEEDS_HTTPS);
    }

    @Test
    public void emptyInput() {
        refuses(null, Problem.EMPTY);
        refuses("", Problem.EMPTY);
        refuses(" \t\n", Problem.EMPTY);
    }

    @Test
    public void invalidInput() {
        String[] inputs = {
            "my server", "https://", "https:///path", "://host", "ftp://host", "file:///etc/hosts",
            "javascript:alert(1)", "intent://host#Intent;end", "mailto:me@example.com",
            "http:/example.com", "http:example.com", "https://host:", "https://host:abc",
            "https://host:0", "https://host:65536", "https://host:123456", "https://user@evil.example",
            "https://edition.example.com@evil.example", "https://a..b", "https://.host",
            "https://evil.example\\@edition.example.com", "https://ho%73t", "https://[::1",
            "\u200bhttps://edition.example.com", "https://?q", "https://a,b", "."
        };
        for (String input : inputs) refuses(input, Problem.INVALID);
    }

    @Test
    public void sameOriginComparesSchemeHostAndPort() {
        assertTrue(EditionUrls.sameOrigin(SERVER, PAGE));
        assertTrue(EditionUrls.sameOrigin(SERVER, "https://EDITION.example.com:443?x"));
        assertTrue(EditionUrls.sameOrigin(SERVER, "https://user:pw@edition.example.com/"));
        assertFalse(EditionUrls.sameOrigin(SERVER, "http://edition.example.com/"));
        assertFalse(EditionUrls.sameOrigin(SERVER, "https://edition.example.com:8443/"));
        assertFalse(EditionUrls.sameOrigin(SERVER, "https://edition.example.com.evil.example/"));
        assertFalse(EditionUrls.sameOrigin(SERVER, "https://edition.example.com@evil.example/"));
        assertFalse(EditionUrls.sameOrigin(SERVER, "about:blank"));
        assertFalse(EditionUrls.sameOrigin(SERVER, null));
        assertFalse(EditionUrls.sameOrigin(null, null));
    }

    @Test
    public void hostNamesTheServerForMessages() {
        assertEquals("edition.example.com", EditionUrls.host(PAGE));
        assertEquals("localhost:8080", EditionUrls.host("http://localhost:8080/"));
        assertEquals("about:blank", EditionUrls.host("about:blank"));
    }

    private static Route tap(String page, String target) {
        return EditionUrls.route(SERVER, page, target, true, true, false);
    }

    @Test
    public void tappedLinkToAnotherSiteOpensOutside() {
        assertEquals(Route.OUTSIDE, tap(PAGE, ARTICLE));
        assertEquals(Route.OUTSIDE, tap(PAGE, "http://news.example.net/story"));
        assertEquals(Route.OUTSIDE, tap(PAGE, "https://edition.example.com:8443/"));
        assertEquals(Route.STAY, tap(PAGE, "https://edition.example.com/api/auth/oidc/login"));
    }

    @Test
    public void signInStaysInside() {
        // Edition -> sign-in page is a redirect, even though a tap started it.
        assertEquals(Route.STAY, EditionUrls.route(SERVER, PAGE, SIGN_IN, true, true, true));
        // Script navigation without a tap.
        assertEquals(Route.STAY, EditionUrls.route(SERVER, PAGE, SIGN_IN, true, false, false));
        // Links on the sign-in page itself, and the way back.
        assertEquals(Route.STAY, tap(SIGN_IN, "https://login.example.org/forgot"));
        assertEquals(Route.STAY, tap(SIGN_IN, "https://other.example.org/"));
        assertEquals(Route.STAY, tap(SIGN_IN, SERVER));
        assertEquals(Route.STAY, tap(null, ARTICLE));
    }

    @Test
    public void framesNeverLeaveForWebPages() {
        assertEquals(Route.STAY, EditionUrls.route(SERVER, PAGE, ARTICLE, false, true, false));
    }

    @Test
    public void otherSchemesNeedATapOrARedirect() {
        assertEquals(Route.OUTSIDE, tap(PAGE, "mailto:editor@example.com"));
        assertEquals(Route.OUTSIDE, tap(SIGN_IN, "msauth://approve?x=1"));
        assertEquals(Route.OUTSIDE, EditionUrls.route(SERVER, SIGN_IN, "msauth://approve", true, false, true));
        assertEquals(Route.BLOCK, EditionUrls.route(SERVER, PAGE, "market://details?id=x", true, false, false));
        assertEquals(Route.BLOCK, EditionUrls.route(SERVER, PAGE, "market://details?id=x", false, false, true));
    }

    @Test
    public void dangerousSchemesAreNeverLaunched() {
        String[] targets = {
            "intent://host#Intent;scheme=x;end", "INTENT:#Intent;end", "android-app://com.example/x",
            "file:///data/data/x", "content://media/external", "javascript:alert(1)", "JavaScript:alert(1)",
            "", "no-scheme"
        };
        for (String target : targets) assertEquals(target, Route.BLOCK, tap(PAGE, target));
        assertEquals(Route.BLOCK, tap(PAGE, null));
    }

    @Test
    public void pageInternalSchemesAreLeftToTheWebView() {
        assertEquals(Route.STAY, tap(PAGE, "about:blank"));
        assertEquals(Route.STAY, tap(PAGE, "blob:https://edition.example.com/1-2"));
        assertEquals(Route.STAY, tap(PAGE, "data:text/plain,x"));
    }
}
