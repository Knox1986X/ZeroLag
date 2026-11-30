package com.zerolag.util;

import com.zerolag.ZeroLag;
import com.zerolag.config.ZeroLagCommonConfig;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Managed daemon worker pool for non-blocking background ZeroLag tasks
 * (async chunk preparation and path pre-computation).
 */
public final class ZeroLagExecutors {
    private static final AtomicInteger THREAD_COUNTER = new AtomicInteger(1);
    private static volatile ExecutorService workerPool;

    private ZeroLagExecutors() {}

    public static ExecutorService getWorkerPool() {
        ExecutorService pool = workerPool;
        if (pool == null || pool.isShutdown()) {
            synchronized (ZeroLagExecutors.class) {
                pool = workerPool;
                if (pool == null || pool.isShutdown()) {
                    int threads = ZeroLagCommonConfig.Cache.resolvedAsyncWorkerThreads();
                    ThreadFactory factory = runnable -> {
                        Thread thread = new Thread(runnable, "ZeroLag-Worker-" + THREAD_COUNTER.getAndIncrement());
                        thread.setDaemon(true);
                        thread.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1));
                        return thread;
                    };
                    pool = Executors.newFixedThreadPool(threads, factory);
                    workerPool = pool;
                }
            }
        }
        return pool;
    }

    public static void shutdown() {
        ExecutorService pool;
        synchronized (ZeroLagExecutors.class) {
            pool = workerPool;
            workerPool = null;
        }
        if (pool != null && !pool.isShutdown()) {
            pool.shutdown();
            try {
                if (!pool.awaitTermination(2, TimeUnit.SECONDS)) {
                    pool.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                pool.shutdownNow();
            }
            ZeroLag.LOGGER.debug("[ZeroLag] Background worker pool shut down.");
        }
    }
}
