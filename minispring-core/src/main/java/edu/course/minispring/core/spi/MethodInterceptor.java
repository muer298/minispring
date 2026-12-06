package edu.course.minispring.core.spi;

/** C 负责实现日志、耗时两个拦截器；proceed() 推进责任链。 */
public interface MethodInterceptor {
    Object invoke(MethodInvocation invocation) throws Throwable;
}
