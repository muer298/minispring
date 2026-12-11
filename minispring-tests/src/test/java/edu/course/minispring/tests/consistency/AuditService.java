package edu.course.minispring.tests.consistency;

/** 被增强服务的接口：真实 AOP 只代理实现了接口的 @Monitored 类。 */
public interface AuditService {
    String record(String message);

    int count();
}
