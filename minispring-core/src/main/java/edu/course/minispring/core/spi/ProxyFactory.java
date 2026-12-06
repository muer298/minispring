package edu.course.minispring.core.spi;

import edu.course.minispring.core.definition.BeanDefinition;

/**
 * C 负责实现：接收已经完成初始化的目标，返回原对象或 JDK 接口代理。
 * A 在 DefaultBeanFactory 中调用；B 保存返回的最终对外引用。
 */
public interface ProxyFactory {
    Object decorate(Object target, BeanDefinition definition, Class<?> beanType);
}
