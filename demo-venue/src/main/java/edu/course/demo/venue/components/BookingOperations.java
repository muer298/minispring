package edu.course.demo.venue.components;

/** 扫描演示组件的接口：真实 AOP 只增强实现了接口的 @Monitored 类。 */
public interface BookingOperations {
    String book(String activity);

    int size();
}
