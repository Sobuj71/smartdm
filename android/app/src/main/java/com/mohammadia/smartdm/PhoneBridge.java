package com.mohammadia.smartdm;

import android.Manifest;
import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.service.notification.StatusBarNotification;
import android.telecom.TelecomManager;
import android.telephony.SmsManager;
import android.telephony.TelephonyManager;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * যুক্ত কম্পিউটার থেকে ফোনের নোটিফিকেশন, SMS, কল আর অ্যাপ। ফোনে আলাদা করে চালু না থাকলে কিছুই করে না,
 * আর প্রতিটা অংশ নিজের Android অনুমতি ছাড়া চলে না।
 */
final class PhoneBridge {
    private PhoneBridge() { }

    static final String[] PERMS = {Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS};

    static boolean has(Context c, String p) { return c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    static boolean notesAllowed(Context c) {
        String s = android.provider.Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(new ComponentName(c, NotifyService.class).flattenToString());
    }

    /** null = ব্যবহারকারী চালু করেননি */
    static byte[] call(Context c, Map<String, String> cmd) {
        if (!AccessStore.phoneOn()) return null;
        JSONObject out = new JSONObject();
        try {
            String t = cmd.get("t");
            if ("state".equals(t)) state(c, out);
            else if ("sms".equals(t)) sms(c, out);
            else if ("apps".equals(t)) apps(c, out);
            else out.put("done", act(c, t, cmd));
        } catch (Exception e) {
            Log.w("SmartDM", "PHONE " + e);
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static boolean act(Context c, String t, Map<String, String> cmd) throws Exception {
        NotifyService n = NotifyService.on;
        String key = cmd.get("key"), text = cmd.get("text"), number = cmd.get("number");
        if ("reply".equals(t)) return n != null && key != null && text != null && n.reply(key, text);
        if ("dismiss".equals(t)) { if (n == null || key == null) return false; n.cancelNotification(key); return true; }
        if ("smsSend".equals(t)) {
            if (!has(c, Manifest.permission.SEND_SMS) || number == null || !number.matches("[+0-9 ()-]{3,30}") || text == null || text.isEmpty()) return false;
            SmsManager m = SmsManager.getDefault();
            ArrayList<String> parts = m.divideMessage(text.length() > 1000 ? text.substring(0, 1000) : text);
            m.sendMultipartTextMessage(number, null, parts, null, null);
            return true;
        }
        TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
        if ("answer".equals(t)) {
            if (Build.VERSION.SDK_INT < 26 || !has(c, Manifest.permission.ANSWER_PHONE_CALLS)) return false;
            tm.acceptRingingCall();
            return true;
        }
        if ("hangup".equals(t)) return Build.VERSION.SDK_INT >= 28 && has(c, Manifest.permission.ANSWER_PHONE_CALLS) && tm.endCall();
        if ("dial".equals(t)) {
            // *, # দেওয়া গোপন কোড দূর থেকে চালানো যায় না
            if (!has(c, Manifest.permission.CALL_PHONE) || number == null || !number.matches("[+0-9 ()-]{3,30}")) return false;
            tm.placeCall(Uri.fromParts("tel", number, null), new android.os.Bundle());
            return true;
        }
        if ("open".equals(t)) {
            // পেছন থেকে অন্য অ্যাপ খোলা যায় কেবল "চালাতে দিন" (Accessibility) চালু থাকলে
            ControlService s = ControlService.on;
            Intent i = cmd.get("pkg") == null ? null : c.getPackageManager().getLaunchIntentForPackage(cmd.get("pkg"));
            if (s == null || i == null) return false;
            s.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        }
        return false;
    }

    private static void state(Context c, JSONObject out) throws Exception {
        JSONObject can = new JSONObject();
        NotifyService n = NotifyService.on;
        can.put("notes", n != null);
        can.put("sms", has(c, Manifest.permission.READ_SMS));
        can.put("calls", has(c, Manifest.permission.ANSWER_PHONE_CALLS) && has(c, Manifest.permission.CALL_PHONE));
        can.put("apps", ControlService.on != null);
        out.put("can", can);
        String call = "idle";
        if (has(c, Manifest.permission.READ_PHONE_STATE)) {
            int s = ((TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE)).getCallState();
            call = s == TelephonyManager.CALL_STATE_RINGING ? "ringing" : s == TelephonyManager.CALL_STATE_OFFHOOK ? "offhook" : "idle";
        }
        out.put("call", call);
        JSONArray list = new JSONArray();
        if (n != null) for (StatusBarNotification s : n.getActiveNotifications()) {
            Notification x = s.getNotification();
            if (s.getPackageName().equals(c.getPackageName()) || (x.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            CharSequence title = x.extras.getCharSequence(Notification.EXTRA_TITLE), text = x.extras.getCharSequence(Notification.EXTRA_TEXT);
            if (title == null && text == null) continue;
            list.put(new JSONObject().put("key", s.getKey()).put("app", label(c, s.getPackageName())).put("title", cut(title)).put("text", cut(text))
                    .put("time", s.getPostTime()).put("reply", NotifyService.replyOf(x) != null));
            if (list.length() >= 50) break;
        }
        out.put("notes", list);
    }

    private static void sms(Context c, JSONObject out) throws Exception {
        JSONArray list = new JSONArray();
        if (has(c, Manifest.permission.READ_SMS)) {
            try (Cursor q = c.getContentResolver().query(Uri.parse("content://sms"), new String[]{"address", "body", "date", "type"}, null, null, "date DESC")) {
                while (q != null && q.moveToNext() && list.length() < 200)
                    list.put(new JSONObject().put("addr", q.getString(0) == null ? "" : q.getString(0)).put("text", cut(q.getString(1)))
                            .put("time", q.getLong(2)).put("out", q.getInt(3) != 1));
            }
        }
        out.put("sms", list);
    }

    private static void apps(Context c, JSONObject out) throws Exception {
        PackageManager pm = c.getPackageManager();
        List<ResolveInfo> found = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        found.sort(new ResolveInfo.DisplayNameComparator(pm));
        JSONArray list = new JSONArray();
        for (ResolveInfo r : found) list.put(new JSONObject().put("pkg", r.activityInfo.packageName).put("name", r.loadLabel(pm).toString()));
        out.put("apps", list);
    }

    private static String label(Context c, String pkg) {
        try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { return pkg; }
    }

    private static String cut(CharSequence s) {
        if (s == null) return "";
        return s.length() > 1000 ? s.subSequence(0, 1000).toString() : s.toString();
    }
}
