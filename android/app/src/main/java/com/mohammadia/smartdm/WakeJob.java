package com.mohammadia.smartdm;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** শর্ত মিললে (নেট এল, চার্জে লাগানো হলো, রাতের সময় হলো) ফোন এটা চালায়, তাতে অপেক্ষার ডাউনলোড আবার শুরু হয় */
public class WakeJob extends JobService {
    @Override public boolean onStartJob(JobParameters p) {
        if (p.getJobId() == Watch.JOB) {   // চ্যানেলের নতুন ভিডিও দেখা (Watch.java)
            new Thread(() -> { try { Watch.checkAll(); } finally { jobFinished(p, false); } }, "watch").start();
            return true;
        }
        Gate.lastPlan = "";
        Hub.netBack();
        return false;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }
}
