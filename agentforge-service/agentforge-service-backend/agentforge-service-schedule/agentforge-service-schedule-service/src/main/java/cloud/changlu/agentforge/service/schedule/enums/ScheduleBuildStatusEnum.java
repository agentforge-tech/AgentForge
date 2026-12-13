package cloud.changlu.agentforge.service.schedule.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ScheduleBuildStatusEnum {
    BUILDING(1, "构建中"),
    BUILD_SUCCESS(2, "构建成功"),
    BUILD_FAILED(3, "构建失败");

    private final Integer code;
    private final String desc;
}
