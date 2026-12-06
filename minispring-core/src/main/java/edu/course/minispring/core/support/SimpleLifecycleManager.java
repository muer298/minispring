package edu.course.minispring.core.support;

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

/**
 * 引导用最小实现（成员 A 提供，D4 起由成员 B 的真实生命周期实现替换）。
 * 跟踪成功初始化完成顺序；关闭时逆序执行 @Destroy，单项失败不影响其余清理。
 */
public final class SimpleLifecycleManager implements LifecycleManager {
    private final Map<String, Object> singletonTargets = new LinkedHashMap<>();

    @Override
    public void initialize(Object target, BeanDefinition definition) {
        Method init = findCallback(target.getClass(), Init.class);
        if (init != null) {
            invoke(init, target, definition, "@Init");
        }
        if (definition.scope() == ScopeType.SINGLETON) {
            singletonTargets.put(definition.name(), target);
        }
    }

    @Override
    public void onCreationFailed(Object target, BeanDefinition definition) {
        Object removed = singletonTargets.remove(definition.name());
        if (removed == null) {
            return;
        }
        Method destroy = findCallback(removed.getClass(), Destroy.class);
        if (destroy != null) {
            invoke(destroy, removed, definition, "回滚 @Destroy");
        }
    }

    @Override
    public void destroyAll() {
        List<Map.Entry<String, Object>> ordered = new ArrayList<>(singletonTargets.entrySet());
        singletonTargets.clear();
        List<RuntimeException> errors = new ArrayList<>();
        for (int i = ordered.size() - 1; i >= 0; i--) {
            Map.Entry<String, Object> entry = ordered.get(i);
            Method destroy = findCallback(entry.getValue().getClass(), Destroy.class);
            if (destroy == null) {
                continue;
            }
            try {
                invoke(destroy, entry.getValue(),
                        new BeanDefinition(entry.getKey(), entry.getValue().getClass(), ScopeType.SINGLETON),
                        "@Destroy");
            } catch (RuntimeException e) {
                errors.add(e);
            }
        }
        if (!errors.isEmpty()) {
            RuntimeException first = errors.get(0);
            errors.subList(1, errors.size()).forEach(first::addSuppressed);
            throw first;
        }
    }

    private static Method findCallback(Class<?> type, Class<? extends Annotation> annotation) {
        for (Method method : type.getMethods()) {
            if (!method.isAnnotationPresent(annotation)) {
                continue;
            }
            if (method.getParameterCount() != 0
                    || method.getReturnType() != void.class
                    || Modifier.isStatic(method.getModifiers())) {
                throw new BeanCreationException(type.getSimpleName(),
                        annotation.getSimpleName() + " 回调必须是 public 无参 void 方法: " + method);
            }
            return method;
        }
        return null;
    }

    private static void invoke(Method method, Object target, BeanDefinition definition, String phase) {
        try {
            method.setAccessible(true);
            method.invoke(target);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new BeanCreationException(definition.name(), phase + " 回调执行失败", cause);
        } catch (IllegalAccessException e) {
            throw new BeanCreationException(definition.name(), phase + " 回调不可访问", e);
        }
    }
}
