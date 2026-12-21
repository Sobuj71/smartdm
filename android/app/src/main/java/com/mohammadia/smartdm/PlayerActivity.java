package com.mohammadia.smartdm;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.util.Locale;

/** নামানো ভিডিও বা গান অ্যাপের ভেতরেই চালানো। গান স্ক্রিন বন্ধ করলেও চলে (PlayerService)। */
public class PlayerActivity extends Activity {
    final Handler h = new Handler(Looper.getMainLooper());
    VideoView video;
    TextView title, pos;
    SeekBar seek;
    LinearLayout audioBox;
    boolean isAudio;

    static boolean isAudio(Item it) { return ListFilter.typeOf(it) == 2; }
    static boolean playable(Item it) { int t = ListFilter.typeOf(it); return it.finalUri != null && (t == 1 || t == 2); }

    /** চালানো গেলে true; না গেলে অন্য অ্যাপে খোলার জন্য false */
    static boolean play(Activity a, Item it) {
        if (!playable(it)) return false;
        a.startActivity(new Intent(a, PlayerActivity.class).putExtra("id", it.id));
        return true;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Pal.apply(this);
        Item it = Hub.get(getIntent().getLongExtra("id", -1));
        if (it == null || it.finalUri == null) { finish(); return; }
        isAudio = isAudio(it);
        Uri u = Uri.parse(it.finalUri);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(isAudio ? Pal.bg : Color.BLACK);
        if (isAudio) {
            audioBox = Ui.col(this);
            audioBox.setGravity(Gravity.CENTER_HORIZONTAL);
            audioBox.setPadding(Ui.dp(24), Ui.dp(24), Ui.dp(24), Ui.dp(24));
            audioBox.addView(Ui.badge(this, it.ext(), 96));
            title = Ui.text(this, it.name, 17, Pal.text, true);
            title.setGravity(Gravity.CENTER);
            audioBox.addView(title, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 18, 0, 6));
            audioBox.addView(Ui.one(this, T.s("bg_play"), 12.5f, Pal.sub, false));
            seek = new SeekBar(this);
            audioBox.addView(seek, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 22, 0, 4));
            pos = Ui.one(this, "", 12.5f, Pal.sub, false);
            audioBox.addView(pos);
            LinearLayout ctl = Ui.row(this);
            ctl.setGravity(Gravity.CENTER);
            ctl.addView(Ui.iconBtn(this, Icon.BACK, Pal.text, 52, v -> PlayerService.seekBy(-10_000)));
            ctl.addView(Ui.iconBtn(this, Icon.PLAY, Pal.accent, 64, v -> PlayerService.toggle(this)), Ui.margins(Ui.lp(Ui.dp(64), Ui.dp(64)), 18, 0, 18, 0));
            ctl.addView(Ui.iconBtn(this, Icon.FWD, Pal.text, 52, v -> PlayerService.seekBy(10_000)));
            audioBox.addView(ctl, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 16, 0, 0));
            audioBox.addView(Ui.button(this, Icon.OPEN, T.s("open_other"), 2, v -> ItemRow.open(this, it)), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), 0, 22, 0, 0));
            root.addView(audioBox, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.CENTER));
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) PlayerService.seekTo(p); }
                @Override public void onStartTrackingTouch(SeekBar s) { }
                @Override public void onStopTrackingTouch(SeekBar s) { }
            });
            PlayerService.start(this, u, it.name);
            h.post(tick);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            video = new VideoView(this);
            MediaController mc = new MediaController(this);
            mc.setAnchorView(video);
            video.setMediaController(mc);
            video.setVideoURI(u);
            video.setOnPreparedListener(mp -> video.start());
            video.setOnErrorListener((mp, what, extra) -> { Ui.toast(this, T.s("cant_play")); ItemRow.open(this, it); finish(); return true; });
            root.addView(video, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH, Gravity.CENTER));
            root.addView(Ui.iconBtn(this, Icon.CLOSE, Color.WHITE, 44, v -> finish()), new FrameLayout.LayoutParams(Ui.dp(44), Ui.dp(44), Gravity.TOP | Gravity.END));
        }
        setContentView(root);
    }

    final Runnable tick = new Runnable() {
        @Override public void run() {
            if (seek != null) {
                int d = PlayerService.duration(), p = PlayerService.position();
                if (d > 0) { seek.setMax(d); seek.setProgress(p); }
                pos.setText(t(p) + " / " + t(d));
            }
            h.postDelayed(this, 500);
        }
    };

    static String t(int ms) { int s = Math.max(0, ms / 1000); return String.format(Locale.US, "%d:%02d", s / 60, s % 60); }

    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy(); }
}
