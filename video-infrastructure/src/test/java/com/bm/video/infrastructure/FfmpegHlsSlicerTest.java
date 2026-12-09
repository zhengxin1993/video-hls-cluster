package com.bm.video.infrastructure;

import com.bm.video.application.port.VideoMetadata;
import com.bm.video.domain.model.job.Codec;
import com.bm.video.domain.model.job.HlsOptions;
import com.bm.video.domain.model.job.PathMode;
import com.bm.video.domain.model.job.Rendition;
import com.bm.video.domain.model.job.Resolution;
import com.bm.video.infrastructure.ffmpeg.BytedecoFfmpegSupport;
import com.bm.video.infrastructure.ffmpeg.FfmpegHlsSlicer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 真实调用 ByteDeco 自带 ffmpeg 生成 HLS，验证切片链路可用。 */
class FfmpegHlsSlicerTest {

    @TempDir
    Path tempDir;

    @Test
    void slicesWithBundledFfmpeg() throws Exception {
        BytedecoFfmpegSupport ffmpeg = new BytedecoFfmpegSupport("");
        assertNotNull(ffmpeg.encoder(Codec.H264));
        assertTrue(ffmpeg.version().contains("ffmpeg version"), ffmpeg.version());

        Path source = tempDir.resolve("source.mp4");
        List<String> generate = List.of(ffmpeg.executable(), "-y",
                "-f", "lavfi", "-i", "testsrc=duration=2:size=1280x720:rate=25",
                "-f", "lavfi", "-i", "anullsrc=r=48000:cl=stereo",
                "-shortest", "-c:v", ffmpeg.encoder(Codec.H264), "-b:v", "1200k",
                "-pix_fmt", "yuv420p", "-c:a", "aac", source.toString());
        Process process = new ProcessBuilder(generate).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        assertEquals(0, process.waitFor(), output);
        assertTrue(Files.size(source) > 0);

        FfmpegHlsSlicer slicer = new FfmpegHlsSlicer(ffmpeg);
        VideoMetadata metadata = slicer.probe(source);
        assertEquals(1280, metadata.resolution().width());

        Rendition rendition = new Rendition("r360", new Resolution(640, 360), Codec.H264, 25, 800);
        HlsOptions options = new HlsOptions(1.0, 0, PathMode.RELATIVE, null, "ts", true, false, null);
        List<Path> files = slicer.slice(source, metadata, rendition,
                options, tempDir.resolve("r360"), "veryfast", 23, 1);

        assertTrue(files.stream().anyMatch(p -> p.getFileName().toString().equals("index.m3u8")),
                "应生成 index.m3u8: " + files);
        long segments = files.stream().filter(p -> p.getFileName().toString().endsWith(".ts")).count();
        assertTrue(segments >= 2, "应至少生成 2 个 ts 分片，实际 " + segments);
    }
}
