package edu.course.minispring.core.support;

import edu.course.minispring.core.spi.MethodInterceptor;
import edu.course.minispring.core.spi.MethodInvocation;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/** 责任链通用执行器：每次调用一个新实例，proceed() 逐项推进，目标只执行一次。 */
public final class DefaultMethodInvocation implements MethodInvocation {
    private static final Object[] EMPTY_ARGS = new Object[0];

    private final Object target;
    private final Method method;
    private final Object[] arguments;
    private final List<MethodInterceptor> interceptors;
    private int index;

    public DefaultMethodInvocation(Object target, Method method, Object[] arguments,
                                   List<MethodInterceptor> interceptors) {
        this.target = target;
        this.method = method;
        this.arguments = arguments == null ? EMPTY_ARGS : arguments;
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
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException e) {
            throw e.getCause() == null ? e : e.getCause();
        }
    }
}
