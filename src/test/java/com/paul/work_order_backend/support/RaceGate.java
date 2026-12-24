package com.paul.work_order_backend.support;

import com.paul.work_order_backend.repository.WorkOrderRepository;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Makes two requests really overlap in Oracle, each on its own connection. A request says its part in a header:
 * FIRST gets the row lock and keeps it until SECOND is about to ask for the same lock; two MEET requests have both found
 * nothing before either inserts its work order.
 */
public final class RaceGate {

    public static final String HEADER = "X-Test-Race";
    public static final String FIRST = "first";
    public static final String SECOND = "second";
    public static final String MEET = "meet";

    private volatile CountDownLatch firstHasTheLock;
    private volatile CountDownLatch secondIsWaiting;
    private volatile CyclicBarrier meeting;

    public BeanPostProcessor asBean() {
        return Around.every(WorkOrderRepository.class, this::around);
    }

    /** Runs all calls at the same time, for one round. A call that does not end in 20 s fails the test. */
    public <T> List<T> run(List<Callable<T>> calls) throws Exception {
        firstHasTheLock = new CountDownLatch(1);
        secondIsWaiting = new CountDownLatch(1);
        meeting = new CyclicBarrier(2);
        return together(calls);
    }

    public static <T> List<T> together(List<Callable<T>> calls) throws Exception {
        CyclicBarrier start = new CyclicBarrier(calls.size());
        try (ExecutorService pool = Executors.newFixedThreadPool(calls.size())) {
            List<Future<T>> running = new ArrayList<>();
            for (Callable<T> call : calls) {
                running.add(pool.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    return call.call();
                }));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> f : running) {
                results.add(f.get(20, TimeUnit.SECONDS));
            }
            return results;
        }
    }

    private Object around(Method method, Object[] args, Callable<Object> real) throws Exception {
        String part = part();
        if (part == null) {
            return real.call();
        }
        if (method.getName().equals("nextId") && part.equals(MEET)) {
            meeting.await(5, TimeUnit.SECONDS);
        }
        if (method.getName().equals("lockById") && part.equals(FIRST)) {
            Object locked = real.call();
            firstHasTheLock.countDown();
            await(secondIsWaiting);
            Thread.sleep(30); // the other request is now sending its SELECT ... FOR UPDATE; the order is already fixed
            return locked;
        }
        if (method.getName().equals("lockById") && part.equals(SECOND)) {
            await(firstHasTheLock);
            secondIsWaiting.countDown();
        }
        return real.call();
    }

    private static void await(CountDownLatch latch) throws InterruptedException {
        if (!latch.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("test: the other request never came");
        }
    }

    private static String part() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a
                ? a.getRequest().getHeader(HEADER) : null;
    }
}
