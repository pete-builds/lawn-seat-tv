package io.github.pete_builds.lawnseat;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONException;

/** A website, full screen, driven by a TV remote, with a live setlist over its video. */
public class MainActivity extends Activity implements Choreographer.FrameCallback {
    private static final String TAG = "LawnSeat";
    private static final long POINTER_MS = 4000;
    /** How soon a second Back counts as "yes, leave". */
    private static final long BACK_MS = 2500;
    private static final long HOLD_MS = 700;
    private static final long REPEAT_MS = 170;
    private static final long SONG_POLL_S = 30;
    /** Every card and panel closes by itself after this long. Back closes them sooner. */
    private static final long CARD_MS = 30000;
    private static final long PILL_MS = 10000;
    /** A live stream can run a minute or two behind the room, so a prompt setlist gives songs away. */
    private static final long SONG_HOLD_MS = 60000;

    /** Some TVs crop the edges of the picture, so cards keep well inside them. */
    private static final int EDGE_X = 80;
    private static final int EDGE_Y = 54;
    private static final int CARD_WIDTH = 640;
    private static final int PANEL_WIDTH = 760;
    private static final int WIDE_WIDTH = 960;
    private static final int SHORT_SET = 10;

    private Prefs prefs;
    /** The on-screen keyboard is up. */
    private boolean typing;
    private boolean backHeld;
    private FrameLayout root;
    private WebView web;
    private Pointer pointer;
    private TextView report;
    private String playerScript;
    private LinearLayout songCard;
    private LinearLayout songList;
    private Burst burst;
    private int cheered = -1;
    private boolean cardUp;
    private TextView pill;
    private boolean pillUp;
    private final Runnable hidePill = this::closePill;
    private boolean listUp;
    private List<Setlist.Song> songs = List.of();
    private ScheduledExecutorService songTimer;
    /** Leaderboard, my picks or everything, down the right side. */
    private LinearLayout side;
    private String sideShows = "";
    private Setlist.Board board;
    private String[] lastCard;
    private boolean cardsOff;
    private boolean arrowDown;
    private boolean arrowHeld;
    private boolean backCloses;
    private final Runnable closeSide = () -> showSide("");
    private int songsSeen;
    private String songsDate = "";
    private volatile String lastSeen = "";
    private final List<Long> arrived = new ArrayList<>();
    private String arrivedDate;
    private final Runnable hideSong = this::closeCard;
    private final Runnable hideList = this::closeList;
    private View fullscreen;
    private WebChromeClient.CustomViewCallback fullscreenCallback;

