package com.rimdroid.premium;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.rimdroid.CloudSyncState;
import com.rimdroid.LauncherPreferences;
import com.rimdroid.SteamCloudSpike;
import com.rimdroid.SteamDownloadSpike;
import com.rimdroid.game.GameInstance;

import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Keeps an instance's saves in step with Steam Cloud on its own, with the session stored at sign-in:
 * the cloud's newer saves come down before Play, this phone's newer saves go up after the game.
 *
 * Nothing is ever lost: a local save is backed up (Colonies, Backups) before a newer cloud copy
 * replaces it, a save that is newer here is never overwritten, and nothing is deleted from the
 * cloud. Every call blocks, so run it off the main thread. Never throws.
 */
final class CloudSync {
    private static final String TAG = "RimDroid/CloudSync";
    private static final int APP_ID = SteamDownloadSpike.RIMWORLD_APP_ID;
    static final String KEY_ON = "pd_cloud_sync";
    private static final String KEY_LAST = "pd_cloud_last_";

    /** What one pull or push did. */
    static final class Result {
        int moved;               // saves brought down (pull) or sent up (push)
        boolean ran;             // signed in, switched on, and Steam answered
        boolean rejected;        // the stored session is no longer valid: sign in again
    }

    private CloudSync() { }

    /** Signed in, switched on, and online (offline, Play must not wait for a sync that can't run). */
    static boolean enabled(Context c) {
        return SteamAccount.isSignedIn(c) && switchedOn() && online(c);
    }

    private static boolean online(Context c) {
        try {
            android.net.ConnectivityManager cm = c.getSystemService(android.net.ConnectivityManager.class);
            android.net.NetworkCapabilities nc = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Throwable t) {
            return true;   // can't tell: let the timeout decide
        }
    }

    static boolean switchedOn() {
        return LauncherPreferences.requireSingleton().getSharedPrefs().getBoolean(KEY_ON, true);
    }

    static void setSwitchedOn(boolean on) {
        LauncherPreferences.requireSingleton().getSharedPrefs().edit().putBoolean(KEY_ON, on).apply();
    }

    /** When this instance last finished a sync with Steam Cloud, or 0. */
    static long lastSync(GameInstance gi) {
        return gi == null ? 0 : prefs().getLong(KEY_LAST + gi.getName(), 0);
    }

    private static SharedPreferences prefs() {
        return LauncherPreferences.requireSingleton().getSharedPrefs();
    }

