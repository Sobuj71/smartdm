package com.mohammadia.smartdm;

import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

/** আঙুল টেনে পরের/আগের গান (বাঁয়ে টানলে পরের, ডানে টানলে আগের), ওপরে টানলে বড় প্লেয়ার। চাপ দেওয়া আগের মতো কাজ করে। */
final class Swipe {
    static void attach(View v, Runnable next, Runnable prev, Runnable up) {
        final boolean[] flung = {false};
        GestureDetector g = new GestureDetector(v.getContext(), new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { flung[0] = false; return false; }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (a == null || b == null) return false;
                float dx = b.getX() - a.getX(), dy = b.getY() - a.getY();
                if (Math.abs(dx) > Ui.dp(50) && Math.abs(dx) > Math.abs(dy) * 1.3f && Math.abs(vx) > 400) {
                    boolean left = dx < 0;
                    Runnable r = left ? next : prev;
                    if (r == null) return false;
                    flung[0] = true;
                    nudge(v, left ? -1 : 1);
                    r.run();
                    return true;
                }
                if (up != null && dy < -Ui.dp(50) && Math.abs(dy) > Math.abs(dx) * 1.3f && Math.abs(vy) > 400) {
                    flung[0] = true;
                    up.run();
                    return true;
                }
                return false;
            }
        });
        v.setOnTouchListener((view, e) -> {
            g.onTouchEvent(e);
            if (e.getActionMasked() == MotionEvent.ACTION_UP && flung[0]) {   // টানা হলে চাপ হিসেবে ধরা নয়
                view.setPressed(false);
                e.setAction(MotionEvent.ACTION_CANCEL);
                view.onTouchEvent(e);
                return true;
            }
            return false;
        });
    }

    /** টানার দিকে একটু সরে আবার ফেরা */
    static void nudge(View v, int dir) {
        v.animate().translationX(dir * Ui.dp(36)).alpha(0.4f).setDuration(120).withEndAction(() -> {
            v.setTranslationX(-dir * Ui.dp(24));
            v.animate().translationX(0).alpha(1f).setDuration(180).start();
        }).start();
    }
}
