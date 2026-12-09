package com.bm.video.app.config;

import com.bm.video.application.port.WorkerPoolManager;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** 与 jobWorkerExecutor 同一个线程池；扩容先抬 max、缩容先降 core，避免违反 ThreadPoolExecutor 约束。 */
public final class ThreadPoolWorkerPoolManager implements WorkerPoolManager {

    private final ThreadPoolExecutor executor;

    public ThreadPoolWorkerPoolManager(ThreadPoolExecutor executor) {
        this.executor = executor;
    }

    @Override
    public void resize(int parallelism) {
        int size = Math.max(1, parallelism);
        if (size > executor.getMaximumPoolSize()) {
            executor.setMaximumPoolSize(size);
            executor.setCorePoolSize(size);
        } else {
            executor.setCorePoolSize(size);
            executor.setMaximumPoolSize(size);
        }
    }

    /** 固定大小线程池，行为与原来的 Executors.newFixedThreadPool 一致。 */
    public static ThreadPoolExecutor createPool(int parallelism) {
        AtomicInteger index = new AtomicInteger();
        ThreadFactory factory = r -> {
            Thread t = new Thread(r, "hls-worker-" + index.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
        int size = Math.max(1, parallelism);
        return new ThreadPoolExecutor(size, size, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(), factory);
    }
}
