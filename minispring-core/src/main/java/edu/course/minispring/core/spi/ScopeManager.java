package edu.course.minispring.core.spi;

import edu.course.minispring.core.ScopeType;

import java.util.Optional;

/**
 * B 负责实现：singleton/prototype 规则与缓存。
 * 约定：store 对 prototype 必须是 no-op；只有成功初始化并增强后的对象才允许存入。
 */
public interface ScopeManager {
    Optional<ManagedBean> lookup(String name);

    boolean isSingleton(ScopeType scope);

    void store(String name, ManagedBean bean);

    void clear();
}
