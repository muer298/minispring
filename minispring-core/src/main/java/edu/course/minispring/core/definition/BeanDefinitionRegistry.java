package edu.course.minispring.core.definition;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Bean 定义注册表：显式 register 与未来扫描共用同一个注册表。 */
public interface BeanDefinitionRegistry {
    /** 名称唯一，重复注册必须抛异常，不得覆盖。 */
    void register(BeanDefinition definition);

    Optional<BeanDefinition> findByName(String name);

    /** 按注册实现类的可赋值关系匹配，不按照接口名硬编码。 */
    List<BeanDefinition> findByType(Class<?> type);

    Collection<BeanDefinition> allDefinitions();
}
