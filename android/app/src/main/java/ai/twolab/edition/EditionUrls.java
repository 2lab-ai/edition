package ai.twolab.edition;

import java.net.IDN;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Every decision about addresses and links. Plain Java, so it runs in unit tests. */
final class EditionUrls {
    enum Problem { NONE, EMPTY, INVALID, NEEDS_HTTPS }

    /** What to do with a navigation. */
    enum Route { STAY, OUTSIDE, BLOCK }

    /** A server address: a URL ending in "/", or the reason there is none. */
    static final class Address {
        final String url;
        final Problem problem;

        private Address(String url, Problem problem) {
            this.url = url;
            this.problem = problem;
        }
    }

    private static final Pattern SCHEME = Pattern.compile("([a-z][a-z0-9+.-]*):.*", Pattern.DOTALL);
    private static final Pattern WEB_URL = Pattern.compile("(https?)://([^/?#\\\\]*).*", Pattern.DOTALL);
    private static final Pattern AUTHORITY = Pattern.compile("(\\[[0-9a-f:.]+]|[^:\\[\\]]+)(?::(\\d{1,5}))?");
    private static final Pattern HOST = Pattern.compile("[a-z0-9_-]+(\\.[a-z0-9_-]+)*\\.?");

    private EditionUrls() { }

    /**
     * Reads what a person typed. Only the origin is kept: Edition serves its assets, API and
     * service worker from the root of a host, so a longer path cannot be a server address.
     */
    static Address parseServer(String input) {
        String text = input == null ? "" : input.trim();
        if (text.isEmpty()) return new Address(null, Problem.EMPTY);
        if (!text.matches("[^/?#]*://.*")) text = "https://" + text;
        Matcher url = WEB_URL.matcher(lower(text));
        // "https://edition@evil.example" and "https://evil.example\\@edition" both lead to
        // evil.example while showing another name, so neither character is accepted.
        if (!url.matches() || url.group(2).contains("@") || text.contains("\\")) {
            return new Address(null, Problem.INVALID);
        }
        String origin = origin(url.group(1), url.group(2));
        if (origin == null) return new Address(null, Problem.INVALID);
        if (url.group(1).equals("http") && !isThisDevice(origin)) {
            return new Address(null, Problem.NEEDS_HTTPS);
        }
        return new Address(origin + "/", Problem.NONE);
    }

    /** The hosts that network_security_config.xml lets through without encryption. */
    private static boolean isThisDevice(String httpOrigin) {
        String host = httpOrigin.substring("http://".length()).replaceFirst(":\\d+$", "");
        return host.equals("localhost") || host.equals("127.0.0.1") || host.equals("10.0.2.2");
    }

    static boolean sameOrigin(String a, String b) {
        String origin = origin(a);
        return origin != null && origin.equals(origin(b));
    }

    /** Host and port for messages, or the input when it is not a web address. */
    static String host(String url) {
        String origin = origin(url);
        return origin == null ? String.valueOf(url) : origin.substring(origin.indexOf("://") + 3);
    }

    /**
     * Only a link the reader tapped on one of Edition's own pages leaves the app. Redirects, script
     * navigation and everything on a third-party page stay, because sign-in is made of those.
     */
    static Route route(String server, String page, String target,
                       boolean mainFrame, boolean gesture, boolean redirect) {
        Matcher scheme = SCHEME.matcher(target == null ? "" : lower(target));
        if (!scheme.matches()) return Route.BLOCK;
        switch (scheme.group(1)) {
            case "http":
            case "https":
                boolean tappedInEdition = mainFrame && gesture && !redirect && sameOrigin(server, page);
                return tappedInEdition && !sameOrigin(server, target) ? Route.OUTSIDE : Route.STAY;
            case "about":
            case "blob":
            case "data":
                return Route.STAY;
            case "intent":
            case "android-app":
            case "file":
            case "content":
            case "javascript":
                return Route.BLOCK;
            default:
                return gesture || (mainFrame && redirect) ? Route.OUTSIDE : Route.BLOCK;
        }
    }

    private static String origin(String url) {
        Matcher match = WEB_URL.matcher(url == null ? "" : lower(url));
        if (!match.matches()) return null;
        String authority = match.group(2);
        return origin(match.group(1), authority.substring(authority.lastIndexOf('@') + 1));
    }

    private static String origin(String scheme, String authority) {
        Matcher match = AUTHORITY.matcher(authority);
        if (!match.matches()) return null;
        String host = match.group(1);
        if (!host.startsWith("[")) {
            try {
                host = lower(IDN.toASCII(host));
            } catch (IllegalArgumentException e) {
                return null;
            }
            if (!HOST.matcher(host).matches()) return null;
        }
        if (match.group(2) == null) return scheme + "://" + host;
        int port = Integer.parseInt(match.group(2));
        if (port < 1 || port > 65535) return null;
        boolean standard = port == (scheme.equals("https") ? 443 : 80);
        return scheme + "://" + host + (standard ? "" : ":" + port);
    }

    private static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}
