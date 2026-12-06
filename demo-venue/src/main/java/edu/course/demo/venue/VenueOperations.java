package edu.course.demo.venue;

/** 对外业务接口；JDK 动态代理按该接口对外提供增强对象。 */
public interface VenueOperations {
    String reserve(String activityId, String room, String leader);

    int getRegisteredCount();
}
