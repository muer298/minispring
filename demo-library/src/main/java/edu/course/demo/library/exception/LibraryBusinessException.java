package edu.course.demo.library.exception;

/** 可预期的图书业务规则拒绝，不表示系统故障。 */
public final class LibraryBusinessException extends RuntimeException {
    public LibraryBusinessException(String message) {
        super(message);
    }
}
