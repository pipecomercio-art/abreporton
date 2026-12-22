package cl.abreporton;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.net.URLEncoder;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Envía UNA orden de apertura. Nunca reintenta: en muchos portones un segundo pulso lo detiene o lo cierra.
 */
public final class GateClient {
    public enum Result {
        SENT("Orden enviada"),
        NOT_SENT("Sin conexión: no se envió"),
        REJECTED("Rechazado: revisa los datos"),
        /** La orden salió, pero no llegó respuesta: el portón pudo haberse movido. */
        UNKNOWN("Sin confirmar: mira el portón");

        public final String message;
        Result(String message) { this.message = message; }
    }

    static final int TIMEOUT_MS = 6000;

    private GateClient() {}

    public static Result open(GateConfig c) {
        if (c.validate() != null) return Result.REJECTED;
        switch (c.type) {
            case DEMO:
                try { Thread.sleep(1200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                return Result.SENT;
            case SHELLY_GEN1:
                return shellyGen1("http://" + c.address, c.user, c.secret);
            case SHELLY_GEN2:
                return shellyGen2("http://" + c.address, c.secret);
            case SHELLY_CLOUD:
                return shellyCloud("https://" + c.address, c.deviceId, c.secret);
            default:
                return webhook(c.address, c.secret);
        }
    }

    static Result shellyGen1(String base, String user, String pass) {
        String auth = pass.isEmpty() ? null : "Basic " + Base64.getEncoder()
                .encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8));
        return post(base + "/relay/0", auth, "application/x-www-form-urlencoded", "turn=on&timer=1").result;
    }

    static Result shellyGen2(String base, String pass) {
        String uri = "/rpc/Switch.Set", body = "{\"id\":0,\"on\":true,\"toggle_after\":1}";
        Response r = post(base + uri, null, "application/json", body);
        // El 401 significa que no se ejecutó nada, así que responder al desafío no duplica la orden.
        if (r.code != 401 || pass.isEmpty() || r.challenge == null) return r.result;
        String auth = digest(r.challenge, "admin", pass, "POST", uri, newNonce());
        return auth == null ? Result.REJECTED : post(base + uri, auth, "application/json", body).result;
    }

    static Result shellyCloud(String base, String id, String key) {
        String url;
        try {
            url = base + "/v2/devices/api/set/switch?auth_key=" + URLEncoder.encode(key, "UTF-8");
        } catch (IOException e) {
            return Result.REJECTED;
        }
        return post(url, null, "application/json",
                "{\"id\":\"" + id + "\",\"channel\":0,\"on\":true,\"toggle_after\":1}").result;
    }

    static Result webhook(String url, String token) {
        return post(url, "Bearer " + token, "application/json", "{\"action\":\"open\"}").result;
    }

    private static final class Response {
        final Result result; final int code; final String challenge;
        Response(Result result, int code, String challenge) {
            this.result = result; this.code = code; this.challenge = challenge;
        }
    }

    /**
     * Siempre POST con largo fijo: HttpURLConnection repite solo un GET si se corta la conexión,
     * pero no puede reenviar un cuerpo en streaming.
     */
    private static Response post(String url, String auth, String contentType, String body) {
        HttpURLConnection c = null;
        boolean connected = false;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(TIMEOUT_MS);
            c.setReadTimeout(TIMEOUT_MS);
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            // Sin conexiones reutilizadas, que el sistema puede reintentar por su cuenta.
            c.setRequestProperty("Connection", "close");
            if (auth != null) c.setRequestProperty("Authorization", auth);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(bytes.length);
            c.setRequestProperty("Content-Type", contentType);
            c.connect();
            connected = true;
            try (OutputStream o = c.getOutputStream()) { o.write(bytes); }
            int code = c.getResponseCode();
            Result r = code >= 200 && code < 300 ? Result.SENT : code >= 500 ? Result.UNKNOWN : Result.REJECTED;
            return new Response(r, code, c.getHeaderField("WWW-Authenticate"));
        } catch (IOException | IllegalArgumentException | SecurityException e) {
            return new Response(connected ? Result.UNKNOWN : Result.NOT_SENT, 0, null);
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** Digest SHA-256 con qop=auth (RFC 7616), el esquema de Shelly Gen2 y posteriores. */
    static String digest(String challenge, String user, String pass, String method, String uri, String cnonce) {
        String realm = param(challenge, "realm"), nonce = param(challenge, "nonce");
        if (!challenge.startsWith("Digest") || realm == null || nonce == null
                || !"SHA-256".equalsIgnoreCase(param(challenge, "algorithm"))) return null;
        String nc = "00000001";
        String ha1 = sha256(user + ":" + realm + ":" + pass);
        String ha2 = sha256(method + ":" + uri);
        String resp = sha256(ha1 + ":" + nonce + ":" + nc + ":" + cnonce + ":auth:" + ha2);
        return "Digest username=\"" + user + "\", realm=\"" + realm + "\", nonce=\"" + nonce + "\", uri=\"" + uri
                + "\", algorithm=SHA-256, qop=auth, nc=" + nc + ", cnonce=\"" + cnonce + "\", response=\"" + resp + "\"";
    }

    private static String param(String header, String key) {
        Matcher m = Pattern.compile("(?:^|[\\s,])" + key + "=(?:\"([^\"]*)\"|([^\\s,]+))").matcher(header);
        return !m.find() ? null : m.group(1) != null ? m.group(1) : m.group(2);
    }

    private static String newNonce() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        return hex(b);
    }

    private static String sha256(String s) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        return s.toString();
    }
}
