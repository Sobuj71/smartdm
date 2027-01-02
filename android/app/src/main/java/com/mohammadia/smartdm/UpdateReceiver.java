package com.mohammadia.smartdm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.util.Log;

/** অ্যাপের ভেতর থেকে আপডেট ইনস্টলের ফল: Android-এর নিশ্চিতকরণ পাতা খোলা, ভুল হলে জানানো */
public final class UpdateReceiver extends BroadcastReceiver {
    @SuppressWarnings("deprecation")
    @Override public void onReceive(Context c, Intent i) {
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        Log.i("SmartDM", "UPDATE status " + st + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (ask != null) try { c.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception e) { Ui.toast(c, T.s("app_err_install")); }
        } else if (st != PackageInstaller.STATUS_SUCCESS && st != PackageInstaller.STATUS_FAILURE_ABORTED) {
            String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Ui.toast(c, T.s(st == PackageInstaller.STATUS_FAILURE_STORAGE ? "app_err_space" : "app_err_install") + (m == null ? "" : "\n" + m));
        }
    }
}
