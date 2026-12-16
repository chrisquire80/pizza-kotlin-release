package app.pizza.coach;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class TelegramDirect {
    private static final String PREFS = "pizza_tg_direct";
    private static final Pattern TOKEN_RE = Pattern.compile("^\\d{6,15}:[A-Za-z0-9_-]{20,80}$");
    private static final Pattern CHAT_RE = Pattern.compile("^-?\\d{5,20}$");
    private static final Pattern UPDATE_CHAT_RE = Pattern.compile("\"chat\"\\s*:\\s*\\{[^\\}]*?\"id\"\\s*:\\s*(-?\\d{5,20})");

    private TelegramDirect() {}

    static boolean isValidToken(String t) { return t != null && TOKEN_RE.matcher(t.trim()).matches(); }
    static boolean isValidChatId(String c) { return c != null && CHAT_RE.matcher(c.trim()).matches(); }

    static String statusJson(Context ctx) {
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String tok = p.getString("tok", ""), chat = p.getString("chat", "");
        return "{\"configured\":" + (isValidToken(tok) && isValidChatId(chat))
                + ",\"hasToken\":" + isValidToken(tok)
                + ",\"chatId\":\"" + esc(chat) + "\"}";
    }

    static String saveConfig(Context ctx, String token, String chatId, boolean auto) {
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String tok = (token == null || token.trim().isEmpty()) ? p.getString("tok", "") : token.trim();
        String chat = chatId == null ? "" : chatId.trim();
        if (!tok.isEmpty() && !isValidToken(tok)) return "{\"ok\":false,\"error\":\"Token non valido.\"}";
        if (!chat.isEmpty() && !isValidChatId(chat)) return "{\"ok\":false,\"error\":\"Chat ID non valido.\"}";
        p.edit().putString("tok", tok).putString("chat", chat).putBoolean("auto", auto).apply();
        return "{\"ok\":true}";
    }

    static void clearConfig(Context ctx) {
        ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
    }

    static void detectChatIdAsync(final Context ctx, final String maybeToken) {
        final Context app = ctx.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                String tok = (maybeToken == null || maybeToken.trim().isEmpty()) ? p.getString("tok", "") : maybeToken.trim();
                if (!isValidToken(tok)) {
                    NativeEvents.notifyJs("pizzaTelegramResult", "{\"ok\":false,\"action\":\"detect\",\"error\":\"Inserisci prima il Bot Token.\"}");
                    return;
                }
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL("https://api.telegram.org/bot" + tok + "/getUpdates?limit=10").openConnection();
                    c.setConnectTimeout(10000); c.setReadTimeout(10000);
                    String body = read(c.getResponseCode() < 300 ? c.getInputStream() : c.getErrorStream());
                    String cid = extractChatId(body);
                    if (cid == null) {
                        NativeEvents.notifyJs("pizzaTelegramResult", "{\"ok\":false,\"action\":\"detect\",\"error\":\"Scrivi /start al bot su Telegram e riprova.\"}");
                        return;
                    }
                    p.edit().putString("tok", tok).putString("chat", cid).apply();
                    NativeEvents.notifyJs("pizzaTelegramResult", "{\"ok\":true,\"action\":\"detect\",\"chatId\":\"" + esc(cid) + "\"}");
                } catch (Exception e) {
                    NativeEvents.notifyJs("pizzaTelegramResult", "{\"ok\":false,\"action\":\"detect\",\"error\":\"Errore rete Telegram.\"}");
                } finally { if (c != null) c.disconnect(); }
            }
        }, "tg-detect").start();
    }

    static void sendAsync(final Context ctx, final String text, final String kind) {
        final Context app = ctx.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                String tok = p.getString("tok", ""), chat = p.getString("chat", "");
                if (!isValidToken(tok) || !isValidChatId(chat)) {
                    NativeEvents.notifyJs("pizzaTelegramResult", "{\"ok\":false,\"error\":\"Configura Bot Token e Chat ID in Altro.\"}");
                    return;
                }
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL("https://api.telegram.org/bot" + tok + "/sendMessage").openConnection();
                    c.setRequestMethod("POST"); c.setDoOutput(true);
                    c.setConnectTimeout(10000); c.setReadTimeout(10000);
                    c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    byte[] body = buildPayload(chat, text).getBytes(StandardCharsets.UTF_8);
                    try (OutputStream os = c.getOutputStream()) { os.write(body); }
                    boolean ok = c.getResponseCode() >= 200 && c.getResponseCode() < 300;
                    NativeEvents.notifyJs("pizzaTelegramResult", ok ? "{\"ok\":true}" : "{\"ok\":false,\"error\":\"Invio rifiutato da Telegram.\"}");
                } catch (Exception e) {
                    NativeEvents.notifyJs("pizzaTelegramResult", "{\"ok\":false,\"error\":\"Connessione a Telegram non riuscita.\"}");
                } finally { if (c != null) c.disconnect(); }
            }
        }, "tg-send").start();
    }

    static String buildPayload(String chatId, String text) {
        String t = text == null ? "" : text.trim();
        if (t.length() > 3900) t = t.substring(0, 3899) + "…";
        return "{\"chat_id\":\"" + esc(chatId) + "\",\"text\":\"" + esc(t) + "\",\"parse_mode\":\"HTML\"}";
    }

    static String extractChatId(String json) {
        if (json == null) return null;
        Matcher m = UPDATE_CHAT_RE.matcher(json);
        String last = null;
        while (m.find()) last = m.group(1);
        return last;
    }

    private static String read(InputStream is) {
        if (is == null) return "";
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[2048]; int n;
            while ((n = is.read(buf)) > 0 && b.size() < 65536) b.write(buf, 0, n);
            return new String(b.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) { return ""; } finally { try { is.close(); } catch (Exception ignored) {} }
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }
}
