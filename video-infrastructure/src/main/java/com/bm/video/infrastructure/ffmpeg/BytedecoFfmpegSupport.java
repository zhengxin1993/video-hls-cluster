package com.bm.video.infrastructure.ffmpeg;

import com.bm.video.application.port.FfmpegBinaryProvider;
import com.bm.video.domain.model.job.Codec;
import org.bytedeco.javacpp.Loader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 从 ByteDeco 的 ffmpeg-platform jar 中提取自带的 ffmpeg 可执行文件与原生库。
 * 不依赖系统安装的 ffmpeg：可执行文件和 .dylib/.so 放在同一目录，@rpath 可直接解析。
 */
public final class BytedecoFfmpegSupport implements FfmpegBinaryProvider {

    private static final Logger log = LoggerFactory.getLogger(BytedecoFfmpegSupport.class);

    private static final Map<Codec, List<String>> ENCODER_PREFERENCES = Map.of(
            Codec.H264, List.of("libx264", "h264_videotoolbox", "libopenh264", "h264_vulkan"),
            Codec.H265, List.of("libx265", "hevc_videotoolbox", "hevc_vulkan"),
            Codec.AV1, List.of("libsvtav1", "libaom-av1"));

    private final String executable;
    private final String version;
    private final Map<Codec, String> encoders = new HashMap<>();

    public BytedecoFfmpegSupport(String configuredExecutable) {
        this.executable = locate(configuredExecutable);
        this.version = firstLine(run(executable, "-version"));
        Set<String> available = detectEncoders();
        for (Codec codec : Codec.values()) {
            String chosen = ENCODER_PREFERENCES.get(codec).stream()
                    .filter(available::contains).findFirst().orElse(null);
            if (chosen == null) {
                log.warn("no encoder available for {}", codec);
            } else {
                encoders.put(codec, chosen);
            }
        }
        log.info("FFmpeg ready: {} ({}) encoders={}", executable, version, encoders);
    }

    private static String locate(String configured) {
        if (configured != null && !configured.isBlank()) {
            File file = new File(configured);
            if (file.isFile()) {
                if (!file.canExecute()) file.setExecutable(true);
                return file.getAbsolutePath();
            }
            log.warn("configured ffmpeg not found, fallback to bundled binary: {}", configured);
        }
        try {
            // 触发原生库加载：ByteDeco 会把 .dylib/.so 解压到 JavaCPP 缓存目录
            Loader.load(org.bytedeco.ffmpeg.global.avformat.class);
            String platform = Loader.getPlatform();
            Path libDir = findNativeLibDir(Loader.getCacheDir().toPath(), platform);
            Files.createDirectories(libDir);

            String resourceName = platform.startsWith("windows")
                    ? "/org/bytedeco/ffmpeg/" + platform + "/ffmpeg.exe"
                    : "/org/bytedeco/ffmpeg/" + platform + "/ffmpeg";
            File extracted = Loader.extractResource(resourceName, libDir.toFile(),
                    platform.startsWith("windows") ? "ffmpeg-bundled.exe" : "ffmpeg-bundled", null);
            if (!extracted.canExecute()) extracted.setExecutable(true);
            return extracted.getAbsolutePath();
        } catch (Exception e) {
            log.warn("failed to extract bundled ffmpeg, trying PATH: {}", e.getMessage());
            return "ffmpeg";
        }
    }

    /** JavaCPP 缓存布局：{cache}/ffmpeg-<version>-<platform>.jar/org/bytedeco/ffmpeg/{platform}/。 */
    private static Path findNativeLibDir(Path cacheDir, String platform) throws Exception {
        try (Stream<Path> stream = Files.walk(cacheDir, 5)) {
            return stream.filter(Files::isDirectory)
                    .filter(p -> p.endsWith("org/bytedeco/ffmpeg/" + platform))
                    .findFirst()
                    .orElseGet(() -> new File(cacheDir.toFile(), "video-hls-ffmpeg/" + platform).toPath());
        }
    }

    private Set<String> detectEncoders() {
        String output = run(executable, "-hide_banner", "-encoders");
        Set<String> names = new java.util.HashSet<>();
        for (String line : output.split("\\R")) {
            String trimmed = line.trim();
            // 形如 " V....D libx264 H.264 / AVC ..."，第二个 token 即编码器名
            String[] tokens = trimmed.split("\\s+");
            if (tokens.length >= 2 && !tokens[0].startsWith("#")) {
                names.add(tokens[1]);
            }
        }
        return names;
    }

    private static String firstLine(String output) {
        for (String line : output.split("\\R")) {
            if (!line.isBlank()) return line.trim();
        }
        return "unknown";
    }

    private static String run(String command, String... args) {
        try {
            java.util.List<String> argv = new java.util.ArrayList<>();
            argv.add(command);
            argv.addAll(java.util.List.of(args));
            Process process = new ProcessBuilder(argv).redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String output = reader.lines().reduce("", (a, b) -> a + "\n" + b);
                process.waitFor();
                return output;
            }
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    public String executable() {
        return executable;
    }

    @Override
    public String version() {
        return version;
    }

    @Override
    public String encoder(Codec codec) {
        String chosen = encoders.get(codec);
        if (chosen == null) {
            throw new IllegalStateException("当前 ffmpeg 不支持 " + codec + " 编码，可用编码器见启动日志");
        }
        return chosen;
    }
}
