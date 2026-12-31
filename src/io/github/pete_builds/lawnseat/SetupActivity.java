package io.github.pete_builds.lawnseat;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import org.json.JSONException;

/** Asks for the website and, if wanted, the setlist server. Opens first, and when Back is held. */
public class SetupActivity extends Activity {
    private EditText site;
    private EditText server;
    private EditText player;
    private CheckBox desktop;
    private TextView message;
    private Button save;
    private String failedServer;
    private boolean backPressed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(px(48), px(28), px(48), px(28));
        form.addView(text(getString(R.string.app_name), 28, Cards.TEXT));
        Prefs now = new Prefs(this);
        int address = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI;
        site = field(form, "Website to open", "example.com", now.site, address);
        server = field(form, "Setlist server (optional)", "setlists.example.com/mcp", now.server, address);
        player = field(form, "Your player name in the setlist game (optional)", "", now.player,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        desktop = new CheckBox(this);
        desktop.setText("Desktop site (best for a big screen)");
        desktop.setTextSize(16);
        desktop.setChecked(now.desktop);
        form.addView(desktop, row(14));
        message = text("", 15, 0xFFFF9AA5);
        form.addView(message, row(4));
        save = new Button(this);
        save.setText("Save and open");
        save.setOnClickListener(v -> check());
        LinearLayout.LayoutParams wide = row(8);
        wide.width = px(220);
        form.addView(save, wide);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form, new ScrollView.LayoutParams(px(640),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        setContentView(scroll);
        if (now.site.isEmpty()) site.requestFocus();
        else save.requestFocus();
    }

    /** The held Back that opened this screen is still down. Its release must not close it. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) backPressed = true;
            if (!backPressed) return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private void check() {
        String where = Address.site(site.getText().toString());
        if (where == null) {
            message.setText("That website address does not look right. It must be an https address.");
            site.requestFocus();
            return;
        }
        String typed = server.getText().toString().trim();
        String songs = typed.isEmpty() ? "" : Address.server(typed);
        if (songs == null) {
            message.setText("That setlist address does not look right. Plain http works only on your home network.");
            server.requestFocus();
            return;
        }
        if (songs.isEmpty() || songs.equals(failedServer)) {
            finishWith(where, songs, "");
            return;
        }
        save.setEnabled(false);
        message.setText("Checking the setlist server\u2026");
        new Thread(() -> {
            Setlist source = new Setlist(songs, "");
            String good = null;
            try {
                int count = source.songs(Setlist.showDate()).size();
                good = count == 0 ? "Setlist server works. No songs tonight yet."
                        : "Setlist server works. Songs tonight: " + count;
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w("LawnSeat", "server check: " + e);
            }
            source.close();
            String result = good;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                save.setEnabled(true);
                if (result != null) {
                    finishWith(where, songs, result);
                    return;
                }
                failedServer = songs;
                message.setText("The setlist server did not answer. Check the address, or save anyway.");
                save.setText("Save anyway");
                save.requestFocus();
            });
        }).start();
    }

    private void finishWith(String where, String songs, String note) {
        Prefs.save(this, where, songs, player.getText().toString().trim(), desktop.isChecked());
        if (!note.isEmpty()) Toast.makeText(this, note, Toast.LENGTH_LONG).show();
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    private EditText field(LinearLayout form, String label, String hint, String value, int type) {
        form.addView(text(label, 15, Cards.SOFT), row(12));
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setInputType(type);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(18);
        form.addView(e, row(0));
        return e;
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private LinearLayout.LayoutParams row(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = px(top);
        return p;
    }

    private int px(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
