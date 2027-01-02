package io.github.pete_builds.lawnseat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.time.ZonedDateTime;

/** Run by test.sh with plain Java. */
final class RulesTest {
    private static int failed;

    private static void same(String want, String got) {
        if (want == null ? got == null : want.equals(got)) return;
        failed++;
        System.err.println("wanted " + want + ", got " + got);
    }

    public static void main(String[] args) throws IOException {
        same("https://example.com", Address.site(" example.com "));
        same("https://example.com/live?x=1", Address.site("example.com/live?x=1"));
        same(null, Address.site("http://example.com"));
        same(null, Address.site("file:///etc/hosts"));
        same(null, Address.site("javascript:alert(1)"));
        same(null, Address.site("example"));
        same(null, Address.site(""));
        same("https://setlists.example.com/mcp", Address.server("setlists.example.com/mcp"));
        same("https://setlists.example.com/mcp", Address.server("setlists.example.com"));
        same("http://192.168.1.50:3705/mcp", Address.server("192.168.1.50:3705"));
        same("http://nas.local:3705/mcp", Address.server("http://nas.local:3705/"));
        same("https://192.168.1.50/mcp", Address.server("https://192.168.1.50"));
        same(null, Address.server("http://setlists.example.com/mcp"));
        same(null, Address.server("http://8.8.8.8/mcp"));
        same(null, Address.server("http://192.168.1.50@evil.example/mcp"));
        same(null, Address.server("not an address"));
        same("https://setlists.example.com/show/2026-12-30/predictions",
                Address.picks("https://setlists.example.com/mcp", "2026-12-30"));
        same(null, Address.server("http://[2606:4700::1111]:3705/mcp"));
        same("https://[2606:4700::1111]/mcp", Address.server("[2606:4700::1111]"));
        same("http://[fd12:3456::9]:3705/mcp", Address.server("[fd12:3456::9]:3705"));
        same("http://[::1]:3705/mcp", Address.server("[::1]:3705"));
        same("http://[0:0:0:0:0:0:0:1]/mcp", Address.server("http://[0:0:0:0:0:0:0:1]"));
        same("http://[fe80::1]/mcp", Address.server("http://[fe80::1]"));
        same(null, Address.server("http://[fd1::192.0.2.1]/mcp"));
        same("https://setlists.example.com/a%2Fb?band=x%20y", Address.server("setlists.example.com/a%2Fb?band=x%20y"));

        BufferedReader in = new BufferedReader(new StringReader(
                ": hello\n\nevent: message\ndata: {\"method\":\"notice\"}\n\ndata: {\"id\":2,\ndata: \"x\":1}\n\ndata:last"));
        same("{\"method\":\"notice\"}", Events.next(in));
        same("{\"id\":2,\n\"x\":1}", Events.next(in));
        same("last", Events.next(in));
        same(null, Events.next(in));

        same("2026-12-30", ShowDay.at(ZonedDateTime.parse("2026-12-31T05:59:00-05:00")));
        same("2026-12-31", ShowDay.at(ZonedDateTime.parse("2026-12-31T06:00:00-05:00")));
        same("2026-12-30", ShowDay.at(ZonedDateTime.parse("2026-12-31T04:00:00Z")));
        // The nights the clocks change, in spring and in fall.
        same("2027-03-14", ShowDay.at(ZonedDateTime.parse("2027-03-14T06:30:00-04:00")));
        same("2027-11-06", ShowDay.at(ZonedDateTime.parse("2027-11-07T05:30:00-05:00")));
        // The game's page before and after 2027-01-01, when each pick got its own tag.
        String old = "<tr><td class=\"who\"><a href=\"/u/ann\">ann</a></td><td class=\"num\">2</td>"
                + "<td class=\"muted\">maze, 46-days</td>\n<td class=\"muted\">loving-cup</td></tr>";
        String tagged = "<table class=\"leaderboard picks-table\"><tr><td class=\"who\"><a href=\"/u/ann\">ann</a>"
                + " <span class=\"me-tag\">you</span></td><td class=\"num\">2</td>"
                + "<td class=\"picks muted\" data-label=\"Picks\"><span class=\"pick pick-hit\">maze</span>"
                + "<span class=\"pick-hit-note\"> (scored)</span>, <span class=\"pick\">46-days</span></td>\n"
                + "<td class=\"encore muted\" data-label=\"Encore call\"><span class=\"pick\">loving-cup</span></td></tr>"
                + "<tr><td class=\"who\"><a href=\"/u/bob\">bob</a></td><td class=\"num\">0</td>"
                + "<td class=\"picks muted\"><span class=\"pick\">sand</span></td>"
                + "<td class=\"encore muted\"><span class=\"pick\">ghost</span></td></tr></table>";
        same("{ann=[maze, 46-days, loving-cup]}", PicksPage.read(old).toString());
        same("{ann=[maze, 46-days, loving-cup], bob=[sand, ghost]}", PicksPage.read(tagged).toString());
        same("true", "" + PicksPage.hasPlayers(tagged));
        same("{}", PicksPage.read("<p class=\"muted\">No predictions submitted for this show.</p>").toString());
        if (failed > 0) System.exit(1);
        System.out.println("rules ok");
    }
}
