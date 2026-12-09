package com.bm.video.infrastructure.cluster;

import org.apache.pekko.actor.ActorRef;
import org.apache.pekko.actor.typed.Behavior;
import org.apache.pekko.actor.typed.javadsl.Adapter;
import org.apache.pekko.actor.typed.javadsl.Behaviors;
import org.apache.pekko.cluster.pubsub.DistributedPubSubMediator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 订阅配置变更主题，收到版本号后让本节点从共享库刷新。 */
public final class ConfigChangeSubscriber {

    private static final Logger log = LoggerFactory.getLogger(ConfigChangeSubscriber.class);

    private ConfigChangeSubscriber() {}

    public static Behavior<String> create(ActorRef mediator, Runnable onChanged) {
        return Behaviors.setup(ctx -> {
            mediator.tell(new DistributedPubSubMediator.Subscribe(
                    PekkoConfigChangePublisher.TOPIC, Adapter.toClassic(ctx.getSelf())), ActorRef.noSender());
            return Behaviors.receiveMessage(message -> {
                if (message != null && message.startsWith(PekkoConfigChangePublisher.PREFIX)) {
                    try {
                        onChanged.run();
                    } catch (Exception e) {
                        log.warn("处理配置变更广播失败，依赖轮询兜底: {}", e.getMessage());
                    }
                }
                return Behaviors.same();
            });
        });
    }
}
