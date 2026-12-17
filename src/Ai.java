import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.*;

public class Ai {
    static final String OLLAMA_URL = System.getenv().getOrDefault("OLLAMA_URL", "http://127.0.0.1:11434/api/chat");
    static final String OLLAMA_MODEL = System.getenv().getOrDefault("OLLAMA_MODEL", "llama3.2:latest");
    static final String GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
    static final String[] GEMINI_MODELS = {"gemini-3.5-flash-lite", "gemini-2.5-flash", "gemini-2.0-flash"};
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Map<String, List<String>> SESSIONS = new ConcurrentHashMap<>();

    public static String handleChat(String sessionKey, Map<String, String> f) throws Exception {
        String q = Main.need(f, "message").trim();
        if (q.isEmpty()) throw new Main.Fail(400, "Xabar matni bo'sh bo'lishi mumkin emas");
        if (q.length() > 4000) throw new Main.Fail(400, "Xabar juda uzun");
        String sid = (sessionKey == null || sessionKey.isBlank()) ? "default" : sessionKey;
        List<String> hist = SESSIONS.computeIfAbsent(sid, k -> new ArrayList<>());
        String sys = "Siz TopSchool platformasining Arvis yordamchisiz. Qisqa va aniq javob bering.";
        String reply = askOllama(sys, hist, q);
        if (reply.isBlank()) {
            String key = loadGeminiKey();
            if (!key.isEmpty()) reply = askGemini(sys, hist, q, key);
        }
        if (reply.isBlank()) throw new Main.Fail(503, "Arvis javob bermadi. GEMINI_API_KEY yoki Ollama sozlamasini tekshiring.");
        hist.add("User: " + cut(q, 800));
        hist.add("Assistant: " + cut(reply.trim(), 800));
        while (hist.size() > 8) hist.remove(0);
        return reply.trim();
    }

    private static String cut(String s, int n) { return s.length() <= n ? s : s.substring(0, n); }

    private static String loadGeminiKey() {
        try {
            Path p = Path.of("data/ai-key.txt");
            if (Files.exists(p)) {
                String t = Files.readString(p, StandardCharsets.UTF_8).trim();
                if (!t.isEmpty()) return t;
            }
        } catch (Exception ignored) {}
        String env = System.getenv("GEMINI_API_KEY");
        return env == null ? "" : env.trim();
    }

    private static String askOllama(String sys, List<String> hist, String q) {
        try {
            String prompt = sys + "\n" + String.join("\n", hist) + (hist.isEmpty() ? "" : "\n") + "User: " + q;
            String body = "{\"model\":\"" + esc(OLLAMA_MODEL) + "\",\"stream\":false,\"messages\":[{\"role\":\"user\",\"content\":\"" + esc(prompt) + "\"}]}";
            HttpRequest req = HttpRequest.newBuilder().uri(URI.create(OLLAMA_URL))
                .header("Content-Type", "application/json; charset=utf-8").timeout(Duration.ofSeconds(90))
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
            HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() < 200 || r.statusCode() >= 300) return "";
            Matcher m = Pattern.compile("\"content\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL).matcher(r.body());
            return m.find() ? unesc(m.group(1)) : "";
        } catch (Exception e) { return ""; }
    }

    private static String askGemini(String sys, List<String> hist, String q, String key) {
        for (String model : GEMINI_MODELS) {
            try {
                String prompt = sys + "\n" + String.join("\n", hist) + (hist.isEmpty() ? "" : "\n") + "User: " + q;
                String body = "{\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":\"" + esc(prompt) + "\"}]}]}";
                HttpRequest req = HttpRequest.newBuilder().uri(URI.create(GEMINI_BASE + model + ":generateContent?key=" + key))
                    .header("Content-Type", "application/json; charset=utf-8").timeout(Duration.ofSeconds(45))
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
                HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                System.err.println("Gemini [" + model + "] status=" + r.statusCode());
                if (r.statusCode() >= 200 && r.statusCode() < 300) {
                    Matcher m = Pattern.compile("\"text\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", Pattern.DOTALL).matcher(r.body());
                    if (m.find()) return unesc(m.group(1));
                }
            } catch (Exception ignored) {}
        }
        return "";
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }

    private static String unesc(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                if (n == 'u' && i + 4 < s.length()) { out.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; }
                else if (n == 'n') out.append('\n');
                else if (n == 'r') out.append('\r');
                else if (n == 't') out.append('\t');
                else out.append(n);
            } else out.append(c);
        }
        return out.toString();
    }
}
