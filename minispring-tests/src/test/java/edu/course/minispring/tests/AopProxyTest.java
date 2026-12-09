package edu.course.minispring.tests;

import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.annotation.Monitored;
import edu.course.minispring.core.aop.AopProxyFactory;
import edu.course.minispring.core.aop.LoggingInterceptor;
import edu.course.minispring.core.aop.TimingInterceptor;
import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.definition.BeanDefinition;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.BeanTypeMismatchException;
import edu.course.minispring.core.spi.MethodInterceptor;
import edu.course.minispring.core.spi.ProxyFactory;
import edu.course.minispring.core.support.BootstrapComponents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C 负责：T09—T11 代理行为、拦截器链顺序、异常传播与接口注入。
 * 对照《MiniSpring 综合大作业任务书》4.4 与第七章测试表。
 */
class AopProxyTest {

    /** 目标方法、拦截器共同写入的轨迹，用于断言完整调用顺序。 */
    private static final List<String> TRACE = new ArrayList<>();

    @BeforeEach
    void clearTrace() {
        TRACE.clear();
    }

    // ========== T09：监控接口方法，目标只执行一次 ==========

    @Test
    void t09_defaultChainTraceIsLogTimerTargetTimerLog() {
        LoggingInterceptor logging = new LoggingInterceptor(msg -> {
            if (msg.startsWith("ENTER")) {
                TRACE.add("log-enter");
            } else if (msg.startsWith("EXIT")) {
                TRACE.add("log-exit");
            }
        });
        TimingInterceptor timing = new TimingInterceptor(msg -> {
            if (msg.startsWith("START")) {
                TRACE.add("timer-start");
            } else if (msg.startsWith("END")) {
                TRACE.add("timer-end");
            }
        });

        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new AopProxyFactory(List.of(logging, timing)))) {
            ctx.register("svc", MonitoredServiceImpl.class, ScopeType.SINGLETON);
            ctx.start();
            MonitoredService svc = ctx.getBean(MonitoredService.class);

            assertEquals("proxied", svc.doWork());
        }

        // 任务书 4.4 固定轨迹：log-enter → timer-start → target → timer-end → log-exit
        assertEquals(List.of("log-enter", "timer-start", "target", "timer-end", "log-exit"), TRACE);
    }

    @Test
    void t09_monitoredMethodIsProxiedButUnmonitoredIsDirect() {
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new AopProxyFactory())) {
            ctx.register("svc", MonitoredServiceImpl.class, ScopeType.SINGLETON);
            ctx.start();

            MonitoredService svc = ctx.getBean(MonitoredService.class);
            assertTrue(Proxy.isProxyClass(svc.getClass()), "标注了 @Monitored 应产生 JDK 代理");

            TRACE.clear();
            assertEquals("proxied", svc.doWork());
            assertEquals(List.of("target"), TRACE, "被增强方法实际执行一次");

            // 未标注 @Monitored 的方法直接调用目标，不进入代理拦截
            TRACE.clear();
            assertEquals("direct", svc.helper());
            assertEquals(List.of(), TRACE);
        }
    }

    @Test
    void t09_noMonitoredAnnotationReturnsOriginalTarget() {
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new AopProxyFactory())) {
            ctx.register("plain", PlainServiceImpl.class, ScopeType.SINGLETON);
            ctx.start();

            PlainService svc = ctx.getBean(PlainService.class);
            assertTrue(!Proxy.isProxyClass(svc.getClass()), "未标注 @Monitored 不应产生代理");
        }
    }

    @Test
    void monitoredButNoInterfaceThrowsClearError() {
        ProxyFactory factory = new AopProxyFactory();
        BeanCreationException ex = assertThrows(BeanCreationException.class, () ->
                factory.decorate(new NoInterfaceBean(),
                        new BeanDefinition("noInterface", NoInterfaceBean.class, ScopeType.SINGLETON),
                        NoInterfaceBean.class));
        assertTrue(ex.getMessage().contains("@Monitored") && ex.getMessage().contains("业务接口"),
                "错误消息应包含清晰提示: " + ex.getMessage());
    }

    // ========== T10：目标抛运行时异常，原异常传播且两层 finally 执行 ==========

    @Test
    void t10_targetExceptionPropagatesAndBothLayersFinallyRun() {
        LoggingInterceptor logging = new LoggingInterceptor(msg -> {
            if (msg.startsWith("ENTER")) {
                TRACE.add("log-enter");
            } else if (msg.startsWith("EXIT")) {
                TRACE.add("log-exit");
            }
        });
        TimingInterceptor timing = new TimingInterceptor(msg -> {
            if (msg.startsWith("START")) {
                TRACE.add("timer-start");
            } else if (msg.startsWith("END")) {
                TRACE.add("timer-end");
            }
        });

        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new AopProxyFactory(List.of(logging, timing)))) {
            ctx.register("failing", FailingServiceImpl.class, ScopeType.SINGLETON);
            ctx.start();
            FailingService svc = ctx.getBean(FailingService.class);

            RuntimeException ex = assertThrows(RuntimeException.class, svc::fail);
            assertEquals("boom", ex.getMessage(), "业务异常应原样传播");
        }

        // 计时与日志的退出逻辑仍执行，顺序为 timer-end → log-exit
        assertEquals(List.of("log-enter", "timer-start", "target", "timer-end", "log-exit"), TRACE);
    }

    // ========== T11：被增强 Bean 经接口注入仍为代理；按实现类获取明确失败 ==========

    @Test
    void t11_monitoredBeanInjectedByInterfaceIsProxyAndImplClassGetFails() {
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new AopProxyFactory())) {
            ctx.register("svc", MonitoredServiceImpl.class, ScopeType.SINGLETON);
            ctx.register("consumer", ConsumerOfMonitored.class, ScopeType.SINGLETON);
            ctx.start();

            ConsumerOfMonitored consumer = ctx.getBean(ConsumerOfMonitored.class);
            MonitoredService injected = consumer.dependency();
            assertTrue(Proxy.isProxyClass(injected.getClass()), "接口注入的依赖应为代理");
            assertSame(ctx.getBean(MonitoredService.class), injected, "singleton 注入与直接获取是同一代理");

            // 按具体实现类获取已被代理的 Bean → 明确类型错误
            BeanTypeMismatchException ex = assertThrows(BeanTypeMismatchException.class,
                    () -> ctx.getBean(MonitoredServiceImpl.class));
            assertTrue(ex.getMessage().contains("业务接口"), "应提示按业务接口获取: " + ex.getMessage());
        }
    }

    @Test
    void t11_targetMethodInvokedExactlyOnceThroughChain() {
        int[] counter = {0};
        MethodInterceptor counting = invocation -> {
            counter[0]++;
            return invocation.proceed();
        };

        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new AopProxyFactory(List.of(counting)))) {
            ctx.register("svc", MonitoredServiceImpl.class, ScopeType.SINGLETON);
            ctx.start();
            TRACE.clear();
            ctx.getBean(MonitoredService.class).doWork();
        }

        assertEquals(1, counter[0], "拦截器只被调用一次");
        assertEquals(List.of("target"), TRACE, "业务目标只执行一次");
    }

    // ========== 作用域语义 ==========

    @Test
    void singletonProxyIsSameInstanceAcrossGets() {
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new AopProxyFactory())) {
            ctx.register("svc", MonitoredServiceImpl.class, ScopeType.SINGLETON);
            ctx.start();

            MonitoredService a = ctx.getBean(MonitoredService.class);
            MonitoredService b = ctx.getBean(MonitoredService.class);
            assertSame(a, b, "singleton 经代理后两次获取应为同一引用");
        }
    }

    @Test
    void prototypeProxyIsNewInstanceEachGet() {
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new AopProxyFactory())) {
            ctx.register("svc", MonitoredServiceImpl.class, ScopeType.PROTOTYPE);
            ctx.start();

            MonitoredService a = ctx.getBean(MonitoredService.class);
            MonitoredService b = ctx.getBean(MonitoredService.class);
            assertNotSame(a, b, "prototype 每次获取都应是新对象");
        }
    }

    // ========== 测试用接口与实现（显式 public 构造器，满足单构造器约束） ==========

    public interface MonitoredService {
        @Monitored
        String doWork();

        String helper();
    }

    public static class MonitoredServiceImpl implements MonitoredService {
        public MonitoredServiceImpl() {
        }

        @Override
        @Monitored
        public String doWork() {
            TRACE.add("target");
            return "proxied";
        }

        @Override
        public String helper() {
            return "direct";
        }
    }

    public static class ConsumerOfMonitored {
        private final MonitoredService dependency;

        public ConsumerOfMonitored(MonitoredService dependency) {
            this.dependency = dependency;
        }

        public MonitoredService dependency() {
            return dependency;
        }
    }

    public interface PlainService {
        String greet();
    }

    public static class PlainServiceImpl implements PlainService {
        public PlainServiceImpl() {
        }

        @Override
        public String greet() {
            return "hi";
        }
    }

    public static class NoInterfaceBean {
        public NoInterfaceBean() {
        }

        @Monitored
        public void doIt() {
        }
    }

    public interface FailingService {
        @Monitored
        void fail();
    }

    public static class FailingServiceImpl implements FailingService {
        public FailingServiceImpl() {
        }

        @Override
        @Monitored
        public void fail() {
            TRACE.add("target");
            throw new RuntimeException("boom");
        }
    }
}