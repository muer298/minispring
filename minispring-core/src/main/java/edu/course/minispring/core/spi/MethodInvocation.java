package edu.course.minispring.core.spi;

import java.lang.reflect.Method;

/** 每次代理调用创建一个新的调用上下文，保证目标只执行一次。 */
public interface MethodInvocation {
    Object getTarget();

    Method getMethod();

    Object[] getArguments();

    Object proceed() throws Throwable;
}
