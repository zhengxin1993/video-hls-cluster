package com.bm.video.application.port;

import com.bm.video.domain.model.job.HlsOptions;
import com.bm.video.domain.model.job.Rendition;

import java.nio.file.Path;
import java.util.List;

/** 视频探测与 HLS 切片端口，由 ByteDeco FFmpeg 适配器实现。 */
public interface VideoProcessor {

    VideoMetadata probe(Path source);

    /**
     * 生成一个清晰度的 HLS 分片，返回本地产出文件（m3u8 + 分片 + 密钥）。
     */
    List<Path> slice(Path source, VideoMetadata metadata, Rendition rendition, HlsOptions options,
                     Path workDir, String encoderPreset, int crf, int ffmpegThreads);
}
