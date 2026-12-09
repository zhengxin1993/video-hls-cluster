package com.bm.video.application.port;

import com.bm.video.domain.event.JobCompletedEvent;
import com.bm.video.domain.event.JobFailedEvent;

/** 异步任务回调端口。 */
public interface CallbackPublisher {

    void publish(JobCompletedEvent event);

    void publish(JobFailedEvent event);

    /** 配置界面的「测试回调」按钮。 */
    boolean test(String url, String secret);
}
