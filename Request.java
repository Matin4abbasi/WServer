import java.net.Socket;

final class Request {
    final Socket socket;
    final String method;
    final String target;
    final long fileSize;
    final long enqueueTimeNanos;

    Request(Socket socket, String method, String target, long fileSize) {
        this.socket = socket;
        this.method = method;
        this.target = target;
        this.fileSize = fileSize;
        this.enqueueTimeNanos = System.nanoTime();
    }
}
