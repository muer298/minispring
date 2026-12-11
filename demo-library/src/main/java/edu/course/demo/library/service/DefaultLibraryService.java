package edu.course.demo.library.service;

import edu.course.demo.library.api.LibraryOperations;
import edu.course.demo.library.model.LoanRecord;
import edu.course.minispring.core.annotation.Monitored;

import java.util.Objects;

/** B 的借还门面；C 的命令和代理均只面向 LibraryOperations。 */
public final class DefaultLibraryService implements LibraryOperations {
    private final BorrowOperation borrowOperation;
    private final ReturnOperation returnOperation;

    public DefaultLibraryService(BorrowOperation borrowOperation,
                                 ReturnOperation returnOperation) {
        this.borrowOperation = Objects.requireNonNull(borrowOperation, "borrowOperation");
        this.returnOperation = Objects.requireNonNull(returnOperation, "returnOperation");
    }

    @Monitored
    @Override
    public String borrow(String bookId, String patronId, String patronType) {
        LoanRecord record = borrowOperation.execute(bookId, patronId, patronType);
        return "BORROWED:" + record.bookId() + ":" + record.patronId()
                + ":DUE=" + record.dueOn();
    }

    @Monitored
    @Override
    public String returnBook(String bookId, String patronId) {
        LoanRecord record = returnOperation.execute(bookId, patronId, null);
        return "RETURNED:" + record.bookId() + ":" + record.patronId()
                + ":ON=" + record.returnedOn();
    }
}
