package com.bm.video.domain.repository;

import com.bm.video.domain.model.config.AppConfig;

/** 运行时配置仓储：整份配置以 JSON 存储，带版本号用于乐观更新。 */
public interface AppConfigRepository {

    AppConfig load();

    /** 只查当前版本号，用于检测其他节点是否改过配置；没有配置时返回 0。 */
    int currentRevision();

    /** @return 新的 revision；版本不匹配时抛 IllegalStateException。 */
    int save(AppConfig config, int expectedRevision);
}
