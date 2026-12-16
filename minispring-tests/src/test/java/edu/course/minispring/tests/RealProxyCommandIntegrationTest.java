package edu.course.minispring.tests;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.command.BorrowCommand;
import edu.course.demo.library.command.CommandExecutor;
import edu.course.demo.library.command.CommandResult;
import edu.course.demo.library.command.ReturnCommand;
import edu.course.demo.library.event.AuditEventListener;
import edu.course.demo.library.event.NotificationEventListener;
import edu.course.demo.library.event.SynchronousEventPublisher;
import edu.course.demo.library.exception.LibraryBusinessException;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.notification.RecordingSmsClient;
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
import edu.course.minispring.core.annotation.Monitored;
import edu.course.minispring.core.aop.AopProxyFactory;
import edu.course.minispring.core.aop.LoggingInterceptor;
import edu.course.minispring.core.aop.TimingInterceptor;
import edu.course.minispring.core.context.MiniApplicationContext;
import edu.course.minispring.core.exception.BeanCreationException;
import edu.course.minispring.core.metrics.MetricsBeanFactory;
import edu.course.minispring.core.spi.MethodInterceptor;
import edu.course.minispring.core.support.BootstrapComponents;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C 负责的 D8：借还命令顺序、失败继续，以及经 C 真实代理（日志/计时责任链 + 统计装饰器）的集成。
 * <p>
 * 与 B 的 {@code LibraryIntegrationTest} 的区别：这里显式使用 {@link AopProxyFactory} 与
 * {@link MetricsBeanFactory}，因此可以断言真实拦截轨迹与统计口径。
 */
class RealProxyCommandIntegrationTest {

    /** 记录拦截器轨迹，避免依赖 System.out。 */
    private final List<String> trace = new ArrayList<>();

    @Test
    void commandQueueKeepsOrderAndContinuesAfterFailureThroughRealProxy() {
        try (MiniApplicationContext context = createContext()) {
            InMemoryBookRepository books = context.getBean(InMemoryBookRepository.class);
            books.save(new Book("B-801", "命令模式"));

            LibraryOperations library = context.getBean(LibraryOperations.class);
            assertTrue(Proxy.isProxyClass(library.getClass()), "LibraryOperations 应为 C 的 JDK 代理");

            long requestsBefore = context.getBeanAccessStats().totalRequests();
            List<CommandResult> results = new CommandExecutor(library).execute(List.of(
                    new BorrowCommand("B-801", "13700000001", "TEACHER"),
                    new BorrowCommand("B-801", "13700000002", "STUDENT"),   // 重复借阅，应失败
                    new ReturnCommand("B-801", "13700000001")));

            assertEquals(3, results.size());
            assertTrue(results.get(0).success(), "第一条命令应成功");
            assertTrue(results.get(0).output().startsWith("BORROWED:B-801"));
            assertFalse(results.get(1).success(), "重复借阅应失败");
            assertInstanceOf(LibraryBusinessException.class, results.get(1).error(),
                    "真实代理链应原样抛出业务异常");
            assertTrue(results.get(2).success(), "失败后应继续执行第三条命令");
            assertTrue(results.get(2).output().startsWith("RETURNED:B-801"));

            // 命令只调用业务接口，不产生额外的 getBean 统计
            assertEquals(requestsBefore, context.getBeanAccessStats().totalRequests());
        }
    }

    @Test
    void proxyChainEmitsLogThenTimerForBothSuccessAndFailure() {
        try (MiniApplicationContext context = createContext()) {
            InMemoryBookRepository books = context.getBean(InMemoryBookRepository.class);
            books.save(new Book("B-802", "责任链"));
            LibraryOperations library = context.getBean(LibraryOperations.class);

            trace.clear();
            library.borrow("B-802", "13700000003", "TEACHER");
            assertTrace(trace, "DefaultLibraryService.borrow", true);

            trace.clear();
            LibraryBusinessException ex = assertThrows(LibraryBusinessException.class,
                    () -> library.borrow("B-802", "13700000004", "STUDENT"));
            assertTrue(ex.getMessage().contains("B-802"), "异常信息应保留业务上下文");
            assertTrace(trace, "DefaultLibraryService.borrow", false);
        }
    }

    @Test
    void monitoredBeanWithoutInterfaceFailsClearlyAndCountsAsFailedRequest() {
        try (MiniApplicationContext context = createContext()) {
            long failedBefore = context.getBeanAccessStats().failedRequests();
            BeanCreationException ex = assertThrows(BeanCreationException.class,
                    () -> context.getBean(IllegalMonitoredBean.class));
            assertTrue(ex.getMessage().contains("业务接口"), "应提示需要业务接口: " + ex.getMessage());
            assertEquals(failedBefore + 1, context.getBeanAccessStats().failedRequests(),
                    "创建失败应计入 failed 统计");
        }
    }

    /** 固定轨迹：log-enter -> timer-start -> timer-end -> log-exit，且目标只执行一次。 */
    private void assertTrace(List<String> events, String signature, boolean success) {
        assertEquals(4, events.size(), "应有且仅有四条拦截记录: " + events);
        assertTrue(events.get(0).startsWith("log: ENTER  " + signature), events.toString());
        assertTrue(events.get(1).startsWith("timer: START " + signature), events.toString());
        assertTrue(events.get(2).startsWith("timer: END   " + signature), events.toString());
        assertTrue(events.get(2).contains(success ? "OK" : "FAIL"), events.toString());
        assertTrue(events.get(3).startsWith("log: EXIT   " + signature), events.toString());
        if (!success) {
            assertTrue(events.get(3).contains("LibraryBusinessException"), events.toString());
        }
    }

    private MiniApplicationContext createContext() {
        LoggingInterceptor logging = new LoggingInterceptor(message -> trace.add("log: " + message));
        TimingInterceptor timing = new TimingInterceptor(message -> trace.add("timer: " + message));
        List<MethodInterceptor> chain = List.of(logging, timing);
        MiniApplicationContext context = new MiniApplicationContext(
                BootstrapComponents.scopeManager(),
                BootstrapComponents.lifecycleManager(),
                new AopProxyFactory(chain),
                MetricsBeanFactory::new);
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
        register(context, "illegalMonitored", IllegalMonitoredBean.class);
        context.start();
        return context;
    }

    private static void register(MiniApplicationContext context, String name, Class<?> type) {
        context.register(name, type, ScopeType.SINGLETON);
    }

    /** 无接口却标注 @Monitored，用于验证 D8 的清晰失败。 */
    public static final class IllegalMonitoredBean {
        public IllegalMonitoredBean() {
        }

        @Monitored
        public String work() {
            return "should-not-be-proxied";
        }
    }
}