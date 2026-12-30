package com.mohammadia.smartdm;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** সাজানোর নিয়ম আর ZIP খোলার নিরাপত্তা; Android ছাড়াই চলে */
public class SixTest {
    static void ok(boolean b, String what) { if (!b) throw new AssertionError(what); }

    static File zip(String... pairs) throws IOException {
        File f = File.createTempFile("six", ".zip");
        f.deleteOnExit();
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f))) {
            for (int i = 0; i < pairs.length; i += 2) {
                z.putNextEntry(new ZipEntry(pairs[i]));
                z.write(pairs[i + 1].getBytes("UTF-8"));
                z.closeEntry();
            }
        }
        return f;
    }

    static int why(File f, Unzip.Sink s, long free) throws IOException {
        try { Unzip.extract(f, s, free); return 0; } catch (Unzip.Fail e) { return e.why; }
    }

    public static void main(String[] args) throws Exception {
        ok(ListSort.natural("file2.bin", "file10.bin") < 0, "natural");
        ok(ListSort.natural("a007", "a7") == 0, "zeros");
        ok(ListSort.compare("size-asc", "a", -1, 1, "b", 5, 1) > 0, "unknown size last asc");
        ok(ListSort.compare("size-desc", "a", -1, 1, "b", 5, 1) > 0, "unknown size last desc");
        ok(ListSort.compare("size-desc", "a", 9, 1, "b", 5, 1) < 0, "size desc");
        ok(ListSort.compare("name-desc", "a", 1, 1, "b", 1, 1) > 0, "name desc");
        ok(ListSort.compare("date-asc", "a", 1, 1, "b", 1, 2) < 0, "date asc");

        final LinkedHashMap<String, ByteArrayOutputStream> got = new LinkedHashMap<>();
        Unzip.Sink sink = parts -> { ByteArrayOutputStream o = new ByteArrayOutputStream(); got.put(String.join("/", parts), o); return o; };
        ok(Unzip.extract(zip("a.txt", "hello", "sub/বাংলা.txt", "x", ".hidden", "h"), sink, 1000) == 3, "count");
        ok(got.get("a.txt").toString().equals("hello") && got.containsKey("sub/বাংলা.txt") && got.containsKey("_hidden"), "content " + got.keySet());

        for (String bad : new String[]{"../evil", "a/../../evil", "..\\evil", "/etc/evil", "C:/evil", ".. /evil"}) {
            got.clear();
            ok(why(zip("ok.txt", "ok", bad, "evil"), sink, 1000) == Unzip.UNSAFE, "unsafe " + bad);
            ok(got.isEmpty(), "nothing written for " + bad);
        }
        ok(why(zip("big", "0123456789"), sink, 5) == Unzip.NO_SPACE, "space");
        File junk = File.createTempFile("junk", ".zip");
        junk.deleteOnExit();
        try (OutputStream o = new FileOutputStream(junk)) { o.write("not a zip".getBytes("UTF-8")); }
        ok(why(junk, sink, 1000) == Unzip.BAD, "junk");
        System.out.println("SIX JAVA TESTS PASSED");
    }
}
