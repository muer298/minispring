package edu.course.demo.library.repository;

import edu.course.demo.library.exception.LibraryBusinessException;
import edu.course.demo.library.model.Book;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class InMemoryBookRepository {
    private final Map<String, Book> books = new LinkedHashMap<>();

    public void save(Book book) {
        Objects.requireNonNull(book, "book");
        if (books.putIfAbsent(book.id(), book) != null) {
            throw new LibraryBusinessException("图书编号已存在: " + book.id());
        }
    }

    public Book require(String bookId) {
        Book book = books.get(bookId);
        if (book == null) {
            throw new LibraryBusinessException("图书不存在: " + bookId);
        }
        return book;
    }
}
