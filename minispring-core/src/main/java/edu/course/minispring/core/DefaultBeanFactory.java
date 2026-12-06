package edu.course.minispring.core;

import edu.course.minispring.core.creation.BeanCreator;
import edu.course.minispring.core.definition.BeanDefinition;
import edu.course.minispring.core.definition.BeanDefinitionRegistry;
import edu.course.minispring.core.exception.AmbiguousBeanException;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.BeanTypeMismatchException;
import edu.course.minispring.core.exception.CircularDependencyException;
import edu.course.minispring.core.exception.MiniSpringException;
import edu.course.minispring.core.exception.NoSuchBeanException;
import edu.course.minispring.core.spi.BeanFactory;
import edu.course.minispring.core.spi.LifecycleManager;
import edu.course.minispring.core.spi.ManagedBean;
import edu.course.minispring.core.spi.ProxyFactory;
import edu.course.minispring.core.spi.ScopeManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A 负责的核心协调器：读取定义 → 查缓存 → 反射创建/递归 DI → 初始化 → 增强 → 交付。
 * 它只实现 BeanFactory 一次；C 的装饰器在它外层统计，内部递归直接调用本对象，不重复计数。
 */
public final class DefaultBeanFactory implements BeanFactory {
    private final BeanDefinitionRegistry registry;
    private final BeanCreator beanCreator = new BeanCreator();
    private final ScopeManager scopeManager;
    private final LifecycleManager lifecycleManager;
    private final ProxyFactory proxyFactory;
    private final Deque<String> creationStack = new ArrayDeque<>();

    public DefaultBeanFactory(BeanDefinitionRegistry registry,
                              ScopeManager scopeManager,
                              LifecycleManager lifecycleManager,
                              ProxyFactory proxyFactory) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.scopeManager = Objects.requireNonNull(scopeManager, "scopeManager");
        this.lifecycleManager = Objects.requireNonNull(lifecycleManager, "lifecycleManager");
        this.proxyFactory = Objects.requireNonNull(proxyFactory, "proxyFactory");
    }

    @Override
    public Object getBean(String name) {
        BeanDefinition definition = registry.findByName(name)
                .orElseThrow(() -> new NoSuchBeanException("未注册的 Bean 名称: " + name));
        return obtain(definition);
    }

    @Override
    public <T> T getBean(Class<T> requiredType) {
        Objects.requireNonNull(requiredType, "requiredType");
        List<BeanDefinition> candidates = registry.findByType(requiredType);
        if (candidates.isEmpty()) {
            throw new NoSuchBeanException("未找到类型匹配的 Bean: " + requiredType.getTypeName());
        }
        if (candidates.size() > 1) {
            throw new AmbiguousBeanException(requiredType,
                    candidates.stream().map(BeanDefinition::name).toList());
        }
        BeanDefinition definition = candidates.get(0);
        Object bean = obtain(definition);
        if (!requiredType.isInstance(bean)) {
            throw new BeanTypeMismatchException(requiredType, definition.name(), bean);
        }
        return requiredType.cast(bean);
    }

    private Object obtain(BeanDefinition definition) {
        Optional<ManagedBean> cached = scopeManager.lookup(definition.name());
        if (cached.isPresent()) {
            return cached.get().external();
        }

        if (creationStack.contains(definition.name())) {
            // push() 加在队头，需按入栈顺序（尾 → 头）还原完整路径
            List<String> path = new ArrayList<>();
            creationStack.descendingIterator().forEachRemaining(path::add);
            path.add(definition.name());
            throw new CircularDependencyException(path);
        }

        creationStack.push(definition.name());
        Object target = null;
        try {
            target = beanCreator.create(definition, this, creationStack);
            lifecycleManager.initialize(target, definition);
            Object external = proxyFactory.decorate(target, definition, definition.beanClass());
            scopeManager.store(definition.name(), new ManagedBean(
                    definition.name(), target, external, definition.scope()));
            return external;
        } catch (MiniSpringException e) {
            rollback(target, definition);
            throw e;
        } catch (RuntimeException e) {
            rollback(target, definition);
            throw new BeanCreationException(definition.name(), "创建失败", e);
        } finally {
            // 无论成功失败都复位创建标记，下一次请求可以重新尝试
            creationStack.pop();
        }
    }

    private void rollback(Object target, BeanDefinition definition) {
        if (target != null) {
            lifecycleManager.onCreationFailed(target, definition);
        }
    }
}
