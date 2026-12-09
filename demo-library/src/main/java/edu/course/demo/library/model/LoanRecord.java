package edu.course.demo.library.model;

import java.time.LocalDate;
import java.util.Objects;

/** 一次借阅记录；归还时只补充 returnedOn，不覆盖原借期。 */
public final class LoanRecord {
    private final String bookId;
    private final String patronId;
    private final PatronType patronType;
    private final LocalDate borrowedOn;
    private final LocalDate dueOn;
    private LocalDate returnedOn;

    public LoanRecord(String bookId, String patronId, PatronType patronType,
                      LocalDate borrowedOn, LocalDate dueOn) {
        this.bookId = Objects.requireNonNull(bookId, "bookId");
        this.patronId = Objects.requireNonNull(patronId, "patronId");
        this.patronType = Objects.requireNonNull(patronType, "patronType");
        this.borrowedOn = Objects.requireNonNull(borrowedOn, "borrowedOn");
        this.dueOn = Objects.requireNonNull(dueOn, "dueOn");
    }

    public String bookId() { return bookId; }
    public String patronId() { return patronId; }
    public PatronType patronType() { return patronType; }
    public LocalDate borrowedOn() { return borrowedOn; }
    public LocalDate dueOn() { return dueOn; }
    public LocalDate returnedOn() { return returnedOn; }
    public boolean active() { return returnedOn == null; }

    public void markReturned(LocalDate date) {
        if (returnedOn != null) {
            throw new IllegalStateException("借阅记录已归还: " + bookId);
        }
        returnedOn = Objects.requireNonNull(date, "date");
    }
}
