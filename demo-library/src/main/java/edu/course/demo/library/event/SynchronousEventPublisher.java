package edu.course.demo.library.event;

import java.util.List;

/** 观察者模式中的主题；按固定顺序同步通知审计与短信监听器。 */
public final class SynchronousEventPublisher {
    private final List<LibraryEventListener> listeners;

    public SynchronousEventPublisher(AuditEventListener audit,
                                     NotificationEventListener notification) {
        listeners = List.of(audit, notification);
    }

    public void publish(LibraryEvent event) {
        listeners.forEach(listener -> listener.onEvent(event));
    }
}
