package edu.course.minispring.tests;

import edu.course.demo.library.LibraryApplication;
import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.event.AuditEventListener;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.model.BookStatus;
import edu.course.demo.library.notification.RecordingSmsClient;
import edu.course.demo.library.repository.InMemoryBookRepository;
import edu.course.minispring.core.context.MiniApplicationContext;
import org.junit.jupiter.api.Test;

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
}
