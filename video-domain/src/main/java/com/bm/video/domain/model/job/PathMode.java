package com.bm.video.domain.model.job;

/** m3u8 中媒体段 URI 的写法。 */
public enum PathMode {
    /** 只写文件名，播放器按 m3u8 所在目录相对解析（适合同桶同目录部署）。 */
    RELATIVE,
    /** 写完整可访问 URL（baseUrl + 对象键），适合跨桶/CDN/独立域名部署。 */
    ABSOLUTE
}
