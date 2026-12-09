package com.bm.video.application.service;

import com.bm.video.application.port.*;
import com.bm.video.application.service.internal.RenditionOutcome;
import com.bm.video.domain.event.JobCompletedEvent;
import com.bm.video.domain.event.JobFailedEvent;
import com.bm.video.domain.model.config.AppConfig;
import com.bm.video.domain.model.job.*;
import com.bm.video.domain.repository.NodeJobAssignmentRepository;
import com.bm.video.domain.repository.TranscodeJobRepository;
import com.bm.video.domain.service.FfmpegThreadAllocation;
import com.bm.video.domain.service.VideoSlicingPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** 转码切片用例的执行编排：下载 → 探测 → 多清晰度切片 → 上传 → 回调。 */
public final class JobExecutionService {

    private static final Logger log = LoggerFactory.getLogger(JobExecutionService.class);

    private final TranscodeJobRepository jobs;
    private final ObjectStorage storage;
    private final VideoProcessor processor;
    private final FfmpegBinaryProvider ffmpeg;
    private final ConfigApplicationService configService;
    private final CallbackPublisher callbacks;
    private final NodeIdentity nodeIdentity;
    private final NodeJobAssignmentRepository assignments;
    private final String playbackBase;

    public JobExecutionService(TranscodeJobRepository jobs, ObjectStorage storage, VideoProcessor processor,
                               FfmpegBinaryProvider ffmpeg, ConfigApplicationService configService,
                               CallbackPublisher callbacks, String playbackBase,
                               NodeIdentity nodeIdentity, NodeJobAssignmentRepository assignments) {
        this.jobs = jobs;
        this.storage = storage;
        this.processor = processor;
        this.ffmpeg = ffmpeg;
        this.configService = configService;
        this.callbacks = callbacks;
        this.nodeIdentity = nodeIdentity;
        this.assignments = assignments;
        this.playbackBase = playbackBase == null || playbackBase.isBlank()
                ? "http://127.0.0.1:8080" : playbackBase.replaceAll("/+$", "");
    }

    public JobExecutionResult execute(String jobId) {
        TranscodeJob job = jobs.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("任务不存在: " + jobId));

        // 幂等：已成功的任务直接返回既有产物，绝不重复切片
        if (job.status() == JobStatus.SUCCEEDED && job.allRenditionsCompleted()) {
            return JobExecutionResult.ok(jobId, job.outputs());
        }

