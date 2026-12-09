package com.bm.video.domain.model.config;

/** 异步任务完成回调策略。 */
public final class CallbackPolicy {

    private int timeoutSeconds = 10;
    private int maxAttempts = 3;
    private long initialBackoffMs = 1000;
    private double backoffMultiplier = 2.0;
    private String signHeader = "X-Video-Hls-Signature";
    private String defaultSecret = "change-me";
    private boolean requireHttps = false;

    public int getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    public int getMaxAttempts() { return maxAttempts; }
    public void setMaxAttempts(int maxAttempts) { this.maxAttempts = maxAttempts; }
    public long getInitialBackoffMs() { return initialBackoffMs; }
    public void setInitialBackoffMs(long initialBackoffMs) { this.initialBackoffMs = initialBackoffMs; }
    public double getBackoffMultiplier() { return backoffMultiplier; }
    public void setBackoffMultiplier(double backoffMultiplier) { this.backoffMultiplier = backoffMultiplier; }
    public String getSignHeader() { return signHeader; }
    public void setSignHeader(String signHeader) { this.signHeader = signHeader; }
    public String getDefaultSecret() { return defaultSecret; }
    public void setDefaultSecret(String defaultSecret) { this.defaultSecret = defaultSecret; }
    public boolean isRequireHttps() { return requireHttps; }
    public void setRequireHttps(boolean requireHttps) { this.requireHttps = requireHttps; }

    public void validate() {
        if (timeoutSeconds < 1 || timeoutSeconds > 120) throw new IllegalArgumentException("timeoutSeconds 需在 1 ~ 120 之间");
        if (maxAttempts < 1 || maxAttempts > 10) throw new IllegalArgumentException("maxAttempts 需在 1 ~ 10 之间");
        if (backoffMultiplier < 1.0) throw new IllegalArgumentException("backoffMultiplier 需 >= 1");
        if (requireHttps) {
            // 仅策略标记，具体 URL 校验在应用层执行
        }
    }
}
