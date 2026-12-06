package edu.course.minispring.core.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 进阶选做：限定目录扫描使用的类标记。
 * 基础方案不要求使用它；扫描只增加一种 BeanDefinition 来源，不改变创建流程。
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Component {
}