        Path workDir = null;
        try {
            job.markRunning();
            jobs.save(job);
            assignments.assign(jobId, nodeIdentity.nodeId(), job.assetId());

            AppConfig config = configService.current();
            FfmpegThreadAllocation allocation = FfmpegThreadAllocation.from(
                    config, Runtime.getRuntime().availableProcessors());
            log.info("ffmpeg 线程预算 jobId={} cpu={} outer={} threadsPerProcess={} total={} fixed={} oversubscribed={}",
                    jobId, allocation.availableCpu(), allocation.outerConcurrency(),
                    allocation.threadsPerProcess(), allocation.totalFfmpegThreads(),
                    allocation.fixed(), allocation.oversubscribed());
            workDir = Files.createDirectories(
                    Path.of(config.getTranscode().getTempDirectory(), jobId));
            Path source = workDir.resolve("source");

            storage.downloadToFile(job.sourceObjectKey(), source);
            VideoMetadata metadata = processor.probe(source);
            List<Rendition> renditions = VideoSlicingPolicy.normalize(
                    job.renditions(), metadata.resolution(), config.getTranscode().getMaxRenditionsPerJob());

            List<OutputArtifact> outputs = new ArrayList<>(job.outputs());
            List<Rendition> toProcess = new ArrayList<>();
            for (Rendition rendition : renditions) {
                if (job.hasCompletedRendition(rendition.id())) continue;
                String prefix = VideoSlicingPolicy.outputPrefix(jobId, rendition.id());
                SliceTask task = job.sliceTask(rendition.id());
                if (task == null) {
                    task = new SliceTask(jobId, rendition.id(), prefix);
                    if (!jobs.insertSliceTaskIfAbsent(task)) {
                        task = jobs.findSliceTasks(jobId).stream()
                                .filter(t -> t.renditionId().equals(rendition.id()))
                                .findFirst().orElse(task);
                    }
                    job.addSliceTask(task);
                }
                toProcess.add(rendition);
            }

            final Path finalWorkDir = workDir;
            int parallelism = Math.min(config.getTranscode().getMaxConcurrentRenditions(),
                    Math.max(1, toProcess.size()));
            ExecutorService executor = Executors.newFixedThreadPool(parallelism, r -> {
                Thread t = new Thread(r, "hls-rendition-" + jobId.substring(0, Math.min(8, jobId.length())));
                t.setDaemon(true);
                return t;
            });
            try {
                List<CompletableFuture<RenditionOutcome>> futures = new ArrayList<>();
                for (Rendition rendition : toProcess) {
                    SliceTask task = job.sliceTask(rendition.id());
                    task.markRunning();
                    jobs.updateSliceTask(task);
                    futures.add(CompletableFuture.supplyAsync(
                            () -> sliceAndUpload(job, rendition, metadata, prefix(rendition, jobId),
                                    finalWorkDir, config, task, allocation.threadsPerProcess()), executor));
                }
                for (CompletableFuture<RenditionOutcome> future : futures) {
                    RenditionOutcome outcome = future.join();
                    SliceTask task = outcome.task();
                    if (outcome.error() != null) {
                        task.markFailed(outcome.error());
                        jobs.updateSliceTask(task);
                        throw new IllegalStateException("切片失败 " + outcome.rendition().id()
                                + ": " + outcome.error());
                    }
                    outputs.removeIf(o -> o.renditionId().equals(outcome.rendition().id()));
                    outputs.add(new OutputArtifact(outcome.rendition().id(), outcome.rendition().resolution(),
                            outcome.rendition().codec(),
                            playbackBase + "/api/hls/" + jobId + "/" + outcome.rendition().id() + "/index.m3u8",
                            null, outcome.segmentCount(), task.objectPrefix()));
                    task.markCompleted(outcome.segmentCount());
                    jobs.updateSliceTask(task);
                    job.addSliceTask(task);
                }
            } finally {
                executor.shutdownNow();
            }

            String masterUrl = null;
            if (job.hls().masterPlaylist()) {
                byte[] master = M3u8UriRewriter.masterPlaylist(job.hls(), outputs, renditions,
                        storage::downloadUrl);
                storage.putObject(VideoSlicingPolicy.masterKey(jobId), master,
                        "application/vnd.apple.mpegurl");
                masterUrl = playbackBase + "/api/hls/" + jobId + "/master.m3u8";
            }
            if (masterUrl != null) {
                final String finalMasterUrl = masterUrl;
                outputs = outputs.stream().map(o -> new OutputArtifact(o.renditionId(), o.resolution(),
                        o.codec(), o.m3u8Url(), finalMasterUrl, o.segmentCount(), o.objectPrefix())).toList();
            }
            if (config.getTranscode().isDeleteSourceAfterSuccess()) {
                storage.deleteObject(job.sourceObjectKey());
            }

            job.markSucceeded(outputs);
            jobs.save(job);
            cleanup(workDir);

            if (job.async() && job.callbackUrl() != null) {
                callbacks.publish(new JobCompletedEvent(jobId, job.assetId(), true, "ok",
                        job.outputs(), job.callbackUrl(), job.callbackSecret()));
            }
            return JobExecutionResult.ok(jobId, job.outputs());
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            job.markFailed(message);
            jobs.save(job);
            if (job.async() && job.callbackUrl() != null) {
                callbacks.publish(new JobFailedEvent(jobId, job.assetId(), message,
                        job.callbackUrl(), job.callbackSecret()));
            }
            return JobExecutionResult.failure(jobId, message);
        } finally {
            try {
                assignments.release(jobId);
            } catch (Exception e) {
                log.warn("释放任务租约失败 jobId={}: {}", jobId, e.getMessage());
            }
            if (workDir != null) cleanup(workDir);
        }
    }

    private RenditionOutcome sliceAndUpload(TranscodeJob job, Rendition rendition, VideoMetadata metadata,
                                            String prefix, Path workDir, AppConfig config, SliceTask task,
                                            int ffmpegThreads) {
        Path renditionDir = null;
        try {
            renditionDir = Files.createDirectories(workDir.resolve("r-" + safeId(rendition.id())));
            String preset = switch (rendition.codec()) {
                case H264 -> config.getHlsProfile().getEncoderPresetH264();
                case H265 -> config.getHlsProfile().getEncoderPresetH265();
                case AV1 -> config.getHlsProfile().getEncoderPresetAv1();
            };
            List<Path> files = processor.slice(workDir.resolve("source"), metadata, rendition,
                    job.hls(), renditionDir, preset, config.getHlsProfile().getCrf(), ffmpegThreads);

            int segmentCount = 0;
            for (Path file : files) {
                String name = file.getFileName().toString();
                String key = prefix + "/" + name;
                if (name.endsWith(".m3u8")) {
                    byte[] content = M3u8UriRewriter.rewrite(Files.readAllBytes(file), job.hls(), prefix,
                            storage::downloadUrl);
                    storage.putObject(key, content, "application/vnd.apple.mpegurl");
                } else if (name.endsWith(".bin")) {
                    storage.putObject(key, Files.readAllBytes(file), "application/octet-stream");
                } else {
                    storage.putObject(key, file, job.hls().segmentFormat().equals("m4s")
                            ? "video/iso.segment" : "video/mp2t");
                    segmentCount++;
                }
            }
            return new RenditionOutcome(rendition, task, segmentCount, null);
        } catch (Exception e) {
            return new RenditionOutcome(rendition, task, 0,
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    private static String safeId(String id) {
        return id == null ? "unknown" : id.replaceAll("[^A-Za-z0-9_.-]", "_");
    }

    private static String prefix(Rendition rendition, String jobId) {
        return VideoSlicingPolicy.outputPrefix(jobId, rendition.id());
    }

    private static void cleanup(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> {
                try { Files.deleteIfExists(p); } catch (IOException ignored) { /* 临时目录清理失败可忽略 */ }
            });
        } catch (IOException ignored) {
            // 临时目录清理失败不影响任务结果
        }
    }
}
