package com.bm.video.infrastructure.ffmpeg;

import com.bm.video.application.port.VideoMetadata;
import com.bm.video.application.port.VideoProcessor;
import com.bm.video.domain.model.job.Resolution;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/** 用 ByteDeco JavaCV 的 FFmpegFrameGrabber 读取源视频元信息。 */
public final class FfmpegVideoProbe {

    private static final Logger log = LoggerFactory.getLogger(FfmpegVideoProbe.class);

    public VideoMetadata probe(Path source) {
        try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(source.toFile())) {
            grabber.start();
            VideoMetadata metadata = new VideoMetadata(
                    new Resolution(grabber.getImageWidth(), grabber.getImageHeight()),
                    grabber.getFrameRate(),
                    grabber.getLengthInTime(),
                    grabber.getVideoCodecName(),
                    grabber.getAudioCodecName(),
                    grabber.getFormat());
            log.info("probed {}: {} @ {}fps, codec={}", source.getFileName(), metadata.resolution(),
                    metadata.frameRate(), metadata.videoCodec());
            return metadata;
        } catch (Exception e) {
            throw new IllegalStateException("无法解析视频文件: " + source, e);
        }
    }
}
