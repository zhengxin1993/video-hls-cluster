package com.bm.video.domain.service;

import com.bm.video.domain.model.config.AppConfig;
import com.bm.video.domain.model.config.TranscodeSettings;

/**
 * ffmpeg 线程预算：外层并发 = worker 线程数 * 每任务档位并发数，
 * 内层线程按可用 CPU（扣除预留核）在外层进程之间平分，避免两层都按 CPU 满额启动造成超配。
 */
public record FfmpegThreadAllocation(
        int availableCpu,
        int reservedCpu,
        int usableCpu,
        int workerParallelism,
        int renditionParallelism,
        int outerConcurrency,
        int threadsPerProcess,
        int totalFfmpegThreads,
        boolean fixed,
        boolean oversubscribed) {

    public static FfmpegThreadAllocation from(AppConfig config, int availableCpu) {
        if (config == null) throw new IllegalArgumentException("config 不能为空");
        TranscodeSettings transcode = config.getTranscode();
        return calculate(
                availableCpu,
                config.getCluster().getWorkerParallelism(),
                transcode.getMaxConcurrentRenditions(),
                transcode.getFfmpegThreadMode(),
                transcode.getFfmpegThreadsPerProcess(),
                transcode.getCpuReserveCores(),
                transcode.getFfmpegCpuRatio());
    }

    public static FfmpegThreadAllocation calculate(int availableCpu, int workerParallelism,
                                                   int renditionParallelism, String mode,
                                                   int fixedThreadsPerProcess, int cpuReserveCores,
                                                   int cpuRatioPercent) {
        int cpu = Math.max(1, availableCpu);
        int workers = Math.max(1, workerParallelism);
        int renditions = Math.max(1, renditionParallelism);
        int outer = workers * renditions;
        int reserved = clamp(cpuReserveCores, 0, cpu - 1);
        int usable = cpu - reserved;
        int ratio = clamp(cpuRatioPercent, 10, 100);
        boolean fixed = mode != null && "fixed".equalsIgnoreCase(mode);

        int threads;
        if (fixed) {
            threads = clamp(fixedThreadsPerProcess, 1, 64);
        } else {
            threads = Math.max(1, (usable * ratio) / (100 * outer));
        }
        int total = threads * outer;
        return new FfmpegThreadAllocation(cpu, reserved, usable, workers, renditions, outer,
                threads, total, fixed, total > usable);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
