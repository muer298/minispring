package edu.course.minispring.tests.consistency;

import edu.course.minispring.core.annotation.Component;

import java.util.ArrayList;
import java.util.List;

/** 被扫描的普通组件：提供可观察的日志存储，用于验证扫描后的 DI 是否生效。 */
@Component
public final class AuditLog {
    private final List<String> entries = new ArrayList<>();

    public String add(String message) {
        entries.add(message);
        return "logged:" + message;
    }

    public int size() {
        return entries.size();
    }
}
