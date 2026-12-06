package edu.course.minispring.core.exception;

/** 框架对外抛出的异常基类，便于调用方统一识别。 */
public class MiniSpringException extends RuntimeException {
    public MiniSpringException(String message) {
        super(message);
    }

    public MiniSpringException(String message, Throwable cause) {
        super(message, cause);
    }
}
