package edu.course.minispring.core.context;

/** 只读统计快照；C 的 MetricsBeanFactory 负责产生真实数值。 */
public record BeanAccessStats(long totalRequests, long successfulRequests, long failedRequests) {
    public static final BeanAccessStats EMPTY = new BeanAccessStats(0, 0, 0);

    public BeanAccessStats {
        if (totalRequests < 0 || successfulRequests < 0 || failedRequests < 0) {
            throw new IllegalArgumentException("访问统计不能为负数");
        }
        if (totalRequests != successfulRequests + failedRequests) {
            throw new IllegalArgumentException("totalRequests 必须等于 successfulRequests + failedRequests");
        }
    }
}
