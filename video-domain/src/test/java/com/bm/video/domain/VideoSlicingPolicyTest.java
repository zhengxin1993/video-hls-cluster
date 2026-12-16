package com.bm.video.domain;

import com.bm.video.domain.model.job.Codec;
import com.bm.video.domain.model.job.OutputArtifact;
import com.bm.video.domain.model.job.PathMode;
import com.bm.video.domain.model.job.Rendition;
import com.bm.video.domain.model.job.Resolution;
import com.bm.video.domain.model.job.TranscodeJob;
import com.bm.video.domain.service.VideoSlicingPolicy;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VideoSlicingPolicyTest {

    @Test
    void normalizesEvenResolutionAndDeduplicates() {
        List<Rendition> normalized = VideoSlicingPolicy.normalize(List.of(
                Rendition.of("a", 1921, 1081, Codec.H264),
                Rendition.of("b", 1920, 1080, Codec.H264), // 与 a 规范化后重复
                Rendition.of("c", 3840, 2160, Codec.H265), // 超过源分辨率，丢弃
                Rendition.of("d", 1280, 720, Codec.AV1)
        ), new Resolution(1920, 1080), 8);

        assertEquals(2, normalized.size());
        assertEquals(new Resolution(1920, 1080), normalized.get(0).resolution());
        assertEquals(Codec.AV1, normalized.get(1).codec());
    }

    @Test
    void keeps720pForPortraitSourceBySwappingOrientation() {
        List<Rendition> normalized = VideoSlicingPolicy.normalize(List.of(
                Rendition.of("r1080", 1920, 1080, Codec.H264),
                Rendition.of("r720", 1280, 720, Codec.H264)
        ), new Resolution(1080, 1920), 8);

        assertEquals(2, normalized.size());
        assertEquals(new Resolution(1080, 1920), normalized.get(0).resolution());
        assertEquals(new Resolution(720, 1280), normalized.get(1).resolution());
        assertEquals("r720", normalized.get(1).id());
    }

    @Test
    void restoreAllowsLegacyJobWithIndependentId() {
        // 历史任务 jobId 与 assetId 不一致：构造函数仍应拒绝，仓储恢复路径必须允许
        assertThrows(IllegalArgumentException.class, () -> new TranscodeJob("job-old", "asset-old", "source.mp4",
                List.of(), null, false, null, null, Instant.now()));

        TranscodeJob restored = TranscodeJob.restore("job-old", "asset-old", "source.mp4",
                List.of(), null, false, null, null, Instant.now());
        assertEquals("job-old", restored.jobId());
        assertEquals("asset-old", restored.assetId());
    }

    @Test
    void deterministicOutputKeysAndNoRepeatSlicing() {
        TranscodeJob job = new TranscodeJob("job-1", "job-1", "source.mp4",
                List.of(Rendition.of("r1", 1280, 720, Codec.H264)),
                new com.bm.video.domain.model.job.HlsOptions(6, 0, PathMode.RELATIVE, null, "ts", true, false, null),
                false, null, null, Instant.now());

        assertEquals("hls/jobs/job-1/r1/index.m3u8",
                VideoSlicingPolicy.playlistKey(VideoSlicingPolicy.outputPrefix("job-1", "r1")));
        assertEquals("hls/jobs/job-1/r1/seg-00007.ts",
                VideoSlicingPolicy.segmentKey(VideoSlicingPolicy.outputPrefix("job-1", "r1"), 7, "ts"));
        assertTrue(VideoSlicingPolicy.needsSlicing(job));

        job.markSucceeded(List.of(new OutputArtifact("r1", new Resolution(1280, 720), Codec.H264,
                "http://x/index.m3u8", null, 10, "prefix")));
        assertFalse(VideoSlicingPolicy.needsSlicing(job), "已完成的任务不应重复切片");
    }
}
