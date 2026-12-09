package edu.course.minispring.tests;

import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.annotation.Monitored;
import edu.course.minispring.core.aop.AopProxyFactory;
import edu.course.minispring.core.context.BeanAccessStats;
import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.exception.NoSuchBeanException;
import edu.course.minispring.core.metrics.MetricsBeanFactory;
import edu.course.minispring.core.support.BootstrapComponents;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C 负责：T12—T13 访问统计装饰器语义。
 * 对照《MiniSpring 综合大作业任务书》4.5 与第七章测试表。
 */
class MetricsTest {

    // ========== T12：2 次成功、1 次失败，统计准确且异常不被吞掉 ==========

    @Test
    void t12_twoSuccessOneFailureAreCountedAccurately() {
        MiniApplicationContext ctx = measuredContext();
        ctx.register("a", SimpleBean.class, ScopeType.SINGLETON);
        ctx.start();

        ctx.getBean("a");               // 成功 1（按名称）
        ctx.getBean(SimpleBean.class);  // 成功 2（按类型，命中缓存也计一次外部请求）
        assertThrows(NoSuchBeanException.class, () -> ctx.getBean("nope")); // 失败 1

        BeanAccessStats stats = ctx.getBeanAccessStats();
        assertEquals(3, stats.totalRequests());
        assertEquals(2, stats.successfulRequests());
        assertEquals(1, stats.failedRequests());
        assertEquals(stats.totalRequests(), stats.successfulRequests() + stats.failedRequests());
    }

    @Test
    void t12_snapshotReadIsNotCounted() {
        MiniApplicationContext ctx = measuredContext();
        ctx.register("a", SimpleBean.class, ScopeType.SINGLETON);
        ctx.start();

        ctx.getBeanAccessStats();
        ctx.getBeanAccessStats();
        assertEquals(0, ctx.getBeanAccessStats().totalRequests());
    }

    // ========== T13：递归依赖不计数；装饰器不改变作用域与代理语义 ==========

    @Test
    void t13_recursiveDependencyCreationIsNotCounted() {
        MiniApplicationContext ctx = measuredContext();
        ctx.register("dep", SimpleBean.class, ScopeType.SINGLETON);
        ctx.register("consumer", ConsumerBean.class, ScopeType.SINGLETON);
        ctx.start();

        // ConsumerBean 构造器依赖 SimpleBean，内部递归创建 dep，但不计入外部请求
        ctx.getBean("consumer");

        BeanAccessStats stats = ctx.getBeanAccessStats();
        assertEquals(1, stats.totalRequests());
        assertEquals(1, stats.successfulRequests());
        assertEquals(0, stats.failedRequests());
    }

    @Test
    void t13_decoratorKeepsSingletonProxyAndPrototypeSemantics() {
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new AopProxyFactory(),
                MetricsBeanFactory::new)) {
            ctx.register("single", MonitoredBean.class, ScopeType.SINGLETON);
            ctx.register("proto", MonitoredBean.class, ScopeType.PROTOTYPE);
            ctx.start();

            Object single1 = ctx.getBean("single");
            Object single2 = ctx.getBean("single");
            assertSame(single1, single2, "装饰器不应破坏 singleton 同一对外引用");
            assertTrue(Proxy.isProxyClass(single1.getClass()), "装饰器不应破坏代理增强");

            Object proto1 = ctx.getBean("proto");
            Object proto2 = ctx.getBean("proto");
            assertNotSame(proto1, proto2, "prototype 仍每次新建");

            assertEquals(4, ctx.getBeanAccessStats().totalRequests());
        }
    }

    @Test
    void t13_decoratorDoesNotSwallowFailures() {
        MiniApplicationContext ctx = measuredContext();
        ctx.start();

        // 失败仍抛原异常，只是额外计数
        assertThrows(NoSuchBeanException.class, () -> ctx.getBean("missing"));
        assertEquals(1, ctx.getBeanAccessStats().failedRequests());
    }

    private MiniApplicationContext measuredContext() {
        return new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                BootstrapComponents.proxyFactory(),
                MetricsBeanFactory::new);
    }

    // ========== 测试用 Bean ==========

    public interface MonitoredApi {
        @Monitored
        String work();
    }

    public static class MonitoredBean implements MonitoredApi {
        public MonitoredBean() {
        }

        @Override
        @Monitored
        public String work() {
            return "done";
        }
    }

    public static class SimpleBean {
        public SimpleBean() {
        }
    }

    public static class ConsumerBean {
        public ConsumerBean(SimpleBean dep) {
        }
    }
}