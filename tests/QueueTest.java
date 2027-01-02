package dev.lusecurity.hymini;

import java.io.EOFException;
import static dev.lusecurity.hymini.AdbClient.Button.*;

public final class QueueTest {
    private static void check(boolean value) {
        if (!value) throw new AssertionError();
    }

    public static void main(String[] args) {
        AdbQueue queue = new AdbQueue();
        for (int i = 0; i < 12; i++) check(queue.add(i % 2 == 0 ? RIGHT : LEFT, 0));
        check(!queue.add(UP, 0));
        for (int i = 0; i < 12; i++) {
            check(queue.next(1).key == (i % 2 == 0 ? RIGHT : LEFT));
            queue.completed();
        }
        queue.add(OK, 0);
        check(queue.next(7000000000L) == null);
        queue.add(OK, 0);
        check(queue.retry(queue.next(0), false, new EOFException()));
        check(!queue.retry(queue.next(1), false, new EOFException()));
        check(queue.next(2) == null);
        queue.add(BACK, 0);
        check(queue.retry(queue.next(0), true, new AdbClient.Refused()));
        queue.completed();
        queue.add(OK, 0);
        queue.add(DOWN, 1);
        check(!queue.retry(queue.next(1), true, new EOFException()));
        check(queue.next(2) == null);
        queue.add(POWER, 0);
        check(!queue.retry(queue.next(0), true, new AdbClient.Refused()));
        System.out.println("PASS: FIFO, capacity, expiration, single safe retry, no replay on lost ack or power");
    }
}
