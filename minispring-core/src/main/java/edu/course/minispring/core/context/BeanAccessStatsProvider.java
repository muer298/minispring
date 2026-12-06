package edu.course.minispring.core.context;

/** C 的 MetricsBeanFactory 同时实现 BeanFactory 和本接口，Context 通过它暴露快照。 */
public interface BeanAccessStatsProvider {
    BeanAccessStats snapshot();
}
