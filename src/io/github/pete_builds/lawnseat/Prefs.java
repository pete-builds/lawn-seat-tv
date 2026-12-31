package io.github.pete_builds.lawnseat;

import android.content.Context;
import android.content.SharedPreferences;

/** What was typed on the settings screen. It stays on this device. */
final class Prefs {
    final String site;
    final String server;
    final String player;
    final boolean desktop;

    Prefs(Context c) {
        SharedPreferences p = open(c);
        site = p.getString("site", "");
        server = p.getString("server", "");
        player = p.getString("player", "");
        desktop = p.getBoolean("desktop", true);
    }

    static void save(Context c, String site, String server, String player, boolean desktop) {
        open(c).edit().putString("site", site).putString("server", server)
                .putString("player", player).putBoolean("desktop", desktop).commit();
    }

    private static SharedPreferences open(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }
}
