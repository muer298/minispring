package edu.course.minispring.core.support;

import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.spi.ManagedBean;
import edu.course.minispring.core.spi.ScopeManager;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 引导用最小实现（成员 A 提供，D4 起由成员 B 的真实作用域实现替换）。
 * 语义与契约一致：prototype 不缓存，只有成功创建的对象才会 store。
 */
public final class SimpleScopeManager implements ScopeManager {
    private final Map<String, ManagedBean> singletons = new LinkedHashMap<>();

    @Override
    public Optional<ManagedBean> lookup(String name) {
        return Optional.ofNullable(singletons.get(name));
    }

    @Override
    public boolean isSingleton(ScopeType scope) {
        return scope == ScopeType.SINGLETON;
    }

    @Override
    public void store(String name, ManagedBean bean) {
        if (isSingleton(bean.scope())) {
            singletons.put(name, bean);
        }
    }

    @Override
    public void clear() {
        singletons.clear();
    }
}
