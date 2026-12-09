package com.bm.video.application;

import com.bm.video.application.service.M3u8UriRewriter;
import com.bm.video.domain.model.job.HlsOptions;
import com.bm.video.domain.model.job.PathMode;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class M3u8UriRewriterTest {

    @Test
    void relativeModeKeepsOriginalPlaylist() {
        byte[] source = "#EXTM3U\n#EXTINF:6.0,\nseg-00000.ts\n".getBytes(StandardCharsets.UTF_8);
        HlsOptions options = new HlsOptions(6, 0, PathMode.RELATIVE, null, "ts", true, false, null);
        assertArrayEquals(source, M3u8UriRewriter.rewrite(source, options, "hls/jobs/j/r1",
                key -> "https://signed.example/" + key));
    }

    @Test
    void absoluteModeUsesConfiguredBaseUrl() {
        byte[] source = ("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"key.bin\"\n"
                + "#EXTINF:6.0,\nseg-00000.ts\n").getBytes(StandardCharsets.UTF_8);
        HlsOptions options = new HlsOptions(6, 0, PathMode.ABSOLUTE,
                "https://cdn.example.com/video-hls/", "ts", true, true, null);
        String rewritten = new String(M3u8UriRewriter.rewrite(source, options, "hls/jobs/j/r1",
                key -> "https://signed.example/" + key), StandardCharsets.UTF_8);
        assertTrue(rewritten.contains("https://cdn.example.com/video-hls/hls/jobs/j/r1/seg-00000.ts"));
        assertTrue(rewritten.contains("URI=\"https://cdn.example.com/video-hls/hls/jobs/j/r1/key.bin\""));
        assertFalse(rewritten.contains("signed.example"));
    }

    @Test
    void absoluteModeFallsBackToObjectStorageUrl() {
        byte[] source = "#EXTM3U\n#EXTINF:6.0,\nseg-00000.ts\n".getBytes(StandardCharsets.UTF_8);
        HlsOptions options = new HlsOptions(6, 0, PathMode.ABSOLUTE, null, "ts", true, false, null);
        String rewritten = new String(M3u8UriRewriter.rewrite(source, options, "hls/jobs/j/r1",
                key -> "https://signed.example/" + key), StandardCharsets.UTF_8);
        assertTrue(rewritten.contains("https://signed.example/hls/jobs/j/r1/seg-00000.ts"));
    }
}
