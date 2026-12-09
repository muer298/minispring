package edu.course.demo.library.service;

import edu.course.demo.library.event.LibraryEvent;
import edu.course.demo.library.event.SynchronousEventPublisher;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.repository.InMemoryBookRepository;
import edu.course.demo.library.repository.InMemoryLoanRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;

/**
 * 模板方法：统一执行参数校验、加载图书、业务扩展点、同步事件发布。
 * 借阅和归还子类分别实现 apply 与 successEvent，不复制主流程。
 */
public abstract class LibraryOperationTemplate<R> {
    protected final InMemoryLoanRepository loans;
    private final InMemoryBookRepository books;
    private final SynchronousEventPublisher publisher;
    private final Clock clock;

    protected LibraryOperationTemplate(InMemoryBookRepository books,
                                       InMemoryLoanRepository loans,
                                       SynchronousEventPublisher publisher,
                                       Clock clock) {
        this.books = Objects.requireNonNull(books, "books");
        this.loans = Objects.requireNonNull(loans, "loans");
        this.publisher = Objects.requireNonNull(publisher, "publisher");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public final R execute(String bookId, String patronId, String patronType) {
        String validBookId = requireText(bookId, "图书编号");
        String validPatronId = requireText(patronId, "借阅人编号");
        Book book = books.require(validBookId);
        LocalDate today = LocalDate.now(clock);
        R result = apply(book, validPatronId, patronType, today);
        publisher.publish(successEvent(book, validPatronId, today, result));
        return result;
    }

    protected abstract R apply(Book book, String patronId, String patronType, LocalDate today);

    protected abstract LibraryEvent successEvent(Book book, String patronId,
                                                  LocalDate today, R result);

    protected static String requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        return value.trim();
    }
}
