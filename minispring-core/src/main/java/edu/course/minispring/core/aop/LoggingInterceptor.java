package edu.course.minispring.core.aop;

import edu.course.minispring.core.spi.MethodInterceptor;
import edu.course.minispring.core.spi.MethodInvocation;

import java.lang.reflect.Method;
import java.util.List;

/**
 * 日志拦截器（责任链外层）。
 * <p>
 * 行为：
 * <ul>
 *   <li>正常返回 → 记录 enter/exit + 结果摘要</li>
 *   <li>抛异常 → finally 保证 exit 日志一定打出；异常原样传播</li>
 * </ul>
 * <p>
 * 默认输出到 {@link System#out}；生产环境可通过自定义构造器传入别的 logger。
 * 设计模式：责任链（调用 {@link MethodInvocation#proceed()} 推进到下一个拦截器/目标）。
 */
public class LoggingInterceptor implements MethodInterceptor {

    /** 简单的日志输出抽象；默认实现写 System.out。 */
    @FunctionalInterface
    public interface Logger {
        void log(String message);
    }

    private final Logger logger;

    public LoggingInterceptor() {
        this(msg -> System.out.println("[AOP-LOG] " + msg));
    }

    public LoggingInterceptor(Logger logger) {
        this.logger = logger;
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        Method method = invocation.getMethod();
        String signature = method.getDeclaringClass().getSimpleName() + "." + method.getName();
        logger.log("ENTER  " + signature + " args=" + summarize(invocation.getArguments()));
        try {
            Object result = invocation.proceed();
            logger.log("EXIT   " + signature + " result=" + summarize(result));
            return result;
        } catch (Throwable t) {
            logger.log("EXIT   " + signature + " exception=" + t.getClass().getSimpleName()
                    + ": " + t.getMessage());
            // 异常原样传播，不再包装
            throw t;
        }
    }

    private static String summarize(Object o) {
        if (o == null) {
            return "null";
        }
        if (o instanceof Object[] arr) {
            List<String> parts = new java.util.ArrayList<>(arr.length);
            for (Object item : arr) {
                parts.add(summarize(item));
            }
            return "[" + String.join(", ", parts) + "]";
        }
        String s = o.toString();
        return s.length() > 80 ? s.substring(0, 80) + "..." : s;
    }
}
