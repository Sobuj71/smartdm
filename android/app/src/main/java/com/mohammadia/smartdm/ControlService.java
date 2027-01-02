package com.mohammadia.smartdm;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Point;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Map;

/**
 * অন্য যন্ত্র থেকে এই ফোনে চাপ, টানা আর লেখা। ব্যবহারকারী নিজে সেটিংসে চালু করলে তবেই কাজ করে,
 * আর শুধু অনুমোদিত সংযোগের নির্দেশ মানে; পর্দার কিছু পড়ে রাখে না।
 */
public class ControlService extends AccessibilityService {
    static volatile ControlService on;

    @Override protected void onServiceConnected() { on = this; }
    @Override public void onDestroy() { on = null; super.onDestroy(); }
    @Override public boolean onUnbind(android.content.Intent i) { on = null; return false; }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }

    private static int num(Map<String, String> c, String k) {
        try { return Math.max(0, Math.min(10000, Integer.parseInt(c.get(k)))); } catch (Exception e) { return 0; }
    }

    private void stroke(int x, int y, int x2, int y2, long ms) {
        Point s = new Point();
        ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealSize(s);
        Path p = new Path();
        p.moveTo(x * (s.x - 1) / 10000f, y * (s.y - 1) / 10000f);
        if (x2 != x || y2 != y) p.lineTo(x2 * (s.x - 1) / 10000f, y2 * (s.y - 1) / 10000f);
        dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, ms)).build(), null, null);
    }

    boolean run(Map<String, String> c) {
        String t = c.get("t");
        if (t == null) return false;
        int x = num(c, "x"), y = num(c, "y");
        switch (t) {
            case "tap": stroke(x, y, x, y, 60); break;
            case "long": stroke(x, y, x, y, 700); break;
            case "swipe": stroke(x, y, num(c, "x2"), num(c, "y2"), 250); break;
            case "back": performGlobalAction(GLOBAL_ACTION_BACK); break;
            case "home": performGlobalAction(GLOBAL_ACTION_HOME); break;
            case "recents": performGlobalAction(GLOBAL_ACTION_RECENTS); break;
            case "text": type(c.get("s")); break;
            default: break;
        }
        return true;
    }

    /** যে ঘরে কার্সর আছে সেখানে লেখা যোগ করা */
    private void type(String s) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        AccessibilityNodeInfo f = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (f == null || s == null) return;
        CharSequence old = f.getText();
        if (old == null || (Build.VERSION.SDK_INT >= 26 && f.isShowingHintText())) old = "";
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, old.toString() + s);
        f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
    }
}
