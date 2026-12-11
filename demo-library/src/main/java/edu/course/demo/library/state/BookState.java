package edu.course.demo.library.state;

import edu.course.demo.library.model.Book;
import edu.course.demo.library.model.BookStatus;

/** 状态模式：不同状态对象决定借阅和归还是否合法以及如何迁移。 */
public interface BookState {
    BookStatus status();

    void borrow(Book book, String patronId);

    void returnBook(Book book, String patronId);
}
