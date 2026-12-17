import com.sun.net.httpserver.HttpServer;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class Main {
    public static class Fail extends Exception {
        public final int code;
        public Fail(int code, String msg) {
            super(msg);
            this.code = code;
        }
    }

    public static String need(Map<String, String> f, String key) throws Fail {
        if (f == null) throw new Fail(400, "So'rov ma'lumotlari topilmadi");
        String v = f.get(key);
        if (v == null || v.isBlank()) throw new Fail(400, key + " maydoni talab qilinadi");
        return v;
    }

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/api/chat", ex -> {
            try {
                String raw;
                try (InputStream is = ex.getRequestBody()) {
                    raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                }
                Map<String, String> params = parseBody(raw);
                String sid = ex.getRequestHeaders().getFirst("X-Session-Id");
                String answer = Ai.handleChat(sid, params);
                byte[] out = answer.getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                ex.sendResponseHeaders(200, out.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(out); }
            } catch (Fail f) {
                byte[] out = f.getMessage().getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                ex.sendResponseHeaders(f.code, out.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(out); }
            } catch (Exception e) {
                byte[] out = ("Server xatosi: " + e.getMessage()).getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                ex.sendResponseHeaders(500, out.length);
                try (OutputStream os = ex.getResponseBody()) { os.write(out); }
            }
        });
        server.start();
        System.out.println("TopSchool server http://127.0.0.1:" + port + " da ishga tushdi");
    }

    private static Map<String, String> parseBody(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isBlank()) return map;
        String trimmed = raw.trim();
        if (trimmed.startsWith("{")) {
            int idx = trimmed.indexOf("\"message\"");
            if (idx >= 0) {
                int colon = trimmed.indexOf(':', idx);
                int q1 = trimmed.indexOf('"', colon + 1);
                if (q1 >= 0) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = q1 + 1; i < trimmed.length(); i++) {
                        char c = trimmed.charAt(i);
                        if (c == '\\' && i + 1 < trimmed.length()) {
                            char n = trimmed.charAt(++i);
                            if (n == 'n') sb.append('\n');
                            else if (n == 'r') sb.append('\r');
                            else if (n == 't') sb.append('\t');
                            else sb.append(n);
                        } else if (c == '"') {
                            break;
                        } else {
                            sb.append(c);
                        }
                    }
                    map.put("message", sb.toString());
                }
            }
            return map;
        }
        for (String pair : trimmed.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }
}
