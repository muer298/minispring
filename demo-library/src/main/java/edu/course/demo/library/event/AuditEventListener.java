package edu.course.demo.library.event;

import java.util.ArrayList;
import java.util.List;

/** 内存审计监听器，保留可测试、可演示的同步事件证据。 */
public final class AuditEventListener implements LibraryEventListener {
    private final List<LibraryEvent> events = new ArrayList<>();

    @Override
    public void onEvent(LibraryEvent event) {
        events.add(event);
    }

    public List<LibraryEvent> events() {
        return List.copyOf(events);
    }
}
