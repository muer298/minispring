package edu.course.minispring.tests;

import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.exception.DuplicateBeanDefinitionException;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.tests.consistency.AuditService;
import edu.course.minispring.tests.consistency.ScannedAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 成员 A · D8：扫描所得的 Bean 与显式注册的 Bean 在 DI、@Init、@Destroy、
 * 真实 AOP 代理与重名处理上行为一致。
 *
 * <p>测试使用默认 Context 装配（B 的作用域/生命周期 + C 的真实 AOP），
 * 因此同时证明扫描路径也经过三人接起来的完整创建流水线。
 */
class ScanConsistencyTest {
    private static final String BASE_PACKAGE = "edu.course.minispring.tests.consistency";

    @BeforeEach
    void resetCounters() {
        ScannedAuditService.initCount = 0;
        ScannedAuditService.destroyCount = 0;
    }

    /** 观测值：同一场景在「扫描」与「显式注册」下应完全相同。 */
    private record Behavior(boolean proxied, String receipt, int count,
                            int initCount, int destroyCount, boolean sameSingleton) {
    }

    private Behavior runScenario(boolean useScan) {
        // 每个场景复位静态计数器，保证两种来源的比较独立
        ScannedAuditService.initCount = 0;
        ScannedAuditService.destroyCount = 0;
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            if (useScan) {
                ctx.scan(BASE_PACKAGE);
            } else {
                ctx.register("auditLog",
                        edu.course.minispring.tests.consistency.AuditLog.class, ScopeType.SINGLETON);
                ctx.register("scannedAuditService", ScannedAuditService.class, ScopeType.SINGLETON);
            }
            assertEquals(0, ScannedAuditService.initCount, "注册/扫描阶段不应实例化或初始化");

            ctx.start();
            AuditService service = ctx.getBean(AuditService.class);
            boolean proxied = Proxy.isProxyClass(service.getClass());
            String receipt = service.record("D8");
            int afterCall = service.count();
            boolean same = service == ctx.getBean(AuditService.class);
            int initSeen = ScannedAuditService.initCount;

            return new Behavior(proxied, receipt, afterCall, initSeen, 0, same);
        }
    }

    @Test
    void scannedAndExplicitBeansShareDiInitProxyAndSingletonBehavior() {
        Behavior explicit = runScenario(false);
        int destroyAfterExplicit = ScannedAuditService.destroyCount;

        Behavior scanned = runScenario(true);
        int destroyAfterScan = ScannedAuditService.destroyCount;

        // 两种来源的可观察行为一致
        assertEquals(explicit.proxied(), scanned.proxied(),
                "@Monitored 的两种来源 Bean 应都被真实 AOP 代理");
        assertTrue(scanned.proxied(), "扫描所得 Bean 也应产生 JDK 代理");
        assertEquals(explicit.receipt(), scanned.receipt());
        assertEquals("logged:D8", scanned.receipt());
        assertEquals(explicit.count(), scanned.count());
        assertEquals(1, scanned.count(), "构造器 DI 注入的 AuditLog 应生效");
        assertEquals(explicit.initCount(), scanned.initCount());
        assertEquals(1, scanned.initCount(), "@Init 应恰好执行一次");
        assertEquals(explicit.sameSingleton(), scanned.sameSingleton());
        assertTrue(scanned.sameSingleton(), "singleton 两次获取应是同一对外对象（代理）");

        // 关闭时均执行一次 @Destroy，且销毁作用于原始目标
        assertEquals(1, destroyAfterExplicit);
        assertEquals(1, destroyAfterScan);
        assertEquals(destroyAfterExplicit, destroyAfterScan);
    }

    @Test
    void duplicateNameBetweenScanAndExplicitRegistrationIsReported() {
        // 显式注册后再扫描同名 Bean 定义
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.register("auditLog",
                    edu.course.minispring.tests.consistency.AuditLog.class, ScopeType.SINGLETON);
            assertThrows(DuplicateBeanDefinitionException.class, () -> ctx.scan(BASE_PACKAGE));
        }

        // 扫描后再显式注册同名 Bean 定义
        try (MiniApplicationContext ctx = new MiniApplicationContext()) {
            ctx.scan(BASE_PACKAGE);
            assertThrows(DuplicateBeanDefinitionException.class,
                    () -> ctx.register("auditLog",
                            edu.course.minispring.tests.consistency.AuditLog.class,
                            ScopeType.SINGLETON));
        }
    }
}
