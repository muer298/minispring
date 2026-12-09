package edu.course.minispring.core.support;

import edu.course.minispring.core.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.core.scope.DefaultScopeManager;
import edu.course.minispring.core.spi.LifecycleManager;
import edu.course.minispring.core.spi.ProxyFactory;
import edu.course.minispring.core.spi.ScopeManager;

/**
 * 默认装配点。作用域与生命周期使用 B 的真实实现；代理暂由 core 引导实现提供，
 * 待 C 的分支集成后替换为其 AOP 实现。
 */
public final class BootstrapComponents {
    private BootstrapComponents() {
    }

    public static ScopeManager scopeManager() {
        return new DefaultScopeManager();
    }

    public static LifecycleManager lifecycleManager() {
        return new DefaultLifecycleManager();
    }

    public static ProxyFactory proxyFactory() {
        return new SimpleProxyFactory();
    }
}
