package com.tvcleanse.installer;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

import dadb.AdbKeyPair;
import dadb.Dadb;

/**
 * Puts the TV Cleanse home screen on a TV from your phone. Same steps as
 * tvcleanse.sh home-install and TV-Cleanse-Windows.bat:
 * connect over Wi-Fi (adb, port 5555), download + verify the app, install it,
 * make it Home, and on Google TV turn on the Home button helper.
 */
public class MainActivity extends Activity {

    static final String REL = "https://github.com/gblanchard77-beep/tv-cleanse/releases/latest/download";
    static final String PKG = "com.tvcleanse.home";
    static final String HELPER = PKG + "/.HomeRedirect";

    private EditText ipBox;
    private TextView logView;
    private ScrollView scroll;
    private Button installBtn, removeBtn, updateBtn;
    private volatile boolean busy = false;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private android.graphics.drawable.GradientDrawable box(int fill, int radiusDp, int strokeColor) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) g.setStroke(dp(1), strokeColor);
        return g;
    }

    private Button bigButton(String text, int fill, int textColor, int stroke) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(textColor);
        b.setBackground(box(fill, 14, stroke));
        b.setStateListAnimator(null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54));
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        final int NAVY = Color.parseColor("#0F172A");
        final int GREEN = Color.parseColor("#22C55E");
        final int SLATE = Color.parseColor("#475569");
        final int PAGE = Color.parseColor("#F1F5F9");

        ScrollView page = new ScrollView(this);
        page.setBackgroundColor(PAGE);
        page.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(40), dp(18), dp(24));
        page.addView(root);

        // header
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setBackground(box(NAVY, 20, 0));
        head.setPadding(dp(20), dp(18), dp(20), dp(18));
        TextView title = new TextView(this);
        title.setText("TV Cleanse");
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        head.addView(title);
        TextView sub = new TextView(this);
        sub.setText("Installer  \u2022  version " + myVersionName());
        sub.setTextSize(14);
        sub.setTextColor(Color.parseColor("#94A3B8"));
        head.addView(sub);
        TextView tag = new TextView(this);
        tag.setText("A simple home screen for your TV, from your phone.");
        tag.setTextSize(15);
        tag.setTextColor(Color.parseColor("#CBD5E1"));
        tag.setPadding(0, dp(8), 0, 0);
        head.addView(tag);
        root.addView(head);

        // update banner
        updateBtn = bigButton("New version available. Tap to update", GREEN, Color.WHITE, 0);
        updateBtn.setVisibility(View.GONE);
        updateBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startUpdate(); }
        });
        root.addView(updateBtn);

        // steps card
        LinearLayout steps = new LinearLayout(this);
        steps.setOrientation(LinearLayout.VERTICAL);
        steps.setBackground(box(Color.WHITE, 16, Color.parseColor("#E2E8F0")));
        steps.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(14);
        steps.setLayoutParams(sp);
        TextView st = new TextView(this);
        st.setText("Before you start");
        st.setTextSize(16);
        st.setTypeface(Typeface.DEFAULT_BOLD);
        st.setTextColor(NAVY);
        steps.addView(st);
        TextView body = new TextView(this);
        body.setText("1.  On the TV, turn on Developer options, then USB debugging and Network debugging.\n"
                + "2.  Phone and TV on the same Wi-Fi.\n"
                + "3.  Type the TV's IP address (TV Settings > Network) below.\n"
                + "4.  Tap Install. When the TV asks \"Allow debugging?\", tick Always allow and press OK.");
        body.setTextSize(14);
        body.setTextColor(SLATE);
        body.setLineSpacing(0, 1.2f);
        body.setPadding(0, dp(6), 0, 0);
        steps.addView(body);
        root.addView(steps);

        // IP field
        ipBox = new EditText(this);
        ipBox.setHint("TV IP address, like 192.168.4.37");
        ipBox.setInputType(InputType.TYPE_CLASS_PHONE);
        ipBox.setSingleLine(true);
        ipBox.setTextSize(18);
        ipBox.setTextColor(NAVY);
        ipBox.setBackground(box(Color.WHITE, 14, Color.parseColor("#CBD5E1")));
        ipBox.setPadding(dp(16), dp(14), dp(16), dp(14));
        SharedPreferences prefs = getSharedPreferences("tv", MODE_PRIVATE);
        ipBox.setText(prefs.getString("ip", ""));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ip.topMargin = dp(14);
        ipBox.setLayoutParams(ip);
        root.addView(ipBox);

        installBtn = bigButton("Install home screen", NAVY, Color.WHITE, 0);
        installBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { start(true); }
        });
        root.addView(installBtn);

        removeBtn = bigButton("Remove it (put the TV back)", Color.WHITE, NAVY, Color.parseColor("#CBD5E1"));
        removeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { start(false); }
        });
        root.addView(removeBtn);

        // log card
        scroll = new ScrollView(this);
        scroll.setBackground(box(Color.WHITE, 16, Color.parseColor("#E2E8F0")));
        scroll.setPadding(dp(14), dp(12), dp(14), dp(12));
        logView = new TextView(this);
        logView.setTextColor(NAVY);
        logView.setTextSize(14);
        logView.setLineSpacing(0, 1.15f);
        scroll.addView(logView);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(200));
        lp.topMargin = dp(14);
        root.addView(scroll, lp);

        setContentView(page);
        checkForUpdate();
    }

    private String myVersionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    // ---- self-update ----

    static final String INSTALLER_REL = "https://github.com/gblanchard77-beep/tv-cleanse/releases/download/installer-v1";

    private int myVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    /** On start: look for a newer version and show an Update button if there is one. */
    private void checkForUpdate() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    final int latest = Integer.parseInt(new String(readAll(INSTALLER_REL + "/installer-version.txt")).trim());
                    if (latest > myVersion()) {
                        runOnUiThread(new Runnable() {
                            public void run() {
                                updateBtn.setText("New version available. Tap to update");
                                updateBtn.setVisibility(View.VISIBLE);
                            }
                        });
                    }
                } catch (Throwable ignored) {
                    // offline or no release yet: stay quiet
                }
            }
        }).start();
    }

    private void startUpdate() {
        if (busy) return;
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            log("Android needs your OK once: turn on \"Allow from this source\" for TV Cleanse Installer, then come back and tap Update again.");
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:" + getPackageName())));
            return;
        }
        busy = true;
        updateBtn.setEnabled(false);
        installBtn.setEnabled(false);
        removeBtn.setEnabled(false);
        logView.setText("");
        new Thread(new Runnable() {
            public void run() {
                try {
                    log("Downloading the new version...");
                    File apk = new File(getCacheDir(), "tvcleanse-installer.apk");
                    download(INSTALLER_REL + "/tvcleanse-installer.apk", apk);
                    String want = new String(readAll(INSTALLER_REL + "/tvcleanse-installer.apk.sha256")).trim().split("\\s+")[0];
                    if (!sha256(apk).equalsIgnoreCase(want)) {
                        log("The download did not match its checksum. Stopping to be safe.");
                        return;
                    }
                    log("Download checked OK. Android will now ask you to confirm the update.");
                    android.content.pm.PackageInstaller pi = getPackageManager().getPackageInstaller();
                    android.content.pm.PackageInstaller.SessionParams sp =
                            new android.content.pm.PackageInstaller.SessionParams(
                                    android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                    int id = pi.createSession(sp);
                    android.content.pm.PackageInstaller.Session session = pi.openSession(id);
                    try (java.io.OutputStream out = session.openWrite("tvcleanse", 0, apk.length());
                         java.io.InputStream in = new java.io.FileInputStream(apk)) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        session.fsync(out);
                    }
                    Intent cb = new Intent(MainActivity.this, InstallReceiver.class);
                    int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
                    if (Build.VERSION.SDK_INT >= 31) flags |= android.app.PendingIntent.FLAG_MUTABLE;
                    android.app.PendingIntent pending = android.app.PendingIntent.getBroadcast(MainActivity.this, id, cb, flags);
                    session.commit(pending.getIntentSender());
                    log("If nothing appears, check the notification shade for the update prompt.");
                } catch (Throwable t) {
                    log("Update failed: " + t);
                    log("If it says the signature does not match, uninstall this app once and install the new one from the download link. After that, updates work from inside the app.");
                } finally {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            busy = false;
                            updateBtn.setEnabled(true);
                            installBtn.setEnabled(true);
                            removeBtn.setEnabled(true);
                        }
                    });
                }
            }
        }).start();
    }

    private void start(final boolean install) {
        if (busy) return;
        final String ip = ipBox.getText().toString().trim();
        if (!ip.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            log("Type the TV's IP address first, like 192.168.4.37");
            return;
        }
        getSharedPreferences("tv", MODE_PRIVATE).edit().putString("ip", ip).apply();
        busy = true;
        installBtn.setEnabled(false);
        removeBtn.setEnabled(false);
        logView.setText("");
        new Thread(new Runnable() {
            public void run() {
                try {
                    if (install) doInstall(ip); else doRemove(ip);
                } catch (Throwable t) {
                    log("Something went wrong: " + t);
                    log("Send a screenshot of this screen.");
                } finally {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            busy = false;
                            installBtn.setEnabled(true);
                            removeBtn.setEnabled(true);
                        }
                    });
                }
            }
        }).start();
    }

    private void log(final String s) {
        runOnUiThread(new Runnable() {
            public void run() {
                logView.append(s + "\n");
                scroll.post(new Runnable() {
                    public void run() { scroll.fullScroll(View.FOCUS_DOWN); }
                });
            }
        });
    }

    // ---- adb helpers ----

    private AdbKeyPair keys() throws Exception {
        File priv = new File(getFilesDir(), "adbkey");
        File pub = new File(getFilesDir(), "adbkey.pub");
        if (!priv.exists() || !pub.exists()) {
            AdbKeyPair.generate(priv, pub);
        }
        return AdbKeyPair.read(priv, pub);
    }

    private Dadb connect(String ip) throws Exception {
        AdbKeyPair kp = keys();
        log("Connecting to " + ip + " ...");
        log("WATCH THE TV: if it asks \"Allow debugging?\", tick Always allow and press OK.");
        Exception last = null;
        for (int i = 0; i < 20; i++) {
            Dadb d = null;
            try {
                d = Dadb.create(ip, 5555, kp);
                String r = d.shell("echo ok").getOutput();
                if (r.contains("ok")) {
                    log("Connected.");
                    return d;
                }
            } catch (Exception e) {
                last = e;
            }
            try { if (d != null) d.close(); } catch (Exception ignored) { }
            Thread.sleep(3000);
        }
        throw new Exception("Could not connect. Check the IP, that phone and TV are on the same Wi-Fi, and that Network debugging is ON. " + (last == null ? "" : last.getMessage()));
    }

    private String sh(Dadb d, String cmd) throws Exception {
        return d.shell(cmd).getAllOutput().trim();
    }

    // ---- install ----

    private void doInstall(String ip) throws Exception {
        Dadb d = connect(ip);
        try {
            log("Downloading the home screen app...");
            File apk = new File(getCacheDir(), "tvcleanse-home.apk");
            download(REL + "/tvcleanse-home.apk", apk);
            String want = new String(readAll(REL + "/tvcleanse-home.apk.sha256")).trim().split("\\s+")[0];
            String got = sha256(apk);
            if (!got.equalsIgnoreCase(want)) {
                log("The download did not match its checksum. Stopping to be safe.");
                return;
            }
            log("Download checked OK.");

            log("Installing...");
            try {
                d.install(apk);
            } catch (Exception e) {
                // Most likely a different signing key from an older build: replace it.
                log("Replacing the older version...");
                d.uninstall(PKG);
                d.install(apk);
            }

            // Safety net: if you don't confirm at the end, the TV puts itself back after about 4 minutes.
            armWatchdog(d);

            sh(d, "cmd role add-role-holder --user 0 android.app.role.HOME " + PKG);

            // Google TV keeps its own Home button, so also turn on our helper.
            // Android 14 needs the app opened once first.
            sh(d, "am start -n " + PKG + "/.MainActivity");
            Thread.sleep(2000);
            String cur = sh(d, "settings get secure enabled_accessibility_services");
            if (cur.equals("null")) cur = "";
            String neu = cur.contains(PKG) ? cur : (cur.isEmpty() ? HELPER : cur + ":" + HELPER);
            sh(d, "settings put secure enabled_accessibility_services " + neu);
            sh(d, "settings put secure accessibility_enabled 1");
            boolean bound = waitBound(d);
            if (!bound) {
                // Android can ignore the setting right after install: switch off and on once.
                sh(d, "settings put secure enabled_accessibility_services '" + cur + "'");
                Thread.sleep(2000);
                sh(d, "settings put secure enabled_accessibility_services " + neu);
                waitBound(d);
            }
            sh(d, "am start -n " + PKG + "/.MainActivity");
            Thread.sleep(2000);
            sh(d, "input keyevent KEYCODE_HOME");

            log("");
            log("Look at the TV now. Press Home on the remote.");
            log("Safety net is ON: if you don't answer in a few minutes, the TV goes back to normal by itself.");
            boolean ok = askSeen();
            if (ok) {
                sh(d, "touch " + OK_FILE);
                log("");
                log("DONE. TV Cleanse is your home screen.");
                log("If it still shows the old screen once, press Home again.");
                log("Last step: on the TV, turn USB debugging and Network debugging OFF.");
            } else {
                log("Putting the TV back to normal...");
                sh(d, "touch " + OK_FILE);
                revertNow(d);
                log("Done. The TV is back to its normal home screen. Nothing was uninstalled; you can try again.");
            }
        } finally {
            try { d.close(); } catch (Exception ignored) { }
        }
    }

    static final String OK_FILE = "/data/local/tmp/tvc_ok";
    static final String WD_FILE = "/data/local/tmp/tvc_wd.sh";

    /** Writes and starts a small script on the TV that undoes our Home changes unless OK_FILE appears. */
    private void armWatchdog(Dadb d) throws Exception {
        String prev = sh(d, "settings get secure enabled_accessibility_services");
        if (prev.equals("null")) prev = "";
        String restore = prev.isEmpty()
                ? "settings delete secure enabled_accessibility_services"
                : "settings put secure enabled_accessibility_services '" + prev.replace("'", "") + "'";
        String script = "#!/system/bin/sh\n"
                + "sleep 240\n"
                + "if [ ! -f " + OK_FILE + " ]; then\n"
                + "  cmd role remove-role-holder --user 0 android.app.role.HOME " + PKG + "\n"
                + "  " + restore + "\n"
                + "  input keyevent KEYCODE_HOME\n"
                + "fi\n"
                + "rm -f " + WD_FILE + "\n";
        String b64 = android.util.Base64.encodeToString(script.getBytes("UTF-8"), android.util.Base64.NO_WRAP);
        sh(d, "rm -f " + OK_FILE);
        sh(d, "echo " + b64 + " | base64 -d > " + WD_FILE);
        d.shell("nohup setsid sh " + WD_FILE + " </dev/null >/dev/null 2>&1 &");
        log("Safety net armed.");
    }

    /** Undo the Home change right now (same steps the watchdog runs). */
    private void revertNow(Dadb d) throws Exception {
        sh(d, "cmd role remove-role-holder --user 0 android.app.role.HOME " + PKG);
        sh(d, "settings delete secure enabled_accessibility_services");
        sh(d, "input keyevent KEYCODE_HOME");
    }

    /** Asks on the phone: do you see TV Cleanse on the TV? Waits up to about 200 seconds. */
    private boolean askSeen() throws Exception {
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        final boolean[] answer = { false };
        runOnUiThread(new Runnable() {
            public void run() {
                new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Do you see TV Cleanse?")
                        .setMessage("Press Home on the TV remote. Do you see the TV Cleanse screen with your apps?")
                        .setCancelable(false)
                        .setPositiveButton("Yes, keep it", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface di, int w) { answer[0] = true; latch.countDown(); }
                        })
                        .setNegativeButton("No, put the TV back", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface di, int w) { answer[0] = false; latch.countDown(); }
                        })
                        .show();
            }
        });
        if (!latch.await(200, java.util.concurrent.TimeUnit.SECONDS)) return false;
        return answer[0];
    }

    private boolean waitBound(Dadb d) throws Exception {
        for (int i = 0; i < 8; i++) {
            String out = sh(d, "dumpsys accessibility");
            for (String line : out.split("\n")) {
                if (line.contains("Bound services") && line.contains("TV Cleanse Home button")) return true;
            }
            Thread.sleep(1000);
        }
        return false;
    }

    private void doRemove(String ip) throws Exception {
        Dadb d = connect(ip);
        try {
            sh(d, "cmd role remove-role-holder --user 0 android.app.role.HOME " + PKG);
            d.uninstall(PKG);
            sh(d, "input keyevent KEYCODE_HOME");
            log("");
            log("Removed. Your TV is back to its normal home screen.");
        } finally {
            try { d.close(); } catch (Exception ignored) { }
        }
    }

    // ---- download ----

    private byte[] readAll(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(60000);
        c.setInstanceFollowRedirects(true);
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        }
    }

    private void download(String url, File out) throws Exception {
        byte[] data = readAll(url);
        try (FileOutputStream fo = new FileOutputStream(out)) {
            fo.write(data);
        }
    }

    private String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] data = java.nio.file.Files.readAllBytes(f.toPath());
        StringBuilder sb = new StringBuilder();
        for (byte x : md.digest(data)) sb.append(String.format("%02x", x));
        return sb.toString();
    }
}
