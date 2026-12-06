package edu.course.minispring.core.spi;

/**
 * 统一的对象获取接口。DefaultBeanFactory 实现真实逻辑，
 * MetricsBeanFactory（C 负责）以组合方式包装它实现同一接口。
 */
public interface BeanFactory {
    Object getBean(String name);

    <T> T getBean(Class<T> requiredType);
}
