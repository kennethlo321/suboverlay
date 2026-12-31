package com.suboverlay;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Local-network phone companion page for pasting AI API keys, signing in to media platforms,
 * or entering Android 11+ Wireless Debugging pairing codes without typing on TV.
 * Only listens on LAN while the QR code is shown, at an unguessable random path.
 */
final class KeyPage extends Thread {
    interface Got { void key(String key); }
    interface FormGot { void submitted(Map<String, String> fields); }

    static final class PageTexts {
        final String lang;
        final String sentOk;
        final String badKey;
        final String projectId;
        final String notFound;
        final String tooLarge;

        PageTexts(String lang, String sentOk, String badKey, String projectId, String notFound, String tooLarge) {
            this.lang = lang == null || lang.isEmpty() ? "en" : lang;
            this.sentOk = sentOk;
            this.badKey = badKey;
            this.projectId = projectId;
            this.notFound = notFound;
            this.tooLarge = tooLarge;
        }

        static PageTexts defaults() {
            return new PageTexts(
                    "en",
                    "Sent to TV. Check your TV screen for the result.",
                    "Invalid API key format. Go back and try again.",
                    "That is a project ID, not an API key. Go back and paste the API key.",
                    "Not found.",
                    "Too large.");
        }
    }

    private final ServerSocket socket;
    private final String path, address;
    private final String formHtml;
    private final PageTexts texts;
    private final Got got;
    private final FormGot formGot;

    KeyPage(Got got) throws IOException {
        this("AI API Key", "API Key", "Save to TV",
                "Stored only on this TV. Sent over local network; do not use on public Wi-Fi.",
                PageTexts.defaults(), got);
    }

    static KeyPage forAiKey(String title, String keyHint, String buttonLabel, String note,
                            PageTexts texts, Got got) throws IOException {
        return new KeyPage(title, keyHint, buttonLabel, note, texts, got);
    }

    private KeyPage(String title, String keyHint, String buttonLabel, String note,
                    PageTexts texts, Got got) throws IOException {
        this(got, null, texts,
                "<p class=t>" + esc(title) + "</p><form method=post>"
                        + "<input name=key type=password placeholder='" + esc(keyHint)
                        + "' autocomplete=off autocapitalize=off spellcheck=false autofocus>"
                        + "<button type=submit>" + esc(buttonLabel) + "</button></form>"
                        + "<p class=s>" + esc(note) + "</p>");
    }

    static KeyPage forPlatform(String title, String hostHint, boolean showHost, boolean showUser,
                               String userLabel, String secretLabel, boolean secretPassword,
                               String buttonLabel, String note, PageTexts texts, FormGot formGot) throws IOException {
        StringBuilder h = new StringBuilder();
        h.append("<p class=t>").append(esc(title)).append("</p><form method=post>");
        if (showHost) {
            h.append("<input name=host placeholder='").append(esc(hostHint)).append("' autocomplete=off autocapitalize=off spellcheck=false autofocus>");
        }
        if (showUser) {
            h.append("<input name=user placeholder='").append(esc(userLabel)).append("' autocomplete=off autocapitalize=off spellcheck=false")
                    .append(showHost ? "" : " autofocus").append(">");
        }
        h.append("<input name=secret type=").append(secretPassword ? "password" : "text")
                .append(" placeholder='").append(esc(secretLabel)).append("' autocomplete=off autocapitalize=off spellcheck=false>");
        h.append("<button type=submit>").append(esc(buttonLabel)).append("</button></form>");
        h.append("<p class=s>").append(esc(note)).append("</p>");
        return new KeyPage(null, formGot, texts, h.toString());
    }

