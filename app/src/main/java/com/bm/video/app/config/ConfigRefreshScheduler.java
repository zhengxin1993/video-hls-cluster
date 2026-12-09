package com.bm.video.app.config;

import com.bm.video.application.service.ConfigApplicationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 广播兜底：节点未订阅成功、消息丢失或启动晚于广播时，最多 5 秒从共享库追上。
 * 与广播共用 revision 幂等判断，重复刷新不会产生副作用。
 */
@Component
public class ConfigRefreshScheduler {

    private static final Logger log = LoggerFactory.getLogger(ConfigRefreshScheduler.class);

    private final ConfigApplicationService config;

    public ConfigRefreshScheduler(ConfigApplicationService config) {
        this.config = config;
    }

    @Scheduled(fixedDelayString = "5000", initialDelayString = "5000")
    public void poll() {
        try {
            config.refreshIfChanged();
        } catch (Exception e) {
            log.warn("配置轮询刷新失败，保留当前配置下次重试: {}", e.getMessage());
        }
    }
}
