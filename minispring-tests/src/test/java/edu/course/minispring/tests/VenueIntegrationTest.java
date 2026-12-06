package edu.course.minispring.tests;

import edu.course.demo.venue.EmailNoticeSender;
import edu.course.demo.venue.VenueApplication;
import edu.course.demo.venue.VenueOperations;
import edu.course.demo.venue.VenueStore;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.spi.MethodInterceptor;
import edu.course.minispring.core.support.BootstrapComponents;
import edu.course.minispring.core.support.SimpleProxyFactory;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 成员 A：T14 场地登记集成与 V02 代理增强。 */
class VenueIntegrationTest {

    @Test
    void venueReceiptRecordAndNoticeAreCorrect() {
        VenueApplication.VenueDemoResult result = VenueApplication.run();
        assertEquals("场地已登记:A-801:教学楼 201", result.receipt());
        assertEquals(1, result.registeredCount());
        assertEquals(1, result.notices().size());
        assertEquals("小林", result.notices().get(0).recipient());
        assertEquals(result.receipt(), result.notices().get(0).message());
    }

    @Test
    void venueServiceIsAProxyAndInterceptorRunsOnce() {
        List<String> trace = new ArrayList<>();
        MethodInterceptor recorder = invocation -> {
            String name = invocation.getMethod().getName();
            trace.add("enter:" + name);
            try {
                return invocation.proceed();
            } finally {
                trace.add("exit:" + name);
            }
        };
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new SimpleProxyFactory(List.of(recorder)))) {
            registerVenueBeans(ctx);
            ctx.start();

            VenueOperations service = ctx.getBean(VenueOperations.class);
            assertTrue(Proxy.isProxyClass(service.getClass()));
            assertEquals("场地已登记:A-801:教学楼 201",
                    service.reserve("A-801", "教学楼 201", "小林"));
            assertEquals(List.of("enter:reserve", "exit:reserve"), trace);

            // 未标注 @Monitored 的方法不进入拦截器
            service.getRegisteredCount();
            assertEquals(List.of("enter:reserve", "exit:reserve"), trace);

            // V02：singleton 两次获取为同一代理
            assertSame(service, ctx.getBean(VenueOperations.class));
            VenueStore store = (VenueStore) ctx.getBean("venueStore");
            assertEquals(List.of("A-801:教学楼 201"), store.getRecords());
        }
    }

    private void registerVenueBeans(MiniApplicationContext ctx) {
        ctx.register("venueStore", VenueStore.class, ScopeType.SINGLETON);
        ctx.register("emailNotice", EmailNoticeSender.class, ScopeType.SINGLETON);
        ctx.register("campusNotice", edu.course.demo.venue.CampusNoticeSender.class, ScopeType.SINGLETON);
        ctx.register("venueService", edu.course.demo.venue.VenueService.class, ScopeType.SINGLETON);
    }
}
