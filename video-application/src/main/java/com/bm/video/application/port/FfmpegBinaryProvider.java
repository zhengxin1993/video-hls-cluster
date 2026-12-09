package com.bm.video.application.port;

import com.bm.video.domain.model.job.Codec;

/** 提供 ByteDeco 自带的 ffmpeg 可执行文件路径，以及该构建实际支持的编码器。 */
public interface FfmpegBinaryProvider {

    String executable();

    String version();

    /** 返回当前可执行文件支持的最佳编码器（libx264 / libopenh264 / hevc_videotoolbox / libsvtav1 ...）。 */
    String encoder(Codec codec);
}
