package edu.course.demo.library.state;

import edu.course.demo.library.exception.LibraryBusinessException;
import edu.course.demo.library.model.Book;
import edu.course.demo.library.model.BookStatus;

public final class AvailableState implements BookState {
    @Override
    public BookStatus status() {
        return BookStatus.AVAILABLE;
    }

    @Override
    public void borrow(Book book, String patronId) {
        book.transitionTo(new BorrowedState(), patronId);
    }

    @Override
    public void returnBook(Book book, String patronId) {
        throw new LibraryBusinessException("图书未借出，不能归还: " + book.id());
    }
}
