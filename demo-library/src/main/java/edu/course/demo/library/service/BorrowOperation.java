package edu.course.demo.library.service;

import edu.course.demo.library.event.LibraryEvent;
import edu.course.demo.library.event.SynchronousEventPublisher;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.model.LoanRecord;
import edu.course.demo.library.model.PatronType;
import edu.course.demo.library.repository.InMemoryBookRepository;
import edu.course.demo.library.repository.InMemoryLoanRepository;
import edu.course.demo.library.strategy.LoanPolicy;
import edu.course.demo.library.strategy.LoanPolicyResolver;

import java.time.Clock;
import java.time.LocalDate;

public final class BorrowOperation extends LibraryOperationTemplate<LoanRecord> {
    private final LoanPolicyResolver policies;

    public BorrowOperation(InMemoryBookRepository books,
                           InMemoryLoanRepository loans,
                           SynchronousEventPublisher publisher,
                           LoanPolicyResolver policies) {
        this(books, loans, publisher, policies, Clock.systemDefaultZone());
    }

    BorrowOperation(InMemoryBookRepository books,
                    InMemoryLoanRepository loans,
                    SynchronousEventPublisher publisher,
                    LoanPolicyResolver policies,
                    Clock clock) {
        super(books, loans, publisher, clock);
        this.policies = policies;
    }

    @Override
    protected LoanRecord apply(Book book, String patronId, String patronType, LocalDate today) {
        PatronType type = PatronType.parse(patronType);
        LoanPolicy policy = policies.resolve(type);
        // 所有可预期拒绝都发生在状态迁移、写记录和发事件之前。
        loans.ensureNoActiveForBook(book.id());
        book.borrowBy(patronId);
        LoanRecord record = new LoanRecord(book.id(), patronId, type,
                today, today.plusDays(policy.loanDays()));
        loans.add(record);
        return record;
    }

    @Override
    protected LibraryEvent successEvent(Book book, String patronId,
                                         LocalDate today, LoanRecord record) {
        return new LibraryEvent(LibraryEvent.Type.BORROWED, book.id(), patronId, today,
                "借阅成功: " + book.title() + "，应还日期 " + record.dueOn());
    }
}
