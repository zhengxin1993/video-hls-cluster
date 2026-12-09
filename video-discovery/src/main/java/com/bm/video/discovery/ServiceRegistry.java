package com.bm.video.discovery;

/** 服务注册生命周期：把当前实例登记到注册中心，并在停机时注销。 */
public interface ServiceRegistry {

    void register();

    void deregister();

    /** 供 /api/cluster/info 展示当前生效的注册中心。 */
    String describe();
}
