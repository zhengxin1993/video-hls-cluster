package com.bm.video.domain.model.job;

import com.bm.video.domain.service.BusinessId;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** 转码切片聚合根：一个视频 import 请求。 */
public final class TranscodeJob {

    private final String jobId;
    private final String assetId;
    private final String sourceObjectKey;
    private final List<Rendition> renditions;
    private final HlsOptions hls;
    private final boolean async;
    private final String callbackUrl;
    private final String callbackSecret;
    private final Instant createdAt;

    private JobStatus status = JobStatus.PENDING;
    private final List<OutputArtifact> outputs = new ArrayList<>();
    private final List<SliceTask> sliceTasks = new ArrayList<>();
    private String errorMessage;
    private int retryCount;
    private Instant updatedAt;

    public TranscodeJob(String jobId, String assetId, String sourceObjectKey, List<Rendition> renditions,
                        HlsOptions hls, boolean async, String callbackUrl, String callbackSecret, Instant createdAt) {
        this(jobId, assetId, sourceObjectKey, renditions, hls, async, callbackUrl, callbackSecret, createdAt, false);
    }

    /**
     * 仓储重建专用：历史任务由旧版导入创建，jobId 是独立生成的，与 assetId 不同。
     * 读取这些行时不能再套用「两者一致」的新约束，否则整个任务列表都无法加载。
     */
    public static TranscodeJob restore(String jobId, String assetId, String sourceObjectKey,
                                       List<Rendition> renditions, HlsOptions hls, boolean async,
                                       String callbackUrl, String callbackSecret, Instant createdAt) {
        return new TranscodeJob(jobId, assetId, sourceObjectKey, renditions, hls, async,
                callbackUrl, callbackSecret, createdAt, true);
    }

    private TranscodeJob(String jobId, String assetId, String sourceObjectKey, List<Rendition> renditions,
                         HlsOptions hls, boolean async, String callbackUrl, String callbackSecret,
                         Instant createdAt, boolean restored) {
        String validJobId = BusinessId.requireValid(jobId, "jobId");
        String validAssetId = BusinessId.requireValid(assetId, "assetId");
        if (!restored && !validJobId.equals(validAssetId)) {
            throw new IllegalArgumentException("jobId 必须与 assetId 一致");
        }
        // 允许空列表：执行阶段按源视频分辨率自动生成 original 档位
        this.jobId = validJobId;
        this.assetId = validAssetId;
        this.sourceObjectKey = sourceObjectKey;
        this.renditions = renditions == null ? List.of() : List.copyOf(renditions);
        this.hls = hls == null ? HlsOptions.defaults() : hls;
        this.async = async;
        this.callbackUrl = callbackUrl;
        this.callbackSecret = callbackSecret;
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
        this.updatedAt = this.createdAt;
    }

    public void markRunning() { this.status = JobStatus.RUNNING; touch(); }

    public void markSucceeded(List<OutputArtifact> result) {
        this.outputs.clear();
        if (result != null) this.outputs.addAll(result);
        this.status = JobStatus.SUCCEEDED;
        this.errorMessage = null;
        touch();
    }

    /** 仓储重建专用：恢复产物但不改变状态。 */
    public void restoreOutputs(List<OutputArtifact> restored) {
        outputs.clear();
        if (restored != null) outputs.addAll(restored);
    }

    public void markFailed(String message) {
        this.status = JobStatus.FAILED;
        this.errorMessage = message;
        touch();
    }

    public void markCancelled() { this.status = JobStatus.CANCELLED; touch(); }
    public void incrementRetry() { this.retryCount++; touch(); }

    public void addSliceTask(SliceTask task) {
        sliceTasks.removeIf(t -> t.renditionId().equals(task.renditionId()));
        sliceTasks.add(task);
        touch();
    }

    public SliceTask sliceTask(String renditionId) {
        return sliceTasks.stream().filter(t -> t.renditionId().equals(renditionId)).findFirst().orElse(null);
    }

    public boolean hasCompletedRendition(String renditionId) {
        // 已有产物即视为完成；切片任务状态作为补充（尚未写入 outputs 的中间态）
        if (outputs.stream().anyMatch(o -> o.renditionId().equals(renditionId))) {
            return true;
        }
        SliceTask task = sliceTask(renditionId);
        return task != null && task.isCompleted();
    }

    public boolean allRenditionsCompleted() {
        return !renditions.isEmpty() && renditions.stream().allMatch(r -> hasCompletedRendition(r.id()));
    }

    private void touch() { this.updatedAt = Instant.now(); }

    public String jobId() { return jobId; }
    public String assetId() { return assetId; }
    public String sourceObjectKey() { return sourceObjectKey; }
    public List<Rendition> renditions() { return renditions; }
    public HlsOptions hls() { return hls; }
    public boolean async() { return async; }
    public String callbackUrl() { return callbackUrl; }
    public String callbackSecret() { return callbackSecret; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
    public JobStatus status() { return status; }
    public List<OutputArtifact> outputs() { return List.copyOf(outputs); }
    public List<SliceTask> sliceTasks() { return List.copyOf(sliceTasks); }
    public String errorMessage() { return errorMessage; }
    public int retryCount() { return retryCount; }
}
