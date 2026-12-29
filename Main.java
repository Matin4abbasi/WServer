import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class Main {
    public static void main(String[] args) {
        try {
            Config config = Config.parse(args);
            WebServer server = new WebServer(config);
            server.start();
        } catch (IllegalArgumentException e) {
            System.err.println("Argument error: " + e.getMessage());
            Config.printUsage();
            System.exit(2);
        } catch (Exception e) {
            System.err.println("Server error: " + e.getMessage());
            System.exit(1);
        }
    }
}

final class Config {
    final Path baseDir;
    final int port, threads, buffers, cacheKb;
    final String policy;

    private Config(Path baseDir, int port, int threads, int buffers, String policy, int cacheKb) {
        this.baseDir = baseDir;
        this.port = port;
        this.threads = threads;
        this.buffers = buffers;
        this.policy = policy;
        this.cacheKb = cacheKb;
    }

    static Config parse(String[] args) {
        Map<String, String> values = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String key = args[i];
            if (!key.matches("-[dptbsc]")) throw new IllegalArgumentException("Unknown option: " + key);
            if (i + 1 >= args.length) throw new IllegalArgumentException("Missing value for " + key);
            if (values.put(key, args[++i]) != null) throw new IllegalArgumentException("Duplicate option: " + key);
        }

        String dir = values.getOrDefault("-d", ".");
        int port = number(values, "-p", 10000);
        int threads = number(values, "-t", 1);
        int buffers = number(values, "-b", 1);
        int cacheKb = number(values, "-c", 0);
        String policy = values.getOrDefault("-s", "FIFO").toUpperCase();

        if (port < 1024 || port > 65535) throw new IllegalArgumentException("Port must be between 1024 and 65535");
        if (threads <= 0) throw new IllegalArgumentException("-t must be greater than zero");
        if (buffers <= 0) throw new IllegalArgumentException("-b must be greater than zero");
        if (cacheKb < 0) throw new IllegalArgumentException("-c cannot be negative");
        if (!policy.equals("FIFO") && !policy.equals("SFF")) throw new IllegalArgumentException("Policy must be FIFO or SFF");

        Path base = Path.of(dir).toAbsolutePath().normalize();
        if (!java.nio.file.Files.isDirectory(base)) throw new IllegalArgumentException("Base directory does not exist: " + base);
        return new Config(base, port, threads, buffers, policy, cacheKb);
    }

    private static int number(Map<String, String> values, String key, int fallback) {
        try { return Integer.parseInt(values.getOrDefault(key, Integer.toString(fallback))); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("Invalid integer for " + key); }
    }

    static void printUsage() {
        System.err.println("Usage: java -jar wserver.jar [-d basedir] [-p port] [-t threads] [-b buffers] [-s FIFO|SFF] [-c cachekb]");
    }
}
