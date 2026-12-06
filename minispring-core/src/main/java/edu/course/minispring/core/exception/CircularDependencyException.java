package edu.course.minispring.core.exception;

import java.util.List;

public final class CircularDependencyException extends MiniSpringException {
    public CircularDependencyException(List<String> path) {
        super("检测到构造器循环依赖: " + String.join(" -> ", path));
    }
}