    private int dx;
    private int dy;
    private long heldSince;
    private long lastFrame;
    private boolean moving;
    /** Free pointer, the backup for things the box cannot reach. Hold OK to switch. */
    private boolean pointerMode;
    private boolean okHeld;
    private long lastMove;
    private long lastBack;
    private int backPress;
    private final Runnable holdOk = this::switchPointer;
    private final Runnable holdBack = () -> {
        backHeld = true;
        startActivity(new Intent(this, SetupActivity.class));
    };
    private final Runnable hideReport = () -> report.setVisibility(View.GONE);
    /** Players drop and retry requests all the time, so speak up only when nothing plays. */
    private final Runnable checkVideo = () -> ask("playing()", answer -> {
        if ("true".equals(answer)) return;
        report.setVisibility(View.VISIBLE);
        report.removeCallbacks(hideReport);
        report.postDelayed(hideReport, 30000);
    });
    private final Runnable hidePointer = this::hideMarker;
    private final Runnable followBox = new Runnable() {
        @Override
        public void run() {
            if (!pointer.hasBox()) return;
            ask("where(" + (fullscreen != null) + ")", MainActivity.this::showBox);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        if (prefs.site.isEmpty()) {
            startActivity(new Intent(this, SetupActivity.class));
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        playerScript = readAsset("player.js") + readAsset("nav.js");
        web = new WebView(this);
        pointer = new Pointer(this);
        root.addView(web, fill());
        root.addView(pointer, fill());
        burst = new Burst(this);
        root.addView(burst, fill());
        songCard = Cards.panel(this);
        root.addView(songCard, corner(Gravity.BOTTOM, CARD_WIDTH, 150)); // Above the player's buttons.
        pill = Cards.pill(this);
        root.addView(pill, corner(Gravity.BOTTOM, WIDE_WIDTH, 150));
        songList = Cards.panel(this);
        root.addView(songList, corner(Gravity.TOP, WIDE_WIDTH, EDGE_Y));
        side = Cards.panel(this);
        root.addView(side, corner(Gravity.TOP, WIDE_WIDTH, EDGE_Y));
        report = new TextView(this);
        report.setTextSize(16);
        report.setTextColor(Color.WHITE);
        report.setBackgroundColor(0xE0701010);
        report.setPadding(32, 20, 32, 20);
        report.setVisibility(View.GONE);
        root.addView(report, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            typing = Build.VERSION.SDK_INT >= 30 && insets.isVisible(WindowInsets.Type.ime());
            // The keyboard moves between the page's boxes by itself, so ours would point at the wrong one.
            if (typing && !pointerMode) hideMarker();
            return v.onApplyWindowInsets(insets);
        });
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        if (prefs.desktop) { // Like "Desktop site" in a phone's browser.
            Matcher m = Pattern.compile("Chrome/(\\d+)").matcher(s.getUserAgentString());
            s.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/" + (m.find() ? m.group(1) : "120") + ".0.0.0 Safari/537.36");
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
        Log.i(TAG, "user agent: " + s.getUserAgentString());
        web.loadUrl(prefs.site);
    }

    // ---- tonight's songs ----

    /** A spot on the right for a box as small as its content, up to a widest size. */
    private FrameLayout.LayoutParams corner(int side, int widest, int bottom) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, side | Gravity.END);
        int left = getResources().getDisplayMetrics().widthPixels - EDGE_X - widest;
        p.setMargins(Math.max(EDGE_X, left), EDGE_Y, EDGE_X, bottom);
        return p;
    }

    private void startSongs() {
        if (songTimer != null || prefs.server.isEmpty()) return;
        songTimer = Executors.newSingleThreadScheduledExecutor();
        Setlist source = new Setlist(prefs.server, prefs.player);
        ScheduledExecutorService timer = songTimer;
        Runnable check = new Runnable() {
            /** When the next held song may show, if a check is already set for then. */
            private long release;

            @Override
            public void run() {
                if (timer.isShutdown()) return; // Set before full screen closed.
                try {
                    String date = Setlist.showDate();
                    List<Setlist.Song> posted = source.songs(date);
                    List<Setlist.Song> songs = posted.subList(0, heard(posted.size(), date));
                    if (songs.size() < posted.size()) {
                        long time = SystemClock.elapsedRealtime();
                        long wait = holdLeft(songs.size());
                        if (release <= time) {
                            release = time + wait;
                            timer.schedule(this, wait, TimeUnit.MILLISECONDS);
                        }
                    }
                    Setlist.Board now = source.board(songs, date); // First: it may fetch newer picks.
                    String key = lastKey(songs, date) + "|" + source.picksId();
                    String about = songs.isEmpty() || key.equals(lastSeen) ? ""
                            : source.details(songs.get(songs.size() - 1), date);
                    runOnUiThread(() -> {
                        if (songTimer != timer) return; // Full screen closed meanwhile.
                        board = now;
                        showSongs(songs, about, date, key);
                    });
                } catch (IOException | JSONException | RuntimeException e) {
                    Log.w(TAG, "songs: " + e);
                }
                if (timer.isShutdown()) source.close();
            }
        };
        timer.scheduleWithFixedDelay(check, 0, SONG_POLL_S, TimeUnit.SECONDS);
        closeSongs = () -> {
            timer.execute(source::close);
            timer.shutdown();
        };
    }

    /** Changes with the last song, also when the setlist is corrected. */
    private static String lastKey(List<Setlist.Song> songs, String date) {
        if (songs.isEmpty()) return "";
        Setlist.Song last = songs.get(songs.size() - 1);
        return date + "|" + songs.size() + "|" + last.set + "|" + last.title;
    }

    /** How many of the posted songs have been held long enough to show. Songs already
     *  posted when the app starts are shown at once. */
    private synchronized int heard(int posted, String date) {
        long now = SystemClock.elapsedRealtime();
        boolean start = !date.equals(arrivedDate);
        if (start) arrived.clear();
        arrivedDate = date;
        while (arrived.size() > posted) arrived.remove(arrived.size() - 1);
        while (arrived.size() < posted) arrived.add(start ? now - SONG_HOLD_MS : now);
        int count = 0;
        while (count < posted && now - arrived.get(count) >= SONG_HOLD_MS) count++;
        return count;
    }