    static KeyPage forAdbPair(String title, String codeHint, String portHint,
                              String buttonLabel, String note,
                              String helpBtn, String helpTitle, String helpSub,
                              String helpSteps, String helpNote, String helpClose,
                              PageTexts texts, FormGot formGot) throws IOException {
        StringBuilder h = new StringBuilder();
        h.append("<div class=hd><p class=t>").append(esc(title)).append("</p>");
        if (helpBtn != null && !helpBtn.isEmpty()) {
            h.append("<button type=button class=hbtn onclick='openHelp()'>").append(esc(helpBtn)).append("</button>");
        }
        h.append("</div><form method=post>");
        h.append("<input name=code type=tel inputmode=numeric maxlength=6 placeholder='").append(esc(codeHint))
                .append("' autocomplete=off autofocus>");
        h.append("<input name=port type=tel inputmode=numeric maxlength=5 placeholder='").append(esc(portHint))
                .append("' autocomplete=off>");
        h.append("<button type=submit>").append(esc(buttonLabel)).append("</button></form>");
        h.append("<p class=s>").append(esc(note)).append("</p>");

        if (helpBtn != null && !helpBtn.isEmpty()) {
            h.append("<div id=hm class=mo onclick='if(event.target===this)closeHelp()'><div class=mc>");
            h.append("<div class=mh><div><h3>").append(esc(helpTitle)).append("</h3>");
            if (helpSub != null && !helpSub.isEmpty()) {
                h.append("<p class=ms>").append(esc(helpSub)).append("</p>");
            }
            h.append("</div><button type=button class=xbtn onclick='closeHelp()' aria-label='").append(esc(helpClose)).append("'>&times;</button></div>");
            if (helpSteps != null && !helpSteps.isEmpty()) {
                String[] blocks = helpSteps.split("\n\n");
                int idx = 1;
                h.append("<ol class=st>");
                for (String block : blocks) {
                    String b = block.trim();
                    if (b.isEmpty()) continue;
                    int nl = b.indexOf('\n');
                    String stTitle = nl >= 0 ? b.substring(0, nl).trim() : b;
                    String stDesc = nl >= 0 ? b.substring(nl + 1).trim() : "";
                    h.append("<li><span class=n>").append(idx++).append("</span><div><b>").append(esc(stTitle)).append("</b>");
                    if (!stDesc.isEmpty()) {
                        h.append("<p>").append(esc(stDesc).replace("\n", "<br>")).append("</p>");
                    }
                    h.append("</div></li>");
                }
                h.append("</ol>");
            }
            if (helpNote != null && !helpNote.isEmpty()) {
                h.append("<div class=mn>").append(esc(helpNote).replace("\n", "<br>")).append("</div>");
            }
            h.append("<button type=button class=cbtn onclick='closeHelp()'>").append(esc(helpClose)).append("</button>");
            h.append("</div></div>");
            h.append("<script>function openHelp(){document.getElementById('hm').classList.add('open');}"
                    + "function closeHelp(){document.getElementById('hm').classList.remove('open');}"
                    + "document.addEventListener('keydown',function(e){if(e.key==='Escape')closeHelp();});</script>");
        }
        return new KeyPage(null, formGot, texts, h.toString());
    }

    static String localIp() {
        try {
            InetAddress ip = home();
            return ip != null ? ip.getHostAddress() : null;
        } catch (IOException e) {
            return null;
        }
    }

    private KeyPage(Got got, FormGot formGot, PageTexts texts, String formHtml) throws IOException {
        super("key page");
        this.got = got;
        this.formGot = formGot;
        this.texts = texts == null ? PageTexts.defaults() : texts;
        this.formHtml = formHtml;
        InetAddress ip = home();
        if (ip == null) throw new IOException("no network");
        byte[] b = new byte[8];
        new SecureRandom().nextBytes(b);
        StringBuilder p = new StringBuilder("/");
        for (byte x : b) p.append(String.format("%02x", x));
        path = p.toString();
        socket = new ServerSocket(0, 4, ip);
        address = "http://" + ip.getHostAddress() + ":" + socket.getLocalPort() + path;
        setDaemon(true);
    }

    String address() { return address; }

    void close() { try { socket.close(); } catch (IOException ignored) { } }

    private final java.util.concurrent.Semaphore slots = new java.util.concurrent.Semaphore(8);

    @Override public void run() {
        while (!socket.isClosed()) {
            try {
                final Socket s = socket.accept();
                if (!slots.tryAcquire()) {
                    try { s.close(); } catch (IOException ignored) {}
                    continue;
                }
                Thread worker = new Thread(() -> {
                    try (Socket conn = s) {
                        conn.setSoTimeout(5000);
                        if (conn.getInetAddress().isSiteLocalAddress()) answer(conn);
                    } catch (IOException ignored) {
                        // closed, or a phone that hung up
                    } finally {
                        slots.release();
                    }
                }, "key-page-req");
                worker.setDaemon(true);
                worker.start();
            } catch (IOException ignored) {
                // socket closed
            }
        }
    }

    private void answer(Socket s) throws IOException {
        InputStream in = s.getInputStream();
        StringBuilder head = new StringBuilder();
        for (int c; head.indexOf("\r\n\r\n") < 0 && head.length() < 8192 && (c = in.read()) >= 0; ) head.append((char) c);
        String[] first = head.substring(0, Math.max(0, head.indexOf("\r\n"))).split(" ");
        if (first.length < 2 || !first[1].equals(path)) { send(s, "404 Not Found", "<p>" + esc(texts.notFound) + "</p>"); return; }
        if (!first[0].equals("POST")) {
            send(s, "200 OK", formHtml);
            return;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)\r\ncontent-length: *(\\d{1,5})\r\n").matcher(head);
        int length = m.find() ? Integer.parseInt(m.group(1)) : 0;
        if (length > 16384) { send(s, "413 Payload Too Large", "<p>" + esc(texts.tooLarge) + "</p>"); return; }
        byte[] body = new byte[length];
        for (int n = 0, r; n < length; n += r) if ((r = in.read(body, n, length - n)) < 0) return;
        Map<String, String> fields = parseForm(new String(body, StandardCharsets.US_ASCII));

        if (formGot != null) {
            send(s, "200 OK", "<p class=ok>" + esc(texts.sentOk) + "</p>");
            formGot.submitted(fields);
            return;
        }
        String key = fields.getOrDefault("key", "").trim();
        if (key.startsWith("gen-lang-client")) { send(s, "200 OK", "<p class=err>" + esc(texts.projectId) + "</p>"); return; }
        if (!valid(key)) { send(s, "200 OK", "<p class=err>" + esc(texts.badKey) + "</p>"); return; }
        send(s, "200 OK", "<p class=ok>" + esc(texts.sentOk) + "</p>");
        got.key(key);
    }

