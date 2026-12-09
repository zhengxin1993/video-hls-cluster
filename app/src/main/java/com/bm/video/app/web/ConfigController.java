package com.bm.video.app.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.bm.video.app.web.dto.CallbackTestRequest;
import com.bm.video.application.port.CallbackPublisher;
import com.bm.video.application.port.ObjectStorage;
import com.bm.video.application.service.ConfigApplicationService;
import com.bm.video.domain.model.config.*;
import com.bm.video.domain.service.FfmpegThreadAllocation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 配置界面后端：热更新运行时配置，不重启。 */
@RestController
@RequestMapping("/api/config")
@Tag(name = "Config", description = "运行时配置：存储 / 上传 / HLS / 转码 / 回调")
public class ConfigController {

    private final ConfigApplicationService config;
    private final ObjectMapper mapper;
    private final ObjectStorage storage;
    private final CallbackPublisher callbacks;

    public ConfigController(ConfigApplicationService config, ObjectMapper mapper,
                            ObjectStorage storage, CallbackPublisher callbacks) {
        this.config = config;
        this.mapper = mapper;
        this.storage = storage;
        this.callbacks = callbacks;
    }

    @GetMapping
    @Operation(summary = "读取全部运行时配置")
    public AppConfig get() {
        return config.current();
    }

    @GetMapping("/thread-allocation")
    @Operation(summary = "按当前 CPU 与并发配置计算 ffmpeg 线程预算")
    public FfmpegThreadAllocation threadAllocation() {
        return FfmpegThreadAllocation.from(config.current(), Runtime.getRuntime().availableProcessors());
    }

    @PutMapping("/storage")
    @Operation(summary = "更新对象存储配置（RustFS/S3）")
    public AppConfig storage(@RequestBody Map<String, Object> body) {
        AppConfig current = copy();
        current.setStorage(convert(body, StorageSettings.class));
        return config.save(current);
    }

    @PutMapping("/upload")
    @Operation(summary = "更新断点续传策略")
    public AppConfig upload(@RequestBody Map<String, Object> body) {
        AppConfig current = copy();
        current.setUpload(convert(body, UploadPolicy.class));
        return config.save(current);
    }

    @PutMapping("/transcode")
    @Operation(summary = "更新转码执行参数")
    public AppConfig transcode(@RequestBody Map<String, Object> body) {
        AppConfig current = copy();
        current.setTranscode(convert(body, TranscodeSettings.class));
        return config.save(current);
    }

    @PutMapping("/sharding")
    @Operation(summary = "更新 Pekko 分片策略", description = "weighted_average / least_shards / round_robin，下一次分配与再平衡即生效")
    public AppConfig sharding(@RequestBody Map<String, Object> body) {
        AppConfig current = copy();
        current.setSharding(convert(body, ShardingSettings.class));
        return config.save(current);
    }

    @PutMapping("/cluster")
    @Operation(summary = "更新集群运行时参数", description = "workerParallelism 保存后立即调整 worker 线程池，无需重启")
    public AppConfig cluster(@RequestBody Map<String, Object> body) {
        AppConfig current = copy();
        current.setCluster(convert(body, ClusterSettings.class));
        return config.save(current);
    }

    @PutMapping("/callback")
    @Operation(summary = "更新回调策略")
    public AppConfig callback(@RequestBody Map<String, Object> body) {
        AppConfig current = copy();
        current.setCallback(convert(body, CallbackPolicy.class));
        return config.save(current);
    }

    @PutMapping("/hls")
    @Operation(summary = "更新默认 m3u8 模板", description = "relative / absolute 路径模式在此配置")
    public AppConfig hls(@RequestBody Map<String, Object> body) {
        AppConfig current = copy();
        current.setHlsProfile(convert(body, HlsProfile.class));
        return config.save(current);
    }

    @PostMapping("/storage/test")
    @Operation(summary = "测试对象存储连通性", description = "必要时自动创建 bucket")
    public Map<String, Object> testStorage() {
        try {
            storage.testConnection();
            return Map.of("ok", true, "message", "连接成功");
        } catch (Exception e) {
            return Map.of("ok", false, "message", e.getMessage() == null ? "连接失败" : e.getMessage());
        }
    }

    @PostMapping("/callback/test")
    @Operation(summary = "测试回调地址", description = "发送一个 jobId=ping 的示例回调")
    public Map<String, Object> testCallback(@RequestBody CallbackTestRequest request) {
        boolean ok = callbacks.test(request.url(), request.secret());
        return Map.of("ok", ok, "message", ok ? "回调成功" : "回调失败，请检查地址与网络");
    }

    private AppConfig copy() {
        AppConfig source = config.current();
        AppConfig copy = mapper.convertValue(source, AppConfig.class);
        copy.setRevision(source.getRevision());
        return copy;
    }

    private <T> T convert(Map<String, Object> body, Class<T> type) {
        return mapper.convertValue(body, type);
    }
}
