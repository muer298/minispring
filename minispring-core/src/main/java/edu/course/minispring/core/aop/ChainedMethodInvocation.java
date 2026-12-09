package edu.course.minispring.core.aop;

import edu.course.minispring.core.spi.MethodInterceptor;
import edu.course.minispring.core.spi.MethodInvocation;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * C 负责的责任链推进实现：每次代理调用创建一个新实例，{@link #proceed()} 逐个推进拦截器，
 * 全部拦截器执行完后才反射调用目标 —— 保证业务目标只执行一次。
 * <p>
 * 与 A 的 {@code core.support.DefaultMethodInvocation} 语义一致，但归属于 C 的 aop 子系统，
 * 不依赖 {@code core.support}（该包是 A 的过渡实现，集成后会被移除）。
 */
public final class ChainedMethodInvocation implements MethodInvocation {

    private final Object target;
    private final Method method;
    private final Object[] arguments;
    private final List<MethodInterceptor> interceptors;
    private int index;

    public ChainedMethodInvocation(Object target, Method method, Object[] arguments,
                                   List<MethodInterceptor> interceptors) {
        this.target = target;
        this.method = method;
        this.arguments = arguments == null ? new Object[0] : arguments;
        this.interceptors = List.copyOf(interceptors);
    }

    @Override
    public Object getTarget() {
        return target;
    }

    @Override
    public Method getMethod() {
        return method;
    }

    @Override
    public Object[] getArguments() {
        return arguments.clone();
    }

    @Override
    public Object proceed() throws Throwable {
        if (index < interceptors.size()) {
            return interceptors.get(index++).invoke(this);
        }
        return invokeTarget();
    }

    private Object invokeTarget() throws Throwable {
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException e) {
            // 解包反射包装，让业务异常原样穿出
            throw e.getCause() == null ? e : e.getCause();
        }
    }
}