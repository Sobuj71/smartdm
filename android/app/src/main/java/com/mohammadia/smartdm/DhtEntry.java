package com.mohammadia.smartdm;

import java.io.ByteArrayOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;

/** DHT শুরুর ঠিকানা খোঁজা। রাউটারগুলো token ছাড়া উত্তর দেয় বলে aria2 আটকে যায়, তাই একটা সাধারণ নোড বের করে দেওয়া হয় (PC-র src/dht.js)। */
final class DhtEntry {
    private static final String[] HOSTS = {"router.bittorrent.com", "dht.transmissionbt.com", "router.utorrent.com", "dht.libtorrent.org"};
    private static final int[] PORTS = {6881, 6881, 6881, 25401};

    private static byte[] query(String q, String key) throws Exception {
        SecureRandom r = new SecureRandom();
        byte[] id = new byte[20], target = new byte[20];
        r.nextBytes(id);
        r.nextBytes(target);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write("d1:ad2:id20:".getBytes(StandardCharsets.ISO_8859_1));
        o.write(id);
        o.write((key.length() + ":" + key + "20:").getBytes(StandardCharsets.ISO_8859_1));
        o.write(target);
        o.write(("e1:q" + q.length() + ":" + q + "1:t2:sd1:y1:qe").getBytes(StandardCharsets.ISO_8859_1));
        return o.toByteArray();
    }

    /** "ip:port" অথবা null। নেটওয়ার্কে যায়, তাই মূল থ্রেডে নয়। */
    static String find(int timeoutMs) {
        try (DatagramSocket s = new DatagramSocket()) {
            long end = System.currentTimeMillis() + timeoutMs;
            for (int i = 0; i < HOSTS.length; i++) {
                try {
                    byte[] q = query("find_node", "target");
                    s.send(new DatagramPacket(q, q.length, InetAddress.getByName(HOSTS[i]), PORTS[i]));
                } catch (Exception ignored) { }
            }
            Set<String> asked = new HashSet<>();
            byte[] buf = new byte[4096];
            long left;
            while ((left = end - System.currentTimeMillis()) > 0) {
                s.setSoTimeout((int) left);
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                s.receive(p);
                String m = new String(buf, 0, p.getLength(), StandardCharsets.ISO_8859_1);
                if (m.contains("5:token")) return p.getAddress().getHostAddress() + ":" + p.getPort();
                int at = m.indexOf("5:nodes"), colon = at < 0 ? -1 : m.indexOf(':', at + 7);
                if (colon < 0) continue;
                int len;
                try { len = Integer.parseInt(m.substring(at + 7, colon)); } catch (NumberFormatException e) { continue; }
                for (int i = colon + 1; i + 26 <= Math.min(m.length(), colon + 1 + len) && asked.size() < 64; i += 26) {
                    String ip = (m.charAt(i + 20) & 255) + "." + (m.charAt(i + 21) & 255) + "." + (m.charAt(i + 22) & 255) + "." + (m.charAt(i + 23) & 255);
                    int port = (m.charAt(i + 24) & 255) * 256 + (m.charAt(i + 25) & 255);
                    if (port == 0 || !asked.add(ip + ":" + port)) continue;
                    byte[] q = query("get_peers", "info_hash");
                    try { s.send(new DatagramPacket(q, q.length, InetAddress.getByName(ip), port)); } catch (Exception ignored) { }
                }
            }
        } catch (Exception ignored) { }
        return null;
    }
}
