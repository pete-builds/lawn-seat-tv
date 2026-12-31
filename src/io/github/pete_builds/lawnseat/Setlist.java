package io.github.pete_builds.lawnseat;

import android.util.Log;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Reads tonight's songs and their gaps from a setlist server, and everyone's picks from the game
 *  at the same address, if it has one. */
class Setlist {
    static final class Song {
        final String set;
        final String title;
        final String segue;
        final String slug;

        Song(String set, String title, String segue, String slug) {
            this.slug = slug;
            this.set = set;
            this.title = title;
            this.segue = segue;
        }
    }

    private static final Pattern PLAYER = Pattern.compile(
            "<a href=\"/u/[^\"]*\">([^<]*)</a>.*?<td class=\"muted\">([^<]*)</td>"
                    + "\\s*<td class=\"muted\">([^<]*)</td>", Pattern.DOTALL);
    private static final long PICKS_NS = 5 * 60 * 1_000_000_000L;
    private final String server;
    /** Whose picks "my picks" shows. */
    private final String player;

    Setlist(String server, String player) {
        this.server = server;
        this.player = player;
    }

    /** The game right now, ready to show. */
    static final class Board {
        /** Players with points, best first, and their points. */
        final List<Map.Entry<String, Integer>> scores = new ArrayList<>();
        final List<String> noPoints = new ArrayList<>();
        /** My picks, and whether each has been played. */
        final Map<String, Boolean> mine = new LinkedHashMap<>();
        private Map<String, List<String>> picks = Map.of();

        /** Players this song scores for. The encore call counts only in the encore. */
        List<String> winners(Song song) {
            List<String> who = new ArrayList<>();
            for (Map.Entry<String, List<String>> p : picks.entrySet()) {
                int last = p.getValue().size() - 1;
                int from = song.set.startsWith("Encore") ? last + 1 : last;
                if (picked(p.getValue().subList(0, from), song)) who.add(p.getKey());
            }
            return who;
        }
    }

    private String session;
    private String picksDate;
    private long picksTried;
    /** Player to picked song names, in the game's order. The encore call comes last, again. */
    private Map<String, List<String>> picks = new LinkedHashMap<>();

    static String showDate() {
        return ShowDay.at(ZonedDateTime.now());
    }

