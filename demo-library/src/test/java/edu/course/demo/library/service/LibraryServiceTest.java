package edu.course.demo.library.service;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.event.AuditEventListener;
import edu.course.demo.library.event.LibraryEvent;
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
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 成员 B：T15—T18，使用固定时钟验证借期、状态、副作用、事件和短信适配。 */
class LibraryServiceTest {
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
        NotificationEventListener notification =
                new NotificationEventListener(new SmsNotificationAdapter(sms));
        SynchronousEventPublisher publisher = new SynchronousEventPublisher(audit, notification);
        LoanPolicyResolver policies =
                new LoanPolicyResolver(new StudentLoanPolicy(), new TeacherLoanPolicy());
        Clock clock = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC);
        library = new DefaultLibraryService(
                new BorrowOperation(books, loans, publisher, policies, clock),
                new ReturnOperation(books, loans, publisher, clock));
    }

    // T15
    @Test
    void studentGetsFourteenDayLoanAndSuccessObserversRun() {
        Book book = addBook("B-101");
        String receipt = library.borrow("B-101", "student-1", "student");

        assertEquals(BookStatus.BORROWED, book.status());
        assertEquals("student-1", book.borrowerId());
        assertEquals(LocalDate.of(2026, 12, 15), loans.records().getFirst().dueOn());
        assertTrue(receipt.contains("DUE=2026-12-15"));
        assertEquals(LibraryEvent.Type.BORROWED, audit.events().getFirst().type());
        assertEquals("student-1", sms.messages().getFirst().mobile());
    }

    // T16
    @Test
    void teacherGetsThirtyDayLoan() {
        addBook("B-102");
        library.borrow("B-102", "teacher-1", "TEACHER");
        assertEquals(LocalDate.of(2026, 12, 31), loans.records().getFirst().dueOn());
    }

    // T17
    @Test
    void rejectedBorrowDoesNotChangeStateRecordsOrSuccessEvents() {
        Book book = addBook("B-103");
        library.borrow("B-103", "student-1", "STUDENT");

        assertThrows(LibraryBusinessException.class,
                () -> library.borrow("B-103", "student-2", "STUDENT"));
        assertEquals(BookStatus.BORROWED, book.status());
        assertEquals("student-1", book.borrowerId());
        assertEquals(1, loans.records().size());
        assertEquals(1, audit.events().size());
        assertEquals(1, sms.messages().size());
    }

    // T18
    @Test
    void onlyBorrowedBookByCurrentPatronCanBeReturned() {
        Book book = addBook("B-104");
        assertThrows(LibraryBusinessException.class,
                () -> library.returnBook("B-104", "student-1"));
        assertEquals(0, audit.events().size());

        library.borrow("B-104", "student-1", "STUDENT");
        String receipt = library.returnBook("B-104", "student-1");
        assertEquals(BookStatus.AVAILABLE, book.status());
        assertEquals(LocalDate.of(2026, 12, 1), loans.records().getFirst().returnedOn());
        assertTrue(receipt.startsWith("RETURNED:B-104"));
        assertEquals(2, audit.events().size());
        assertEquals(LibraryEvent.Type.RETURNED, audit.events().get(1).type());
        assertEquals(2, sms.messages().size());

        assertThrows(LibraryBusinessException.class,
                () -> library.returnBook("B-104", "student-1"));
        assertEquals(2, audit.events().size());
    }

    private Book addBook(String id) {
        Book book = new Book(id, "测试图书 " + id);
        books.save(book);
        return book;
    }
}