    private synchronized long holdLeft(int song) {
        return Math.max(0, arrived.get(song) + SONG_HOLD_MS - SystemClock.elapsedRealtime()) + 50;
    }

    private Runnable closeSongs;

    private void stopSongs() {
        if (songTimer == null) return;
        closeSongs.run();
        songTimer = null;
        closeAll();
    }

    // ---- the panel down the right side ----

    /** Opens "leaders", "mine" or "all". The same one again, or "", closes it. */
    private void showSide(String what) {
        side.removeCallbacks(closeSide);
        sideShows = what.equals(sideShows) ? "" : what;
        Cards.show(side, !sideShows.isEmpty());
        if (sideShows.isEmpty()) return;
        closeList();
        closeCard();
        closePill();
        fillSide();
        side.postDelayed(closeSide, CARD_MS);
    }

    private void fillSide() {
        // A long show has a lot to list, so shrink the text until it fits.
        int room = root.getHeight() - EDGE_Y * 2;
        boolean all = sideShows.equals("all");
        int width = all && songs.size() <= SHORT_SET ? PANEL_WIDTH : WIDE_WIDTH;
        side.getLayoutParams().width = all ? width : ViewGroup.LayoutParams.WRAP_CONTENT;
        for (float size = 16; size >= 9; size -= 0.5f) {
            side.removeAllViews();
            fillSide(size);
            side.measure(View.MeasureSpec.makeMeasureSpec(width,
                    all ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            if (side.getMeasuredHeight() <= room) break;
        }
    }

    private void fillSide(float size) {
        boolean all = sideShows.equals("all");
        if (all && lastCard != null) {
            Cards.section(side, "Last song:", size);
            Cards.headline(side, lastCard[1], size * 1.3f);
            if (!lastCard[2].isEmpty()) Cards.quiet(side, lastCard[2].replace("\n", ".  "), size);
        }
        if (all) addSetlist(side, size);
        if (all || sideShows.equals("leaders")) {
            Cards.section(side, "Leaderboard:", size);
            if (board == null) {
                Cards.quiet(side, "The picks have not loaded yet", size);
            } else {
                addLeaders(side, board, size, board.scores.size(),
                        !all ? 1 : songs.size() <= SHORT_SET ? 2 : 3);
                if (!board.noPoints.isEmpty()) {
                    Cards.quiet(side, "No points yet: " + String.join(", ", board.noPoints), size * 0.9f,
                            all ? Integer.MAX_VALUE : 460);
                }
            }
        }
        if (all || sideShows.equals("mine")) {
            Cards.section(side, "My picks:", size);
            if (board == null || board.mine.isEmpty()) {
                Cards.quiet(side, board == null ? "The picks have not loaded yet" : "No picks for tonight", size);
                return;
            }
            List<LinearLayout> rows = new ArrayList<>();
            for (Map.Entry<String, Boolean> pick : board.mine.entrySet()) {
                rows.add(Cards.row(side, (pick.getValue() ? "\u2713 " : "") + pick.getKey(), "", size,
                        pick.getValue() ? Cards.ACCENT : Cards.TEXT));
            }
            Cards.rows(side, rows, all ? 2 : 1);
        }
    }

    private static void addLeaders(LinearLayout to, Setlist.Board b, float size, int most, int columns) {
        List<LinearLayout> rows = new ArrayList<>();
        for (int i = 0; i < Math.min(most, b.scores.size()); i++) {
            String pad = i < 9 && Math.min(most, b.scores.size()) > 9 ? "\u2007" : ""; // As wide as a digit.
            rows.add(Cards.row(to, pad + (i + 1) + "  " + b.scores.get(i).getKey(),
                    b.scores.get(i).getValue() + (columns == 1 ? " pts" : ""), size, Cards.TEXT));
        }
        Cards.rows(to, rows, columns);
    }

    private void addSetlist(LinearLayout to, float size) {
        Cards.section(to, "Set list:", size);
        if (songs.isEmpty()) Cards.quiet(to, "No songs yet", size);
        for (int i = 0; i < songs.size();) {
            String set = songs.get(i).set;
            StringBuilder line = new StringBuilder();
            for (; i < songs.size() && songs.get(i).set.equals(set); i++) {
                Setlist.Song s = songs.get(i);
                line.append(s.title);
                boolean more = i + 1 < songs.size() && songs.get(i + 1).set.equals(set);
                if (more) line.append(s.segue.endsWith(">") ? "\u00a0" + s.segue + " " : ", ");
            }
            Cards.named(to, set, line, size);
        }
    }

    /** Held arrows over a full screen video. */
    private void hold(int x, int y) {
        if (prefs.server.isEmpty()) {
            noServer();
        } else if (y > 0) {
            showSide("leaders");
        } else if (x < 0) {
            showSide("mine");
        } else if (x > 0) {
            cardsOff = !cardsOff;
            if (cardsOff) closePill();
            Toast.makeText(this, cardsOff ? "New song names off" : "New song names on", Toast.LENGTH_SHORT).show();
        } else if (lastCard != null) {
            closeAll();
            hideMarker();
            showCard(lastCard[0], lastCard[1], lastCard[2], board);
        } else {
            Toast.makeText(this, "No songs yet tonight", Toast.LENGTH_SHORT).show();
        }
    }

    private void noServer() {
        Toast.makeText(this, "For songs, add a setlist server: leave full screen, then hold Back",
                Toast.LENGTH_LONG).show();
    }

    private void showSongs(List<Setlist.Song> songs, String about, String date, String key) {
        if (!date.equals(songsDate)) { // A new show day.
            songsDate = date;
            songsSeen = 0;
            cheered = -1;
        }
        this.songs = songs;
        Log.i(TAG, "songs so far: " + songs.size());
        // Songs from before the app started get no cheer.
        if (cheered < 0 || cheered > songs.size()) cheered = songs.size();
        if (songs.isEmpty()) {
            songsSeen = 0;
            lastCard = null;
            lastSeen = "";
            closeList();
            if (!sideShows.isEmpty()) fillSide();
            return;
        }
        songList.removeAllViews();
        addSetlist(songList, 16);
        Setlist.Song now = songs.get(songs.size() - 1);
        if (!key.equals(lastSeen)) lastCard = new String[] {now.set, now.title, about};
        lastSeen = key;
        if (songs.size() > songsSeen && !cardsOff && !sideShows.equals("all")) showPill(now);
        songsSeen = songs.size();
        if (cheered < songs.size() && !cardsOff) cheer(songs.subList(cheered, songs.size()));
        cheered = songs.size();
        if (!sideShows.isEmpty()) fillSide();
    }

    private void showCard(String set, String title, String about, Setlist.Board game) {
        songCard.removeAllViews();
        Cards.section(songCard, set, 15);
        Cards.headline(songCard, title, 24);
        if (!about.isEmpty()) Cards.quiet(songCard, about, 16, 520);
        if (game != null && !game.scores.isEmpty()) {
            Cards.section(songCard, "Leaders:", 15);
            addLeaders(songCard, game, 16, 3, 1);
        }
        cardUp = true;
        Cards.show(songCard, true);
        songCard.removeCallbacks(hideSong);
        songCard.postDelayed(hideSong, CARD_MS);
        songCard.post(() -> {
            if (cardUp && songList.getBottom() > songCard.getTop()) closeList(); // No room for both.
        });
    }

    /** The last song's pill again, with its cheer if it had one. */
    private void replaySong() {
        if (songs.isEmpty()) {
            Toast.makeText(this, "No songs yet tonight", Toast.LENGTH_SHORT).show();
            return;
        }
        Setlist.Song last = songs.get(songs.size() - 1);
        closeAll();
        showPill(last);
        cheer(List.of(last));
    }

    /** Fireworks when a song is my pick, a balloon for each other player who picked it. */
    private void cheer(List<Setlist.Song> fresh) {
        if (fullscreen == null || board == null) return;
        Set<String> who = new LinkedHashSet<>();
        for (Setlist.Song s : fresh) who.addAll(board.winners(s));
        boolean mine = who.remove(prefs.player);
        Log.i(TAG, "cheer: mine " + mine + ", others " + who);
        if (mine || !who.isEmpty()) burst.go(mine, new ArrayList<>(who));
    }

    private void showPill(Setlist.Song song) {
        closeCard();
        pill.setText(song.title);
        pillUp = true;
        Cards.show(pill, true);
        pill.removeCallbacks(hidePill);
        pill.postDelayed(hidePill, PILL_MS);
    }

    private void closePill() {
        pillUp = false;
        pill.removeCallbacks(hidePill);
        Cards.show(pill, false);
    }

    private void closeCard() {
        cardUp = false;
        songCard.removeCallbacks(hideSong);
        Cards.show(songCard, false);
    }

    private void openList() {
        if (fullscreen == null || songs.isEmpty() || !sideShows.isEmpty()) return;
        listUp = true;
        Cards.show(songList, true);
        songList.removeCallbacks(hideList);
        songList.postDelayed(hideList, CARD_MS);
        if (cardUp && songList.getBottom() > songCard.getTop()) closeCard(); // No room for both.
        if (songList.getBottom() > pill.getTop()) closePill();
    }

    private void closeList() {
        listUp = false;
        songList.removeCallbacks(hideList);
        Cards.show(songList, false);
    }

    private void closeAll() {
        burst.stop();
        closePill();
        closeCard();
        closeList();
        showSide("");
    }

    private String readAsset(String name) {
        try (InputStream in = getAssets().open(name)) {
            byte[] data = new byte[in.available()];
            int read = in.read(data);
            return new String(data, 0, read, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("missing asset " + name, e);
        }
    }

    private static FrameLayout.LayoutParams fill() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && e.getRepeatCount() == 0;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return arrow(e, -1, 0);
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return arrow(e, 1, 0);
            case KeyEvent.KEYCODE_DPAD_UP:
                return arrow(e, 0, -1);
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return arrow(e, 0, 1);
            case KeyEvent.KEYCODE_DPAD_CENTER:
                ok(e, first);
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (first || !down) pointer.removeCallbacks(holdBack);
                if (first) {
                    backHeld = false;
                    if (fullscreen == null) pointer.postDelayed(holdBack, HOLD_MS);
                }
                if (backHeld) return true;
                // The web player would take Back first and leave full screen.
                if (first) backCloses = pillUp || cardUp || listUp || !sideShows.isEmpty();
                if (!backCloses) return super.dispatchKeyEvent(e);
                if (first) closeAll();
                return true;
            case KeyEvent.KEYCODE_MENU:
                if (first) startActivity(new Intent(this, SetupActivity.class));
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (first) media("v.paused?v.play():v.pause()");
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                if (first) media("v.play()");
                return true;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_STOP:
                if (first) media("v.pause()");
                return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (first) ask("skip(-1)", null);
                return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (first) ask("skip(1)", null);
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    // ---- the box that jumps between buttons ----

    private void ask(String call, ValueCallback<String> answer) {
        web.evaluateJavascript("window.__tvNav?__tvNav." + call + ":''", answer);
    }

    private boolean arrow(KeyEvent e, int x, int y) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && e.getRepeatCount() == 0;
        if (pointerMode) return steer(down, first, x, y);
        if (fullscreen != null) {
            // A press acts on release, so that holding can mean something else.
            if (first) {
                arrowDown = true;
                arrowHeld = false;
            } else if (down && arrowDown && !arrowHeld) {
                arrowHeld = true;
                hold(x, y);
            } else if (!down) {
                if (arrowDown && !arrowHeld) {
                    if (!pointer.hasBox() && x != 0) ask("skip(" + x + ")", null);
                    else if (!pointer.hasBox() && y > 0 && !prefs.server.isEmpty()) replaySong();
                    else {
                        if (!sideShows.isEmpty()) showSide(""); // The setlist takes its place.
                        go(x, y);
                    }
                }
                arrowDown = false;
            }
            return true;
        }
        arrowDown = false;
        if (!down) return true;
        long now = SystemClock.uptimeMillis();
        if (!first && now - lastMove < REPEAT_MS) return true;
        lastMove = now;
        go(x, y);
        return true;
    }

    private void go(int x, int y) {
        String way = x < 0 ? "left" : x > 0 ? "right" : y < 0 ? "up" : "down";
        ask("move('" + way + "')", answer -> {
            if ("\"edge\"".equals(answer)) {
                if (y != 0) scroll(-y * 3);
                keepMarker();
            } else {
                showBox(answer);
                // Some players have no buttons the box can find. The setlist opens all the same.
                if (y < 0 && fullscreen != null && !pointerMode) openList();
            }
        });
    }

    private void showBox(String answer) {
        String[] n = answer == null ? new String[0] : answer.replace("\"", "").split(",");
        pointer.removeCallbacks(followBox);
        if (pointerMode) return;
        if (n.length != 4 || typing) {
            hideMarker();
            return;
        }
        boolean fresh = !pointer.hasBox();
        boolean moved = pointer.setBox(Float.parseFloat(n[0]), Float.parseFloat(n[1]),
                Float.parseFloat(n[2]), Float.parseFloat(n[3]));
        if (fresh || moved) keepMarker();
        pointer.postDelayed(followBox, 250);
    }

    private void ok(KeyEvent e, boolean first) {
        if (first) {
            okHeld = false;
            pointer.postDelayed(holdOk, HOLD_MS);
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) return;
        pointer.removeCallbacks(holdOk);
        if (!okHeld) {
            if (pointer.getVisibility() == View.VISIBLE) {
                tap();
            } else if (fullscreen != null) {
                media("v.paused?v.play():v.pause()");
            } else {
                ask("move('down')", this::showBox);
            }
        }
    }

    private void switchPointer() {
        okHeld = true;
        if (fullscreen != null && !pointerMode) { // Everything about the show, on or off.
            if (prefs.server.isEmpty()) {
                noServer();
                return;
            }
            hideMarker();
            showSide("all");
            return;
        }
        pointerMode = !pointerMode;
        hideMarker();
        if (pointerMode) showPointer();
        Toast.makeText(this, pointerMode ? "Free pointer on. Hold OK to go back."
                : "Free pointer off", Toast.LENGTH_SHORT).show();
    }

    private void hideMarker() {
        pointer.setVisibility(View.INVISIBLE);
        pointer.clearBox();
        ask("clear()", null);
    }

    // ---- free pointer ----

    private boolean steer(boolean down, boolean first, int x, int y) {
        if (first) {
            dx = x;
            dy = y;
            heldSince = SystemClock.uptimeMillis();
            showPointer();
            pointer.move(x * 12, y * 12);
            if (!moving) {
                moving = true;
                lastFrame = 0;
                Choreographer.getInstance().postFrameCallback(this);
            }
        } else if (!down && dx == x && dy == y) {
            moving = false;
        }
        return true;
    }

    @Override
    public void doFrame(long nanos) {
        if (!moving) return;
        if (lastFrame != 0) {
            float seconds = Math.min(0.05f, (nanos - lastFrame) / 1e9f);
            float held = Math.min(1f, (SystemClock.uptimeMillis() - heldSince) / 900f);
            float step = (300 + 1100 * held) * seconds;
            boolean stuck = !pointer.move(dx * step, dy * step);
            if (stuck && dy != 0) scroll(-dy * seconds * 12);
            showPointer();
        }
        lastFrame = nanos;
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void showPointer() {
        pointer.clearBox();
        keepMarker();
    }

    /** Shows the box or pointer. Over a full screen video it goes away by itself. */
    private void keepMarker() {
        pointer.setVisibility(View.VISIBLE);
        openList();
        pointer.removeCallbacks(hidePointer);
        if (fullscreen != null) pointer.postDelayed(hidePointer, POINTER_MS);
    }

    private View target() {
        return fullscreen != null ? fullscreen : web;
    }

    private void tap() {
        keepMarker();
        View view = target();
        long start = SystemClock.uptimeMillis();
        float x = pointer.x;
        float y = pointer.y;
        touch(view, MotionEvent.ACTION_DOWN, start, x, y);
        view.postDelayed(() -> touch(view, MotionEvent.ACTION_UP, start, x, y), 60);
    }

    private static void touch(View view, int action, long start, float x, float y) {
        MotionEvent e = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        view.dispatchTouchEvent(e);
        e.recycle();
    }

    private void scroll(float amount) {
        MotionEvent.PointerProperties p = new MotionEvent.PointerProperties();
        p.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords c = new MotionEvent.PointerCoords();
        c.x = pointer.x;
        c.y = pointer.y;
        c.setAxisValue(MotionEvent.AXIS_VSCROLL, amount);
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 1,
                new MotionEvent.PointerProperties[] {p}, new MotionEvent.PointerCoords[] {c},
                0, 0, 1, 1, 0, 0, InputDevice.SOURCE_MOUSE, 0);
        target().dispatchGenericMotionEvent(e);
        e.recycle();
    }

    /** Runs one statement on the video in use. */
    private void media(String statement) {
        web.evaluateJavascript("(function(){var v=window.__tvNav?__tvNav.media():document.querySelector('video,audio');if(!v)return 'none';"
                + statement + ";return 'ok'})()", r -> Log.i(TAG, "media: " + r));
    }

    /** Shows why the video failed. Host and file type only: full links can carry tokens. */
    private void explain(Uri url, String why) {
        String path = String.valueOf(url.getPath());
        String file = path.substring(path.lastIndexOf('/') + 1);
        String type = file.contains(".") ? file.substring(file.lastIndexOf('.')) : "";
        boolean video = type.matches("\\.(m3u8|mpd|ts|m4s|mp4|key)")
                || path.contains("license") || path.contains("widevine");
        Log.w(TAG, "request failed: " + why + " " + url.getHost() + " " + type);
        if (video) {
            String text = "Video request failed: " + why + "\n" + url.getHost() + "  " + file
                    + "\nThe website did not send this video.";
            Log.w(TAG, text);
            report.setText(text);
            report.removeCallbacks(checkVideo);
            report.postDelayed(checkVideo, 4000);
        }
    }

    // ---- lifecycle ----

    @Override
    public void onBackPressed() {
        if (fullscreen != null) {
            leaveFullscreen();
        } else if (web.canGoBack()) {
            pageBack();
        } else if (SystemClock.uptimeMillis() - lastBack < BACK_MS) {
            finish();
        } else {
            lastBack = SystemClock.uptimeMillis();
            Toast.makeText(this, "Press Back again to close. Hold Back for settings.", Toast.LENGTH_SHORT).show();
        }
    }

    /** Asks before dropping a typed password. A page too busy to answer does not hold Back up. */
    private void pageBack() {
        int press = ++backPress;
        Runnable leave = () -> {
            if (press != backPress) return; // Already answered.
            backPress++;
            lastBack = 0;
            web.goBack();
        };
        pointer.postDelayed(leave, 400);
        ask("unsent()", typed -> {
            if (press != backPress) return;
            if (!"true".equals(typed) || SystemClock.uptimeMillis() - lastBack < BACK_MS) {
                leave.run();
                return;
            }
            backPress++;
            lastBack = SystemClock.uptimeMillis();
            Toast.makeText(this, "Press Back again to leave this page and clear the password.",
                    Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) moving = false;
    }

    @Override
    protected void onPause() {
        moving = false;
        stopSongs();
        if (web != null) {
            web.onPause();
            CookieManager.getInstance().flush();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        if (fullscreen != null) startSongs();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            root.removeAllViews();
            web.destroy();
        }
        super.onDestroy();
    }

    private void leaveFullscreen() {
        if (fullscreen == null) return;
        root.removeView(fullscreen);
        fullscreen = null;
        fullscreenCallback.onCustomViewHidden();
        fullscreenCallback = null;
        hideMarker();
        stopSongs();
    }

    private class Client extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            return !"https".equals(r.getUrl().getScheme());
        }

        /** Forms skip the check above, so stop every unprotected request here, before it is sent. */
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            if (!"http".equalsIgnoreCase(r.getUrl().getScheme())) return null;
            Log.w(TAG, "blocked http to " + r.getUrl().getHost());
            return new WebResourceResponse("text/plain", "utf-8", 403, "Blocked", Map.of(),
                    new ByteArrayInputStream("Blocked: this address is not https.".getBytes(StandardCharsets.UTF_8)));
        }

        @Override
        public void onPageStarted(WebView v, String url, Bitmap icon) {
            Log.i(TAG, "page: " + Uri.parse(url).getHost());
            if (!pointerMode) hideMarker();
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            v.evaluateJavascript(playerScript, null);
        }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            explain(r.getUrl(), String.valueOf(e.getDescription()));
            if (r.isForMainFrame()) {
                Toast.makeText(MainActivity.this, "Could not load the page: " + e.getDescription()
                        + ". Hold Back for settings.", Toast.LENGTH_LONG).show();
            }
        }

        @Override
        public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse a) {
            explain(r.getUrl(), "HTTP " + a.getStatusCode());
        }

