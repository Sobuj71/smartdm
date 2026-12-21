package com.mohammadia.smartdm;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.Rational;

import java.util.ArrayList;

/** ভাসমান ছোট ভিডিও (Picture-in-Picture): অ্যাপ ছাড়লেও ভিডিও ছোট জানালায় চলে */
final class Pip {
    static boolean supported(Activity a) {
        return Build.VERSION.SDK_INT >= 26 && PrefsX.pip() && a.getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    static Rational ratio(int w, int h) {
        if (w <= 0 || h <= 0) return new Rational(16, 9);
        double r = (double) w / h;
        if (r > 2.39) return new Rational(239, 100);
        if (r < 1 / 2.39) return new Rational(100, 239);
        return new Rational(w, h);
    }

    /** ছোট জানালায় চালানো/থামানোর বোতাম (প্লেয়ারের জন্য; ব্রাউজারে actions null) */
    static PictureInPictureParams params(Activity a, int w, int h, boolean playerButtons) {
        PictureInPictureParams.Builder b = new PictureInPictureParams.Builder().setAspectRatio(ratio(w, h));
        if (playerButtons) {
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            ArrayList<RemoteAction> acts = new ArrayList<>();
            acts.add(act(a, R.drawable.ic_n_prev, T.s("mu_prev"), PendingIntent.getService(a, 31, new Intent(a, PlayerService.class).setAction(PlayerService.ACT_PREV), fl)));
            boolean pl = PlayerService.playing();
            acts.add(act(a, pl ? R.drawable.ic_n_pause : R.drawable.ic_n_play, pl ? T.s("pause") : T.s("play"),
                    PendingIntent.getService(a, 32, new Intent(a, PlayerService.class).setAction(PlayerService.ACT_TOGGLE), fl)));
            acts.add(act(a, R.drawable.ic_n_next, T.s("mu_next"), PendingIntent.getService(a, 33, new Intent(a, PlayerService.class).setAction(PlayerService.ACT_NEXT), fl)));
            b.setActions(acts);
        }
        return b.build();
    }

    static RemoteAction act(Activity a, int icon, String label, PendingIntent pi) {
        return new RemoteAction(Icon.createWithResource(a, icon), label, label, pi);
    }

    static boolean enter(Activity a, int w, int h, boolean playerButtons) {
        if (!supported(a)) return false;
        try { return a.enterPictureInPictureMode(params(a, w, h, playerButtons)); } catch (Exception e) { return false; }
    }

    static boolean inPip(Activity a) { return Build.VERSION.SDK_INT >= 24 && a.isInPictureInPictureMode(); }
}
