package dev.alwaysandforever.love;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Always and Forever's start screen: the couple scene, sign in with Ely.by, import the game files
 * made on the PC, and Play. Play renews the Ely.by sign-in, writes the session file and the game's
 * arguments into the app's storage, and opens GameActivity (crates/horizon-android reads them).
 */
public class LauncherActivity extends Activity {
    private static final String AUTH = "https://authserver.ely.by/auth/";
    private static final int PICK_ZIP = 4101;
    private static final int PURPLE = 0xFF8A3FFC;
    private static final int PURPLE_LIGHT = 0xFFC9A2FF;
    private static final int PANEL = 0xD90B0614;

    private SharedPreferences prefs;
    private LinearLayout accountBox;
    private TextView status;
    private TextView filesLine;
    private Button playButton;
    private Button importButton;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("love", MODE_PRIVATE);
        if (prefs.getString("clientToken", null) == null) {
            prefs.edit().putString("clientToken", UUID.randomUUID().toString()).apply();
        }
        setContentView(buildScreen());
        refreshAccount();
        refreshFiles();
    }

    @Override
    protected void onResume() {
        super.onResume();
        setBusy(false);
        showCrashIfAny();
    }

    // ---------------------------------------------------------------- screen

    private View buildScreen() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        ImageView scene = new ImageView(this);
        scene.setImageResource(R.drawable.love_scene);
        scene.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(scene, new FrameLayout.LayoutParams(-1, -1));

        // The sidebar, as on the PC launcher.
        ScrollView sideScroll = new ScrollView(this);
        sideScroll.setBackgroundColor(PANEL);
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(dp(22), dp(22), dp(22), dp(22));
        sideScroll.addView(side, new ViewGroup.LayoutParams(-1, -2));
        root.addView(sideScroll, new FrameLayout.LayoutParams(dp(300), -1, Gravity.START));

        TextView title = text("Always and Forever", 24, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        side.addView(title);
        TextView subtitle = text("\u2665 Love edition", 15, PURPLE_LIGHT);
        subtitle.setPadding(0, dp(2), 0, dp(20));
        side.addView(subtitle);

        side.addView(label("ACCOUNT"));
        accountBox = new LinearLayout(this);
        accountBox.setOrientation(LinearLayout.VERTICAL);
        side.addView(accountBox);

        side.addView(spacer(18));
        side.addView(label("GAME FILES"));
        filesLine = text("", 14, Color.WHITE);
        side.addView(filesLine);
        importButton = button("Import game files", false);
        importButton.setOnClickListener(v -> pickZip());
        side.addView(importButton, buttonParams());

        side.addView(spacer(14));
        status = text("", 13, PURPLE_LIGHT);
        side.addView(status);

        // Welcome text and Play, over the scene.
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.addView(text("Welcome back", 15, PURPLE_LIGHT));
        TextView ready = text("Ready to play?", 30, Color.WHITE);
        ready.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(ready);
        FrameLayout.LayoutParams headParams = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        headParams.leftMargin = dp(330);
        headParams.topMargin = dp(24);
        root.addView(head, headParams);

        playButton = button("PLAY", true);
        playButton.setTextSize(26);
        playButton.setTypeface(Typeface.DEFAULT_BOLD);
        playButton.setOnClickListener(v -> play());
        FrameLayout.LayoutParams playParams = new FrameLayout.LayoutParams(dp(220), dp(72), Gravity.BOTTOM | Gravity.END);
        playParams.rightMargin = dp(36);
        playParams.bottomMargin = dp(30);
        root.addView(playButton, playParams);
        return root;
    }

    private void refreshAccount() {
        accountBox.removeAllViews();
        String name = prefs.getString("name", null);
        if (name != null && prefs.getString("accessToken", null) != null) {
            TextView who = text(name, 18, Color.WHITE);
            who.setTypeface(Typeface.DEFAULT_BOLD);
            accountBox.addView(who);
            accountBox.addView(text("\u25CF Ely.by", 13, 0xFF6EE7A0));
            Button out = button("Sign out", false);
            out.setOnClickListener(v -> signOut());
            accountBox.addView(out, buttonParams());
            return;
        }
        final EditText login = field("Ely.by username or email", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        final EditText password = field("Password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final EditText code = field("Two-factor code", InputType.TYPE_CLASS_NUMBER);
        code.setVisibility(View.GONE);
        accountBox.addView(login, fieldParams());
        accountBox.addView(password, fieldParams());
        accountBox.addView(code, fieldParams());
        Button in = button("Sign in with Ely.by", true);
        in.setOnClickListener(v -> signIn(login, password, code));
        accountBox.addView(in, buttonParams());
    }

    private void refreshFiles() {
        File resources = resourcesDir();
        if (resources != null) {
            filesLine.setText("\u2713 Ready");
            importButton.setText("Replace game files");
        } else {
            filesLine.setText("Not imported yet. Make them on your PC with export-game-files.ps1.");
            importButton.setText("Import game files");
        }
    }

    // ---------------------------------------------------------------- Ely.by

    private void signIn(EditText loginField, EditText passwordField, EditText codeField) {
        final String login = loginField.getText().toString().trim();
        String pass = passwordField.getText().toString();
        final String code = codeField.getText().toString().trim();
        if (login.isEmpty() || pass.isEmpty()) {
            say("Enter your Ely.by login and password.");
            return;
        }
        if (codeField.getVisibility() == View.VISIBLE && !code.isEmpty()) {
            pass = pass + ":" + code;
        }
        final String password = pass;
        setBusy(true);
        say("Signing in\u2026");
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("username", login);
                body.put("password", password);
                body.put("clientToken", prefs.getString("clientToken", ""));
                body.put("requestUser", true);
                Reply reply = post("authenticate", body);
                if (reply.code == 200) {
                    JSONObject json = new JSONObject(reply.body);
                    saveSession(json);
                    runOnUiThread(() -> {
                        setBusy(false);
                        say("Signed in.");
                        refreshAccount();
                    });
                    return;
                }
                String message = errorMessage(reply);
                boolean twoFactor = message.toLowerCase().contains("two factor");
                runOnUiThread(() -> {
                    setBusy(false);
                    if (twoFactor) {
                        codeField.setVisibility(View.VISIBLE);
                        codeField.requestFocus();
                        say("Enter the code from your authenticator app, then sign in again.");
                    } else {
                        say(message);
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setBusy(false);
                    say("Couldn't reach Ely.by: " + e.getMessage());
                });
            }
        }).start();
    }

    private void saveSession(JSONObject json) throws Exception {
        JSONObject profile = json.getJSONObject("selectedProfile");
        prefs.edit()
                .putString("accessToken", json.getString("accessToken"))
                .putString("clientToken", json.optString("clientToken", prefs.getString("clientToken", "")))
                .putString("name", profile.getString("name"))
                .putString("uuid", profile.getString("id"))
                .apply();
    }

    private void signOut() {
        final String token = prefs.getString("accessToken", null);
        final String client = prefs.getString("clientToken", "");
        prefs.edit().remove("accessToken").remove("name").remove("uuid").apply();
        refreshAccount();
        say("Signed out.");
        if (token == null) return;
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("accessToken", token);
                body.put("clientToken", client);
                post("invalidate", body);
            } catch (Exception ignored) {
            }
        }).start();
    }

    /** Renews the sign-in. Returns null when it may play, or why not. */
    private String renew() {
        try {
            JSONObject body = new JSONObject();
            body.put("accessToken", prefs.getString("accessToken", ""));
            body.put("clientToken", prefs.getString("clientToken", ""));
            body.put("requestUser", true);
            Reply reply = post("refresh", body);
            if (reply.code == 200) {
                JSONObject json = new JSONObject(reply.body);
                if (!json.has("selectedProfile")) {
                    json.put("selectedProfile", new JSONObject()
                            .put("name", prefs.getString("name", ""))
                            .put("id", prefs.getString("uuid", "")));
                }
                saveSession(json);
                return null;
            }
            if (reply.code == 401 || reply.code == 403) {
                prefs.edit().remove("accessToken").apply();
                return "Your Ely.by sign-in ran out. Sign in again.";
            }
            return null; // Ely.by is having a moment: play with the token we have.
        } catch (Exception e) {
            return null; // Offline: the token we have still works for single player.
        }
    }

    private static final class Reply {
        final int code;
        final String body;

        Reply(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private Reply post(String endpoint, JSONObject body) throws IOException {
        HttpURLConnection http = (HttpURLConnection) new URL(AUTH + endpoint).openConnection();
        http.setConnectTimeout(15000);
        http.setReadTimeout(20000);
        http.setRequestMethod("POST");
        http.setDoOutput(true);
        http.setRequestProperty("Content-Type", "application/json");
        try (OutputStream out = http.getOutputStream()) {
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = http.getResponseCode();
        InputStream in = code >= 400 ? http.getErrorStream() : http.getInputStream();
        String text = in == null ? "" : readAll(in);
        http.disconnect();
        return new Reply(code, text);
    }

    private static String errorMessage(Reply reply) {
        try {
            JSONObject json = new JSONObject(reply.body);
            String message = json.optString("errorMessage", "");
            if (!message.isEmpty()) return message;
        } catch (Exception ignored) {
        }
        return "Ely.by said no (" + reply.code + ").";
    }

    // ---------------------------------------------------------------- Play

    private void play() {
        if (busy) return;
        if (prefs.getString("accessToken", null) == null) {
            say("Sign in with Ely.by first.");
            return;
        }
        final File resources = resourcesDir();
        if (resources == null) {
            say("Import the game files first.");
            return;
        }
        setBusy(true);
        say("Getting ready\u2026");
        new Thread(() -> {
            String problem = renew();
            if (problem != null) {
                runOnUiThread(() -> {
                    setBusy(false);
                    say(problem);
                    refreshAccount();
                });
                return;
            }
            try {
                File session = new File(getFilesDir(), "session.json");
                JSONObject json = new JSONObject();
                json.put("name", prefs.getString("name", ""));
                json.put("uuid", prefs.getString("uuid", ""));
                json.put("access_token", prefs.getString("accessToken", ""));
                json.put("user_type", "mojang");
                writeText(session, json.toString());
                File game = new File(getFilesDir(), "game");
                game.mkdirs();
                String args = "--resources\n" + resources.getAbsolutePath() + "\n"
                        + "--game-dir\n" + game.getAbsolutePath() + "\n"
                        + "--session-file\n" + session.getAbsolutePath() + "\n"
                        + "--fullscreen\n";
                writeText(new File(getFilesDir(), "launch-args.txt"), args);
                runOnUiThread(() -> {
                    say("");
                    startActivity(new Intent(this, GameActivity.class));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setBusy(false);
                    say("Couldn't start: " + e.getMessage());
                });
            }
        }).start();
    }

    private void showCrashIfAny() {
        final File crash = new File(getFilesDir(), "crash.txt");
        File log = new File(getFilesDir(), "last-run.log");
        if (!crash.isFile()) return;
        String text = readFileQuiet(crash);
        String tail = readFileQuiet(log);
        if (tail.length() > 4000) tail = tail.substring(tail.length() - 4000);
        crash.delete();
        final String report = text + "\n\n--- last-run.log (end) ---\n" + tail;
        TextView body = text(report.length() > 6000 ? report.substring(0, 6000) : report, 12, Color.WHITE);
        body.setTextIsSelectable(true);
        body.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("The game closed with an error")
                .setView(scroll)
                .setPositiveButton("Copy", (d, w) -> {
                    ClipboardManager clip = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    clip.setPrimaryClip(ClipData.newPlainText("Always and Forever error", report));
                    Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    // ---------------------------------------------------------------- game files

    private void pickZip() {
        if (busy) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        startActivityForResult(intent, PICK_ZIP);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_ZIP || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        importZip(data.getData());
    }

    private void importZip(final Uri uri) {
        setBusy(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        say("Importing game files\u2026");
        new Thread(() -> {
            File staging = new File(getFilesDir(), "resources-import");
            File target = new File(getFilesDir(), "resources");
            try {
                deleteTree(staging);
                staging.mkdirs();
                String stagingRoot = staging.getCanonicalPath() + File.separator;
                int count = 0;
                byte[] buffer = new byte[1 << 16];
                try (InputStream raw = getContentResolver().openInputStream(uri);
                     ZipInputStream zip = new ZipInputStream(new BufferedInputStream(raw, 1 << 16))) {
                    ZipEntry entry;
                    while ((entry = zip.getNextEntry()) != null) {
                        // Windows zips can name entries with backslashes (assets\\minecraft\\...);
                        // Android would take those as one flat file name, so the game finds no textures.
                        String name = entry.getName().replace('\\', '/');
                        File out = new File(staging, name);
                        if (!out.getCanonicalPath().startsWith(stagingRoot)) continue; // no ../ escapes
                        if (entry.isDirectory() || name.endsWith("/")) {
                            out.mkdirs();
                            continue;
                        }
                        out.getParentFile().mkdirs();
                        try (OutputStream o = new FileOutputStream(out)) {
                            int n;
                            while ((n = zip.read(buffer)) > 0) o.write(buffer, 0, n);
                        }
                        count++;
                        if (count % 200 == 0) {
                            final int done = count;
                            runOnUiThread(() -> say("Importing game files\u2026 " + done + " files"));
                        }
                    }
                }
                File manifest = findManifest(staging, 4);
                if (manifest == null) {
                    deleteTree(staging);
                    throw new IOException("that zip has no horizon-resources.json. Use the zip export-game-files.ps1 makes.");
                }
                deleteTree(target);
                if (!staging.renameTo(target)) throw new IOException("couldn't move the files into place");
                String relative = manifest.getParentFile().getCanonicalPath()
                        .substring(staging.getCanonicalPath().length());
                prefs.edit().putString("resourcesRelative", relative).apply();
                final int total = count;
                runOnUiThread(() -> {
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    setBusy(false);
                    say("Imported " + total + " files.");
                    refreshFiles();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    setBusy(false);
                    say("Import failed: " + e.getMessage());
                });
            }
        }).start();
    }

    /** The folder holding horizon-resources.json, or null before an import. */
    private File resourcesDir() {
        File base = new File(getFilesDir(), "resources");
        String relative = prefs.getString("resourcesRelative", null);
        if (relative == null) return null;
        File dir = new File(base.getAbsolutePath() + relative);
        return new File(dir, "horizon-resources.json").isFile() ? dir : null;
    }

    private static File findManifest(File dir, int depth) {
        File here = new File(dir, "horizon-resources.json");
        if (here.isFile()) return here;
        if (depth == 0) return null;
        File[] children = dir.listFiles();
        if (children == null) return null;
        for (File child : children) {
            if (child.isDirectory()) {
                File found = findManifest(child, depth - 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- helpers

    private void setBusy(boolean value) {
        busy = value;
        if (playButton != null) playButton.setEnabled(!value);
        if (importButton != null) importButton.setEnabled(!value);
    }

    private void say(String message) {
        status.setText(message);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        return view;
    }

    private TextView label(String value) {
        TextView view = text(value, 11, 0xFF9C8FB8);
        view.setLetterSpacing(0.12f);
        view.setPadding(0, 0, 0, dp(6));
        return view;
    }

    private View spacer(int height) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(height)));
        return view;
    }

    private Button button(String value, boolean primary) {
        Button view = new Button(this);
        view.setText(value);
        view.setAllCaps(false);
        view.setTextColor(Color.WHITE);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(14));
        if (primary) {
            shape.setColors(new int[]{0xFFA05CFF, PURPLE});
            shape.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        } else {
            shape.setColor(0x33FFFFFF);
            shape.setStroke(dp(1), 0x55C9A2FF);
        }
        view.setBackground(shape);
        return view;
    }

    private EditText field(String hint, int type) {
        EditText view = new EditText(this);
        view.setHint(hint);
        view.setHintTextColor(0x99FFFFFF);
        view.setTextColor(Color.WHITE);
        view.setTextSize(15);
        view.setSingleLine(true);
        view.setInputType(type);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(10));
        shape.setColor(0x26FFFFFF);
        view.setBackground(shape);
        view.setPadding(dp(12), dp(10), dp(12), dp(10));
        return view;
    }

    private LinearLayout.LayoutParams fieldParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        return params;
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(46));
        params.topMargin = dp(6);
        return params;
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        in.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String readFileQuiet(File file) {
        try (InputStream in = new java.io.FileInputStream(file)) {
            return readAll(in);
        } catch (IOException e) {
            return "";
        }
    }

    private static void writeText(File file, String text) throws IOException {
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void deleteTree(File file) {
        if (!file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }
}
