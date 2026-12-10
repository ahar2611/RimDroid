package com.rimdroid.premium;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

/**
 * The home-screen icon's colour. Android can't recolour an app icon at run time, so each colour is
 * its own launcher entry (an activity-alias in the manifest, .premium.Icon_<id>) and exactly one is
 * enabled. Midnight is the default.
 */
final class AppIcon {

    static final String[] IDS = {"midnight", "graphite", "amber", "ember", "forest", "violet",
            "colony", "aurora", "sunset", "ocean", "icefire", "toxic"};
    static final String[] LABELS = {"Midnight", "Graphite", "Amber", "Ember", "Forest", "Violet",
            "Colony", "Aurora", "Sunset", "Ocean dusk", "Ice and fire", "Toxic fallout"};

    private AppIcon() {}

    private static ComponentName alias(Context c, String id) {
        return new ComponentName(c.getPackageName(), "com.rimdroid.premium.Icon_" + id);
    }

    /** The colour now on the home screen. */
    static String current(Context c) {
        PackageManager pm = c.getPackageManager();
        for (String id : IDS) {
            int st = pm.getComponentEnabledSetting(alias(c, id));
            if (st == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return id;
        }
        return IDS[0];   // nothing switched yet: the manifest's default
    }

    static String label(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return LABELS[i];
        return LABELS[0];
    }

    static int mipmap(Context c, String id) {
        return c.getResources().getIdentifier("ic_launcher_" + id, "mipmap", c.getPackageName());
    }

    /** Switches the home-screen icon. The new entry goes on before the old one goes off, so the app
     *  always has one; DONT_KILL_APP keeps the launcher open. */
    static void set(Context c, String id) {
        if (id.equals(current(c))) return;
        PackageManager pm = c.getPackageManager();
        pm.setComponentEnabledSetting(alias(c, id), PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP);
        for (String other : IDS) {
            if (other.equals(id)) continue;
            pm.setComponentEnabledSetting(alias(c, other), PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP);
        }
    }
}
