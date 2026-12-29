import java.util.ArrayList;
import java.util.List;

final class RequestQueue {
    private final int capacity;
    private final String policy;
    private final List<Request> items = new ArrayList<>();
    private int maximumSize = 0;

    RequestQueue(int capacity, String policy) {
        this.capacity = capacity;
        this.policy = policy;
    }

    public synchronized void put(Request request) throws InterruptedException {
        while (items.size() >= capacity) wait();
        items.add(request);
        if (items.size() > maximumSize) maximumSize = items.size();
        notifyAll();
    }

    public synchronized Request take() throws InterruptedException {
        while (items.isEmpty()) wait();
        int selected = 0;
        if (policy.equals("SFF")) {
            for (int i = 1; i < items.size(); i++) {
                if (items.get(i).fileSize < items.get(selected).fileSize) selected = i;
            }
        }
        Request result = items.remove(selected);
        notifyAll();
        return result;
    }

    public synchronized int currentSize() { return items.size(); }
    public synchronized int maximumSize() { return maximumSize; }
}
