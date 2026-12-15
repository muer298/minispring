package edu.course.demo.library;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.event.AuditEventListener;
import edu.course.demo.library.exception.LibraryBusinessException;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.notification.ConsoleSmsClient;
import edu.course.demo.library.notification.RecordingSmsClient;
import edu.course.demo.library.repository.InMemoryBookRepository;
import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.annotation.Destroy;
import edu.course.minispring.core.annotation.Init;
import edu.course.minispring.core.context.MiniApplicationContext;

import java.util.ArrayList;
import java.util.List;

/** 成员 B 的 D12 综合演示：作用域、生命周期、借还、状态、事件与短信替换。 */
public final class BWeek2Demo {
    private static final List<String> LIFECYCLE_EVENTS = new ArrayList<>();

    private BWeek2Demo() {
    }

    public static void main(String[] args) {
        demonstrateScopeAndLifecycle();
        demonstrateLibraryRules();
        demonstrateSmsReplacement();
    }

    private static void demonstrateScopeAndLifecycle() {
        System.out.println("=== 1. 作用域与生命周期 ===");
        LIFECYCLE_EVENTS.clear();
        PrototypeProbe.reset();
        MiniApplicationContext context = new MiniApplicationContext();
        context.register("firstResource", FirstResource.class, ScopeType.SINGLETON);
        context.register("secondResource", SecondResource.class, ScopeType.SINGLETON);
        context.register("prototypeProbe", PrototypeProbe.class, ScopeType.PROTOTYPE);
        context.start();

        Object first = context.getBean("firstResource");
        Object firstAgain = context.getBean("firstResource");
        Object prototypeOne = context.getBean("prototypeProbe");
        Object prototypeTwo = context.getBean("prototypeProbe");
        context.getBean("secondResource");

        System.out.println("singleton 两次为同一对象: " + (first == firstAgain));
        System.out.println("prototype 两次为不同对象: " + (prototypeOne != prototypeTwo));
        System.out.println("关闭前事件: " + LIFECYCLE_EVENTS);
        context.close();
        context.close();
        System.out.println("关闭后事件: " + LIFECYCLE_EVENTS);
        System.out.println("prototype 初始化/销毁次数: "
                + PrototypeProbe.initCount + "/" + PrototypeProbe.destroyCount);
    }

    private static void demonstrateLibraryRules() {
        System.out.println("\n=== 2. 借还、状态、事件与短信 ===");
        try (MiniApplicationContext context = LibraryApplication.createContext()) {
            InMemoryBookRepository books = context.getBean(InMemoryBookRepository.class);
            Book studentBook = new Book("B-D12-1", "学生借阅演示");
            Book teacherBook = new Book("B-D12-2", "教师借阅演示");
            books.save(studentBook);
            books.save(teacherBook);
            LibraryOperations library = context.getBean(LibraryOperations.class);

            System.out.println(library.borrow("B-D12-1", "student-01", "STUDENT"));
            System.out.println("学生图书状态: " + studentBook.status());
            System.out.println(library.borrow("B-D12-2", "teacher-01", "TEACHER"));
            try {
                library.borrow("B-D12-1", "student-02", "STUDENT");
            } catch (LibraryBusinessException error) {
                System.out.println("重复借阅被拒绝: " + error.getMessage());
            }
            System.out.println(library.returnBook("B-D12-1", "student-01"));
            System.out.println("归还后状态: " + studentBook.status());
            System.out.println("审计事件数: "
                    + context.getBean(AuditEventListener.class).events().size());
            System.out.println("模拟短信数: "
                    + context.getBean(RecordingSmsClient.class).messages().size());
        }
    }

    private static void demonstrateSmsReplacement() {
        System.out.println("\n=== 3. 替换短信供应商 ===");
        try (MiniApplicationContext context =
                     LibraryApplication.createContext(ConsoleSmsClient.class)) {
            InMemoryBookRepository books = context.getBean(InMemoryBookRepository.class);
            books.save(new Book("B-D12-3", "适配器替换演示"));
            context.getBean(LibraryOperations.class)
                    .borrow("B-D12-3", "teacher-02", "TEACHER");
            System.out.println("备用短信记录数: "
                    + context.getBean(ConsoleSmsClient.class).messages().size());
            System.out.println("借还服务、事件发布器和通知监听器均未修改");
        }
    }

    public static class FirstResource {
        public FirstResource() {
        }

        @Init public void init() { LIFECYCLE_EVENTS.add("init:first"); }
        @Destroy public void destroy() { LIFECYCLE_EVENTS.add("destroy:first"); }
    }

    public static class SecondResource {
        public SecondResource() {
        }

        @Init public void init() { LIFECYCLE_EVENTS.add("init:second"); }
        @Destroy public void destroy() { LIFECYCLE_EVENTS.add("destroy:second"); }
    }

    public static class PrototypeProbe {
        private static int initCount;
        private static int destroyCount;

        public PrototypeProbe() {
        }

        static void reset() {
            initCount = 0;
            destroyCount = 0;
        }

        @Init public void init() { initCount++; }
        @Destroy public void destroy() { destroyCount++; }
    }
}
