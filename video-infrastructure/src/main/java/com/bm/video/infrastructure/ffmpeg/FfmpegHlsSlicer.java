package com.bm.video.infrastructure.ffmpeg;

import com.bm.video.application.port.FfmpegBinaryProvider;
import com.bm.video.application.port.VideoMetadata;
import com.bm.video.application.port.VideoProcessor;
import com.bm.video.domain.model.job.Codec;
import com.bm.video.domain.model.job.HlsOptions;
import com.bm.video.domain.model.job.Rendition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 调用 ByteDeco 自带的 ffmpeg 生成 HLS 分片（相对/绝对路径由 M3u8UriRewriter 后处理）。 */
public final class FfmpegHlsSlicer implements VideoProcessor {

    private static final Logger log = LoggerFactory.getLogger(FfmpegHlsSlicer.class);

    private final FfmpegBinaryProvider ffmpeg;
    private final FfmpegVideoProbe probe = new FfmpegVideoProbe();

    public FfmpegHlsSlicer(FfmpegBinaryProvider ffmpeg) {
        this.ffmpeg = ffmpeg;
    }

    @Override
    public VideoMetadata probe(Path source) {
        return probe.probe(source);
    }

    @Override
    public List<Path> slice(Path source, VideoMetadata metadata, Rendition rendition, HlsOptions options,
                            Path workDir, String encoderPreset, int crf, int ffmpegThreads) {
        try {
            // ffmpeg 子进程的工作目录是档位目录，所有路径必须绝对化，否则相对路径会解析错
            Path work = workDir.toAbsolutePath().normalize();
            Path input = source.toAbsolutePath().normalize();
            Files.createDirectories(work);
            String format = options.segmentFormat();
            Path playlist = work.resolve("index.m3u8");
            String encoder = ffmpeg.encoder(rendition.codec());
            List<String> command = buildCommand(ffmpeg.executable(), encoder, input, work,
                    rendition, options, encoderPreset, crf, ffmpegThreads);

            log.info("ffmpeg: codec={} resolution={} segments=*.{} preset={} threads={}",
                    rendition.codec(), rendition.resolution(), format, encoderPreset, ffmpegThreads);
            ProcessBuilder builder = new ProcessBuilder(command)
                    .directory(work.toFile())
                    .redirectErrorStream(true);
            Process process = builder.start();
            String output;
            try (InputStream in = process.getInputStream()) {
                output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            int exit = process.waitFor();
            if (exit != 0) {
                String tail = output.length() > 3000 ? output.substring(output.length() - 3000) : output;
                throw new IllegalStateException("ffmpeg 退出码=" + exit + "\n" + tail);
            }
            if (!Files.exists(playlist)) {
                throw new IllegalStateException("ffmpeg 未生成 m3u8: " + playlist);
            }

            try (var stream = Files.list(work)) {
                return stream.filter(Files::isRegularFile)
                        .filter(p -> !p.getFileName().toString().endsWith(".keyinfo"))
                        .sorted(Comparator.comparing(Path::toString))
                        .toList();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("ffmpeg 被中断", e);
        } catch (Exception e) {
            log.error("HLS slice failed: rendition={}", rendition.id(), e);
            Throwable root = e;
            while (root.getCause() != null && root.getCause() != root) root = root.getCause();
            String msg = root.getMessage();
            String detail = root.getClass().getSimpleName() + (msg == null || msg.isBlank() ? "" : ": " + msg);
            throw new IllegalStateException("HLS 切片失败: " + rendition.id() + ": " + detail, e);
        }
    }

    /** 构造 ffmpeg 命令；-threads 放在 -i 之后，作为输出流（编码器）线程数。 */
    static List<String> buildCommand(String executable, String encoder, Path input, Path work,
                                     Rendition rendition, HlsOptions options,
                                     String encoderPreset, int crf, int ffmpegThreads) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(executable);
        command.add("-y");
        command.add("-i");
        command.add(input.toString());
        args(command, "-threads", String.valueOf(Math.max(1, ffmpegThreads)));
        args(command, "-map", "0:v:0");
        args(command, "-map", "0:a?");
        args(command, "-c:v", encoder);

        if (encoder.startsWith("libx264") || encoder.startsWith("libx265")) {
            args(command, "-preset", normalizePreset(encoderPreset, rendition.codec()));
            if (rendition.bitrateKbps() != null) {
                args(command, "-b:v", rendition.bitrateKbps() + "k");
            } else {
                args(command, "-crf", String.valueOf(crf));
            }
        } else if (encoder.startsWith("libsvtav1") || encoder.startsWith("libaom")) {
            args(command, "-cpu-used", String.valueOf(parseCpuUsed(encoderPreset, 4)));
            if (encoder.startsWith("libaom")) args(command, "-b:v", "0");
            args(command, "-crf", String.valueOf(Math.min(63, crf + 10)));
        } else {
            long bitrate = rendition.bitrateKbps() == null ? 2500L : rendition.bitrateKbps();
            args(command, "-b:v", bitrate + "k");
        }

        args(command, "-pix_fmt", "yuv420p");
        args(command, "-vf", "scale=" + rendition.resolution().width() + ":"
                + rendition.resolution().height() + ":flags=lanczos");
        if (rendition.fps() != null && rendition.fps() > 0) {
            args(command, "-r", String.valueOf(rendition.fps()));
        }
        args(command, "-sc_threshold", "0");
        args(command, "-c:a", "aac");
        args(command, "-b:a", "128k");
        args(command, "-f", "hls");
        args(command, "-hls_time", String.valueOf(options.segmentSeconds()));
        args(command, "-hls_list_size", String.valueOf(options.playlistSize()));
        if (options.playlistSize() == 0) args(command, "-hls_playlist_type", "vod");
        String format = options.segmentFormat();
        args(command, "-hls_segment_filename", work.resolve("seg-%05d." + format).toString());
        if ("m4s".equals(format)) {
            args(command, "-hls_segment_type", "fmp4");
            args(command, "-hls_fmp4_init_filename", "init.mp4");
        }
        if (options.aes128()) {
            args(command, "-hls_key_info_file", writeKeyInfo(work).toString());
        }
        command.add(work.resolve("index.m3u8").toString());
        return command;
    }

    private static void args(List<String> command, String... values) {
        for (String value : values) command.add(value);
    }

    private static String normalizePreset(String preset, Codec codec) {
        if (preset == null || preset.isBlank()) {
            return codec == Codec.H265 ? "medium" : "veryfast";
        }
        return preset;
    }

    private static int parseCpuUsed(String preset, int fallback) {
        if (preset != null && preset.contains("cpu-used=")) {
            try {
                return Integer.parseInt(preset.substring(preset.indexOf("cpu-used=") + 9,
                        preset.indexOf("cpu-used=") + 11).trim());
            } catch (Exception ignored) { /* 走默认值 */ }
        }
        return fallback;
    }

    /** ffmpeg keyinfo 格式：第 1 行是写进 m3u8 的 URI，第 2 行才是 ffmpeg 读取的密钥文件路径。 */
    private static Path writeKeyInfo(Path workDir) throws Exception {
        byte[] key = new byte[16];
        new SecureRandom().nextBytes(key);
        Path keyFile = workDir.resolve("key.bin");
        Files.write(keyFile, key);
        Path info = workDir.resolve("enc.keyinfo");
        Files.writeString(info, "key.bin\n" + keyFile.toAbsolutePath() + "\n", StandardCharsets.UTF_8);
        return info;
    }
}
