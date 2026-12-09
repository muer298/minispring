package edu.course.demo.library.model;

import edu.course.demo.library.state.AvailableState;
import edu.course.demo.library.state.BookState;

import java.util.Objects;

/** 图书聚合；行为委托给当前状态对象，外部不能直接改状态字段。 */
public final class Book {
    private final String id;
    private final String title;
    private BookState state = new AvailableState();
    private String borrowerId;

    public Book(String id, String title) {
        this.id = requireText(id, "图书编号");
        this.title = requireText(title, "书名");
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public BookStatus status() {
        return state.status();
    }

    public String borrowerId() {
        return borrowerId;
    }

    public void borrowBy(String patronId) {
        state.borrow(this, requireText(patronId, "借阅人编号"));
    }

    public void returnBy(String patronId) {
        state.returnBook(this, requireText(patronId, "借阅人编号"));
    }

    /** 仅供状态对象完成状态迁移。业务服务不应直接调用。 */
    public void transitionTo(BookState nextState, String nextBorrowerId) {
        this.state = Objects.requireNonNull(nextState, "nextState");
        this.borrowerId = nextBorrowerId;
    }

    private static String requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        return value.trim();
    }
}
