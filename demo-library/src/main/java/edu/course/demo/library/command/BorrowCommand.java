package edu.course.demo.library.command;

import edu.course.demo.library.api.LibraryOperations;

import java.util.Objects;

/**
 * 借书命令：封装一次借书请求，不直接操作 Book 或存储，只调用 {@link LibraryOperations}。
 * <p>
 * 设计模式：Command。对象不可变（final 字段 + 无 setter），可安全放入队列顺序执行。
 */
public final class BorrowCommand implements LibraryCommand {
    private final String bookId;
    private final String patronId;
    private final String patronType;

    public BorrowCommand(String bookId, String patronId, String patronType) {
        this.bookId = Objects.requireNonNull(bookId, "bookId");
        this.patronId = Objects.requireNonNull(patronId, "patronId");
        this.patronType = Objects.requireNonNull(patronType, "patronType");
    }

    @Override
    public String execute(LibraryOperations operations) {
        return operations.borrow(bookId, patronId, patronType);
    }

    @Override
    public String summary() {
        return toString();
    }

    public String bookId() {
        return bookId;
    }

    public String patronId() {
        return patronId;
    }

    public String patronType() {
        return patronType;
    }

    @Override
    public String toString() {
        return "BorrowCommand[" + bookId + " by " + patronId + "(" + patronType + ")]";
    }
}