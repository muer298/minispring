package edu.course.minispring.tests;

import edu.course.demo.library.LibraryApplication;
import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.event.AuditEventListener;
import edu.course.demo.library.event.NotificationEventListener;
import edu.course.demo.library.event.SynchronousEventPublisher;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.model.BookStatus;
import edu.course.demo.library.notification.RecordingSmsClient;
import edu.course.demo.library.notification.ConsoleSmsClient;
import edu.course.demo.library.notification.SmsNotificationAdapter;
import edu.course.demo.library.repository.InMemoryBookRepository;
import edu.course.demo.library.repository.InMemoryLoanRepository;
import edu.course.demo.library.service.BorrowOperation;
import edu.course.demo.library.service.DefaultLibraryService;
import edu.course.demo.library.service.ReturnOperation;
import edu.course.demo.library.strategy.LoanPolicyResolver;
import edu.course.demo.library.strategy.StudentLoanPolicy;
import edu.course.demo.library.strategy.TeacherLoanPolicy;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.aop.AopProxyFactory;
import edu.course.minispring.core.context.BeanAccessStats;
import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.lifecycle.DefaultLifecycleManager;
import edu.course.minispring.core.metrics.MetricsBeanFactory;
import edu.course.minispring.core.scope.DefaultScopeManager;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** D6：B 的图书业务通过 A 的真实容器完成 DI、作用域、初始化和代理流程。 */
class LibraryIntegrationTest {
    @Test
    void libraryRunsThroughRealContainer() {
        try (MiniApplicationContext context = LibraryApplication.createContext()) {
            InMemoryBookRepository books = context.getBean(InMemoryBookRepository.class);
            Book book = new Book("B-201", "容器里的设计模式");
            books.save(book);

            LibraryOperations operations = context.getBean(LibraryOperations.class);
            assertSame(operations, context.getBean(LibraryOperations.class));
            assertTrue(operations.borrow("B-201", "13900000000", "TEACHER")
                    .startsWith("BORROWED:B-201"));
            assertEquals(BookStatus.BORROWED, book.status());
            assertTrue(operations.returnBook("B-201", "13900000000")
                    .startsWith("RETURNED:B-201"));
            assertEquals(BookStatus.AVAILABLE, book.status());
            assertEquals(2, context.getBean(AuditEventListener.class).events().size());
            assertEquals(2, context.getBean(RecordingSmsClient.class).messages().size());
        }
    }

    /**
     * B/C 正式集成：B 的真实借还业务由 C 的 AopProxyFactory 增强，
     * 外部 Bean 获取由 C 的 MetricsBeanFactory 统计，内部递归 DI 不重复计数。
     */
    @Test
    void libraryBusinessUsesOfficialAopProxyAndMetricsDecorator() {
        try (MiniApplicationContext context = new MiniApplicationContext(
                new DefaultScopeManager(),
                new DefaultLifecycleManager(),
                new AopProxyFactory(),
                MetricsBeanFactory::new)) {
            registerLibraryBeans(context);
            context.start();

            InMemoryBookRepository books = context.getBean(InMemoryBookRepository.class);
            Book book = new Book("B-301", "代理与装饰器集成");
            books.save(book);

            LibraryOperations first = context.getBean(LibraryOperations.class);
            LibraryOperations second = context.getBean(LibraryOperations.class);
            assertTrue(Proxy.isProxyClass(first.getClass()),
                    "@Monitored 图书服务必须由 C 的 JDK 动态代理对外交付");
            assertSame(first, second, "B 的 singleton 缓存必须复用同一个代理引用");

            BeanAccessStats beforeBusiness = context.getBeanAccessStats();
            assertEquals(3, beforeBusiness.totalRequests(),
                    "仓储获取一次、图书服务获取两次；递归 DI 不应重复统计");
            assertEquals(3, beforeBusiness.successfulRequests());
            assertEquals(0, beforeBusiness.failedRequests());

            assertTrue(first.borrow("B-301", "13700000000", "STUDENT")
                    .startsWith("BORROWED:B-301"));
            assertEquals(BookStatus.BORROWED, book.status());
            assertTrue(first.returnBook("B-301", "13700000000")
                    .startsWith("RETURNED:B-301"));
            assertEquals(BookStatus.AVAILABLE, book.status());

            // Metrics 只装饰外部 getBean，业务代理方法调用不会被误算成 Bean 获取。
            assertEquals(beforeBusiness, context.getBeanAccessStats());
            assertEquals(2, context.getBean(AuditEventListener.class).events().size());
            assertEquals(2, context.getBean(RecordingSmsClient.class).messages().size());

            BeanAccessStats finalStats = context.getBeanAccessStats();
            assertEquals(5, finalStats.totalRequests());
            assertEquals(5, finalStats.successfulRequests());
            assertEquals(0, finalStats.failedRequests());
        }
    }

    @Test
    void smsProviderCanBeReplacedWithoutChangingLibraryBusiness() {
        try (MiniApplicationContext context =
                     LibraryApplication.createContext(ConsoleSmsClient.class)) {
            InMemoryBookRepository books = context.getBean(InMemoryBookRepository.class);
            books.save(new Book("B-401", "短信替换测试"));

            LibraryOperations operations = context.getBean(LibraryOperations.class);
            assertTrue(operations.borrow("B-401", "teacher-2", "TEACHER")
                    .startsWith("BORROWED:B-401"));
            assertEquals(1, context.getBean(ConsoleSmsClient.class).messages().size());
            assertEquals(1, context.getBean(AuditEventListener.class).events().size());
        }
    }

    private static void registerLibraryBeans(MiniApplicationContext context) {
        register(context, "bookRepository", InMemoryBookRepository.class);
        register(context, "loanRepository", InMemoryLoanRepository.class);
        register(context, "studentPolicy", StudentLoanPolicy.class);
        register(context, "teacherPolicy", TeacherLoanPolicy.class);
        register(context, "policyResolver", LoanPolicyResolver.class);
        register(context, "smsClient", RecordingSmsClient.class);
        register(context, "smsAdapter", SmsNotificationAdapter.class);
        register(context, "auditListener", AuditEventListener.class);
        register(context, "notificationListener", NotificationEventListener.class);
        register(context, "eventPublisher", SynchronousEventPublisher.class);
        register(context, "borrowOperation", BorrowOperation.class);
        register(context, "returnOperation", ReturnOperation.class);
        register(context, "libraryService", DefaultLibraryService.class);
    }

    private static void register(MiniApplicationContext context, String name, Class<?> type) {
        context.register(name, type, ScopeType.SINGLETON);
    }
}