    static Map<String, String> parseForm(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) return map;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            try {
                String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
                String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
                map.put(k, v);
            } catch (Exception ignored) {}
        }
        return map;
    }

    static boolean valid(String key) { return key != null && key.matches("[A-Za-z0-9._\\-+/:=]{12,400}"); }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&#39;").replace("\"", "&quot;");
    }

    private void send(Socket s, String status, String html) throws IOException {
        byte[] b = ("<!doctype html><html lang='" + esc(texts.lang) + "'><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>SubOverlay</title>"
                + "<style>"
                + "body{font:17px/1.5 -apple-system,BlinkMacSystemFont,system-ui,sans-serif;background:#0b0d12;color:#f5f7fa;max-width:480px;margin:32px auto;padding:0 20px 32px}"
                + "h2{margin:0 0 18px;font-size:22px;letter-spacing:-.2px}"
                + ".hd{display:flex;align-items:center;justify-content:space-between;gap:12px;margin:0 0 8px}"
                + ".t{margin:0 0 10px;font-size:17px;font-weight:600;color:#e5eaf2}.hd .t{margin:0}"
                + "input,button{font:inherit;width:100%;box-sizing:border-box;padding:14px;border-radius:12px;border:1px solid #2c313c;margin:8px 0}"
                + "input{background:#181b22;color:#fff}input:focus{outline:none;border-color:#4d8dff}"
                + "button[type=submit]{background:#2563eb;border-color:#3b82f6;color:#fff;font-weight:600;cursor:pointer}"
                + ".hbtn{width:auto;margin:0;padding:7px 14px;border-radius:999px;background:rgba(255,255,255,.1);border:1px solid rgba(255,255,255,.22);color:#e8eef8;font-size:14px;font-weight:600;white-space:nowrap;cursor:pointer}"
                + ".s{font-size:14px;color:#9ba5b4;margin-top:12px}.ok{color:#7fe0b8}.err{color:#ff8a80}"
                + ".mo{display:none;position:fixed;inset:0;background:rgba(0,0,0,.72);z-index:50;padding:18px;overflow-y:auto;align-items:flex-start;justify-content:center}"
                + ".mo.open{display:flex}"
                + ".mc{background:#161a22;border:1px solid rgba(255,255,255,.16);border-radius:18px;max-width:460px;width:100%;margin:24px auto;padding:20px;box-sizing:border-box}"
                + ".mh{display:flex;justify-content:space-between;align-items:flex-start;gap:12px;margin-bottom:14px}"
                + ".mh h3{margin:0;font-size:18px;color:#fff}.ms{margin:4px 0 0;font-size:13px;color:#9ba5b4}"
                + ".xbtn{width:34px;height:34px;padding:0;margin:0;border-radius:999px;background:rgba(255,255,255,.08);border:1px solid rgba(255,255,255,.14);color:#fff;font-size:22px;line-height:1;flex-shrink:0;cursor:pointer}"
                + ".st{list-style:none;padding:0;margin:0;display:flex;flex-direction:column;gap:12px}"
                + ".st li{display:flex;gap:12px;align-items:flex-start;background:rgba(255,255,255,.04);border:1px solid rgba(255,255,255,.08);border-radius:12px;padding:12px}"
                + ".st .n{width:24px;height:24px;border-radius:999px;background:#2563eb;color:#fff;font-size:13px;font-weight:700;display:flex;align-items:center;justify-content:center;flex-shrink:0;margin-top:2px}"
                + ".st b{display:block;font-size:15px;color:#fff;margin-bottom:4px}.st p{margin:0;font-size:14px;color:#cbd5e1}"
                + ".mn{margin:14px 0 12px;padding:10px 12px;border-radius:10px;background:rgba(59,130,246,.12);border:1px solid rgba(59,130,246,.28);font-size:13px;color:#cbd5e1}"
                + ".cbtn{background:rgba(255,255,255,.12);border-color:rgba(255,255,255,.2);color:#fff;font-weight:600;cursor:pointer;margin-bottom:0}"
                + "</style>"
                + "<h2>SubOverlay</h2>" + html + "</html>").getBytes(StandardCharsets.UTF_8);
        OutputStream out = s.getOutputStream();
        out.write(("HTTP/1.1 " + status + "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length
                + "\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(b);
        out.flush();
    }

    private static InetAddress home() throws IOException {
        for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!n.isUp() || n.isLoopback() || n.isPointToPoint()) continue;
            for (InetAddress a : Collections.list(n.getInetAddresses())) if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a;
        }
        return null;
    }
}
