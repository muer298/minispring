package edu.course.demo.library.service;

import edu.course.demo.library.event.LibraryEvent;
import edu.course.demo.library.event.SynchronousEventPublisher;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.model.LoanRecord;
import edu.course.demo.library.repository.InMemoryBookRepository;
import edu.course.demo.library.repository.InMemoryLoanRepository;

import java.time.Clock;
import java.time.LocalDate;

public final class ReturnOperation extends LibraryOperationTemplate<LoanRecord> {
    public ReturnOperation(InMemoryBookRepository books,
                           InMemoryLoanRepository loans,
                           SynchronousEventPublisher publisher) {
        this(books, loans, publisher, Clock.systemDefaultZone());
    }

    ReturnOperation(InMemoryBookRepository books,
                    InMemoryLoanRepository loans,
                    SynchronousEventPublisher publisher,
                    Clock clock) {
        super(books, loans, publisher, clock);
    }

    @Override
    protected LoanRecord apply(Book book, String patronId, String ignored, LocalDate today) {
        LoanRecord active = loans.requireActive(book.id(), patronId);
        book.returnBy(patronId);
        active.markReturned(today);
        return active;
    }

    @Override
    protected LibraryEvent successEvent(Book book, String patronId,
                                         LocalDate today, LoanRecord record) {
        return new LibraryEvent(LibraryEvent.Type.RETURNED, book.id(), patronId, today,
                "归还成功: " + book.title());
    }
}
