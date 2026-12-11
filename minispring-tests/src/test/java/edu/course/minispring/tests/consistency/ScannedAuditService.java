package edu.course.minispring.tests.consistency;

import edu.course.minispring.core.annotation.Component;
import edu.course.minispring.core.annotation.Init;
import edu.course.minispring.core.annotation.Monitored;

import java.util.Objects;

/**
 * 被扫描的完整组件：同时具备构造器 DI、@Init 回调与 @Monitored 方法，
 * 用于验证扫描所得的 Bean 与显式注册 Bean 在创建流水线上行为一致。
 */
@Component
public final class ScannedAuditService implements AuditService {
    public static int initCount;
    public static int destroyCount;

    private final AuditLog log;

    public ScannedAuditService(AuditLog log) {
        this.log = Objects.requireNonNull(log, "log");
    }

    @Init
    public void initialize() {
        initCount++;
    }

    @Monitored
    @Override
    public String record(String message) {
        return log.add(message);
    }

    @Override
    public int count() {
        return log.size();
    }

    @edu.course.minispring.core.annotation.Destroy
    public void cleanup() {
        destroyCount++;
    }
}
