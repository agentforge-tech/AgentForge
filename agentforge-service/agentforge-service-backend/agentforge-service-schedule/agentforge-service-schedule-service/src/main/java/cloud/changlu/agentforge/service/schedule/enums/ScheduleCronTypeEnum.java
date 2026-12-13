package cloud.changlu.agentforge.service.schedule.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ScheduleCronTypeEnum {
    QUARTZ(1, "QUARTZ");

    private final Integer code;
    private final String desc;

    public static ScheduleCronTypeEnum getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ScheduleCronTypeEnum value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
