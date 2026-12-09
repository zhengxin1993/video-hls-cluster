package com.bm.video.application.port;

/** 当前节点在集群中的稳定标识（remoting host:port），由启动参数决定。 */
@FunctionalInterface
public interface NodeIdentity {

    String nodeId();
}
