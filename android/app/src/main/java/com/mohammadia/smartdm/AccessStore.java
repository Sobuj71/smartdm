package com.mohammadia.smartdm;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** ডিভাইস অ্যাক্সেসের সেভ করা জিনিস: নিজের পাসওয়ার্ড, চেনা ঠিকানা, কে কখন ঢুকল। পাসওয়ার্ড Android Keystore-এর চাবিতে বন্ধ থাকে। */
final class AccessStore {
    private static SecretKey key() throws Exception {
        KeyStore s = KeyStore.getInstance("AndroidKeyStore");
        s.load(null);
        if (!s.containsAlias("smartdm_access")) {
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder("smartdm_access", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            g.generateKey();
        }
        return (SecretKey) s.getKey("smartdm_access", null);
    }

    private static String lock(String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            return Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(c.doFinal(s.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        } catch (Exception e) { return ""; }
    }

    private static String unlock(String s) {
        try {
            String[] p = s.split(":");
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) { return ""; }
    }

    static String password() { return unlock(PrefsX.sp().getString("acc_pw", "")); }
    static void password(String p) { PrefsX.sp().edit().putString("acc_pw", lock(p)).apply(); }

    static boolean clipOn() { return PrefsX.sp().getBoolean("acc_clip", true); }
    static void clipOn(boolean v) { PrefsX.sp().edit().putBoolean("acc_clip", v).apply(); }

    static boolean phoneOn() { return PrefsX.sp().getBoolean("acc_phone", false); }
    static void phoneOn(boolean v) { PrefsX.sp().edit().putBoolean("acc_phone", v).apply(); }

    static boolean wasOn() { return PrefsX.sp().getBoolean("acc_on", false); }
    static void wasOn(boolean v) { PrefsX.sp().edit().putBoolean("acc_on", v).apply(); }

    private static JSONArray list(String k) {
        try { return new JSONArray(PrefsX.sp().getString(k, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    static final class Saved {
        final String addr, name, password;
        Saved(String addr, String name, String password) { this.addr = addr; this.name = name; this.password = password; }
    }

    static ArrayList<Saved> saved() {
        ArrayList<Saved> out = new ArrayList<>();
        JSONArray a = list("acc_saved");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) out.add(new Saved(o.optString("addr"), o.optString("name"), unlock(o.optString("pw"))));
        }
        return out;
    }

    static String passwordFor(String addr) {
        for (Saved s : saved()) if (s.addr.equals(addr)) return s.password;
        return "";
    }

    /** নতুনটা ওপরে; password ফাঁকা হলে সেভ থাকে না */
    static void remember(String addr, String name, String password) {
        JSONArray a = list("acc_saved"), out = new JSONArray();
        try { out.put(new JSONObject().put("addr", addr).put("name", name).put("pw", lock(password))); } catch (Exception ignored) { }
        for (int i = 0; i < a.length() && out.length() < 12; i++)
            if (!addr.equals(a.optJSONObject(i).optString("addr"))) out.put(a.optJSONObject(i));
        PrefsX.sp().edit().putString("acc_saved", out.toString()).apply();
    }

    static void forget(String addr) {
        JSONArray a = list("acc_saved"), out = new JSONArray();
        for (int i = 0; i < a.length(); i++) if (!addr.equals(a.optJSONObject(i).optString("addr"))) out.put(a.optJSONObject(i));
        PrefsX.sp().edit().putString("acc_saved", out.toString()).apply();
    }

    static void record(String name, String how) {
        JSONArray a = list("acc_log"), out = new JSONArray();
        try { out.put(new JSONObject().put("t", System.currentTimeMillis()).put("name", name).put("how", how)); } catch (Exception ignored) { }
        for (int i = 0; i < a.length() && out.length() < 50; i++) out.put(a.opt(i));
        PrefsX.sp().edit().putString("acc_log", out.toString()).apply();
    }

    static JSONArray log() { return list("acc_log"); }

    private AccessStore() { }
}
