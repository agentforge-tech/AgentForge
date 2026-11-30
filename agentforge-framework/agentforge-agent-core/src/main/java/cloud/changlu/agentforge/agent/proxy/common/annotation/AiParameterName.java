package cloud.changlu.agentforge.agent.proxy.common.annotation;

import java.lang.annotation.*;

@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface AiParameterName {
    String value();
}
