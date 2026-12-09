package edu.course.minispring.core.aop;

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
import java.util.Objects;

/**
 * C 负责的真实代理工厂（替换 A 的引导 SimpleProxyFactory）。
 * <p>
 * 职责：
 * <ul>
 *   <li>扫描 target 的 public 方法，查找 {@link Monitored} 标注</li>
 *   <li>有 @Monitored 但 target 未实现任何业务接口 → 抛 BeanCreationException（清晰错误）</li>
 *   <li>无 @Monitored → 直接返回 target，不产生代理</li>
 *   <li>有 @Monitored 且有接口 → 创建 JDK 动态代理</li>
 * </ul>
 * <p>
 * 代理只拦截标注了 @Monitored 的实现类方法；未标注的、Object 的 toString/equals/hashCode 直接反射调用原 target。
 * 拦截器链顺序由调用者指定（约定：外层日志、内层计时）。
 * <p>
 * 设计模式：Proxy（JDK 动态代理）、责任链（MethodInterceptor + DefaultMethodInvocation）。
 */
public final class AopProxyFactory implements ProxyFactory {
    private final List<MethodInterceptor> interceptors;

    /** 默认装配：外层 LoggingInterceptor，内层 TimingInterceptor。 */
    public AopProxyFactory() {
        this(List.of(new LoggingInterceptor(), new TimingInterceptor()));
    }

    /** 可自定义拦截器顺序（用于测试或替换）。 */
    public AopProxyFactory(List<MethodInterceptor> interceptors) {
        this.interceptors = List.copyOf(Objects.requireNonNull(interceptors, "interceptors"));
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
                    "@Monitored 只能增强实现了接口的类，请为该类提供业务接口"
                            + "（目标类: " + target.getClass().getName() + "）");
        }

        return Proxy.newProxyInstance(
                target.getClass().getClassLoader(),
                interfaces,
                new Handler(target, definition));
    }

    /** 每个代理绑定一个 Handler；一次代理调用对应一个 DefaultMethodInvocation，保证目标只执行一次。 */
    private final class Handler implements InvocationHandler {
        private final Object target;
        private final BeanDefinition definition;

        Handler(Object target, BeanDefinition definition) {
            this.target = target;
            this.definition = definition;
        }

        @Override
        public Object invoke(Object proxy, Method interfaceMethod, Object[] args) throws Throwable {
            // Object 根方法（toString/equals/hashCode 等）直接调用，不进入拦截器链
            if (interfaceMethod.getDeclaringClass() == Object.class) {
                return invokeDirectly(interfaceMethod, target, args);
            }

            Method implementation = findImplementation(target.getClass(), interfaceMethod);
            if (implementation == null || !implementation.isAnnotationPresent(Monitored.class)) {
                return invokeDirectly(interfaceMethod, target, args);
            }

            // 只有实现类上标注了 @Monitored 的方法才走责任链；异常原样传播
            return new ChainedMethodInvocation(target, implementation, args, interceptors).proceed();
        }
    }

    /** 根据接口方法签名在实现类上定位对应方法（按名称 + 参数类型匹配）。 */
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
