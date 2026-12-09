package com.bm.video.domain.model.config;

/** 集群运行时参数：worker 线程数可在界面修改并立即调整线程池，其余启动参数仍在 yml。 */
public final class ClusterSettings {

    public static final int DEFAULT_WORKER_PARALLELISM = 4;

    private int workerParallelism = DEFAULT_WORKER_PARALLELISM;

    public int getWorkerParallelism() { return workerParallelism; }
    public void setWorkerParallelism(int workerParallelism) { this.workerParallelism = workerParallelism; }

    public void validate() {
        if (workerParallelism < 1 || workerParallelism > 64) {
            throw new IllegalArgumentException("workerParallelism 需在 1 ~ 64 之间");
        }
    }
}
