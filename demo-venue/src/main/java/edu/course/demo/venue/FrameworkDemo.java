package edu.course.demo.venue;

import edu.course.demo.venue.components.BookingOperations;
import edu.course.demo.venue.components.BookingService;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.context.BeanAccessStats;
import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.exception.CircularDependencyException;
import edu.course.minispring.core.support.BootstrapComponents;

import java.lang.reflect.Proxy;
import java.util.Objects;

/**
 * 成员 A 的框架层综合演示入口（D12）：注册 / 类型解析 / 构造器 DI + Qualifier /
 * 循环路径检测 / 限定目录扫描 / 场地登记，并展示 B 的生命周期与 C 的真实代理、统计。
 *
 * <p>运行方式见 README；所有输出来自真实容器，不伪造。
 */
public final class FrameworkDemo {
    private static final String COMPONENT_PACKAGE = "edu.course.demo.venue.components";

    private FrameworkDemo() {
    }

    public static void main(String[] args) {
        System.out.println("== 1. 注册 / 按名称与接口查找 ==");
        demoRegisterLookup();
        System.out.println();

        System.out.println("== 2. 构造器 DI + Qualifier ==");
        demoQualifier();
        System.out.println();

        System.out.println("== 3. 循环依赖完整路径 ==");
        demoCycle();
        System.out.println();

        System.out.println("== 4. 限定目录扫描（DI / @Init / 真实代理一致）==");
        demoScan();
        System.out.println();

        System.out.println("== 5. 场地登记 + 真实 AOP + 访问统计 ==");
        demoVenueAndStats();
    }

    private static void demoRegisterLookup() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("store", VenueStore.class, ScopeType.SINGLETON);
            ctx.start();
            Object byName = ctx.getBean("store");
            System.out.println("按名称: " + byName.getClass().getSimpleName()
                    + "，两次获取同一实例=" + (byName == ctx.getBean("store")));
        }
    }

    private static void demoQualifier() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("venueStore", VenueStore.class, ScopeType.SINGLETON);
            ctx.register("emailNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
            ctx.register("campusNotice", CampusNoticeSender.class, ScopeType.SINGLETON);
            ctx.register("venueService", VenueService.class, ScopeType.SINGLETON);
            ctx.start();
            VenueOperations service = ctx.getBean(VenueOperations.class);
            System.out.println("Qualifier 选中 emailNotice: "
                    + service.reserve("DEMO-1", "实验楼 302", "小周"));
        }
    }

    private static void demoCycle() {
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("a", CycleA.class, ScopeType.SINGLETON);
            ctx.register("b", CycleB.class, ScopeType.SINGLETON);
            ctx.register("store", VenueStore.class, ScopeType.SINGLETON);
            ctx.start();
            try {
                ctx.getBean(CycleA.class);
            } catch (CircularDependencyException e) {
                System.out.println("检测到循环: " + e.getMessage());
            }
            // 创建标记已复位：无关的 Bean 不受循环失败影响
            System.out.println("失败标记已复位，其他 Bean 仍可取: "
                    + (ctx.getBean("store") instanceof VenueStore));
        }
    }

    private static void demoScan() {
        BookingService.initCount = 0;
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.scan(COMPONENT_PACKAGE);
            System.out.println("扫描阶段已初始化数量: " + BookingService.initCount + "（应为 0）");
            ctx.start();
            BookingOperations service = ctx.getBean(BookingOperations.class);
            System.out.println("扫描后 @Init 次数: " + BookingService.initCount);
            System.out.println("扫描后是 JDK 代理: " + Proxy.isProxyClass(service.getClass()));
            System.out.println("调用增强方法: " + service.book("扫描演示"));
            System.out.println("构造器 DI 生效，记录数: " + service.size());
        }
        System.out.println("关闭后 @Destroy 由 B 的生命周期组件处理");
    }

    private static void demoVenueAndStats() {
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                BootstrapComponents.proxyFactory(),
                BootstrapComponents.metricsDecorator())) {
            ctx.register("venueStore", VenueStore.class, ScopeType.SINGLETON);
            ctx.register("emailNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
            ctx.register("campusNotice", CampusNoticeSender.class, ScopeType.SINGLETON);
            ctx.register("venueService", VenueService.class, ScopeType.SINGLETON);
            ctx.start();

            VenueOperations service = ctx.getBean(VenueOperations.class);
            System.out.println(service.reserve("A-801", "教学楼 201", "小林"));
            BeanAccessStats stats = ctx.getBeanAccessStats();
            System.out.println("访问统计: total=" + stats.totalRequests()
                    + ", success=" + stats.successfulRequests()
                    + ", failed=" + stats.failedRequests()
                    + "（读取快照不计入）");
        }
    }

    public static final class CycleA {
        public CycleA(CycleB b) {
            Objects.requireNonNull(b);
        }
    }

    public static final class CycleB {
        public CycleB(CycleA a) {
            Objects.requireNonNull(a);
        }
    }
}
