package edu.course.minispring.core.exception;

public final class BeanCreationException extends MiniSpringException {
    public BeanCreationException(String beanName, String detail) {
        super("创建 Bean '" + beanName + "' 失败: " + detail);
    }

    public BeanCreationException(String beanName, String detail, Throwable cause) {
        super("创建 Bean '" + beanName + "' 失败: " + detail, cause);
    }
}
