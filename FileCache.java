import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantReadWriteLock;

final class FileCache {
    private static final class Node {
        String key;
        byte[] value;
        Node previous, next;
        Node(String key, byte[] value) { this.key = key; this.value = value; }
    }

    private final long capacityBytes;
    private long usedBytes;
    private final Map<String, Node> map = new HashMap<>();
    private final Node head = new Node("", null);
    private final Node tail = new Node("", null);
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private long hits, misses, evictions;

    FileCache(int capacityKb) {
        capacityBytes = capacityKb * 1024L;
        head.next = tail;
        tail.previous = head;
    }

    byte[] get(String key) {

        lock.writeLock().lock();
        try {
            Node node = map.get(key);
            if (node == null) { misses++; return null; }
            hits++;
            unlink(node);
            linkAtFront(node);
            return node.value;
        } finally {
            lock.writeLock().unlock();
        }
    }

    void put(String key, byte[] value) {
        if (capacityBytes <= 0 || value.length > capacityBytes) return;
        lock.writeLock().lock();
        try {
            Node old = map.get(key);
            if (old != null) {
                usedBytes -= old.value.length;
                unlink(old);
                map.remove(key);
            }
            while (usedBytes + value.length > capacityBytes) {
                Node victim = tail.previous;
                if (victim == head) break;
                unlink(victim);
                map.remove(victim.key);
                usedBytes -= victim.value.length;
                evictions++;
            }
            Node node = new Node(key, value);
            map.put(key, node);
            linkAtFront(node);
            usedBytes += value.length;
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void unlink(Node node) {
        node.previous.next = node.next;
        node.next.previous = node.previous;
    }

    private void linkAtFront(Node node) {
        node.next = head.next;
        node.previous = head;
        head.next.previous = node;
        head.next = node;
    }

    long hits() { lock.readLock().lock(); try { return hits; } finally { lock.readLock().unlock(); } }
    long misses() { lock.readLock().lock(); try { return misses; } finally { lock.readLock().unlock(); } }
    long evictions() { lock.readLock().lock(); try { return evictions; } finally { lock.readLock().unlock(); } }
}
