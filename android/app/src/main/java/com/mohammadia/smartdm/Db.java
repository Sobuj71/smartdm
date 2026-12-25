package com.mohammadia.smartdm;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** ডাউনলোডের তালিকা ফোনে জমা রাখে, যাতে অ্যাপ বন্ধ হলেও Resume করা যায়। */
public class Db extends SQLiteOpenHelper {
    public Db(Context c) { super(c, "smartdm.db", null, 2); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE items (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT, name TEXT, mime TEXT, referer TEXT, cookies TEXT, ua TEXT," +
                " temp TEXT, final_uri TEXT, error TEXT, format TEXT, site TEXT, total INTEGER, done INTEGER, created INTEGER, finished INTEGER," +
                " lim INTEGER, status INTEGER, conns INTEGER, kind INTEGER, resumable INTEGER, open_done INTEGER, notify_done INTEGER, segs TEXT, thumb_url TEXT, save_dir TEXT)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) {
        if (o < 2) {   // আগের ডাউনলোডের তালিকা অক্ষত রেখে দুটো নতুন ঘর
            db.execSQL("ALTER TABLE items ADD COLUMN thumb_url TEXT");
            db.execSQL("ALTER TABLE items ADD COLUMN save_dir TEXT");
        }
    }

    private ContentValues cv(Item it) {
        ContentValues v = new ContentValues();
        v.put("url", it.url); v.put("name", it.name); v.put("mime", it.mime); v.put("referer", it.referer);
        v.put("cookies", it.cookies); v.put("ua", it.ua); v.put("temp", it.tempPath); v.put("final_uri", it.finalUri);
        v.put("error", it.error); v.put("format", it.format); v.put("site", it.site); v.put("total", it.total);
        v.put("done", it.done); v.put("created", it.created); v.put("finished", it.finished); v.put("lim", it.limit);
        v.put("status", it.status); v.put("conns", it.conns); v.put("kind", it.kind); v.put("resumable", it.resumable ? 1 : 0);
        v.put("open_done", it.openWhenDone ? 1 : 0); v.put("notify_done", it.notifyWhenDone ? 1 : 0);
        v.put("segs", it.segsToString()); v.put("thumb_url", it.thumbUrl); v.put("save_dir", it.saveDir);
        return v;
    }

    public synchronized void insert(Item it) {
        it.id = getWritableDatabase().insert("items", null, cv(it));
    }

    public synchronized void save(Item it) {
        if (it.id <= 0) { insert(it); return; }
        getWritableDatabase().update("items", cv(it), "id=?", new String[]{String.valueOf(it.id)});
    }

    public synchronized void delete(long id) {
        getWritableDatabase().delete("items", "id=?", new String[]{String.valueOf(id)});
    }

    public synchronized List<Item> all() {
        ArrayList<Item> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("items", null, null, null, null, null, "id DESC")) {
            while (c.moveToNext()) {
                Item it = new Item();
                it.id = c.getLong(c.getColumnIndexOrThrow("id"));
                it.url = s(c, "url"); it.name = s(c, "name"); it.mime = s(c, "mime"); it.referer = s(c, "referer");
                it.cookies = s(c, "cookies"); it.ua = s(c, "ua"); it.tempPath = s(c, "temp"); it.finalUri = s(c, "final_uri");
                it.error = s(c, "error"); it.format = s(c, "format"); it.site = s(c, "site");
                it.total = l(c, "total"); it.done = l(c, "done"); it.created = l(c, "created"); it.finished = l(c, "finished");
                it.limit = l(c, "lim"); it.status = (int) l(c, "status"); it.conns = (int) l(c, "conns"); it.kind = (int) l(c, "kind");
                it.resumable = l(c, "resumable") == 1; it.openWhenDone = l(c, "open_done") == 1; it.notifyWhenDone = l(c, "notify_done") == 1;
                it.segsFromString(s(c, "segs"));
                it.thumbUrl = s(c, "thumb_url"); it.saveDir = s(c, "save_dir");
                if (it.name == null) it.name = "";
                if (it.url == null) it.url = "";
                out.add(it);
            }
        }
        return out;
    }

    private static String s(Cursor c, String k) { int i = c.getColumnIndexOrThrow(k); return c.isNull(i) ? null : c.getString(i); }
    private static long l(Cursor c, String k) { int i = c.getColumnIndexOrThrow(k); return c.isNull(i) ? 0 : c.getLong(i); }
}
