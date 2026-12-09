package com.bm.video.infrastructure.callback;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.bm.video.application.port.CallbackPublisher;
import com.bm.video.application.service.ConfigApplicationService;
import com.bm.video.domain.event.JobCompletedEvent;
import com.bm.video.domain.event.JobFailedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** HTTP 回调分发：成功标记 + 各清晰度 m3u8 下载地址列表，带 HMAC 签名与指数退避重试。 */
public final class RestCallbackPublisher implements CallbackPublisher {

    private static final Logger log = LoggerFactory.getLogger(RestCallbackPublisher.class);

    private final ObjectMapper mapper;
    private final ConfigApplicationService configService;
    private final ExecutorService executor = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "video-callback");
        t.setDaemon(true);
        return t;
    });

    public RestCallbackPublisher(ObjectMapper mapper, ConfigApplicationService configService) {
        this.mapper = mapper;
        this.configService = configService;
    }

    @Override
    public void publish(JobCompletedEvent event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jobId", event.jobId());
        payload.put("assetId", event.assetId());
        payload.put("success", event.success());
        payload.put("message", event.message());
        payload.put("outputs", event.outputs());
        executor.execute(() -> deliver(event.callbackUrl(), event.callbackSecret(), payload));
    }

    @Override
    public void publish(JobFailedEvent event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jobId", event.jobId());
        payload.put("assetId", event.assetId());
        payload.put("success", false);
        payload.put("message", event.message());
        payload.put("outputs", java.util.List.of());
        executor.execute(() -> deliver(event.callbackUrl(), event.callbackSecret(), payload));
    }

    @Override
    public boolean test(String url, String secret) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jobId", "ping");
        payload.put("assetId", "ping");
        payload.put("success", true);
        payload.put("message", "callback test");
        payload.put("outputs", java.util.List.of());
        return deliver(url, secret, payload);
    }

    private boolean deliver(String url, String secret, Map<String, Object> payload) {
        com.bm.video.domain.model.config.CallbackPolicy policy = configService.current().getCallback();
        int timeoutMs = policy.getTimeoutSeconds() * 1000;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        RestClient client = RestClient.builder().requestFactory(factory).build();

        String body;
        try {
            body = mapper.writeValueAsString(payload);
        } catch (Exception e) {
            log.error("callback payload 序列化失败", e);
            return false;
        }

        long backoff = policy.getInitialBackoffMs();
        for (int attempt = 1; attempt <= policy.getMaxAttempts(); attempt++) {
            try {
                String timestamp = String.valueOf(System.currentTimeMillis());
                String signature = hmac(secret == null ? "" : secret, timestamp + "." + body);
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.set(policy.getSignHeader(), "sha256=" + signature);
                headers.set("X-Video-Hls-Timestamp", timestamp);

                client.post().uri(url).headers(h -> h.addAll(headers))
                        .body(body)
                        .retrieve().toBodilessEntity();
                log.info("callback delivered: {} attempt={}", url, attempt);
                return true;
            } catch (Exception e) {
                log.warn("callback failed: {} attempt={}/{} error={}", url, attempt,
                        policy.getMaxAttempts(), e.getMessage());
                if (attempt < policy.getMaxAttempts()) {
                    try { Thread.sleep(backoff); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                    backoff = (long) (backoff * policy.getBackoffMultiplier());
                }
            }
        }
        return false;
    }

    private static String hmac(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC 计算失败", e);
        }
    }
}
