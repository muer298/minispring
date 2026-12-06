package edu.course.minispring.core.creation;

import edu.course.minispring.core.annotation.Qualifier;
import edu.course.minispring.core.definition.BeanDefinition;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.exception.BeanTypeMismatchException;
import edu.course.minispring.core.spi.BeanFactory;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Parameter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

/**
 * 只负责「按注册定义反射创建 + 构造器依赖解析」。
 * 它不知道作用域、生命周期、AOP，也不统计对外请求。
 * 依赖递归通过传入的内部 BeanFactory（DefaultBeanFactory 本身）完成，
 * 因此绝不会经过 C 的 MetricsBeanFactory 装饰器。
 */
public final class BeanCreator {

    public Object create(BeanDefinition definition, BeanFactory internalFactory, Deque<String> creationStack) {
        Class<?> beanClass = definition.beanClass();
        Constructor<?>[] publicConstructors = beanClass.getConstructors();
        if (publicConstructors.length != 1) {
            throw new BeanCreationException(definition.name(),
                    "要求恰好一个 public 构造器，实际找到 " + publicConstructors.length + " 个");
        }
        Constructor<?> constructor = publicConstructors[0];
        Parameter[] parameters = constructor.getParameters();
        Object[] arguments = new Object[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            arguments[i] = resolveArgument(definition, parameters[i], internalFactory);
        }
        try {
            return constructor.newInstance(arguments);
        } catch (InvocationTargetException e) {
            throw new BeanCreationException(definition.name(), "构造器执行时抛出异常", unwrap(e));
        } catch (ReflectiveOperationException e) {
            throw new BeanCreationException(definition.name(), "构造器调用失败", e);
        }
    }

    private Object resolveArgument(BeanDefinition owner, Parameter parameter, BeanFactory internalFactory) {
        Class<?> requiredType = parameter.getType();
        if (requiredType.isPrimitive() || requiredType == String.class || requiredType == Optional.class) {
            throw new BeanCreationException(owner.name(),
                    "不支持值类型或可选依赖参数: " + requiredType.getTypeName());
        }

        Qualifier qualifier = parameter.getAnnotation(Qualifier.class);
        if (qualifier != null) {
            String beanName = qualifier.value();
            if (beanName == null || beanName.isBlank()) {
                throw new BeanCreationException(owner.name(), "@Qualifier 名称不能为空");
            }
            Object bean = internalFactory.getBean(beanName);
            if (!requiredType.isInstance(bean)) {
                throw new BeanTypeMismatchException(requiredType, beanName, bean);
            }
            return bean;
        }

        // 无 Qualifier：候选由注册表按可赋值关系决定，0 个或 >1 个由内部工厂明确报错
        return internalFactory.getBean(requiredType);
    }

    private Throwable unwrap(InvocationTargetException e) {
        return e.getCause() == null ? e : e.getCause();
    }

    /** 供 DefaultBeanFactory 构造循环路径使用，保持一个可变创建栈。 */
    public static Deque<String> newCreationStack() {
        return new ArrayDeque<>();
    }
}
