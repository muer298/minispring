package edu.course.demo.venue.components;

import edu.course.minispring.core.annotation.Component;

import java.util.ArrayList;
import java.util.List;

/** 扫描演示组件：纯存储，被 BookingService 通过构造器注入。 */
@Component
public final class BookingLog {
    private final List<String> entries = new ArrayList<>();

    public void add(String entry) {
        entries.add(entry);
    }

    public List<String> entries() {
        return List.copyOf(entries);
    }
}
