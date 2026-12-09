package com.bm.video.app.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI videoOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Distributed Video HLS API")
                .description("""
                        Spring Boot 4 + Apache Pekko Cluster Sharding + ByteDeco FFmpeg + S3/RustFS。

                        上传支持分片断点续传；每个 jobId 由唯一分片实体处理，绝不重复切片；
                        同步导入直接返回结果，异步导入通过 callbackUrl 回传成功标记与 m3u8 地址列表。
                        """)
                .version("1.0.0"));
    }
}
