import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class HttpHandler {
    private final Config config;
    private final FileCache cache;
    private final RequestQueue queue;
    private final ServerStats stats;

    HttpHandler(Config config, FileCache cache, RequestQueue queue, ServerStats stats) {
        this.config = config;
        this.cache = cache;
        this.queue = queue;
        this.stats = stats;
    }

    void handle(Request request, String workerName) {
        try (var socket = request.socket) {
            socket.setSoTimeout(10000);
            if (!request.method.equals("GET")) {
                send(socket.getOutputStream(), 501, "Not Implemented", "Only GET is supported".getBytes(StandardCharsets.UTF_8));
                return;
            }

            String rawPath = request.target.split("\\?", 2)[0];
            String decodedPath;
            try { decodedPath = URLDecoder.decode(rawPath, StandardCharsets.UTF_8); }
            catch (IllegalArgumentException e) {
                send(socket.getOutputStream(), 400, "Bad Request", "Malformed URL".getBytes(StandardCharsets.UTF_8));
                return;
            }

            if (decodedPath.contains("..")) {
                send(socket.getOutputStream(), 403, "Forbidden", "Path traversal is forbidden".getBytes(StandardCharsets.UTF_8));
                return;
            }

            if (decodedPath.equals("/stats")) {
                byte[] body = stats.snapshot(queue, cache).getBytes(StandardCharsets.UTF_8);
                send(socket.getOutputStream(), 200, "OK", body);
                return;
            }

            if (decodedPath.equals("/spin")) {
                String msText = queryValue(request.target, "ms");
                long ms;
                try {
                    if (msText == null) throw new NumberFormatException();
                    ms = Long.parseLong(msText);
                    if (ms < 0 || ms > Integer.MAX_VALUE) throw new NumberFormatException();
                } catch (NumberFormatException e) {
                    send(socket.getOutputStream(), 400, "Bad Request", "ms must be a non-negative integer".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                try { Thread.sleep(ms); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                send(socket.getOutputStream(), 200, "OK", ("Slept for " + ms + " ms").getBytes(StandardCharsets.UTF_8));
                return;
            }

            String relative = decodedPath.startsWith("/") ? decodedPath.substring(1) : decodedPath;
            Path file = config.baseDir.resolve(relative).normalize();
            if (!file.startsWith(config.baseDir)) {
                send(socket.getOutputStream(), 403, "Forbidden", new byte[0]);
                return;
            }

            if (!Files.isRegularFile(file) || !Files.isReadable(file)) {
                send(socket.getOutputStream(), 404, "Not Found", "File not found".getBytes(StandardCharsets.UTF_8));
                return;
            }

            Path realFile = file.toRealPath();
            if (!realFile.startsWith(config.baseDir.toRealPath())) {
                send(socket.getOutputStream(), 403, "Forbidden", new byte[0]);
                return;
            }

            String cacheKey = realFile.toString();
            byte[] content = cache.get(cacheKey);
            if (content == null) {
                content = Files.readAllBytes(realFile);
                cache.put(cacheKey, content);
            }
            send(socket.getOutputStream(), 200, "OK", content);
        } catch (IOException e) {
            System.err.println(workerName + " I/O error: " + e.getMessage());
        } finally {
            stats.workerServed(workerName);
        }
    }

    private static String queryValue(String target, String key) {
        int q = target.indexOf('?');
        if (q < 0) return null;
        for (String part : target.substring(q + 1).split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2 && pair[0].equals(key)) return pair[1];
        }
        return null;
    }

    private static void send(java.io.OutputStream out, int code, String reason, byte[] body) throws IOException {
        String headers = "HTTP/1.1 " + code + " " + reason + "\r\n" +
                "Content-Type: text/plain; charset=utf-8\r\n" +
                "Content-Length: " + body.length + "\r\n" +
                "Connection: close\r\n\r\n";
        out.write(headers.getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }
}
