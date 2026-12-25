package com.mohammadia.smartdm;

import android.content.Context;

import java.io.File;
import java.util.List;

/** youtubedl-android-এর সাথে আসা ffmpeg আর aria2c সরাসরি চালানো (লাইভ রেকর্ড আর টরেন্টের জন্য) */
final class Native {
    static File packages(Context c) { return new File(c.getNoBackupFilesDir(), "youtubedl-android/packages"); }

    static File cert(Context c) { return new File(packages(c), "python/usr/etc/tls/cert.pem"); }

    /** lib = "libffmpeg.so" বা "libaria2c.so"; বাকিটা ওই প্রোগ্রামের আর্গুমেন্ট */
    static Process start(Context c, String lib, List<String> args, File dir) throws java.io.IOException {
        args.add(0, new File(c.getApplicationInfo().nativeLibraryDir, lib).getAbsolutePath());
        ProcessBuilder pb = new ProcessBuilder(args);
        File p = packages(c);
        pb.environment().put("LD_LIBRARY_PATH", new File(p, "python/usr/lib") + ":" + new File(p, "ffmpeg/usr/lib") + ":" + new File(p, "aria2c/usr/lib"));
        pb.environment().put("SSL_CERT_FILE", cert(c).getAbsolutePath());
        pb.environment().put("HOME", c.getFilesDir().getAbsolutePath());
        if (dir != null) pb.directory(dir);
        pb.redirectErrorStream(true);
        return pb.start();
    }

    private Native() { }
}
