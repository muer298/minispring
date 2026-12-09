package edu.course.minispring.core.metrics;

import edu.course.minispring.core.context.BeanAccessStats;
import edu.course.minispring.core.context.BeanAccessStatsProvider;
import edu.course.minispring.core.exception.MiniSpringException;
import edu.course.minispring.core.spi.BeanFactory;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * C 负责的 BeanFactory 装饰器：统计外部 {@code getBean} 调用。
 * <p>
 * 关键约定（来自 D1 接口契约）：
 * <ul>
 *   <li>外部 getBean 每次计一次，成功或失败都计入 totalRequests</li>
 *   <li>成功返回 → successfulRequests++；抛异常（无论什么类型）→ failedRequests++</li>
 *   <li>内部递归依赖解析（DefaultBeanFactory 自己调用自己）不走本装饰器，因此不会重复计数</li>
 *   <li>{@link BeanAccessStats#EMPTY} 是默认快照，真实快照由 {@link #snapshot()} 产生</li>
 *   <li>snapshot() 本身不计入统计，读取是 O(1) 的原子读取</li>
 * </ul>
 * <p>
 * 设计模式：装饰器（Wrapper）— 包装内部 BeanFactory 实现相同接口，透明增强。
 */
public final class MetricsBeanFactory implements BeanFactory, BeanAccessStatsProvider {
    private final BeanFactory delegate;
    private final AtomicLong total = new AtomicLong();
    private final AtomicLong successful = new AtomicLong();
    private final AtomicLong failed = new AtomicLong();

    public MetricsBeanFactory(BeanFactory delegate) {
        this.delegate = Objects.requireNonNull(delegate, "内部 BeanFactory 不能为 null");
    }

    @Override
    public Object getBean(String name) {
        total.incrementAndGet();
        try {
            Object result = delegate.getBean(name);
            successful.incrementAndGet();
            return result;
        } catch (RuntimeException e) {
            failed.incrementAndGet();
            throw e;
        }
    }

    @Override
    public <T> T getBean(Class<T> requiredType) {
        total.incrementAndGet();
        try {
            T result = delegate.getBean(requiredType);
            successful.incrementAndGet();
            return result;
        } catch (RuntimeException e) {
            failed.incrementAndGet();
            throw e;
        }
    }

    @Override
    public BeanAccessStats snapshot() {
        // 只读快照，本身不计入统计。任务书只要求单线程正确性，
        // total 在委托调用前自增，successful/failed 在调用返回后自增，
        // 因此同线程内 totalRequests 恒等于 successfulRequests + failedRequests。
        return new BeanAccessStats(total.get(), successful.get(), failed.get());
    }
}
