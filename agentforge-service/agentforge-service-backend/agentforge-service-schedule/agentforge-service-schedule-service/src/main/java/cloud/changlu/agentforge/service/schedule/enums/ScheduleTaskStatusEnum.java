package cloud.changlu.agentforge.service.schedule.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ScheduleTaskStatusEnum {
    NORMAL(0, "正常"),
    FROZEN(1, "冻结");

    private final Integer code;
    private final String desc;

    public static ScheduleTaskStatusEnum getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ScheduleTaskStatusEnum value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