        @Override
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            Log.e(TAG, "web page process ended, crashed=" + d.didCrash());
            recreate();
            return true;
        }
    }

    private class Chrome extends WebChromeClient {
        /** Android's own placeholder is a grainy play icon that looks broken. Show black. */
        @Override
        public Bitmap getDefaultVideoPoster() {
            Bitmap black = Bitmap.createBitmap(16, 9, Bitmap.Config.ARGB_8888);
            black.eraseColor(Color.BLACK);
            return black;
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            if (fullscreen != null) {
                callback.onCustomViewHidden();
                return;
            }
            fullscreen = view;
            fullscreenCallback = callback;
            root.addView(view, root.indexOfChild(pointer), fill());
            hideMarker();
            startSongs();
            Log.i(TAG, "full screen on");
        }

        @Override
        public void onHideCustomView() {
            leaveFullscreen();
        }

        @Override
        public void onPermissionRequest(PermissionRequest r) {
            // Standard copy-protected playback, as in any browser. Never camera or microphone.
            String host = String.valueOf(r.getOrigin().getHost());
            boolean secure = "https".equals(r.getOrigin().getScheme());
            for (String wanted : r.getResources()) {
                if (secure && PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID.equals(wanted)) {
                    Log.i(TAG, "protected playback allowed for " + host);
                    r.grant(new String[] {wanted});
                    return;
                }
            }
            r.deny();
        }

        @Override
        public boolean onConsoleMessage(ConsoleMessage m) {
            if ("lawn-seat:fullscreen".equals(m.message())) {
                web.requestFocus();
                web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_F12));
                web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_F12));
                return true;
            }
            if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                // Links can carry sign-in tokens, so cut them out of the log.
                String text = m.message().replaceAll("https?://\\S+", "<link>");
                Log.w(TAG, "page error: " + text);
                if (text.contains("CORS policy")) {
                    Toast.makeText(MainActivity.this, "Blocked by the video server (CORS)",
                            Toast.LENGTH_LONG).show();
                }
            }
            return true;
        }
    }

    /** Draws the box around the chosen button, or the free pointer. Never takes touches. */
    private static class Pointer extends View {
        float x = -1;
        float y = -1;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);

        Pointer(Context c) {
            super(c);
            setVisibility(INVISIBLE);
            fillPaint.setColor(0xCC8FB8FF);
            ring.setColor(Color.BLACK);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(3);
            line.setStyle(Paint.Style.STROKE);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            if (x < 0) {
                x = w / 2f;
                y = h / 2f;
            }
        }

        boolean hasBox() {
            return !box.isEmpty();
        }

        void clearBox() {
            box.setEmpty();
            invalidate();
        }

        /** Puts the box on a button and aims the tap at its middle. Returns true if it moved. */
        boolean setBox(float left, float top, float right, float bottom) {
            RectF next = new RectF(left, top, right, bottom);
            if (next.equals(box)) return false;
            box.set(next);
            x = box.centerX();
            y = box.centerY();
            invalidate();
            return true;
        }

        /** Returns false when the pointer is already against the edge. */
        boolean move(float mx, float my) {
            float nx = Math.max(2, Math.min(getWidth() - 3, x + mx));
            float ny = Math.max(2, Math.min(getHeight() - 3, y + my));
            boolean moved = nx != x || ny != y;
            x = nx;
            y = ny;
            invalidate();
            return moved;
        }

        @Override
        protected void onDraw(Canvas c) {
            if (hasBox()) {
                // Dark line under a light one, so it shows on any background.
                RectF r = new RectF(box);
                r.inset(-5, -5);
                r.intersect(5, 5, getWidth() - 5, getHeight() - 5);
                line.setColor(Color.BLACK);
                line.setStrokeWidth(10);
                c.drawRoundRect(r, 10, 10, line);
                line.setColor(Cards.ACCENT);
                line.setStrokeWidth(6);
                c.drawRoundRect(r, 10, 10, line);
                return;
            }
            c.drawCircle(x, y, 14, fillPaint);
            c.drawCircle(x, y, 14, ring);
        }
    }
}
