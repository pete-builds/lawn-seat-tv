package io.github.pete_builds.lawnseat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads everyone's picks out of the game's page for one show. */
final class PicksPage {
    private static final Pattern PLAYER = Pattern.compile("<a href=\"/u/[^\"]*\">([^<]*)</a>");
    /** The picks, then the encore call. Other classes and attributes may come and go. */
    private static final Pattern CELL = Pattern.compile(
            "<td class=\"(?:[^\"]* )?muted(?: [^\"]*)?\"[^>]*>(.*?)</td>", Pattern.DOTALL);
    /** The " (scored)" after a played pick, which is not part of its name. */
    private static final Pattern NOTE = Pattern.compile("<span class=\"pick-hit-note\">[^<]*</span>");

    private PicksPage() {}

    /** Player to picked song names, in the page's order. The encore call comes last, again. */
    static Map<String, List<String>> read(String html) {
        Map<String, List<String>> all = new LinkedHashMap<>();
        for (String row : html.split("</tr>")) {
            Matcher player = PLAYER.matcher(row);
            if (!player.find()) continue;
            Matcher cell = CELL.matcher(row);
            if (!cell.find(player.end())) continue;
            List<String> songs = new ArrayList<>();
            for (String s : text(cell.group(1)).split(",")) songs.add(s.trim());
            if (!cell.find()) continue;
            songs.add(text(cell.group(1)).trim());
            all.put(player.group(1).trim(), songs);
        }
        return all;
    }

    /** True when the page lists players, so reading none of them means its layout changed. */
    static boolean hasPlayers(String html) {
        return html.contains("picks-table") && PLAYER.matcher(html).find();
    }

    private static String text(String cell) {
        return NOTE.matcher(cell).replaceAll("").replaceAll("<[^>]*>", "");
    }
}
