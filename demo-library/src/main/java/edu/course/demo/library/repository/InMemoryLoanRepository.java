package edu.course.demo.library.repository;

import edu.course.demo.library.exception.LibraryBusinessException;
import edu.course.demo.library.model.LoanRecord;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class InMemoryLoanRepository {
    private final List<LoanRecord> records = new ArrayList<>();

    public void add(LoanRecord record) {
        Objects.requireNonNull(record, "record");
        ensureNoActiveForBook(record.bookId());
        records.add(record);
    }

    public void ensureNoActiveForBook(String bookId) {
        if (records.stream().anyMatch(existing -> existing.bookId().equals(bookId) && existing.active())) {
            throw new LibraryBusinessException("图书已有未归还记录: " + bookId);
        }
    }

    public LoanRecord requireActive(String bookId, String patronId) {
        return records.stream()
                .filter(record -> record.active()
                        && record.bookId().equals(bookId)
                        && record.patronId().equals(patronId))
                .findFirst()
                .orElseThrow(() -> new LibraryBusinessException(
                        "未找到该借阅人的有效借阅记录: " + bookId));
    }

    public List<LoanRecord> records() {
        return List.copyOf(records);
    }
}
