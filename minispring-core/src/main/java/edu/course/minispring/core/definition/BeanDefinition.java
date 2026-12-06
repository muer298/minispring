package edu.course.minispring.core.definition;

import edu.course.minispring.core.ScopeType;

import java.util.Objects;

/**
 * 注册阶段保存的元数据。register() 只产生该对象，绝不实例化 beanClass。
 */
public record BeanDefinition(String name, Class<?> beanClass, ScopeType scope) {
    public BeanDefinition {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Bean 名称不能为空");
        }
        Objects.requireNonNull(beanClass, "beanClass 不能为 null");
        Objects.requireNonNull(scope, "scope 不能为 null");
    }
}
