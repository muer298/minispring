package edu.course.demo.library.event;

import java.time.LocalDate;
import java.util.Objects;

public record LibraryEvent(Type type, String bookId, String patronId,
                           LocalDate occurredOn, String detail) {
    public LibraryEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(bookId, "bookId");
        Objects.requireNonNull(patronId, "patronId");
        Objects.requireNonNull(occurredOn, "occurredOn");
        Objects.requireNonNull(detail, "detail");
    }

    public enum Type {
        BORROWED,
        RETURNED
    }
}
