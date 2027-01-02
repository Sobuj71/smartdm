package com.mohammadia.smartdm;

import android.app.Notification;
import android.app.RemoteInput;
import android.content.Intent;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** ব্যবহারকারী সেটিং থেকে চালু করলে তবেই: ফোনের নোটিফিকেশন যুক্ত কম্পিউটারে দেখানো আর উত্তর দেওয়া */
public class NotifyService extends NotificationListenerService {
    static volatile NotifyService on;

    @Override public void onListenerConnected() { on = this; Access.version++; }
    @Override public void onListenerDisconnected() { on = null; Access.version++; }
    @Override public void onDestroy() { on = null; super.onDestroy(); }

    /** উত্তর লেখার ঘরওয়ালা প্রথম বোতাম */
    static Notification.Action replyOf(Notification n) {
        if (n.actions != null)
            for (Notification.Action a : n.actions)
                if (a.getRemoteInputs() != null && a.getRemoteInputs().length > 0 && a.actionIntent != null) return a;
        return null;
    }

    StatusBarNotification find(String key) {
        for (StatusBarNotification s : getActiveNotifications()) if (s.getKey().equals(key)) return s;
        return null;
    }

    boolean reply(String key, String text) {
        StatusBarNotification s = find(key);
        Notification.Action a = s == null ? null : replyOf(s.getNotification());
        if (a == null) return false;
        Intent i = new Intent();
        Bundle b = new Bundle();
        for (RemoteInput r : a.getRemoteInputs()) b.putCharSequence(r.getResultKey(), text);
        RemoteInput.addResultsToIntent(a.getRemoteInputs(), i, b);
        try { a.actionIntent.send(this, 0, i); return true; }
        catch (android.app.PendingIntent.CanceledException e) { return false; }
    }
}
