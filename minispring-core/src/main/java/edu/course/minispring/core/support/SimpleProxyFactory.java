package edu.course.minispring.core.support;

import edu.course.minispring.core.annotation.Monitored;
import edu.course.minispring.core.definition.BeanDefinition;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.spi.MethodInterceptor;
import edu.course.minispring.core.spi.ProxyFactory;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;

/**
 * 引导用最小实现（成员 A 提供，D4 起由成员 C 的真实 AOP 实现替换）。
 * 只做接口代理与责任链骨架；日志/计时拦截器由 C 提供，测试可用记录型拦截器。
 */
public final class SimpleProxyFactory implements ProxyFactory {
    private final List<MethodInterceptor> interceptors;

    public SimpleProxyFactory() {
        this(List.of());
    }

    public SimpleProxyFactory(List<MethodInterceptor> interceptors) {
        this.interceptors = List.copyOf(interceptors);
    }

    @Override
    public Object decorate(Object target, BeanDefinition definition, Class<?> beanType) {
        boolean hasMonitored = Arrays.stream(target.getClass().getMethods())
                .anyMatch(method -> method.isAnnotationPresent(Monitored.class));
        if (!hasMonitored) {
            return target;
        }
        Class<?>[] interfaces = target.getClass().getInterfaces();
        if (interfaces.length == 0) {
            throw new BeanCreationException(definition.name(),
                    "@Monitored 只能增强实现了接口的类，请为该类提供业务接口");
        }
        return Proxy.newProxyInstance(target.getClass().getClassLoader(), interfaces,
                handler(target, definition));
    }

    private InvocationHandler handler(Object target, BeanDefinition definition) {
        return (proxy, interfaceMethod, args) -> {
            if (interfaceMethod.getDeclaringClass() == Object.class) {
                return invokeDirectly(interfaceMethod, target, args);
            }
            Method implementation = findImplementation(target.getClass(), interfaceMethod);
            if (implementation == null || !implementation.isAnnotationPresent(Monitored.class)) {
                return invokeDirectly(interfaceMethod, target, args);
            }
            return new DefaultMethodInvocation(target, implementation, args, interceptors).proceed();
        };
    }

    private static Method findImplementation(Class<?> targetClass, Method interfaceMethod) {
        try {
            return targetClass.getMethod(interfaceMethod.getName(), interfaceMethod.getParameterTypes());
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static Object invokeDirectly(Method method, Object target, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause() == null ? e : e.getCause();
        }
    }
}
