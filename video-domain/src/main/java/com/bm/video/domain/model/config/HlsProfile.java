package com.bm.video.domain.model.config;

import com.bm.video.domain.model.job.HlsOptions;
import com.bm.video.domain.model.job.PathMode;

/** 配置界面里的「默认 m3u8 模板」，导入请求可不传 hls 直接套用。 */
public final class HlsProfile {

    private String name = "default";
    private double segmentSeconds = 6.0;
    private int playlistSize = 0;
    private PathMode pathMode = PathMode.RELATIVE;
    private String baseUrl = "";
    private String segmentFormat = "ts";
    private boolean masterPlaylist = true;
    private boolean aes128 = false;
    private String keyUri = "";
    private String encoderPresetH264 = "veryfast";
    private String encoderPresetH265 = "medium";
    private String encoderPresetAv1 = "cpu-used=4";
    private int crf = 23;

    public HlsOptions toHlsOptions() {
        return new HlsOptions(segmentSeconds, playlistSize, pathMode,
                baseUrl == null || baseUrl.isBlank() ? null : baseUrl,
                segmentFormat, masterPlaylist, aes128,
                keyUri == null || keyUri.isBlank() ? null : keyUri);
    }

    public void validate() {
        // 借助值对象复用全部约束
        toHlsOptions();
        if (crf < 0 || crf > 51) throw new IllegalArgumentException("crf 需在 0 ~ 51 之间");
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public double getSegmentSeconds() { return segmentSeconds; }
    public void setSegmentSeconds(double segmentSeconds) { this.segmentSeconds = segmentSeconds; }
    public int getPlaylistSize() { return playlistSize; }
    public void setPlaylistSize(int playlistSize) { this.playlistSize = playlistSize; }
    public PathMode getPathMode() { return pathMode; }
    public void setPathMode(PathMode pathMode) { this.pathMode = pathMode; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getSegmentFormat() { return segmentFormat; }
    public void setSegmentFormat(String segmentFormat) { this.segmentFormat = segmentFormat; }
    public boolean isMasterPlaylist() { return masterPlaylist; }
    public void setMasterPlaylist(boolean masterPlaylist) { this.masterPlaylist = masterPlaylist; }
    public boolean isAes128() { return aes128; }
    public void setAes128(boolean aes128) { this.aes128 = aes128; }
    public String getKeyUri() { return keyUri; }
    public void setKeyUri(String keyUri) { this.keyUri = keyUri; }
    public String getEncoderPresetH264() { return encoderPresetH264; }
    public void setEncoderPresetH264(String encoderPresetH264) { this.encoderPresetH264 = encoderPresetH264; }
    public String getEncoderPresetH265() { return encoderPresetH265; }
    public void setEncoderPresetH265(String encoderPresetH265) { this.encoderPresetH265 = encoderPresetH265; }
    public String getEncoderPresetAv1() { return encoderPresetAv1; }
    public void setEncoderPresetAv1(String encoderPresetAv1) { this.encoderPresetAv1 = encoderPresetAv1; }
    public int getCrf() { return crf; }
    public void setCrf(int crf) { this.crf = crf; }
}
