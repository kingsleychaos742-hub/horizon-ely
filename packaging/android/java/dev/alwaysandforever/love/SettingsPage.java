package dev.alwaysandforever.love;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.text.DateFormat;
import java.util.Date;

/**
 * Settings: the Ely.by accounts (add, use, refresh, remove: the PC's "Manage accounts"), the game
 * options the game takes as arguments (--render-distance, and extra arguments as the PC
 * launcher's "Game arguments"), keeping the screen on, and the last run's log with Copy, for
 * finding out why a start failed.
 */
final class SettingsPage {
    private static final int MAX_DISTANCE = 32;
    private final LauncherActivity a;
    private final Ui ui;
    private TextView logView;
    private TextView logInfo;

    SettingsPage(LauncherActivity a) {
        this.a = a;
        this.ui = a.ui;
    }

    View build() {
        ScrollView scroll = new ScrollView(a);
        LinearLayout list = ui.column();
        scroll.addView(list);
        accounts(list);
        game(list);
        launcher(list);
        logs(list);
        about(list);
        return scroll;
    }

    // ------------------------------------------------------------------ accounts

    private void accounts(LinearLayout list) {
        list.addView(ui.heading("Ely.by accounts"));
        Accounts.Account active = a.accounts.active();
        for (final Accounts.Account acc : a.accounts.list()) {
            boolean on = active != null && active.uuid.equals(acc.uuid);
            LinearLayout row = ui.card();
            if (on) row.setBackground(ui.round(0x664C2A85, 12, Ui.PILL_EDGE));
            ImageView face = new ImageView(a);
            face.setScaleType(ImageView.ScaleType.FIT_XY);
            a.images.face(face, acc.name, 64);
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40));
            fp.rightMargin = ui.dp(12);
            row.addView(face, fp);
            LinearLayout text = ui.column();
            text.addView(ui.oneLine(ui.bold(acc.name, 16, Color.WHITE)));
            LinearLayout line = ui.row();
            line.addView(ui.dot(acc.needsSignIn ? Ui.WARN : Ui.ONLINE, 8));
            line.addView(ui.text(acc.needsSignIn ? "Sign in again" : (on ? "Plays  \u00B7  Ely.by" : "Ely.by"), 12,
                    acc.needsSignIn ? Ui.WARN : Ui.LAVENDER));
            text.addView(line);
            row.addView(text, ui.weight());

