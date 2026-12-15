package edu.course.demo.library.service;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.event.AuditEventListener;
import edu.course.demo.library.event.NotificationEventListener;
import edu.course.demo.library.event.SynchronousEventPublisher;
import edu.course.demo.library.exception.LibraryBusinessException;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.model.BookStatus;
import edu.course.demo.library.notification.RecordingSmsClient;
import edu.course.demo.library.notification.SmsNotificationAdapter;
import edu.course.demo.library.repository.InMemoryBookRepository;
import edu.course.demo.library.repository.InMemoryLoanRepository;
import edu.course.demo.library.strategy.LoanPolicyResolver;
import edu.course.demo.library.strategy.StudentLoanPolicy;
import edu.course.demo.library.strategy.TeacherLoanPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** B · D8：补充缺失图书、非法类型、空参数和错误归还人的失败无副作用边界。 */
class LibraryBoundaryTest {
    private InMemoryBookRepository books;
    private InMemoryLoanRepository loans;
    private AuditEventListener audit;
    private RecordingSmsClient sms;
    private LibraryOperations library;

    @BeforeEach
    void setUp() {
        books = new InMemoryBookRepository();
        loans = new InMemoryLoanRepository();
        audit = new AuditEventListener();
        sms = new RecordingSmsClient();
        SynchronousEventPublisher publisher = new SynchronousEventPublisher(
                audit, new NotificationEventListener(new SmsNotificationAdapter(sms)));
        LoanPolicyResolver policies =
                new LoanPolicyResolver(new StudentLoanPolicy(), new TeacherLoanPolicy());
        Clock clock = Clock.fixed(Instant.parse("2026-12-15T00:00:00Z"), ZoneOffset.UTC);
        library = new DefaultLibraryService(
                new BorrowOperation(books, loans, publisher, policies, clock),
                new ReturnOperation(books, loans, publisher, clock));
    }

    @Test
    void missingBookCannotBeBorrowedOrReturnedAndProducesNoSideEffects() {
        assertThrows(LibraryBusinessException.class,
                () -> library.borrow("missing", "student-1", "STUDENT"));
        assertThrows(LibraryBusinessException.class,
                () -> library.returnBook("missing", "student-1"));
        assertNoSideEffects();
    }

    @Test
    void invalidPatronTypeDoesNotChangeAvailableBook() {
        Book book = addBook("B-EDGE-1");
        assertThrows(LibraryBusinessException.class,
                () -> library.borrow("B-EDGE-1", "visitor-1", "VISITOR"));
        assertEquals(BookStatus.AVAILABLE, book.status());
        assertNoSideEffects();
    }

    @Test
    void blankRequestFieldsAreRejectedBeforeBusinessMutation() {
        Book book = addBook("B-EDGE-2");
        assertThrows(IllegalArgumentException.class,
                () -> library.borrow(" ", "student-1", "STUDENT"));
        assertThrows(IllegalArgumentException.class,
                () -> library.borrow("B-EDGE-2", " ", "STUDENT"));
        assertThrows(LibraryBusinessException.class,
                () -> library.borrow("B-EDGE-2", "student-1", " "));
        assertEquals(BookStatus.AVAILABLE, book.status());
        assertNoSideEffects();
    }

    @Test
    void differentPatronCannotReturnAndSuccessObserversDoNotRunAgain() {
        Book book = addBook("B-EDGE-3");
        library.borrow("B-EDGE-3", "student-1", "STUDENT");

        assertThrows(LibraryBusinessException.class,
                () -> library.returnBook("B-EDGE-3", "student-2"));
        assertEquals(BookStatus.BORROWED, book.status());
        assertEquals("student-1", book.borrowerId());
        assertEquals(1, loans.records().size());
        assertEquals(1, audit.events().size());
        assertEquals(1, sms.messages().size());
    }

    private Book addBook(String id) {
        Book book = new Book(id, "边界测试图书 " + id);
        books.save(book);
        return book;
    }

    private void assertNoSideEffects() {
        assertEquals(0, loans.records().size());
        assertEquals(0, audit.events().size());
        assertEquals(0, sms.messages().size());
    }
}
