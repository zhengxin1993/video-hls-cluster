package com.bm.video.application.port;

/** 配置变更后向集群广播 revision，其他节点收到后自行从共享库刷新。 */
@FunctionalInterface
public interface ConfigChangePublisher {

    void publish(int revision);
}
