package edu.course.minispring.core;

/**
 * Bean 的作用域。注意：这里的 singleton/prototype 是容器作用域，
 * 不是 GoF Singleton / Prototype 模式。
 */
public enum ScopeType {
    SINGLETON,
    PROTOTYPE
}
