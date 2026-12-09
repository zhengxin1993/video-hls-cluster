package com.bm.video.infrastructure.cluster;

import com.bm.video.application.port.ConfigChangePublisher;
import org.apache.pekko.actor.ActorRef;
import org.apache.pekko.actor.typed.ActorSystem;
import org.apache.pekko.actor.typed.javadsl.Adapter;
import org.apache.pekko.cluster.pubsub.DistributedPubSub;
import org.apache.pekko.cluster.pubsub.DistributedPubSubMediator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 通过 classic DistributedPubSub 广播配置版本号。
 *
 * <p>只发 "config-changed:revision" 字符串：Pekko 内置 String 序列化，跨版本兼容；
 * 各节点收到后自行读共享库，避免大消息和对象序列化差异。</p>
 */
public final class PekkoConfigChangePublisher implements ConfigChangePublisher {

    private static final Logger log = LoggerFactory.getLogger(PekkoConfigChangePublisher.class);

    public static final String TOPIC = "video-config-changed";
    public static final String PREFIX = "config-changed:";

    private final ActorRef mediator;

    public PekkoConfigChangePublisher(ActorSystem<?> system) {
        this.mediator = DistributedPubSub.get(Adapter.toClassic(system)).mediator();
    }

    @Override
    public void publish(int revision) {
        try {
            // tell 是非阻塞的；广播失败不能让已经落库的配置回滚
            mediator.tell(new DistributedPubSubMediator.Publish(TOPIC, PREFIX + revision),
                    ActorRef.noSender());
        } catch (Exception e) {
            log.warn("配置变更广播失败 revision={}，依赖轮询兜底: {}", revision, e.getMessage());
        }
    }
}
