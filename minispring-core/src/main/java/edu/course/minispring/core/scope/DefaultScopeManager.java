package edu.course.minispring.core.scope;

import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.spi.ManagedBean;
import edu.course.minispring.core.spi.ScopeManager;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * B 负责的作用域实现。
 * singleton 保存完整的 ManagedBean，确保后续返回的是同一个对外对象；prototype 永不进入缓存。
 * 本课程项目只要求单线程语义，因此不引入并发容器或锁。
 */
public final class DefaultScopeManager implements ScopeManager {
    private final Map<String, ManagedBean> singletons = new LinkedHashMap<>();

    @Override
    public Optional<ManagedBean> lookup(String name) {
        return Optional.ofNullable(singletons.get(Objects.requireNonNull(name, "name")));
    }

    @Override
    public boolean isSingleton(ScopeType scope) {
        return Objects.requireNonNull(scope, "scope") == ScopeType.SINGLETON;
    }

    @Override
    public void store(String name, ManagedBean bean) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(bean, "bean");
        if (!name.equals(bean.name())) {
            throw new IllegalArgumentException("缓存键与 ManagedBean 名称不一致: " + name);
        }
        if (!isSingleton(bean.scope())) {
            return;
        }
        ManagedBean previous = singletons.putIfAbsent(name, bean);
        if (previous != null && previous != bean) {
            throw new IllegalStateException("singleton 已存在，禁止覆盖: " + name);
        }
    }

    @Override
    public void clear() {
        singletons.clear();
    }
}
