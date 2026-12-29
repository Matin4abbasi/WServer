import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class WebServer {
    private final Config config;
    private final RequestQueue queue;
    private final FileCache cache;
    private final ServerStats stats = new ServerStats();
    private final HttpHandler handler;

    WebServer(Config config) {
        this.config = config;
        this.queue = new RequestQueue(config.buffers, config.policy);
        this.cache = new FileCache(config.cacheKb);
        this.handler = new HttpHandler(config, cache, queue, stats);
    }

    void start() throws IOException {
        for (int i = 1; i <= config.threads; i++) {
            new Worker(i, queue, handler, stats).start();
        }

        try (ServerSocket server = new ServerSocket(config.port)) {
            System.out.println("WServer listening on port " + config.port);
            System.out.println("Root=" + config.baseDir + ", workers=" + config.threads +
                    ", buffers=" + config.buffers + ", policy=" + config.policy +
                    ", cacheKB=" + config.cacheKb);
            while (true) {
                Socket socket = server.accept();
                try {
                    socket.setSoTimeout(10000);
                    String requestLine = readLine(socket.getInputStream());
                    if (requestLine == null || requestLine.isBlank()) {
                        socket.close();
                        continue;
                    }
                    String[] parts = requestLine.trim().split("\\s+");
                    if (parts.length < 2) {
                        socket.close();
                        continue;
                    }
                    String method = parts[0];
                    String target = parts[1];
                    long size = estimateSize(method, target);
                    stats.requestReceived();
                    queue.put(new Request(socket, method, target, size));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    socket.close();
                    break;
                } catch (Exception e) {
                    try { socket.close(); } catch (IOException ignored) {}
                    System.err.println("Could not accept request: " + e.getMessage());
                }
            }
        }
    }

    private long estimateSize(String method, String target) {
        if (!method.equals("GET")) return Long.MAX_VALUE;
        String path = target.split("\\?", 2)[0];
        if (path.equals("/stats") || path.equals("/spin")) return 0;
        try {
            String decoded = java.net.URLDecoder.decode(path, StandardCharsets.UTF_8);
            if (decoded.contains("..")) return Long.MAX_VALUE;
            String relative = decoded.startsWith("/") ? decoded.substring(1) : decoded;
            Path file = config.baseDir.resolve(relative).normalize();
            if (!file.startsWith(config.baseDir) || !Files.isRegularFile(file)) return Long.MAX_VALUE;
            return Files.size(file);
        } catch (Exception e) {
            return Long.MAX_VALUE;
        }
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder line = new StringBuilder();
        int value;
        while ((value = in.read()) != -1) {
            if (value == '\n') break;
            if (value != '\r') line.append((char) value);
            if (line.length() > 8192) throw new IOException("HTTP request line too long");
        }
        if (value == -1 && line.length() == 0) return null;
        return line.toString();
    }
}
