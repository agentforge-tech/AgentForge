package cloud.changlu.agentforge.service.schedule.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ScheduleTypeEnum {
    T_PLUS_1(0, "T+1生成"),
    IMMEDIATE(1, "立即生成");

    private final Integer code;
    private final String desc;

    public static ScheduleTypeEnum getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ScheduleTypeEnum value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
