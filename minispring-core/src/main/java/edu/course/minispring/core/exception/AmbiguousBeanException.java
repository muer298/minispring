package edu.course.minispring.core.exception;

import java.util.List;

public final class AmbiguousBeanException extends MiniSpringException {
    public AmbiguousBeanException(Class<?> requiredType, List<String> candidateNames) {
        super("类型 " + requiredType.getName() + " 存在多个候选 Bean: " + candidateNames
                + "；请使用 @Qualifier 精确指定名称");
    }
}