            HorizontalScrollView buttonsScroll = new HorizontalScrollView(a);
            buttonsScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout buttons = ui.row();
            if (!on) {
                Button use = ui.button("Use", Ui.Kind.PRIMARY);
                use.setOnClickListener(v -> {
                    a.accounts.setActive(acc.uuid);
                    a.go(LauncherActivity.Page.SETTINGS);
                });
                buttons.addView(use, ui.margins(ui.wrap(), 0, 0, 6, 0));
            }
            if (acc.needsSignIn) {
                Button again = ui.button("Sign in", Ui.Kind.PRIMARY);
                again.setOnClickListener(v -> a.signInDialog(acc));
                buttons.addView(again, ui.margins(ui.wrap(), 0, 0, 6, 0));
            } else {
                final Button refresh = ui.button("Refresh", Ui.Kind.GLASS);
                refresh.setOnClickListener(v -> {
                    refresh.setEnabled(false);
                    refresh.setText("\u2026");
                    new Thread(() -> {
                        final String problem = a.accounts.refresh(acc);
                        a.runOnUiThread(() -> {
                            a.toast(problem == null ? acc.name + " is signed in." : problem);
                            a.go(LauncherActivity.Page.SETTINGS);
                        });
                    }).start();
                });
                buttons.addView(refresh, ui.margins(ui.wrap(), 0, 0, 6, 0));
            }
            Button remove = ui.button("Remove", Ui.Kind.DANGER);
            remove.setOnClickListener(v -> a.confirm("Remove " + acc.name + "?",
                    "It is signed out and taken off this phone. Sign in again to play as it.", "Remove", () -> {
                        a.accounts.remove(acc);
                        a.go(LauncherActivity.Page.SETTINGS);
                    }));
            buttons.addView(remove);
            buttonsScroll.addView(buttons);
            row.addView(buttonsScroll);
            list.addView(row, ui.margins(ui.fill(), 0, 0, 0, 8));
        }
        Button add = ui.button(a.accounts.list().isEmpty() ? "Sign in with Ely.by" : "Add another account", Ui.Kind.GLASS);
        add.setOnClickListener(v -> a.signInDialog(null));
        list.addView(add, ui.wrap());
    }

    // ------------------------------------------------------------------ game

    private void game(LinearLayout list) {
        list.addView(ui.heading("Game"));
        LinearLayout card = ui.card();
        card.setOrientation(LinearLayout.VERTICAL);

        int distance = a.prefs.getInt("renderDistance", 0);
        LinearLayout head = ui.row();
        LinearLayout labels = ui.column();
        labels.addView(ui.bold("Render distance", 15, Color.WHITE));
        final TextView value = ui.text(distanceText(distance), 13, Ui.LAVENDER);
        labels.addView(value);
        head.addView(labels, ui.weight());
        final Switch own = new Switch(a);
        own.setText("Set here  ");
        own.setTextColor(Ui.LAVENDER);
        own.setChecked(distance >= 2);
        head.addView(own);
        card.addView(head, ui.fill());
        final SeekBar bar = new SeekBar(a);
        bar.setMax(MAX_DISTANCE - 2);
        bar.setProgress(Math.max(0, (distance >= 2 ? distance : 8) - 2));
        bar.setEnabled(distance >= 2);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                a.prefs.edit().putInt("renderDistance", progress + 2).apply();
                value.setText(distanceText(progress + 2));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        own.setOnCheckedChangeListener((b, checked) -> {
            int d = checked ? bar.getProgress() + 2 : 0;
            a.prefs.edit().putInt("renderDistance", d).apply();
            bar.setEnabled(checked);
            value.setText(distanceText(d));
        });
        card.addView(bar, ui.margins(ui.fill(), 0, 6, 0, 10));

        card.addView(ui.bold("Game arguments", 15, Color.WHITE));
        card.addView(ui.text("Extra arguments for the game, passed through as-is (quotes group a word with spaces). "
                + "Applies the next time the game starts.", 12, Ui.LAVENDER));
        final EditText args = ui.textField("For example --creative");
        args.setText(a.prefs.getString("gameArgs", ""));
        args.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                a.prefs.edit().putString("gameArgs", s.toString()).apply();
            }
        });
        card.addView(args, ui.margins(ui.fill(), 0, 6, 0, 0));
        list.addView(card, ui.fill());
    }

    private static String distanceText(int d) {
        return d >= 2 ? d + " chunks (passed as --render-distance)" : "The game's own setting (Options > Video)";
    }

    // ------------------------------------------------------------------ launcher

    private void launcher(LinearLayout list) {
        list.addView(ui.heading("Launcher"));
        LinearLayout card = ui.card();
        LinearLayout text = ui.column();
        text.addView(ui.bold("Keep the screen on", 15, Color.WHITE));
        text.addView(ui.text("While this launcher is open (the game always keeps it on).", 12, Ui.LAVENDER));
        card.addView(text, ui.weight());
        Switch keep = new Switch(a);
        keep.setChecked(a.prefs.getBoolean("keepScreenOn", false));
        keep.setOnCheckedChangeListener((b, on) -> {
            a.prefs.edit().putBoolean("keepScreenOn", on).apply();
            if (on) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
        card.addView(keep);
        list.addView(card, ui.fill());
    }

    // ------------------------------------------------------------------ logs

    private void logs(LinearLayout list) {
        list.addView(ui.heading("Logs"));
        LinearLayout card = ui.card();
        card.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = ui.row();
        LinearLayout text = ui.column();
        text.addView(ui.bold("Last run (last-run.log)", 15, Color.WHITE));
        logInfo = ui.text("", 12, Ui.LAVENDER);
        text.addView(logInfo);
        head.addView(text, ui.weight());
        Button reload = ui.button("Reload", Ui.Kind.GLASS);
        reload.setOnClickListener(v -> loadLog());
        head.addView(reload, ui.margins(ui.wrap(), 0, 0, 6, 0));
        Button copy = ui.button("Copy", Ui.Kind.PRIMARY);
        copy.setOnClickListener(v -> {
            File log = new File(a.getFilesDir(), "last-run.log");
            String all = LauncherActivity.readFileQuiet(log);
            if (all.isEmpty()) a.toast("The log is empty.");
            else a.copy("Always and Forever last-run.log", all);
        });
        head.addView(copy);
        card.addView(head, ui.fill());

        ScrollView box = new ScrollView(a);
        box.setBackground(ui.round(0xCC07050F, 10, Ui.ROW_EDGE));
        box.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        HorizontalScrollView wide = new HorizontalScrollView(a);
        logView = ui.text("", 11, 0xFFE4DEFA);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        wide.addView(logView);
        box.addView(wide);
        card.addView(box, ui.margins(new LinearLayout.LayoutParams(-1, ui.dp(300)), 0, 10, 0, 0));
        list.addView(card, ui.fill());
        loadLog();
        final ScrollView scroller = box;
        box.post(() -> scroller.fullScroll(View.FOCUS_DOWN));
    }

    private void loadLog() {
        File log = new File(a.getFilesDir(), "last-run.log");
        if (!log.isFile()) {
            logInfo.setText("No run yet.");
            logView.setText("The game writes its output here each time it starts.");
            return;
        }
        String all = LauncherActivity.readFileQuiet(log);
        logInfo.setText(Ui.bytes(log.length()) + "  \u00B7  "
                + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(log.lastModified())));
        // A TextView slows down with megabytes of text: the end is what explains a failure.
        final int keep = 60000;
        logView.setText(all.length() > keep ? "\u2026 (start cut: Copy takes the whole log)\n" + all.substring(all.length() - keep) : all);
    }

    // ------------------------------------------------------------------ about

    private void about(LinearLayout list) {
        list.addView(ui.heading("About"));
        String version = "";
        try {
            version = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        list.addView(ui.text("Always and Forever \u2665 Love edition " + version
                + "\nHorizon Ely for Android  \u00B7  Ely.by accounts only", 13, Ui.LAVENDER), ui.margins(ui.fill(), 0, 0, 0, 12));
    }
}
