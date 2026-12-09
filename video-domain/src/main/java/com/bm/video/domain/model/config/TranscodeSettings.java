package com.bm.video.domain.model.config;

/** 转码执行参数（每节点并发、重试、临时目录等）。 */
public final class TranscodeSettings {

    private int maxConcurrentJobsPerNode = 2;
    private int maxConcurrentRenditions = 1;
    private String ffmpegThreadMode = "auto";
    private int ffmpegThreadsPerProcess = 0;
    private int ffmpegCpuRatio = 100;
    private int cpuReserveCores = 1;
    private String tempDirectory = "./work";
    private int retryLimit = 2;
    private long retryBackoffMs = 2000;
    private int maxRenditionsPerJob = 8;
    private boolean deleteSourceAfterSuccess = false;
    private int syncTimeoutSeconds = 1800;

    public int getMaxConcurrentJobsPerNode() { return maxConcurrentJobsPerNode; }
    public void setMaxConcurrentJobsPerNode(int maxConcurrentJobsPerNode) { this.maxConcurrentJobsPerNode = maxConcurrentJobsPerNode; }
    public int getMaxConcurrentRenditions() { return maxConcurrentRenditions; }
    public void setMaxConcurrentRenditions(int maxConcurrentRenditions) { this.maxConcurrentRenditions = maxConcurrentRenditions; }
    public String getFfmpegThreadMode() { return ffmpegThreadMode; }
    public void setFfmpegThreadMode(String ffmpegThreadMode) { this.ffmpegThreadMode = ffmpegThreadMode; }
    public int getFfmpegThreadsPerProcess() { return ffmpegThreadsPerProcess; }
    public void setFfmpegThreadsPerProcess(int ffmpegThreadsPerProcess) { this.ffmpegThreadsPerProcess = ffmpegThreadsPerProcess; }
    public int getFfmpegCpuRatio() { return ffmpegCpuRatio; }
    public void setFfmpegCpuRatio(int ffmpegCpuRatio) { this.ffmpegCpuRatio = ffmpegCpuRatio; }
    public int getCpuReserveCores() { return cpuReserveCores; }
    public void setCpuReserveCores(int cpuReserveCores) { this.cpuReserveCores = cpuReserveCores; }
    public String getTempDirectory() { return tempDirectory; }
    public void setTempDirectory(String tempDirectory) { this.tempDirectory = tempDirectory; }
    public int getRetryLimit() { return retryLimit; }
    public void setRetryLimit(int retryLimit) { this.retryLimit = retryLimit; }
    public long getRetryBackoffMs() { return retryBackoffMs; }
    public void setRetryBackoffMs(long retryBackoffMs) { this.retryBackoffMs = retryBackoffMs; }
    public int getMaxRenditionsPerJob() { return maxRenditionsPerJob; }
    public void setMaxRenditionsPerJob(int maxRenditionsPerJob) { this.maxRenditionsPerJob = maxRenditionsPerJob; }
    public boolean isDeleteSourceAfterSuccess() { return deleteSourceAfterSuccess; }
    public void setDeleteSourceAfterSuccess(boolean deleteSourceAfterSuccess) { this.deleteSourceAfterSuccess = deleteSourceAfterSuccess; }
    public int getSyncTimeoutSeconds() { return syncTimeoutSeconds; }
    public void setSyncTimeoutSeconds(int syncTimeoutSeconds) { this.syncTimeoutSeconds = syncTimeoutSeconds; }

    public void validate() {
        if (maxConcurrentJobsPerNode < 1 || maxConcurrentJobsPerNode > 64) {
            throw new IllegalArgumentException("maxConcurrentJobsPerNode 需在 1 ~ 64 之间");
        }
        if (maxConcurrentRenditions < 1 || maxConcurrentRenditions > 8) {
            throw new IllegalArgumentException("maxConcurrentRenditions 需在 1 ~ 8 之间");
        }
        if (!"auto".equalsIgnoreCase(ffmpegThreadMode) && !"fixed".equalsIgnoreCase(ffmpegThreadMode)) {
            throw new IllegalArgumentException("ffmpegThreadMode 只能是 auto 或 fixed");
        }
        if (ffmpegThreadsPerProcess < 0 || ffmpegThreadsPerProcess > 64) {
            throw new IllegalArgumentException("ffmpegThreadsPerProcess 需在 0 ~ 64 之间");
        }
        if ("fixed".equalsIgnoreCase(ffmpegThreadMode) && ffmpegThreadsPerProcess < 1) {
            throw new IllegalArgumentException("fixed 模式下 ffmpegThreadsPerProcess 至少为 1");
        }
        if (ffmpegCpuRatio < 10 || ffmpegCpuRatio > 100) {
            throw new IllegalArgumentException("ffmpegCpuRatio 需在 10 ~ 100 之间");
        }
        if (cpuReserveCores < 0 || cpuReserveCores > 63) {
            throw new IllegalArgumentException("cpuReserveCores 需在 0 ~ 63 之间");
        }
        if (tempDirectory == null || tempDirectory.isBlank()) throw new IllegalArgumentException("tempDirectory 不能为空");
        if (maxRenditionsPerJob < 1 || maxRenditionsPerJob > 32) {
            throw new IllegalArgumentException("maxRenditionsPerJob 需在 1 ~ 32 之间");
        }
        if (retryLimit < 0 || retryLimit > 10) throw new IllegalArgumentException("retryLimit 需在 0 ~ 10 之间");
        if (syncTimeoutSeconds < 30) throw new IllegalArgumentException("syncTimeoutSeconds 至少 30 秒");
    }
}
