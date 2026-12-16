package edu.course.minispring.core.support;

import edu.course.minispring.core.aop.AopProxyFactory;
import edu.course.minispring.core.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.core.metrics.MetricsBeanFactory;
import edu.course.minispring.core.scope.DefaultScopeManager;
import edu.course.minispring.core.spi.BeanFactory;
import edu.course.minispring.core.spi.LifecycleManager;
import edu.course.minispring.core.spi.ProxyFactory;
import edu.course.minispring.core.spi.ScopeManager;

import java.util.function.Function;

/**
 * 默认装配点：把 A 的创建/扫描、B 的作用域/生命周期、C 的代理/统计三段真实实现接起来。
 * <p>
 * D8「真实代理集成」后，{@link #proxyFactory()} 返回 C 的 {@link AopProxyFactory}，
 * 不再使用 A 早期引导用的 {@link SimpleProxyFactory}。后者仅作为历史引导代码保留，
 * 供显式需要自定义拦截器的场景使用，默认容器不再装配它。
 * <p>
 * 需要访问统计的装配可传入 {@link #metricsDecorator()}：
 * <pre>
 *   new MiniApplicationContext(scopeManager(), lifecycleManager(), proxyFactory(), metricsDecorator());
 * </pre>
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

    /** C 的真实 AOP 代理工厂（外层日志、内层计时）。 */
    public static ProxyFactory proxyFactory() {
        return new AopProxyFactory();
    }

    /** C 的统计装饰器工厂，交给 Context 的第四参数装配。 */
    public static Function<BeanFactory, BeanFactory> metricsDecorator() {
        return MetricsBeanFactory::new;
    }
}
