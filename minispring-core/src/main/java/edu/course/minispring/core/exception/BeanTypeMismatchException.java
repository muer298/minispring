package edu.course.minispring.core.exception;

public final class BeanTypeMismatchException extends MiniSpringException {
    public BeanTypeMismatchException(Class<?> requestedType, String beanName, Object actual) {
        super("Bean '" + beanName + "' 的实际对象类型 " + actual.getClass().getName()
                + " 不能转换为请求类型 " + requestedType.getName()
                + "（若该 Bean 已被接口代理，请按业务接口类型获取）");
    }
}
