package com.rimdroid.premium;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.rimdroid.BuildConfig;
import com.rimdroid.InstanceSettings;
import com.rimdroid.LauncherPreferences;
import com.rimdroid.R;
import com.rimdroid.game.GameInstance;

/**
 * Settings: the few choices a player makes, in plain words. Everything technical (game copies,
 * engines, drivers, imports) waits behind Developer mode, opened by tapping the version 7 times.
 */
final class SettingsPage {
    private static final String KEY_READY_NOTICES = "pd_ready_notices";

    /** "Ready to play" when a download finishes in the background (L9). On by default. */
    static boolean readyNotices() {
        return LauncherPreferences.requireSingleton().getSharedPrefs().getBoolean(KEY_READY_NOTICES, true);
    }


    static final String KEY_DEV = "pd_dev_mode";
    private static final int TAPS = 7;

    private final PremiumActivity host;
    private final Context c;
    private int versionTaps;
    private Runnable resetVersion;

    SettingsPage(PremiumActivity host) {
        this.host = host;
        this.c = host;
    }

    static boolean devMode() {
        return LauncherPreferences.requireSingleton().getSharedPrefs().getBoolean(KEY_DEV, false);
    }

    static void setDevMode(boolean on) {
        LauncherPreferences.requireSingleton().getSharedPrefs().edit().putBoolean(KEY_DEV, on).apply();
    }

    View build() {
        boolean port = PdUi.portrait(c);
        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(PdUi.titleRow(c, c.getString(R.string.pd_set_title), null));

        LinearLayout left = column(), right = port ? left : column();
        if (port) {
            root.addView(scroller(left), scrollerParams(port));
        } else {
            // Two columns that scroll on their own, so Developer never pushes Game off screen.
            LinearLayout cols = new LinearLayout(c);
            cols.setOrientation(LinearLayout.HORIZONTAL);
            cols.addView(scroller(left), new LinearLayout.LayoutParams(0, -1, 1f));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, -1, 1f);
            rlp.setMarginStart(PdUi.dp(c, 18));
            cols.addView(scroller(right), rlp);
            root.addView(cols, scrollerParams(port));
        }

