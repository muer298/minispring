package edu.course.minispring.core.spi;

import edu.course.minispring.core.ScopeType;

/**
 * B 负责定义的目标/对外引用表示：
 * target 用于执行 @Destroy，external 可能是 JDK 代理，用于对外交付和注入。
 */
public record ManagedBean(String name, Object target, Object external, ScopeType scope) {
}
