package edu.course.minispring.core.exception;

public final class DuplicateBeanDefinitionException extends MiniSpringException {
    public DuplicateBeanDefinitionException(String name) {
        super("Bean 名称重复注册: " + name);
    }
}