        GameInstance gi = host.instance();
        if (gi != null) addGame(left, new InstanceSettings(gi.getName()));
        addCommunity(right);
        addAccount(right);
        addAbout(right);
        if (devMode()) addDeveloper(right);
        return root;
    }

    private ScrollView scroller(View content) {
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(PdUi.dp(c, 24));
        sv.addView(content, new FrameLayout.LayoutParams(-1, -2));
        return sv;
    }

    private LinearLayout.LayoutParams scrollerParams(boolean port) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
        lp.topMargin = PdUi.dp(c, port ? 16 : 18);
        return lp;
    }

    private LinearLayout column() {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        return col;
    }

    private void addSection(LinearLayout col, int label, LinearLayout group) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        if (col.getChildCount() > 0) lp.topMargin = PdUi.dp(c, 22);
        col.addView(PdUi.section(c, c.getString(label)), lp);
        col.addView(group, new LinearLayout.LayoutParams(-1, -2));
    }

    private void addGame(LinearLayout col, InstanceSettings is) {
        LinearLayout g = PdUi.group(c);
        LinearLayout[] fps = new LinearLayout[1];
        fps[0] = PdUi.linkRow(c, c.getString(R.string.pd_set_fps), fpsLabel(is.getFpsCap()), v -> {
            Sheet sh = new Sheet(host, c.getString(R.string.pd_set_fps));
            for (int cap : new int[]{0, 60, 30}) {
                sh.option(fpsLabel(cap), is.getFpsCap() == cap, () -> {
                    is.setFpsCap(cap);
                    PdUi.setValue(fps[0], fpsLabel(cap));
                });
            }
            sh.show();
        });
        PdUi.addRow(g, fps[0]);

        LauncherPreferences prefs = LauncherPreferences.requireSingleton();
        LinearLayout[] hud = new LinearLayout[1];
        hud[0] = PdUi.linkRow(c, c.getString(R.string.pd_set_hud), hudLabel(prefs.getHudMode()), v -> {
            Sheet sh = new Sheet(host, c.getString(R.string.pd_set_hud));
            for (int mode : new int[]{LauncherPreferences.HUD_OFF, LauncherPreferences.HUD_FPS, LauncherPreferences.HUD_FULL}) {
                sh.option(hudLabel(mode), prefs.getHudMode() == mode, () -> {
                    prefs.setHudMode(mode);
                    PdUi.setValue(hud[0], hudLabel(mode));
                });
            }
            sh.show();
        });
        PdUi.addRow(g, hud[0]);

        MaterialSwitch haptics = PdUi.toggle(c, is.isHapticFeedback());
        haptics.setOnCheckedChangeListener((b, on) -> is.setHapticFeedback(on));
        LinearLayout hr = PdUi.row(c, c.getString(R.string.pd_set_haptics), null, haptics);
        hr.setOnClickListener(v -> haptics.toggle());
        PdUi.addRow(g, hr);

        MaterialSwitch recovery = PdUi.toggle(c, CrashWatch.switchedOn());
        recovery.setOnCheckedChangeListener((b, on) -> CrashWatch.setSwitchedOn(on));
        LinearLayout rr = PdUi.row(c, c.getString(R.string.pd_set_crash_recovery), null, recovery);
        rr.setOnClickListener(v -> recovery.toggle());
        PdUi.addRow(g, rr);

        MaterialSwitch seamless = PdUi.toggle(c, SeamlessStart.switchedOn());
        seamless.setOnCheckedChangeListener((b, on) -> SeamlessStart.setSwitchedOn(on));
        LinearLayout sr = PdUi.row(c, c.getString(R.string.pd_set_seamless), null, seamless);
        sr.setOnClickListener(v -> seamless.toggle());
        PdUi.addRow(g, sr);
        addSection(col, R.string.pd_set_game, g);
    }

    /** Website, Discord and Ko-fi, from links.json; a link without a URL is not shown. */
    private void addCommunity(LinearLayout col) {
        java.util.Map<String, String> links = CommunityLinks.load(c);
        if (links.isEmpty()) return;
        LinearLayout g = PdUi.group(c);
        for (java.util.Map.Entry<String, String> e : links.entrySet()) {
            int icon, label;
            switch (e.getKey()) {
                case "website": icon = R.drawable.ic_pd_link_website; label = R.string.pd_link_website; break;
                case "discord": icon = R.drawable.ic_pd_link_discord; label = R.string.pd_link_discord; break;
                case "kofi": icon = R.drawable.ic_pd_link_kofi; label = R.string.pd_link_kofi; break;
                default: continue;
            }
            String url = e.getValue();
            PdUi.addRow(g, PdUi.iconLinkRow(c, icon, c.getString(label), v -> {
                try {
                    host.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(url)));
                } catch (android.content.ActivityNotFoundException ignored) {
                    host.say(c.getString(R.string.pd_s_no_browser));
                }
            }));
        }
        if (g.getChildCount() > 0) addSection(col, R.string.pd_set_community, g);
    }

    private void addAccount(LinearLayout col) {
        LinearLayout g = PdUi.group(c);
        LinearLayout[] steam = new LinearLayout[1];
        steam[0] = PdUi.linkRow(c, c.getString(R.string.pd_set_steam), steamLabel(), v -> {
            if (!SteamAccount.isSignedIn(c)) {
                // Sign in only (the game is already here): it keeps saves in step with Steam Cloud.
                host.startActivity(new android.content.Intent(host, WelcomeActivity.class)
                        .putExtra(WelcomeActivity.EXTRA_SIGN_IN, true));
                return;
            }
            String name = SteamAccount.accountName(c);
            new Sheet(host, c.getString(R.string.pd_set_sign_out_title))
                    .message(name == null ? null : c.getString(R.string.pd_set_sign_out_meta, name))
                    .confirm(c.getString(R.string.pd_set_sign_out), true, () -> {
                        SteamAccount.signOut(c);
                        PdUi.setValue(steam[0], steamLabel());
                    })
                    .show();
        });
        PdUi.addRow(g, steam[0]);
        // Before Play the cloud's newer saves come down; after the game this phone's go up.
        MaterialSwitch cloud = PdUi.toggle(c, CloudSync.switchedOn());
        cloud.setOnCheckedChangeListener((b, on) -> CloudSync.setSwitchedOn(on));
        LinearLayout cr = PdUi.row(c, c.getString(R.string.pd_set_cloud_sync), null, cloud);
        cr.setOnClickListener(v -> cloud.toggle());
        PdUi.addRow(g, cr);
        addSection(col, R.string.pd_set_account, g);
    }

    private void addAbout(LinearLayout col) {
        LinearLayout g = PdUi.group(c);
        // Real-device results (D2): off until the player says yes.
        MaterialSwitch share = PdUi.toggle(c, DeviceResults.switchedOn());
        share.setOnCheckedChangeListener((b, on) -> DeviceResults.setSwitchedOn(on));
        LinearLayout shr = PdUi.row(c, c.getString(R.string.pd_set_share_results),
                c.getString(R.string.pd_set_share_results_meta), share);
        shr.setOnClickListener(v -> share.toggle());
        PdUi.addRow(g, shr);
        MaterialSwitch votes = PdUi.toggle(c, PhoneVotes.switchedOn());
        votes.setOnCheckedChangeListener((b, on) -> PhoneVotes.setSwitchedOn(on));
        LinearLayout vr = PdUi.row(c, c.getString(R.string.pd_set_phone_votes), null, votes);
        vr.setOnClickListener(v -> votes.toggle());
        PdUi.addRow(g, vr);
        MaterialSwitch sc = PdUi.toggle(c, AppShortcuts.switchedOn());
        sc.setOnCheckedChangeListener((b, on) -> AppShortcuts.setSwitchedOn(c, on));
        LinearLayout scr = PdUi.row(c, c.getString(R.string.pd_set_app_shortcuts), null, sc);
        scr.setOnClickListener(v -> sc.toggle());
        PdUi.addRow(g, scr);
        MaterialSwitch rd = PdUi.toggle(c, readyNotices());
        rd.setOnCheckedChangeListener((b, on) -> LauncherPreferences.requireSingleton().getSharedPrefs()
                .edit().putBoolean(KEY_READY_NOTICES, on).apply());
        LinearLayout rdr = PdUi.row(c, c.getString(R.string.pd_set_ready_notices), null, rd);
        rdr.setOnClickListener(v -> rd.toggle());
        PdUi.addRow(g, rdr);
        LinearLayout[] icon = new LinearLayout[1];
        icon[0] = PdUi.linkRow(c, c.getString(R.string.pd_set_icon), AppIcon.label(AppIcon.current(c)),
                v -> showIconPicker(icon[0]));
        PdUi.addRow(g, icon[0]);
        String version = BuildConfig.VERSION_NAME.replace("-mobile", "");
        LinearLayout ver = PdUi.valueRow(c, c.getString(R.string.pd_set_version), version);
        ver.setBackground(PdUi.pressable(c, new android.graphics.drawable.ColorDrawable(0), 0));
        ver.setClickable(true);
        ver.setOnClickListener(v -> tapVersion(ver, version));
        PdUi.addRow(g, ver);
        PdUi.addRow(g, PdUi.linkRow(c, c.getString(R.string.pd_set_report), null, v -> host.openReportForm(null)));
        PdUi.addRow(g, PdUi.linkRow(c, c.getString(R.string.pd_set_licenses), null, v -> showLicenses()));
        addSection(col, R.string.pd_set_about, g);
    }

    /** The home-screen icon's colours as a grid of the real icons; the current one is ringed. */
    private void showIconPicker(LinearLayout row) {
        String current = AppIcon.current(c);
        Sheet sheet = new Sheet(host, c.getString(R.string.pd_set_icon));
        android.widget.GridLayout grid = new android.widget.GridLayout(c);
        int cols = 4;
        grid.setColumnCount(cols);
        grid.setPadding(PdUi.dp(c, 12), 0, PdUi.dp(c, 12), PdUi.dp(c, 8));
        for (int i = 0; i < AppIcon.IDS.length; i++) {
            String id = AppIcon.IDS[i];
            LinearLayout tile = new LinearLayout(c);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            tile.setPadding(0, PdUi.dp(c, 8), 0, PdUi.dp(c, 8));
            android.widget.ImageView img = new android.widget.ImageView(c);
            int res = AppIcon.mipmap(c, id);
            if (res != 0) img.setImageDrawable(c.getDrawable(res));   // the adaptive icon, in the phone's own shape
            int pad = PdUi.dp(c, 3);
            img.setPadding(pad, pad, pad, pad);
            if (id.equals(current)) {
                android.graphics.drawable.GradientDrawable ring = PdUi.rounded(0, 0, c, 22);
                ring.setStroke(PdUi.dp(c, 2), PdUi.AMBER);
                img.setBackground(ring);
            }
            tile.addView(img, new LinearLayout.LayoutParams(PdUi.dp(c, 62), PdUi.dp(c, 62)));
            android.widget.TextView name = PdUi.oneLine(PdUi.text(c, AppIcon.LABELS[i], 12, id.equals(current) ? 700 : 500,
                    id.equals(current) ? PdUi.AMBER_TEXT : PdUi.MUTED));
            name.setGravity(android.view.Gravity.CENTER);
            name.setPadding(0, PdUi.dp(c, 6), 0, 0);
            tile.addView(name, new LinearLayout.LayoutParams(-1, -2));
            tile.setBackground(PdUi.pressable(c, new android.graphics.drawable.ColorDrawable(0), PdUi.BUTTON_RADIUS));
            tile.setClickable(true);
            tile.setContentDescription(AppIcon.LABELS[i]);
            tile.setOnClickListener(v -> {
                sheet.dismiss();
                if (id.equals(current)) return;
                AppIcon.set(host, id);   // reopens the app from the new icon, on Settings
            });
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams(
                    android.widget.GridLayout.spec(i / cols), android.widget.GridLayout.spec(i % cols, 1f));
            lp.width = 0;
            grid.addView(tile, lp);
        }
        sheet.content(grid).show();
    }

    /** The notices the app's parts ask to travel with it (assets/licenses, copied from NOTICE and
     *  LICENSES/ at build time). */
    private void showLicenses() {
        String[][] items = {
                {c.getString(R.string.pd_lic_all), "NOTICE.txt"},
                {"Keyline Icons", "Keyline-Icons-MIT.txt"},
                {"Inter", "Inter-OFL-1.1.txt"},
        };
        Sheet list = new Sheet(host, c.getString(R.string.pd_set_licenses));
        for (String[] it : items) {
            list.item(it[0], () -> new Sheet(host, it[0]).message(readLicense(it[1]))
                    .ok(c.getString(R.string.pd_done), null).show());
        }
        list.show();
    }

    /** License files are wrapped at 80 columns for a terminal: join each paragraph's lines so the
     *  phone wraps them itself. Table-like lines (column gaps, rules, list items) stay as they are. */
    static String unwrap(String text) {
        StringBuilder sb = new StringBuilder();
        String prev = null;
        for (String line : text.replace("\r", "").split("\n", -1)) {
            boolean keep = line.isEmpty() || line.contains("  ") || line.startsWith("-") || line.startsWith("=")
                    || line.startsWith("*") || line.startsWith("\t");
            if (prev != null) {
                boolean prevKeep = prev.isEmpty() || prev.contains("  ") || prev.startsWith("-") || prev.startsWith("=");
                sb.append(!keep && !prevKeep ? " " : "\n");
            }
            sb.append(keep ? line : line.trim());
            prev = line;
        }
        return sb.toString();
    }

    private String readLicense(String name) {
        try (java.io.InputStream in = c.getAssets().open("licenses/" + name)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return unwrap(out.toString("UTF-8").trim());
        } catch (java.io.IOException e) {
            return name;
        }
    }

    private void addDeveloper(LinearLayout col) {
        LinearLayout g = PdUi.group(c);
        PdUi.addRow(g, PdUi.linkRow(c, c.getString(R.string.pd_dev_classic), null, v -> host.openClassic(null)));
        PdUi.addRow(g, PdUi.linkRow(c, c.getString(R.string.pd_dev_add_copy), null, v -> host.openClassic("new_instance")));
        PdUi.addRow(g, PdUi.linkRow(c, c.getString(R.string.pd_dev_download), null, v -> host.openClassic("download")));
        PdUi.addRow(g, PdUi.linkRow(c, c.getString(R.string.pd_dev_gog), null, v -> host.openClassic("gog")));
        PdUi.addRow(g, PdUi.linkRow(c, c.getString(R.string.pd_dev_cloud), null, v -> host.openClassic("cloud_saves")));
        PdUi.addRow(g, PdUi.linkRow(c, c.getString(R.string.pd_dev_mods), null, v -> host.openClassic("mods")));
        PdUi.addRow(g, PdUi.linkRow(c, c.getString(R.string.pd_dev_welcome), null, v -> host.openWelcomePreview()));
        MaterialSwitch on = PdUi.toggle(c, true);
        on.setOnCheckedChangeListener((b, checked) -> {
            if (checked) return;
            setDevMode(false);
            host.say(c.getString(R.string.pd_dev_off));
            host.showPage(PremiumActivity.PAGE_SETTINGS);
        });
        PdUi.addRow(g, PdUi.row(c, c.getString(R.string.pd_dev_mode), null, on));
        addSection(col, R.string.pd_dev_title, g);
    }

    /** Seven taps on the version, as on Android itself; the last few count down in the row. */
    private void tapVersion(LinearLayout row, String version) {
        if (devMode()) {
            host.say(c.getString(R.string.pd_dev_already));
            return;
        }
        versionTaps++;
        int left = TAPS - versionTaps;
        if (left <= 0) {
            setDevMode(true);
            host.say(c.getString(R.string.pd_dev_on));
            host.showPage(PremiumActivity.PAGE_SETTINGS);
        } else if (left <= 4) {
            PdUi.setValue(row, c.getResources().getQuantityString(R.plurals.pd_dev_taps, left, left));
            row.removeCallbacks(resetVersion);
            resetVersion = () -> { versionTaps = 0; PdUi.setValue(row, version); };
            row.postDelayed(resetVersion, 3000);
        }
    }

    private String fpsLabel(int cap) {
        return cap > 0 ? c.getString(R.string.pd_set_fps_n, cap) : c.getString(R.string.pd_set_fps_max);
    }

    private String hudLabel(int mode) {
        switch (mode) {
            case LauncherPreferences.HUD_FPS: return c.getString(R.string.pd_set_hud_fps);
            case LauncherPreferences.HUD_FULL: return c.getString(R.string.pd_set_hud_full);
            default: return c.getString(R.string.pd_set_hud_off);
        }
    }

    private String steamLabel() {
        return c.getString(SteamAccount.isSignedIn(c) ? R.string.pd_set_signed_in : R.string.pd_set_signed_out);
    }
}
