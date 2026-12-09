package edu.course.demo.library.model;

import edu.course.demo.library.exception.LibraryBusinessException;

import java.util.Locale;

public enum PatronType {
    STUDENT,
    TEACHER;

    public static PatronType parse(String value) {
        if (value == null || value.isBlank()) {
            throw new LibraryBusinessException("借阅人类型不能为空");
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            throw new LibraryBusinessException("不支持的借阅人类型: " + value);
        }
    }
}
