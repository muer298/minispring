package edu.course.demo.library.state;

import edu.course.demo.library.exception.LibraryBusinessException;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.model.BookStatus;

public final class BorrowedState implements BookState {
    @Override
    public BookStatus status() {
        return BookStatus.BORROWED;
    }

    @Override
    public void borrow(Book book, String patronId) {
        throw new LibraryBusinessException("图书已借出，不能重复借阅: " + book.id());
    }

    @Override
    public void returnBook(Book book, String patronId) {
        if (!patronId.equals(book.borrowerId())) {
            throw new LibraryBusinessException("只有当前借阅人可以归还图书: " + book.id());
        }
        book.transitionTo(new AvailableState(), null);
    }
}
