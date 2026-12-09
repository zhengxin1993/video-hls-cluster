package com.bm.video.application.port;

/** 配置热更新端口：调整当前节点执行 ffmpeg / S3 阻塞任务的 worker 线程数。 */
public interface WorkerPoolManager {

    void resize(int parallelism);
}
