package com.bm.video.app;

import com.bm.video.app.config.ThreadPoolWorkerPoolManager;
import org.junit.jupiter.api.Test;

import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 验证配置保存时的线程池增减容顺序，防止扩容时抛 IllegalArgumentException。 */
class ThreadPoolWorkerPoolManagerTest {

    private ThreadPoolExecutor pool(int size) {
        return ThreadPoolWorkerPoolManager.createPool(size);
    }

    @Test
    void growsAndShrinks() {
        ThreadPoolExecutor executor = pool(4);
        ThreadPoolWorkerPoolManager manager = new ThreadPoolWorkerPoolManager(executor);

        manager.resize(8);
        assertEquals(8, executor.getCorePoolSize());
        assertEquals(8, executor.getMaximumPoolSize());

        manager.resize(2);
        assertEquals(2, executor.getCorePoolSize());
        assertEquals(2, executor.getMaximumPoolSize());

        manager.resize(5);
        assertEquals(5, executor.getCorePoolSize());
        assertEquals(5, executor.getMaximumPoolSize());
        executor.shutdownNow();
    }

    @Test
    void createPoolKeepsFixedSemantics() {
        ThreadPoolExecutor executor = pool(3);
        assertEquals(3, executor.getCorePoolSize());
        assertEquals(3, executor.getMaximumPoolSize());
        assertEquals(0, executor.getKeepAliveTime(TimeUnit.MILLISECONDS));
        executor.shutdownNow();
    }
}
