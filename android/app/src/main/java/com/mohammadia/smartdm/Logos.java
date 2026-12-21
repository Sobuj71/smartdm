package com.mohammadia.smartdm;

/** সাইটের নিজের লোগো (সাইটের favicon, Google-এর favicon সেবা থেকে), শুরুর পাতা আর মিউজিক ট্যাবের জন্য */
final class Logos {
    static String url(String domain) { return "https://www.google.com/s2/favicons?sz=128&domain=" + domain; }

    static String url(String domain, int size) { return "https://www.google.com/s2/favicons?sz=" + size + "&domain=" + domain; }
}
