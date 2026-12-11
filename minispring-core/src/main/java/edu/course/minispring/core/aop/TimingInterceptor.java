package edu.course.minispring.core.aop;

import edu.course.minispring.core.spi.MethodInterceptor;
import edu.course.minispring.core.spi.MethodInvocation;

import java.lang.reflect.Method;

/**
 * 计时拦截器（责任链内层，靠近目标）。
 * <p>
 * 行为（对应任务书 4.4 的固定轨迹）：
 * <ol>
 *   <li>进入时输出 {@code START}（即 timer-start）</li>
 *   <li>{@code proceed()} 推进到目标</li>
 *   <li>无论正常返回还是抛异常，都在 finally 中输出 {@code END}（即 timer-end）并带耗时</li>
 * </ol>
 * 计时本身不参与异常判定，业务异常原样向外传播。
 * <p>
 * 设计模式：责任链（内层）。
 */
public class TimingInterceptor implements MethodInterceptor {

    /** 计时事件输出抽象；默认写 System.out，测试可注入记录器。 */
    @FunctionalInterface
    public interface TimerLogger {
        void log(String message);
    }

    private final TimerLogger logger;

    public TimingInterceptor() {
        this(msg -> System.out.println("[AOP-TIME] " + msg));
    }

    public TimingInterceptor(TimerLogger logger) {
        this.logger = logger;
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        Method method = invocation.getMethod();
        String signature = method.getDeclaringClass().getSimpleName() + "." + method.getName();
        logger.log("START " + signature);
        long start = System.nanoTime();
        boolean failed = false;
        try {
            return invocation.proceed();
        } catch (Throwable t) {
            failed = true;
            throw t;
        } finally {
            long elapsed = System.nanoTime() - start;
            String ms = String.format("%.3f ms", elapsed / 1_000_000.0);
            logger.log("END   " + signature + " " + (failed ? "FAIL" : "OK") + " " + ms);
        }
    }
}