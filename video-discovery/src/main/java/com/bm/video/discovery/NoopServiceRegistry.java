package com.bm.video.discovery;

/** provider=config 时不向外部注册中心登记，实例列表来自 yml 静态配置。 */
public final class NoopServiceRegistry implements ServiceRegistry {

    @Override
    public void register() { /* no-op */ }

    @Override
    public void deregister() { /* no-op */ }

    @Override
    public String describe() { return "static-config"; }
}
