package io.github.pete_builds.lawnseat;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;

/** Turns what someone types with a remote into full addresses. No Android here, so it can be tested. */
final class Address {
    private Address() {}

    /** A website: https only. Null when it is not an address. */
    static String site(String typed) {
        String s = typed.trim();
        if (!s.contains("://")) s = "https://" + s;
        URI u = parse(s);
        if (u == null || !"https".equals(scheme(u)) || !u.getHost().contains(".")) return null;
        return u.toString();
    }

    /** A setlist server. Plain http only inside the home network. Null when it is not an address. */
    static String server(String typed) {
        String s = typed.trim();
        if (!s.contains("://")) {
            URI guess = parse("https://" + s);
            if (guess == null) return null;
            s = (home(guess.getHost()) ? "http://" : "https://") + s;
        }
        URI u = parse(s);
        if (u == null) return null;
        boolean http = "http".equals(scheme(u));
        if (!http && !"https".equals(scheme(u)) || http && !home(u.getHost())) return null;
        String path = u.getRawPath() == null || u.getRawPath().isEmpty() || u.getRawPath().equals("/")
                ? "/mcp" : u.getRawPath();
        return scheme(u) + "://" + u.getRawAuthority() + path + (u.getRawQuery() == null ? "" : "?" + u.getRawQuery());
    }

    /** Where the server's game shows everyone's picks for a date, if it has a game. */
    static String picks(String server, String date) {
        URI u = URI.create(server);
        return u.getScheme() + "://" + u.getRawAuthority() + "/show/" + date + "/predictions";
    }

    /** Names and addresses that exist only on a private network. */
    static boolean home(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        if (h.startsWith("[")) return homeV6(h);
        if (h.matches("[0-9.]+")) {
            String[] n = h.split("\\.");
            if (n.length != 4) return false;
            int a = Integer.parseInt(n[0]);
            int b = Integer.parseInt(n[1]);
            return a == 10 || a == 127 || a == 192 && b == 168 || a == 172 && b >= 16 && b < 32
                    || a == 100 && b >= 64 && b < 128;
        }
        return !h.contains(".") || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa");
    }

    private static boolean homeV6(String literal) {
        try {
            InetAddress a = InetAddress.getByName(literal); // A literal, so nothing is looked up.
            byte[] b = a.getAddress();
            return a.isLoopbackAddress() || a.isLinkLocalAddress() || b.length == 16 && (b[0] & 0xfe) == 0xfc;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    private static String scheme(URI u) {
        return u.getScheme().toLowerCase(Locale.ROOT);
    }

    private static URI parse(String s) {
        try {
            URI u = new URI(s);
            return u.getHost() == null || u.getScheme() == null || u.getUserInfo() != null ? null : u;
        } catch (URISyntaxException e) {
            return null;
        }
    }
}