    /** Songs so far, in order. Empty when the show has none yet or there is no show. */
    List<Song> songs(String date) throws IOException, JSONException {
        List<Song> songs = new ArrayList<>();
        JSONObject show = tool("get_show", new JSONObject().put("date_or_id", date)).optJSONObject("data");
        JSONArray list = show == null ? null : show.optJSONArray("setlist");
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject s = list.getJSONObject(i);
            songs.add(new Song(s.optString("set_name"), s.optString("song_title"),
                    s.optString("transition").trim(), s.optString("song_slug")));
        }
        return songs;
    }

    /** Gap and pickers for one song, a line each. A lookup that fails only
     *  loses its lines. */
    String details(Song song, String date) {
        String title = song.title;
        List<String> lines = new ArrayList<>();
        try {
            int gap = gap(title, date);
            if (gap > 0) lines.add("Gap: " + gap + (gap == 1 ? " show" : " shows"));
        } catch (IOException | JSONException | RuntimeException e) {
            Log.w("LawnSeat", "gap: " + e);
        }
        try {
            needPicks(date);
            List<String> who = new ArrayList<>();
            for (Map.Entry<String, List<String>> p : picks.entrySet()) {
                if (picked(p.getValue(), song)) who.add(p.getKey());
            }
            if (!who.isEmpty()) lines.add("Picked by " + String.join(", ", who));
            else if (!picks.isEmpty()) lines.add("Nobody picked it");
        } catch (IOException | RuntimeException e) {
            Log.w("LawnSeat", "picks: " + e);
        }
        return String.join("\n", lines);
    }

    private static boolean picked(List<String> names, Song song) {
        for (String name : names) {
            String n = plain(name);
            if (n.equals(plain(song.title)) || n.equals(plain(song.slug))) return true;
        }
        return false;
    }

    private void needPicks(String date) throws IOException {
        if (!date.equals(picksDate) || picks.isEmpty()) {
            loadPicks(date);
            return;
        }
        // People change their picks up to the start of the show, so look again now and then.
        if (System.nanoTime() - picksTried < PICKS_NS) return;
        try {
            loadPicks(date);
        } catch (IOException e) {
            Log.w("LawnSeat", "picks kept: " + e);
        }
    }

    /** Changes when anyone's picks do. */
    int picksId() {
        return picks.hashCode();
    }

    /** Everyone's points and my own picks, the played ones ticked. Null without picks. */
    Board board(List<Song> played, String date) {
        try {
            needPicks(date);
        } catch (IOException | RuntimeException e) {
            Log.w("LawnSeat", "picks: " + e);
            return null;
        }
        if (picks.isEmpty()) return null;
        Board b = new Board();
        for (Map.Entry<String, Integer> s : scores(played)) {
            if (s.getValue() == 0) b.noPoints.add(s.getKey());
            else b.scores.add(s);
        }
        List<String> songs = picks.getOrDefault(player, List.of());
        b.picks = picks;
        for (int i = 0; i < songs.size(); i++) {
            boolean encore = i == songs.size() - 1;
            String name = songs.get(i);
            boolean hit = false;
            for (Song s : played) {
                hit |= (!encore || s.set.startsWith("Encore")) && picked(List.of(name), s);
            }
            b.mine.put((encore ? "Encore: " : "") + title(name), hit);
        }
        return b;
    }

    /** The game lists songs like "what-s-going-through-your-mind". */
    private static String title(String slug) {
        StringBuilder out = new StringBuilder();
        for (String word : slug.replaceAll("-(s|t|re|ll|ve|m|d)(?=-|$)", "'$1").split("-")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }

    /** Every player by the game's rule: 2 points a played pick, 5 more for the encore call.
     *  Counted here because the game's own page can be a minute behind the song. */
    private List<Map.Entry<String, Integer>> scores(List<Song> played) {
        Map<String, Integer> scores = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> p : picks.entrySet()) {
            int last = p.getValue().size() - 1;
            int score = 0;
            for (String name : p.getValue().subList(0, last)) {
                for (Song s : played) {
                    if (picked(List.of(name), s)) {
                        score += 2;
                        break;
                    }
                }
            }
            for (Song s : played) {
                if (s.set.startsWith("Encore") && picked(p.getValue().subList(last, last + 1), s)) {
                    score += 5;
                    break;
                }
            }
            scores.put(p.getKey(), score);
        }
        List<Map.Entry<String, Integer>> order = new ArrayList<>(scores.entrySet());
        order.sort((a, b) -> b.getValue() - a.getValue()); // Ties keep the game's order.
        return order;
    }

    /** Shows since the last play, tonight included. 0 = unknown. */
    private int gap(String title, String date) throws IOException, JSONException {
        String slug = slug(title, title);
        if (slug == null) {
            // Apostrophes differ between sources, so try again with the longest plain word.
            String word = "";
            for (String w : title.split("[^A-Za-z0-9]+")) if (w.length() > word.length()) word = w;
            if (word.length() > 2) slug = slug(word, title);
        }
        if (slug == null) return 0;
        JSONObject song = tool("get_song", new JSONObject().put("slug", slug)).optJSONObject("data");
        if (song == null || song.isNull("gap") || song.isNull("last_played_date")) return 0;
        // Once the database has tonight's play, its gap starts over and says nothing.
        if (song.getString("last_played_date").compareTo(date) >= 0) return 0;
        return song.getInt("gap") + 1;
    }

    private String slug(String query, String title) throws IOException, JSONException {
        JSONArray found = tool("search_songs", new JSONObject().put("query", query).put("limit", 100))
                .optJSONArray("data");
        for (int i = 0; found != null && i < found.length(); i++) {
            JSONObject s = found.getJSONObject(i);
            if (plain(s.optString("title")).equals(plain(title))) return s.getString("slug");
        }
        return null;
    }

    private void loadPicks(String date) throws IOException {
        picksTried = System.nanoTime();
        HttpURLConnection c = open(Address.picks(server, date));
        c.setConnectTimeout(5000);
        c.setReadTimeout(8000);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            Map<String, List<String>> all = new LinkedHashMap<>();
            Matcher m = PLAYER.matcher(read(c));
            while (m.find()) {
                List<String> songs = new ArrayList<>();
                for (String s : m.group(2).split(",")) songs.add(s.trim());
                songs.add(m.group(3).trim());
                all.put(m.group(1).trim(), songs);
            }
            picks = all;
            picksDate = date;
        } finally {
            c.disconnect();
        }
    }

    /** Letters and digits only: the two sites punctuate song names differently. */
    private static String plain(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private JSONObject tool(String name, JSONObject arguments) throws IOException, JSONException {
        if (session == null) start();
        JSONObject call = new JSONObject()
                .put("jsonrpc", "2.0").put("id", 2).put("method", "tools/call")
                .put("params", new JSONObject().put("name", name).put("arguments", arguments));
        JSONObject reply;
        try {
            reply = post(call);
        } catch (IOException e) {
            session = null; // The server may have restarted: start over next time.
            throw e;
        }
        return new JSONObject(reply.getJSONObject("result").getJSONArray("content")
                .getJSONObject(0).getString("text"));
    }

    /** Ends the server session, so sessions do not pile up there. */
    void close() {
        if (session == null) return;
        try {
            HttpURLConnection c = connect("DELETE");
            c.getResponseCode();
            c.disconnect();
        } catch (IOException e) {
            // The server is gone, and the session with it.
        }
        session = null;
    }

    private void start() throws IOException, JSONException {
        post(new JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", "initialize")
                .put("params", new JSONObject().put("protocolVersion", "2025-06-18")
                        .put("capabilities", new JSONObject())
                        .put("clientInfo", new JSONObject().put("name", "lawn-seat-tv").put("version", "1"))));
        post(new JSONObject().put("jsonrpc", "2.0").put("method", "notifications/initialized"));
    }

    /** Never follows a redirect: it could lead from the home network to anywhere. */
    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setInstanceFollowRedirects(false);
        return c;
    }

    private HttpURLConnection connect(String method) throws IOException {
        HttpURLConnection c = open(server);
        c.setRequestMethod(method);
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        if (session != null) c.setRequestProperty("mcp-session-id", session);
        return c;
    }

    /** The answer with the same id, or null for a notice, which gets none. */
    private JSONObject post(JSONObject body) throws IOException, JSONException {
        HttpURLConnection c = connect("POST");
        try {
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Accept", "application/json, text/event-stream");
            c.setDoOutput(true);
            c.getOutputStream().write(body.toString().getBytes(StandardCharsets.UTF_8));
            int code = c.getResponseCode();
            if (code >= 300) throw new IOException("HTTP " + code);
            String id = c.getHeaderField("mcp-session-id");
            if (id != null) session = id;
            if (!body.has("id")) return null;
            String type = c.getContentType();
            if (type == null || !type.toLowerCase(Locale.ROOT).startsWith("text/event-stream")) return new JSONObject(read(c));
            try (BufferedReader in = new BufferedReader(
                    new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                for (String data = Events.next(in); data != null; data = Events.next(in)) {
                    JSONObject answer = new JSONObject(data);
                    if (!answer.has("method") && answer.optInt("id") == body.getInt("id")) return answer;
                }
            }
            throw new IOException("the stream ended without an answer");
        } finally {
            c.disconnect();
        }
    }

    private static String read(HttpURLConnection c) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] part = new byte[8192];
        try (InputStream in = c.getInputStream()) {
            for (int n = in.read(part); n > 0; n = in.read(part)) out.write(part, 0, n);
        }
        return out.toString("UTF-8");
    }
}
