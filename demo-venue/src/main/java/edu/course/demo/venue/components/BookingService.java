package edu.course.demo.venue.components;

import edu.course.minispring.core.annotation.Component;
import edu.course.minispring.core.annotation.Init;
import edu.course.minispring.core.annotation.Monitored;

import java.util.Objects;

/** 扫描演示组件：构造器 DI + @Init + @Monitored，经真实 AOP 代理。 */
@Component
public final class BookingService implements BookingOperations {
    public static int initCount;

    private final BookingLog log;

    public BookingService(BookingLog log) {
        this.log = Objects.requireNonNull(log, "log");
    }

    @Init
    public void initialize() {
        initCount++;
    }

    @Monitored
    @Override
    public String book(String activity) {
        log.add(activity);
        return "已预约:" + activity;
    }

    @Override
    public int size() {
        return log.entries().size();
    }
}
