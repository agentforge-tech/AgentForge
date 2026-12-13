package cloud.changlu.agentforge.service.schedule.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum FinishedStatus {
    SUBMIT_FAILED(JobStatusEnum.SUBMIT_FAILED.getCode(), "提交失败"),
    RUN_SUCCESS(JobStatusEnum.RUN_SUCCESS.getCode(), "运行完成"),
    RUN_FAILED(JobStatusEnum.RUN_FAILED.getCode(), "运行失败"),
    RUN_FAILED_SERVER_DOWN(JobStatusEnum.RUN_FAILED_SERVER_DOWN.getCode(), "运行失败-服务重启");

    private final Integer code;
    private final String desc;

    public static boolean contains(Integer code) {
        return Arrays.stream(values()).anyMatch(item -> item.code.equals(code));
    }
}
