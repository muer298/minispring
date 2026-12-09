package edu.course.minispring.core.lifecycle;

import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.annotation.Destroy;
import edu.course.minispring.core.annotation.Init;
import edu.course.minispring.core.definition.BeanDefinition;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.spi.LifecycleManager;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * B 负责的生命周期实现：执行初始化回调，跟踪成功初始化的单例目标，并在关闭时逆序销毁。
 */
public final class DefaultLifecycleManager implements LifecycleManager {
    private final Map<String, LifecycleEntry> initializedSingletons = new LinkedHashMap<>();

    @Override
    public void initialize(Object target, BeanDefinition definition) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(definition, "definition");

        Method init = findSingleCallback(target.getClass(), Init.class, definition);
        Method destroy = findSingleCallback(target.getClass(), Destroy.class, definition);
        if (init != null) {
            invoke(init, target, definition, "@Init");
        }

        // 只有初始化完整成功的 singleton 才进入清理序列。
        if (definition.scope() == ScopeType.SINGLETON) {
            initializedSingletons.put(definition.name(),
                    new LifecycleEntry(definition, target, destroy));
        }
    }

    @Override
    public void onCreationFailed(Object target, BeanDefinition definition) {
        if (target == null || definition == null) {
            return;
        }
        LifecycleEntry entry = initializedSingletons.get(definition.name());
        if (entry == null || entry.target() != target) {
            return;
        }
        initializedSingletons.remove(definition.name());
        if (entry.destroyMethod() != null) {
            invoke(entry.destroyMethod(), target, definition, "创建回滚 @Destroy");
        }
    }

    @Override
    public void destroyAll() {
        List<LifecycleEntry> entries = new ArrayList<>(initializedSingletons.values());
        // 先清空保证重复 close/destroyAll 不会再次清理，即使某个回调失败也一样。
        initializedSingletons.clear();

        List<RuntimeException> errors = new ArrayList<>();
        for (int index = entries.size() - 1; index >= 0; index--) {
            LifecycleEntry entry = entries.get(index);
            if (entry.destroyMethod() == null) {
                continue;
            }
            try {
                invoke(entry.destroyMethod(), entry.target(), entry.definition(), "@Destroy");
            } catch (RuntimeException error) {
                errors.add(error);
            }
        }
        if (!errors.isEmpty()) {
            RuntimeException first = errors.get(0);
            errors.subList(1, errors.size()).forEach(first::addSuppressed);
            throw first;
        }
    }

    private static Method findSingleCallback(Class<?> type,
                                             Class<? extends Annotation> annotation,
                                             BeanDefinition definition) {
        rejectNonPublicCallbacks(type, annotation, definition);
        List<Method> callbacks = new ArrayList<>();
        for (Method method : type.getMethods()) {
            if (method.isAnnotationPresent(annotation)) {
                validateCallback(method, annotation, definition);
                callbacks.add(method);
            }
        }
        if (callbacks.size() > 1) {
            throw new BeanCreationException(definition.name(),
                    "只能声明一个 @" + annotation.getSimpleName() + " 回调");
        }
        return callbacks.isEmpty() ? null : callbacks.get(0);
    }

    private static void rejectNonPublicCallbacks(Class<?> type,
                                                  Class<? extends Annotation> annotation,
                                                  BeanDefinition definition) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.isAnnotationPresent(annotation) && !Modifier.isPublic(method.getModifiers())) {
                    throw new BeanCreationException(definition.name(),
                            "@" + annotation.getSimpleName() + " 回调必须是 public: " + method);
                }
            }
        }
    }

    private static void validateCallback(Method method,
                                         Class<? extends Annotation> annotation,
                                         BeanDefinition definition) {
        if (Modifier.isStatic(method.getModifiers())
                || method.getParameterCount() != 0
                || method.getReturnType() != void.class) {
            throw new BeanCreationException(definition.name(),
                    "@" + annotation.getSimpleName()
                            + " 回调必须是 public、非 static、无参、void 方法: " + method);
        }
    }

    private static void invoke(Method method,
                               Object target,
                               BeanDefinition definition,
                               String phase) {
        try {
            method.invoke(target);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            throw new BeanCreationException(definition.name(), phase + " 回调执行失败", cause);
        } catch (IllegalAccessException error) {
            throw new BeanCreationException(definition.name(), phase + " 回调不可访问", error);
        }
    }

    private record LifecycleEntry(BeanDefinition definition, Object target, Method destroyMethod) {
    }
}
