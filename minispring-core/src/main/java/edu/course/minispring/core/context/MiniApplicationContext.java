package edu.course.minispring.core.context;

import edu.course.minispring.core.DefaultBeanFactory;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.definition.BeanDefinition;
import edu.course.minispring.core.definition.BeanDefinitionRegistry;
import edu.course.minispring.core.definition.DefaultBeanDefinitionRegistry;
import edu.course.minispring.core.scan.ComponentScanner;
import edu.course.minispring.core.spi.BeanFactory;
import edu.course.minispring.core.spi.LifecycleManager;
import edu.course.minispring.core.spi.ProxyFactory;
import edu.course.minispring.core.spi.ScopeManager;
import edu.course.minispring.core.support.BootstrapComponents;

import java.util.function.Function;

/**
 * 外观（Facade）：应用只接触本类完成 register / start / getBean / close。
 * 内部组件由 A 协调，B 和 C 通过 SPI 实现自己的子系统：
 *
 * <pre>
 *   new MiniApplicationContext(
 *       bScopeManager, bLifecycleManager, cProxyFactory,
 *       factory -&gt; new MetricsBeanFactory(factory));   // C 的装饰器
 * </pre>
 *
 * 无参构造使用 core 内置的引导实现，仅用于 B/C 尚未集成时的本地验证。
 */
public final class MiniApplicationContext implements AutoCloseable {
    private enum State { NEW, RUNNING, CLOSED }

    private final BeanDefinitionRegistry registry = new DefaultBeanDefinitionRegistry();
    private final ScopeManager scopeManager;
    private final LifecycleManager lifecycleManager;
    private final BeanFactory externalBeanFactory;
    private final BeanAccessStatsProvider statsProvider;
    private final ComponentScanner scanner;
    private State state = State.NEW;

    public MiniApplicationContext() {
        this(BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                BootstrapComponents.proxyFactory());
    }

    public MiniApplicationContext(ScopeManager scopeManager,
                                  LifecycleManager lifecycleManager,
                                  ProxyFactory proxyFactory) {
        this(scopeManager, lifecycleManager, proxyFactory, null);
    }

    /**
     * @param factoryDecorator C 的 BeanFactory 装饰器；传入 null 表示不统计。
     */
    public MiniApplicationContext(ScopeManager scopeManager,
                                  LifecycleManager lifecycleManager,
                                  ProxyFactory proxyFactory,
                                  Function<BeanFactory, BeanFactory> factoryDecorator) {
        this.scopeManager = scopeManager;
        this.lifecycleManager = lifecycleManager;
        DefaultBeanFactory internal = new DefaultBeanFactory(registry, scopeManager, lifecycleManager, proxyFactory);
        BeanFactory decorated = factoryDecorator == null ? internal : factoryDecorator.apply(internal);
        this.externalBeanFactory = decorated;
        this.statsProvider = decorated instanceof BeanAccessStatsProvider provider
                ? provider : () -> BeanAccessStats.EMPTY;
        this.scanner = new ComponentScanner(registry);
    }

    /** 只保存 BeanDefinition，不创建对象；仅在 NEW 状态允许。 */
    public void register(String name, Class<?> beanClass, ScopeType scope) {
        requireState(State.NEW, "register");
        registry.register(new BeanDefinition(name, beanClass, scope));
    }

    /** 进阶选做：扫描只产生定义并交给同一个注册表，绝不 new 对象。 */
    public void scan(String basePackage) {
        requireState(State.NEW, "scan");
        for (BeanDefinition definition : scanner.scan(basePackage)) {
            registry.register(definition);
        }
    }

    /** NEW → RUNNING；start() 本身不预创建任何 singleton。 */
    public void start() {
        requireState(State.NEW, "start");
        state = State.RUNNING;
    }

    public Object getBean(String name) {
        requireRunning();
        return externalBeanFactory.getBean(name);
    }

    public <T> T getBean(Class<T> requiredType) {
        requireRunning();
        return externalBeanFactory.getBean(requiredType);
    }

    /** 读取快照本身不计入统计。 */
    public BeanAccessStats getBeanAccessStats() {
        return statsProvider.snapshot();
    }

    /** 重复调用只有第一次真正清理；按 B 的 LifecycleManager 逆序销毁单例。 */
    @Override
    public void close() {
        if (state == State.CLOSED) {
            return;
        }
        state = State.CLOSED;
        try {
            lifecycleManager.destroyAll();
        } finally {
            scopeManager.clear();
        }
    }

    private void requireState(State expected, String operation) {
        if (state != expected) {
            throw new IllegalStateException(
                    operation + " 只能在 " + expected + " 状态执行，当前状态为 " + state);
        }
    }

    private void requireRunning() {
        if (state != State.RUNNING) {
            throw new IllegalStateException(
                    "容器未处于 RUNNING 状态（当前 " + state + "），不能获取 Bean");
        }
    }
}
