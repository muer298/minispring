package edu.course.minispring.tests;

import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.annotation.Destroy;
import edu.course.minispring.core.annotation.Init;
import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.core.scope.DefaultScopeManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 成员 B：T02、T03、T08 与生命周期恢复边界。 */
class ScopeLifecycleTest {
    private static final List<String> EVENTS = new ArrayList<>();

    @BeforeEach
    void reset() {
        EVENTS.clear();
        PrototypeBean.initCount = 0;
        PrototypeBean.destroyCount = 0;
        FlakyInit.attempts = 0;
    }

    // T02
    @Test
    void singletonReturnsSameExternalObject() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("singleton", PlainBean.class, ScopeType.SINGLETON);
            context.start();
            assertSame(context.getBean("singleton"), context.getBean("singleton"));
        }
    }

    // T03
    @Test
    void prototypeCreatesEveryTimeAndIsNotDestroyedByContainer() {
        MiniApplicationContext context = new MiniApplicationContext();
        context.register("prototype", PrototypeBean.class, ScopeType.PROTOTYPE);
        context.start();

        Object first = context.getBean("prototype");
        Object second = context.getBean("prototype");
        assertNotSame(first, second);
        assertEquals(2, PrototypeBean.initCount);

        context.close();
        assertEquals(0, PrototypeBean.destroyCount);
    }

    // T08
    @Test
    void initializesOnceAndDestroysSingletonsInReverseCompletionOrder() {
        MiniApplicationContext context = new MiniApplicationContext();
        context.register("first", FirstBean.class, ScopeType.SINGLETON);
        context.register("second", SecondBean.class, ScopeType.SINGLETON);
        context.start();
        context.getBean("first");
        context.getBean("second");

        assertEquals(List.of("init:first", "init:second"), EVENTS);
        context.close();
        assertEquals(List.of("init:first", "init:second", "destroy:second", "destroy:first"), EVENTS);

        context.close();
        assertEquals(4, EVENTS.size(), "重复关闭不能重复销毁");
    }

    @Test
    void destroyFailureDoesNotPreventRemainingCleanup() {
        MiniApplicationContext context = new MiniApplicationContext();
        context.register("good", FirstBean.class, ScopeType.SINGLETON);
        context.register("bad", FailingDestroyBean.class, ScopeType.SINGLETON);
        context.start();
        context.getBean("good");
        context.getBean("bad");

        assertThrows(BeanCreationException.class, context::close);
        assertEquals(List.of("init:first", "init:bad", "destroy:bad", "destroy:first"), EVENTS);
        context.close();
    }

    @Test
    void failedInitializationIsNotCachedAndCanBeRetried() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("flaky", FlakyInit.class, ScopeType.SINGLETON);
            context.start();

            assertThrows(BeanCreationException.class, () -> context.getBean("flaky"));
            Object recovered = context.getBean("flaky");
            assertSame(recovered, context.getBean("flaky"));
            assertEquals(2, FlakyInit.attempts);
        }
    }

    @Test
    void storesExternalReferenceButDestroysOriginalTarget() {
        Object external = new Object();
        MiniApplicationContext context = new MiniApplicationContext(
                new DefaultScopeManager(),
                new DefaultLifecycleManager(),
                (target, definition, beanType) -> external);
        context.register("resource", FirstBean.class, ScopeType.SINGLETON);
        context.start();

        assertSame(external, context.getBean("resource"));
        assertSame(external, context.getBean("resource"));
        context.close();
        assertEquals(List.of("init:first", "destroy:first"), EVENTS);
    }

    @Test
    void proxyFailureRollsBackInitializedSingletonTarget() {
        MiniApplicationContext context = new MiniApplicationContext(
                new DefaultScopeManager(),
                new DefaultLifecycleManager(),
                (target, definition, beanType) -> {
                    throw new IllegalStateException("expected proxy failure");
                });
        context.register("resource", FirstBean.class, ScopeType.SINGLETON);
        context.start();

        assertThrows(BeanCreationException.class, () -> context.getBean("resource"));
        assertEquals(List.of("init:first", "destroy:first"), EVENTS);
        context.close();
    }

    @Test
    void rejectsNonPublicLifecycleCallback() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("privateInit", PrivateInitBean.class, ScopeType.SINGLETON);
            context.start();
            assertThrows(BeanCreationException.class, () -> context.getBean("privateInit"));
        }
    }

    @Test
    void rejectsLifecycleCallbackWithInvalidSignature() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("badInit", InvalidInitBean.class, ScopeType.SINGLETON);
            context.start();
            assertThrows(BeanCreationException.class, () -> context.getBean("badInit"));
        }
    }

    @Test
    void rejectsMultipleInitCallbacks() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("multipleInit", MultipleInitBean.class, ScopeType.SINGLETON);
            context.start();
            assertThrows(BeanCreationException.class, () -> context.getBean("multipleInit"));
        }
    }

    public static class PlainBean {
        public PlainBean() {
        }
    }

    public static class PrototypeBean {
        static int initCount;
        static int destroyCount;

        public PrototypeBean() {
        }

        @Init public void init() { initCount++; }
        @Destroy public void destroy() { destroyCount++; }
    }

    public static class FirstBean {
        public FirstBean() {
        }

        @Init public void init() { EVENTS.add("init:first"); }
        @Destroy public void destroy() { EVENTS.add("destroy:first"); }
    }

    public static class SecondBean {
        public SecondBean() {
        }

        @Init public void init() { EVENTS.add("init:second"); }
        @Destroy public void destroy() { EVENTS.add("destroy:second"); }
    }

    public static class FailingDestroyBean {
        public FailingDestroyBean() {
        }

        @Init public void init() { EVENTS.add("init:bad"); }
        @Destroy public void destroy() {
            EVENTS.add("destroy:bad");
            throw new IllegalStateException("expected destroy failure");
        }
    }

    public static class FlakyInit {
        static int attempts;

        public FlakyInit() {
        }

        @Init
        public void init() {
            attempts++;
            if (attempts == 1) {
                throw new IllegalStateException("expected init failure");
            }
        }
    }

    public static class PrivateInitBean {
        public PrivateInitBean() {
        }

        @Init
        private void init() {
        }
    }

    public static class InvalidInitBean {
        public InvalidInitBean() {
        }

        @Init
        public String init() {
            return "invalid";
        }
    }

    public static class MultipleInitBean {
        public MultipleInitBean() {
        }

        @Init public void first() { }
        @Init public void second() { }
    }
}
