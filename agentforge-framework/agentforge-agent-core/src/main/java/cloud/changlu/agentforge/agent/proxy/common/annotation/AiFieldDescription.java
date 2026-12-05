package cloud.changlu.agentforge.agent.proxy.common.annotation;

import java.lang.annotation.*;

/** 用于描述返回对象字段的含义，帮助AI理解字段的用途 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AiFieldDescription {
    String value(); // 字段描述

    String example() default ""; // 可选的示例值

    boolean required() default true; // 是否必需
}