    /** Bring the cloud's newer saves down. Gives up (keeping everything as it was) after the timeout. */
    static Result pull(Context context, GameInstance gi, long timeoutMs) {
        Result r = new Result();
        try {
            if (gi == null || !enabled(context)) return r;
            SteamAccount acc = SteamAccount.load(context);
            if (acc == null) return r;
            File saves = SaveFiles.savesDir(gi);
            File temp = new File(context.getCacheDir(), "cloud_sync/" + gi.getName());
            AtomicBoolean rejected = new AtomicBoolean();
            AtomicBoolean ok = new AtomicBoolean();
            SteamCloudSpike spike = SteamCloudSpike.forPull(null, null, APP_ID, temp, saves,
                    listener(rejected, ok, null, "Downloaded")).withSession(acc.accountName, acc.refreshToken);
            run(spike, timeoutMs);
            if (rejected.get()) return rejected(context, r);
            if (!ok.get()) return r;

            File[] got = temp.listFiles();
            if (got != null && got.length > 0) {
                if (!saves.isDirectory() && !saves.mkdirs()) return r;
                CloudSyncState state = CloudSyncState.load(gi.getName());
                for (File f : got) {
                    File dest = new File(saves, f.getName());
                    // Only a cloud copy newer than the one here replaces it, and only after a backup.
                    boolean take = !dest.exists() || f.lastModified() > dest.lastModified() + 2000L;
                    if (take && dest.exists() && SaveFiles.backUp(gi, dest) == null) take = false;
                    if (take && move(f, dest)) {
                        r.moved++;
                        String sha = SteamCloudSpike.sha1Hex(dest);
                        if (sha != null) state.remember(dest.getName(), sha);
                    }
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
                state.save();
            }
            r.ran = true;
            stamp(gi);
            Log.i(TAG, "pull: " + r.moved + " save(s) from the cloud into " + gi.getName());
        } catch (Throwable t) {
            Log.w(TAG, "pull skipped", t);
        }
        return r;
    }

    /** Send this phone's newer saves up. */
    static Result push(Context context, GameInstance gi, long timeoutMs) {
        Result r = new Result();
        try {
            if (gi == null || !enabled(context)) return r;
            if (!SaveFiles.savesDir(gi).isDirectory()) return r;
            SteamAccount acc = SteamAccount.load(context);
            if (acc == null) return r;
            AtomicBoolean rejected = new AtomicBoolean();
            AtomicBoolean ok = new AtomicBoolean();
            AtomicInteger sent = new AtomicInteger();
            SteamCloudSpike spike = SteamCloudSpike.forPush(null, null, APP_ID, gi.getName(),
                    listener(rejected, ok, sent, "Sent: ")).withSession(acc.accountName, acc.refreshToken)
                    .autoSync(true);
            run(spike, timeoutMs);
            if (rejected.get()) return rejected(context, r);
            if (!ok.get()) return r;
            r.moved = sent.get();
            r.ran = true;
            stamp(gi);
            Log.i(TAG, "push: " + r.moved + " save(s) from " + gi.getName() + " to the cloud");
        } catch (Throwable t) {
            Log.w(TAG, "push skipped", t);
        }
        return r;
    }

    private static Result rejected(Context context, Result r) {
        // A refused session can't be fixed by retrying: sign out, so Settings asks for a sign-in.
        SteamAccount.signOut(context);
        r.rejected = true;
        return r;
    }

    private static void stamp(GameInstance gi) {
        prefs().edit().putLong(KEY_LAST + gi.getName(), System.currentTimeMillis()).apply();
    }

    /** Done messages that mean Steam answered and the job finished (see SteamCloudSpike). */
    private static boolean finished(String m) {
        return m != null && (m.startsWith("Downloaded ") || m.startsWith("Cloud enumeration OK")
                || m.startsWith("Send complete") || m.startsWith("Nothing to send"));
    }

    private static SteamCloudSpike.CloudListener listener(AtomicBoolean rejected, AtomicBoolean ok,
                                                          AtomicInteger count, String countPrefix) {
        return new SteamCloudSpike.CloudListener() {
            @Override public void onFileList(java.util.List<SteamCloudSpike.CloudFile> files) { }
            @Override public java.util.concurrent.CompletableFuture<String> requestSteamGuardCode(boolean previousWrong, String email) {
                // A stored session never asks for a code; if Steam does, this sync just gives up.
                return java.util.concurrent.CompletableFuture.completedFuture(null);
            }
            @Override public void onProgress(String message) {
                if (count != null && message != null && message.startsWith(countPrefix)) count.incrementAndGet();
            }
            @Override public void onSessionRejected() { rejected.set(true); }
            @Override public void onDone(String message) { ok.set(finished(message)); }
        };
    }

    /** Runs the job on its own thread and waits for it, cancelling it at the timeout. */
    private static void run(SteamCloudSpike spike, long timeoutMs) throws InterruptedException {
        CountDownLatch end = new CountDownLatch(1);
        Thread t = new Thread(() -> {
            try { spike.run(); } finally { end.countDown(); }
        }, "rd-cloud-sync");
        t.start();
        if (!end.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            Log.i(TAG, "Steam Cloud did not answer in time: skipped");
            spike.cancel();
            end.await(5, TimeUnit.SECONDS);
        }
    }

    private static boolean move(File from, File to) {
        long when = from.lastModified();
        File tmp = new File(to.getPath() + ".rdtmp");
        //noinspection ResultOfMethodCallIgnored
        tmp.delete();
        boolean ok = from.renameTo(tmp);
        if (!ok) {
            try {
                java.nio.file.Files.copy(from.toPath(), tmp.toPath());
                ok = true;
            } catch (Exception e) {
                return false;
            }
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.setLastModified(when);
        //noinspection ResultOfMethodCallIgnored
        to.delete();
        return tmp.renameTo(to);
    }
}
