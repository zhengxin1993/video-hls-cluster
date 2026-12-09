package com.bm.video.application.service;

import com.bm.video.application.dto.*;
import com.bm.video.application.port.JobExecutionResult;
import com.bm.video.application.port.JobScheduler;
import com.bm.video.domain.model.asset.VideoAsset;
import com.bm.video.domain.model.job.Codec;
import com.bm.video.domain.model.job.HlsOptions;
import com.bm.video.domain.model.job.Rendition;
import com.bm.video.domain.model.job.Resolution;
import com.bm.video.domain.model.job.TranscodeJob;
import com.bm.video.domain.repository.TranscodeJobRepository;
import com.bm.video.domain.repository.VideoAssetRepository;
import com.bm.video.domain.service.BusinessId;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/** 视频导入用例：同步等待与异步回调两条路径。 */
public final class ImportApplicationService {

    private final VideoAssetRepository assets;
    private final TranscodeJobRepository jobs;
    private final JobScheduler scheduler;
    private final ConfigApplicationService configService;

    public ImportApplicationService(VideoAssetRepository assets, TranscodeJobRepository jobs,
                                     JobScheduler scheduler, ConfigApplicationService configService) {
        this.assets = assets;
        this.jobs = jobs;
        this.scheduler = scheduler;
        this.configService = configService;
    }

    public CompletionStage<JobExecutionResult> importSync(ImportCommand cmd) {
        TranscodeJob job = buildJob(cmd, false);
        jobs.save(job);
        Duration timeout = Duration.ofSeconds(configService.current().getTranscode().getSyncTimeoutSeconds());
        return scheduler.submitAndWait(job, timeout);
    }

    public CompletionStage<ImportAccepted> importAsync(ImportCommand cmd) {
        if (cmd.callbackUrl() == null || cmd.callbackUrl().isBlank()) {
            throw new IllegalArgumentException("异步导入必须提供 callbackUrl");
        }
        TranscodeJob job = buildJob(cmd, true);
        jobs.save(job);
        scheduler.submitAsync(job);
        return CompletableFuture.completedFuture(
                new ImportAccepted(job.jobId(), "ACCEPTED", "任务已提交，完成后回调 " + job.callbackUrl()));
    }

    /** assetId 与 jobId 是同一个业务标识；调用方可以只传其中一个，但两者不能冲突。 */
    static Ids resolveIds(String assetId, String jobId) {
        boolean hasAsset = assetId != null && !assetId.isBlank();
        boolean hasJob = jobId != null && !jobId.isBlank();
        if (!hasAsset && !hasJob) {
            throw new IllegalArgumentException("assetId 或 jobId 至少提供一个");
        }
        String resolvedAsset = BusinessId.requireValid(hasAsset ? assetId : jobId, "assetId");
        String resolvedJob = hasJob ? BusinessId.requireValid(jobId, "jobId") : resolvedAsset;
        if (!resolvedAsset.equals(resolvedJob)) {
            throw new IllegalArgumentException("jobId 必须与 assetId 一致");
        }
        return new Ids(resolvedAsset, resolvedJob);
    }

    record Ids(String assetId, String jobId) {}

    private TranscodeJob buildJob(ImportCommand cmd, boolean async) {
        Ids ids = resolveIds(cmd.assetId(), cmd.jobId());
        VideoAsset asset = assets.findById(ids.assetId())
                .orElseThrow(() -> new IllegalArgumentException("资产不存在: " + ids.assetId()));
        List<Rendition> renditions = new ArrayList<>();
        if (cmd.renditions() != null) {
            for (RenditionInput in : cmd.renditions()) {
                if (in.width() == null || in.height() == null) continue;
                String id = in.id() == null || in.id().isBlank()
                        ? in.width() + "x" + in.height() + "-" + (in.codec() == null ? "h264" : in.codec())
                        : in.id();
                renditions.add(new Rendition(id, new Resolution(in.width(), in.height()),
                        Codec.parse(in.codec()), in.fps(), in.bitrateKbps()));
            }
        }
        HlsOptions hls = cmd.hls() != null ? cmd.hls() : configService.current().getHlsProfile().toHlsOptions();
        String secret = cmd.callbackSecret() == null || cmd.callbackSecret().isBlank()
                ? configService.current().getCallback().getDefaultSecret() : cmd.callbackSecret();
        if (async && configService.current().getCallback().isRequireHttps()
                && !cmd.callbackUrl().startsWith("https://")) {
            throw new IllegalArgumentException("回调地址必须使用 HTTPS");
        }
        return new TranscodeJob(ids.jobId(), asset.assetId(), asset.objectKey(),
                renditions, hls, async, cmd.callbackUrl(), secret, Instant.now());
    }
}
