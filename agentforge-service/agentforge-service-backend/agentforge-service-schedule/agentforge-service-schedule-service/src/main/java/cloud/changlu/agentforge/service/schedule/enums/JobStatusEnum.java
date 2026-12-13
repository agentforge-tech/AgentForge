package cloud.changlu.agentforge.service.schedule.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum JobStatusEnum {
    WAIT_SUBMIT(0, "等待提交"),
    // ENQUEUE_SUCCESS(1, "入队成功")  —— 已移除：队列环节状态移交 schedule_job_queue.stage，code=1 不再复用
    SUBMITTING(2, "提交中"),
    SUBMIT_FAILED(6, "提交失败"),
    SUBMIT_SUCCESS(3, "提交成功"),
    RUNNING(4, "运行中"),
    RUN_SUCCESS(5, "运行完成"),
    RUN_FAILED(7, "运行失败"),
    FROZEN(8, "已冻结"),
    RUN_FAILED_SERVER_DOWN(9, "运行失败-服务重启");

    private final Integer code;
    private final String desc;

    public static JobStatusEnum getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (JobStatusEnum value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }

    public static boolean canRerun(Integer code) {
        return Arrays.asList(
                        RUN_SUCCESS.getCode(),
                        RUN_FAILED.getCode(),
                        RUN_FAILED_SERVER_DOWN.getCode(),
                        FROZEN.getCode())
                .contains(code);
    }
}
