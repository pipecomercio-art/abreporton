package cl.abreporton;

import static org.junit.Assert.*;
import cl.abreporton.GateClient.Result;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.*;

public class GateClientTest {
    private static final class Exchange {
        String uri, auth, extraHeader = "";
    }
    interface Handler { int handle(Exchange x) throws Exception; }
    private final List<String> seen = Collections.synchronizedList(new ArrayList<>());
    private ServerSocket server;
    private String base;

    /** Servidor HTTP mínimo: una petición por conexión. */
    private void serve(Handler h) throws Exception {
        server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        base = "http://127.0.0.1:" + server.getLocalPort();
        new Thread(() -> {
            while (!server.isClosed()) try (Socket k = server.accept()) {
                BufferedReader in = new BufferedReader(new InputStreamReader(k.getInputStream()));
                String[] first = in.readLine().split(" ");
                Exchange x = new Exchange();
                x.uri = first[1];
                int len = 0;
                for (String l; !(l = in.readLine()).isEmpty(); ) {
                    if (l.startsWith("Authorization: ")) x.auth = l.substring(15);
                    if (l.startsWith("Content-Length: ")) len = Integer.parseInt(l.substring(16));
                }
                char[] body = new char[len];
                for (int n = 0; n < len; ) n += in.read(body, n, len - n);
                seen.add(first[0] + " " + x.uri + " | " + x.auth + " | " + new String(body));
                int code = h.handle(x);
                k.getOutputStream().write(("HTTP/1.1 " + code + " X\r\n" + x.extraHeader
                        + "Content-Length: 0\r\nConnection: close\r\n\r\n").getBytes());
            } catch (Exception ignored) { }
        }).start();
    }
    @After public void stop() throws Exception { if (server != null) server.close(); }

    @Test public void gen1PulsesOnce() throws Exception {
        serve(x -> 200);
        assertEquals(Result.SENT, GateClient.shellyGen1(base, "u", "p"));
        assertEquals(List.of("POST /relay/0 | Basic dTpw | turn=on&timer=1"), seen);
    }
    @Test public void gen2AnswersDigestChallenge() throws Exception {
        String ch = "Digest qop=\"auth\", realm=\"shellyplus1-abc\", nonce=\"60dc2c4a\", algorithm=SHA-256";
        serve(x -> {
            String a = x.auth;
            if (a == null) { x.extraHeader = "WWW-Authenticate: " + ch + "\r\n"; return 401; }
            String cn = a.replaceAll(".*cnonce=\"([^\"]+)\".*", "$1");
            return a.equals(GateClient.digest(ch, "admin", "clave", "POST", x.uri, cn)) ? 200 : 401;
        });
        assertEquals(Result.SENT, GateClient.shellyGen2(base, "clave"));
        assertEquals(2, seen.size());
        assertTrue(seen.get(1).endsWith(" | {\"id\":0,\"on\":true,\"toggle_after\":1}"));
        assertEquals(Result.REJECTED, GateClient.shellyGen2(base, "mala"));
    }
    /** Vector de ejemplo del RFC 7616, sección 3.9.1. */
    @Test public void digestMatchesRfc() {
        String h = GateClient.digest("Digest realm=\"http-auth@example.org\", qop=\"auth, auth-int\", algorithm=SHA-256, "
                + "nonce=\"7ypf/xlj9XXwfDPEoM4URrv/xwf94BcCAzFZH4GiTo0v\"", "Mufasa", "Circle of Life", "GET",
                "/dir/index.html", "f2/wE4q74E6zIJEtWaHKaf5wv/H5QzzpXusqGemxURZJ");
        assertTrue(h, h.contains("response=\"753927fa0e85d155564e2e272a28d1802ca10daf4496794697cf8db5856cb6c1\""));
    }
    @Test public void cloudAndWebhookPayloads() throws Exception {
        serve(x -> 200);
        assertEquals(Result.SENT, GateClient.shellyCloud(base, "abc123", "k+/="));
        assertEquals(Result.SENT, GateClient.webhook(base + "/abrir", "tok"));
        assertEquals("POST /v2/devices/api/set/switch?auth_key=k%2B%2F%3D | null | "
                + "{\"id\":\"abc123\",\"channel\":0,\"on\":true,\"toggle_after\":1}", seen.get(0));
        assertEquals("POST /abrir | Bearer tok | {\"action\":\"open\"}", seen.get(1));
    }
    @Test public void noAnswerIsUnknownAndNeverRetried() throws Exception {
        serve(x -> { Thread.sleep(GateClient.TIMEOUT_MS + 1500); return 200; });
        assertEquals(Result.UNKNOWN, GateClient.webhook(base, "tok"));
        assertEquals(1, seen.size());
    }
    @Test public void droppedConnectionIsNeverRetried() throws Exception {
        int[] hits = {0};
        try (ServerSocket s = new ServerSocket(0)) {
            Thread t = new Thread(() -> { try { while (true) { java.net.Socket k = s.accept();
                k.getInputStream().read(new byte[4096]); hits[0]++; k.close(); } } catch (Exception ignored) {} });
            t.start();
            String b = "http://127.0.0.1:" + s.getLocalPort();
            assertEquals(Result.UNKNOWN, GateClient.webhook(b, "tok"));
            Thread.sleep(300);
            assertEquals(1, hits[0]);
            assertEquals(Result.UNKNOWN, GateClient.shellyGen1(b, "", ""));
            Thread.sleep(300);
            assertEquals(2, hits[0]);
            assertEquals(Result.UNKNOWN, GateClient.shellyGen2(b, "clave"));
            Thread.sleep(300);
            assertEquals(3, hits[0]);
        }
    }
    @Test public void unreachableIsNotSentAndRedirectIsRejected() throws Exception {
        int port; try (ServerSocket s = new ServerSocket(0)) { port = s.getLocalPort(); }
        assertEquals(Result.NOT_SENT, GateClient.webhook("http://127.0.0.1:" + port, "tok"));
        serve(x -> { x.extraHeader = "Location: /otro\r\n"; return 302; });
        assertEquals(Result.REJECTED, GateClient.webhook(base, "tok"));
        assertEquals(1, seen.size());
    }
    @Test public void validation() {
        assertNull(cfg(GateConfig.Type.SHELLY_GEN2, "192.168.1.50", "", ""));
        assertNull(cfg(GateConfig.Type.SHELLY_GEN2, "172.16.0.9", "", ""));
        for (String bad : new String[]{"8.8.8.8", "172.32.0.1", "192.168.1.999", "192.168.1.5@evil.com", ""})
            assertNotNull(bad, cfg(GateConfig.Type.SHELLY_GEN2, bad, "", ""));
        assertNull(cfg(GateConfig.Type.SHELLY_CLOUD, "shelly-00-eu.shelly.cloud", "abc", "k"));
        assertNotNull(cfg(GateConfig.Type.SHELLY_CLOUD, "evil.com/.shelly.cloud", "abc", "k"));
        assertNotNull(cfg(GateConfig.Type.WEBHOOK, "http://x.cl/a", "", "1234567890123456"));
        assertNull(cfg(GateConfig.Type.WEBHOOK, "https://x.cl/a", "", "1234567890123456"));
    }
    private static String cfg(GateConfig.Type t, String a, String d, String s) {
        return new GateConfig(t, "P", a, d, "", s).validate();
    }
}
