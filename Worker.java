final class Worker extends Thread {
    private final RequestQueue queue;
    private final HttpHandler handler;
    private final ServerStats stats;

    Worker(int number, RequestQueue queue, HttpHandler handler, ServerStats stats) {
        super("worker-" + number);
        this.queue = queue;
        this.handler = handler;
        this.stats = stats;
    }
    @Override
    public void run() {
        while (!isInterrupted()) {
            try {
                Request request = queue.take();
                stats.recordWait(System.nanoTime() - request.enqueueTimeNanos);
                handler.handle(request, getName());
            } catch (InterruptedException e) {
                interrupt();
            }
        }
    }
}
