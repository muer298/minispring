package edu.course.minispring.tests;

import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.definition.BeanDefinition;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.spi.LifecycleManager;
import edu.course.minispring.core.spi.ManagedBean;
import edu.course.minispring.core.spi.ProxyFactory;
import edu.course.minispring.core.spi.ScopeManager;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** D1 契约证据：A 的 DefaultBeanFactory 按约定顺序调用 B/C 的 SPI。 */
class CoordinationTest {
    private final List<String> events = new ArrayList<>();

    @Test
    void coordinatesCreateInitProxyAndStoreInOrder() {
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                new RecordingScope(), new RecordingLifecycle(), new RecordingProxy())) {
            ctx.register("alpha", Alpha.class, ScopeType.SINGLETON);
            ctx.start();
            ctx.getBean("alpha");

            assertEquals(List.of("init:alpha", "proxy:alpha", "store:alpha"), events);
        }
    }

    @Test
    void failedCreationIsNotStoredAndDoesNotLeaveCreationMark() {
        try (MiniApplicationContext ctx = new MiniApplicationContext(
                new RecordingScope(), new RecordingLifecycle(), new RecordingProxy())) {
            ctx.register("two", TwoConstructors.class, ScopeType.SINGLETON);
            ctx.register("alpha", Alpha.class, ScopeType.SINGLETON);
            ctx.start();

            assertThrows(BeanCreationException.class, () -> ctx.getBean("two"));
            assertEquals(List.of(), events);
            ctx.getBean("alpha");
            assertEquals(List.of("init:alpha", "proxy:alpha", "store:alpha"), events);
        }
    }

    public static class Alpha {
        public Alpha() {
        }
    }

    public static class TwoConstructors {
        public TwoConstructors() {
        }

        public TwoConstructors(String ignored) {
        }
    }

    private final class RecordingScope implements ScopeManager {
        private final Map<String, ManagedBean> cache = new LinkedHashMap<>();

        @Override
        public Optional<ManagedBean> lookup(String name) {
            return Optional.ofNullable(cache.get(name));
        }

        @Override
        public boolean isSingleton(ScopeType scope) {
            return scope == ScopeType.SINGLETON;
        }

        @Override
        public void store(String name, ManagedBean bean) {
            events.add("store:" + name);
            if (isSingleton(bean.scope())) {
                cache.put(name, bean);
            }
        }

        @Override
        public void clear() {
            cache.clear();
        }
    }

    private final class RecordingLifecycle implements LifecycleManager {
        @Override
        public void initialize(Object target, BeanDefinition definition) {
            events.add("init:" + definition.name());
        }

        @Override
        public void onCreationFailed(Object target, BeanDefinition definition) {
            events.add("rollback:" + definition.name());
        }

        @Override
        public void destroyAll() {
            events.add("destroyAll");
        }
    }

    private final class RecordingProxy implements ProxyFactory {
        @Override
        public Object decorate(Object target, BeanDefinition definition, Class<?> beanType) {
            events.add("proxy:" + definition.name());
            return target;
        }
    }
}
