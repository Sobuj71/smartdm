package com.mohammadia.smartdm;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;

/** পর্দা দেখাতে Android-এর নিজের অনুমতির জানালা; ব্যবহারকারী "শুরু" চাপলে তবেই চালু */
public class ScreenAskActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) return;
        // শব্দও পাঠাতে চাইলে মাইক্রোফোনের অনুমতি লাগে (Android-এর নিয়ম); না দিলে শুধু ছবি যায়
        if (Build.VERSION.SDK_INT >= 29 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 42);
        else ask();
    }

    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req == 42) ask();
    }

    private void ask() {
        try { startActivityForResult(((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE)).createScreenCaptureIntent(), 41); }
        catch (Exception e) { Ui.toast(this, e.getMessage()); finish(); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 41 && res == RESULT_OK && data != null) ScreenService.start(this, res, data);
        finish();
    }
}
