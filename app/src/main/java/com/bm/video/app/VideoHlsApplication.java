package com.bm.video.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 分布式视频 HLS 切片服务入口。 */
@SpringBootApplication
@EnableScheduling
public class VideoHlsApplication {

    public static void main(String[] args) {
        SpringApplication.run(VideoHlsApplication.class, args);
    }
}
