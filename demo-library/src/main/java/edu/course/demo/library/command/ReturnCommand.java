package edu.course.demo.library.command;

import edu.course.demo.library.api.LibraryOperations;

import java.util.Objects;

/**
 * 归还命令：封装一次归还请求，不直接操作 Book 或存储，只调用 {@link LibraryOperations}。
 * <p>
 * 设计模式：Command。对象不可变，放入顺序队列后由 {@link CommandExecutor} 逐个执行。
 */
public final class ReturnCommand implements LibraryCommand {
    private final String bookId;
    private final String patronId;

    public ReturnCommand(String bookId, String patronId) {
        this.bookId = Objects.requireNonNull(bookId, "bookId");
        this.patronId = Objects.requireNonNull(patronId, "patronId");
    }

    @Override
    public String execute(LibraryOperations operations) {
        return operations.returnBook(bookId, patronId);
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

    @Override
    public String toString() {
        return "ReturnCommand[" + bookId + " by " + patronId + "]";
    }
}