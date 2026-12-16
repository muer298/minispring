package edu.course.demo.library;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.event.AuditEventListener;
import edu.course.demo.library.event.NotificationEventListener;
import edu.course.demo.library.event.SynchronousEventPublisher;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.notification.RecordingSmsClient;
import edu.course.demo.library.notification.SmsNotificationAdapter;
import edu.course.demo.library.notification.ThirdPartySmsClient;
import edu.course.demo.library.repository.InMemoryBookRepository;
import edu.course.demo.library.repository.InMemoryLoanRepository;
import edu.course.demo.library.service.BorrowOperation;
import edu.course.demo.library.service.DefaultLibraryService;
import edu.course.demo.library.service.ReturnOperation;
import edu.course.demo.library.strategy.LoanPolicyResolver;
import edu.course.demo.library.strategy.StudentLoanPolicy;
import edu.course.demo.library.strategy.TeacherLoanPolicy;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.context.MiniApplicationContext;

/** 使用真实 MiniSpring 容器装配 B 的第一周图书业务。 */
public final class LibraryApplication {
    private LibraryApplication() {
    }

    public static void main(String[] args) {
        try (MiniApplicationContext context = createContext()) {
            InMemoryBookRepository books = context.getBean(InMemoryBookRepository.class);
            books.save(new Book("B-001", "设计模式"));
            LibraryOperations library = context.getBean(LibraryOperations.class);
            System.out.println(library.borrow("B-001", "13800000000", "STUDENT"));
            System.out.println(library.returnBook("B-001", "13800000000"));
            System.out.println("审计事件: " + context.getBean(AuditEventListener.class).events().size());
            System.out.println("短信通知: " + context.getBean(RecordingSmsClient.class).messages().size());
        }
    }

    public static MiniApplicationContext createContext() {
        return createContext(RecordingSmsClient.class);
    }

    /**
     * 用同一套图书业务装配替换短信供应商；调用方只选择实现类，业务服务与监听器无需修改。
     */
    public static MiniApplicationContext createContext(
            Class<? extends ThirdPartySmsClient> smsClientType) {
        MiniApplicationContext context = new MiniApplicationContext();
        register(context, "bookRepository", InMemoryBookRepository.class);
        register(context, "loanRepository", InMemoryLoanRepository.class);
        register(context, "studentPolicy", StudentLoanPolicy.class);
        register(context, "teacherPolicy", TeacherLoanPolicy.class);
        register(context, "policyResolver", LoanPolicyResolver.class);
        register(context, "smsClient", smsClientType);
        register(context, "smsAdapter", SmsNotificationAdapter.class);
        register(context, "auditListener", AuditEventListener.class);
        register(context, "notificationListener", NotificationEventListener.class);
        register(context, "eventPublisher", SynchronousEventPublisher.class);
        register(context, "borrowOperation", BorrowOperation.class);
        register(context, "returnOperation", ReturnOperation.class);
        register(context, "libraryService", DefaultLibraryService.class);
        context.start();
        return context;
    }

    private static void register(MiniApplicationContext context, String name, Class<?> type) {
        context.register(name, type, ScopeType.SINGLETON);
    }
}
