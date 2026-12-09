package com.bm.video.app.web;

import com.bm.video.application.port.ObjectStorage;
import com.bm.video.domain.model.job.OutputArtifact;
import com.bm.video.domain.model.job.TranscodeJob;
import com.bm.video.domain.repository.TranscodeJobRepository;
import com.bm.video.domain.service.VideoSlicingPolicy;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** HLS 播放代理：对外暴露稳定、无签名参数的 m3u8 / 分片地址。 */
@RestController
@RequestMapping("/api/hls")
@Tag(name = "HLS Playback", description = "代理访问 m3u8 与分片，客户端不接触对象存储签名")
public class HlsPlaybackController {

    private final TranscodeJobRepository jobs;
    private final ObjectStorage storage;

    public HlsPlaybackController(TranscodeJobRepository jobs, ObjectStorage storage) {
        this.jobs = jobs;
        this.storage = storage;
    }

    @GetMapping("/{jobId}/master.m3u8")
    @Operation(summary = "获取主播放列表")
    public ResponseEntity<byte[]> master(@PathVariable String jobId) {
        requireJob(jobId);
        return serve(VideoSlicingPolicy.masterKey(jobId), "application/vnd.apple.mpegurl");
    }

    @GetMapping("/{jobId}/{renditionId}/{file:.+}")
    @Operation(summary = "获取档位 m3u8 或分片")
    public ResponseEntity<byte[]> renditionFile(@PathVariable String jobId,
                                                @PathVariable String renditionId,
                                                @PathVariable String file) {
        if (!safe(jobId) || !safe(renditionId) || !safe(file)) {
            throw new IllegalArgumentException("非法路径");
        }
        TranscodeJob job = requireJob(jobId);
        boolean allowed = job.renditions().stream().anyMatch(r -> renditionId.equals(r.id()))
                || job.outputs().stream().anyMatch(o -> renditionId.equals(o.renditionId()));
        if (!allowed) {
            throw new IllegalArgumentException("未知档位: " + renditionId);
        }
        String prefix = job.outputs().stream()
                .filter(o -> renditionId.equals(o.renditionId()))
                .map(OutputArtifact::objectPrefix)
                .findFirst()
                .orElse("hls/jobs/" + jobId + "/" + renditionId);
        return serve(prefix + "/" + file, contentType(file));
    }

    private TranscodeJob requireJob(String jobId) {
        if (!safe(jobId)) throw new IllegalArgumentException("非法 jobId");
        return jobs.findById(jobId)
                .orElseThrow(() -> new IllegalArgumentException("任务不存在: " + jobId));
    }

    private ResponseEntity<byte[]> serve(String key, String contentType) {
        if (!storage.exists(key)) {
            return ResponseEntity.notFound().build();
        }
        try (InputStream in = storage.getObject(key)) {
            byte[] bytes = in.readAllBytes();
            if ("application/vnd.apple.mpegurl".equals(contentType)) {
                bytes = sanitizeKeyUri(bytes);
            }
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .header(HttpHeaders.CACHE_CONTROL, "public, max-age=3600")
                    .body(bytes);
        } catch (IOException e) {
            throw new IllegalStateException("读取 HLS 文件失败: " + key, e);
        }
    }

    /** 只修正历史遗留的本地磁盘路径；对象存储的 http(s) 直连地址保持原样，保证 m3u8 通用。 */
    private static byte[] sanitizeKeyUri(byte[] playlist) {
        String text = new String(playlist, StandardCharsets.UTF_8);
        String fixed = text.replaceAll("(URI=\")((?:/|[A-Za-z]:\\\\)[^\"]*key\\.bin)(\")", "$1key.bin$3");
        return fixed.getBytes(StandardCharsets.UTF_8);
    }

    private static String contentType(String file) {
        String lower = file.toLowerCase();
        if (lower.endsWith(".m3u8")) return "application/vnd.apple.mpegurl";
        if (lower.endsWith(".ts")) return "video/mp2t";
        if (lower.endsWith(".m4s")) return "video/iso.segment";
        if (lower.endsWith(".mp4")) return "video/mp4";
        return "application/octet-stream";
    }

    private static boolean safe(String value) {
        return value != null && value.matches("[A-Za-z0-9_.-]+");
    }
}
