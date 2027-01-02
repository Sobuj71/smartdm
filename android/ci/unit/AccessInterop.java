package com.mohammadia.smartdm;

import java.io.File;
import java.io.FileInputStream;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.util.Collections;

/** test/access.test.js এটা চালায়: "host <ফোল্ডার>" বা "client <ঠিকানা> <কাজের ফোল্ডার>" */
public class AccessInterop {
    public static void main(String[] args) throws Exception {
        if (args[0].equals("host")) {
            ServerSocket s = new ServerSocket(0);
            AccessCore.Host[] h = new AccessCore.Host[1];
            h[0] = new AccessCore.Host(Collections.singletonList(new AccessCore.Root("Phone", "ফোন", new File(args[1]))), "Java Phone", "phone", () -> {
                AccessCore.Ask a = h[0].ask;
                if (a != null) { System.out.println("ASK " + a.sas); System.out.flush(); h[0].answer(a.id, true); }
            });
            // ধরন অনুযায়ী দেখার নকল ভাণ্ডার
            File big = new File(args[1], "বড় ফাইল.bin");
            h[0].library = new AccessCore.Library() {
                public java.util.List<AccessCore.Entry> list(String kind) {
                    return Collections.singletonList(new AccessCore.Entry(false, big.length(), "1", "a.jpg"));
                }
                public byte[] read(String kind, String id, long off, long[] size) throws Exception {
                    try (java.io.RandomAccessFile r = new java.io.RandomAccessFile(big, "r")) {
                        size[0] = r.length();
                        byte[] b = new byte[(int) Math.max(0, Math.min(AccessCore.CHUNK, size[0] - off))];
                        r.seek(off);
                        r.readFully(b);
                        return b;
                    }
                }
                public byte[] thumb(String kind, String id) { return "THUMB".getBytes(); }
            };
            h[0].setPassword("phone-secret-99");
            h[0].start(s);
            System.out.println("PORT " + s.getLocalPort());
            System.out.flush();
            Thread.sleep(60000);
            return;
        }
        if (args[0].equals("password")) {
            AccessCore.Client p = AccessCore.Client.connect(u -> (HttpURLConnection) u.openConnection(), args[1], "Java Phone", "phone", code -> { System.out.println("ASKED"); System.exit(1); }, args[2]);
            StringBuilder got = new StringBuilder();
            for (AccessCore.Entry e : p.list("Desktop")) got.append(e.name).append('|');
            System.out.println("LIST " + got);
            p.close();
            System.out.println("DONE");
            System.exit(0);
        }
        AccessCore.Client c = AccessCore.Client.connect(u -> (HttpURLConnection) u.openConnection(), args[1], "Java Phone", "phone", code -> { System.out.println("CODE " + code); System.out.flush(); });
        File work = new File(args[2]);
        StringBuilder names = new StringBuilder();
        for (AccessCore.Entry e : c.list("Desktop")) names.append(e.name).append('|');
        System.out.println("LIST " + names);
        File got = new File(work, "got.bin");
        c.download("Desktop/বড় ফাইল.bin", got, (a, b) -> true);
        try (FileInputStream in = new FileInputStream(got)) {
            System.out.println("UP " + c.upload(in, "বড় ফাইল.bin", got.length(), "Desktop", (a, b) -> true));
        }
        try { c.list("Desktop/.."); System.out.println("ESCAPED"); } catch (AccessCore.Fail e) { System.out.println("REFUSED " + e.getMessage()); }
        c.close();
        System.out.println("DONE");
        System.exit(0);
    }
}
