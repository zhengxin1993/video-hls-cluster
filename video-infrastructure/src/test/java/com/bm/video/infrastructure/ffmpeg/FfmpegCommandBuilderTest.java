package com.bm.video.infrastructure.ffmpeg;

import com.bm.video.domain.model.job.Codec;
import com.bm.video.domain.model.job.HlsOptions;
import com.bm.video.domain.model.job.PathMode;
import com.bm.video.domain.model.job.Rendition;
import com.bm.video.domain.model.job.Resolution;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FfmpegCommandBuilderTest {

    @Test
    void passesAllocatedThreadsAsOutputOption() throws Exception {
        Rendition rendition = new Rendition("r360", new Resolution(640, 360), Codec.H264, 25, 800);
        HlsOptions options = new HlsOptions(1.0, 0, PathMode.RELATIVE, null, "ts", true, false, null);

        List<String> command = FfmpegHlsSlicer.buildCommand(
                "/opt/ffmpeg", "libx264", Path.of("/data/source.mp4"), Path.of("/data/job/r360"),
                rendition, options, "veryfast", 23, 4);

        int threads = command.indexOf("-threads");
        assertTrue(threads > 0, "命令应包含 -threads: " + command);
        assertTrue(threads > command.indexOf("-i"), "-threads 应位于 -i 之后作为输出选项");
        assertEquals("4", command.get(threads + 1));
        assertEquals("/data/job/r360/index.m3u8", command.get(command.size() - 1));
    }

    @Test
    void keepsAtLeastOneThread() throws Exception {
        Rendition rendition = new Rendition("r360", new Resolution(640, 360), Codec.H264, 25, 800);
        HlsOptions options = new HlsOptions(1.0, 0, PathMode.RELATIVE, null, "ts", true, false, null);

        List<String> command = FfmpegHlsSlicer.buildCommand(
                "/opt/ffmpeg", "libx264", Path.of("/data/source.mp4"), Path.of("/data/job/r360"),
                rendition, options, "veryfast", 23, 0);

        assertEquals("1", command.get(command.indexOf("-threads") + 1));
    }
}
