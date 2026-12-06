package edu.course.minispring.core.support;

import edu.course.minispring.core.spi.LifecycleManager;
import edu.course.minispring.core.spi.ProxyFactory;
import edu.course.minispring.core.spi.ScopeManager;

/**
 * 过渡用装配点：在 B/C 的真实实现尚未合入前，让 A 的容器与场地 demo 可以运行和验证。
 * 集成时不要用本类，改为向 MiniApplicationContext 构造函数传入 B/C 的实现。
 */
public final class BootstrapComponents {
    private BootstrapComponents() {
    }

    public static ScopeManager scopeManager() {
        return new SimpleScopeManager();
    }

    public static LifecycleManager lifecycleManager() {
        return new SimpleLifecycleManager();
    }

    public static ProxyFactory proxyFactory() {
        return new SimpleProxyFactory();
    }
}
