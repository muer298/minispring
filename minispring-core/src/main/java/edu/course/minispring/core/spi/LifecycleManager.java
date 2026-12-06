package edu.course.minispring.core.spi;

import edu.course.minispring.core.definition.BeanDefinition;

/**
 * B 负责实现：@Init/@Destroy、单例成功初始化顺序跟踪、逆序清理。
 * 约定：initialize 只在回调成功后跟踪单例；onCreationFailed 必须回滚跟踪，
 * 且某个销毁方法抛异常时 destroyAll 仍要继续清理其余单例。
 */
public interface LifecycleManager {
    void initialize(Object target, BeanDefinition definition);

    void onCreationFailed(Object target, BeanDefinition definition);

    void destroyAll();
}
