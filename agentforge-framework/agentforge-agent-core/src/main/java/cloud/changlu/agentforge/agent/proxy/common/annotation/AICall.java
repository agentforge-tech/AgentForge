package cloud.changlu.agentforge.agent.proxy.common.annotation;

import cloud.changlu.agentforge.agent.proxy.common.enums.TemplateRendererType;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AICall {
    String systemPrompt() default "";

    String question() default "";

    String jsonSchema() default ""; // 可选的JSON Schema，如果为空则自动生成

    TemplateRendererType rendererType() default TemplateRendererType.DEFAULT;

    // 重试相关参数
    int retryCount() default 3; // 重试次数，默认3次

    long retryInterval() default 1000; // 重试间隔时间(毫秒)，默认1秒
}
