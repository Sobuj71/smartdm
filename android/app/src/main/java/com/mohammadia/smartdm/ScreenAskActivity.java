package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

/** পর্দা দেখাতে Android-এর নিজের অনুমতির জানালা; ব্যবহারকারী "শুরু" চাপলে তবেই চালু */
public class ScreenAskActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) return;
        try { startActivityForResult(((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE)).createScreenCaptureIntent(), 41); }
        catch (Exception e) { Ui.toast(this, e.getMessage()); finish(); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 41 && res == RESULT_OK && data != null) ScreenService.start(this, res, data);
        finish();
    }
}
