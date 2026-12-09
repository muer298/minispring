package edu.course.demo.library.event;

/** 观察者模式中的观察者。 */
public interface LibraryEventListener {
    void onEvent(LibraryEvent event);
}
