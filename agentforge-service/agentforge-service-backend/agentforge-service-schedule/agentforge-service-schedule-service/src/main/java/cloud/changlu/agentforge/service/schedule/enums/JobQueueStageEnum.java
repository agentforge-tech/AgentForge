package cloud.changlu.agentforge.service.schedule.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * schedule_job_queue 队列阶段枚举：描述实例在调度队列体系中的位置，与 schedule_job.status（实例生命周期）职责分离。
 *
 * <ul>
 *   <li>{@link #DB}：队列记录已落库，尚未进入内存队列（含入队失败等待延迟重试）；
 *   <li>{@link #INQUEUE}：已成功进入对应资源队列的内存队列；
 *   <li>{@link #SUBMITTED}：已由提交器确认受理至执行体系（executionMap 已注册）；
 *   <li>{@link #NORESOURCE}：提交时运行资源不足，挂起等待下次尝试（非失败、非终态）。
 * </ul>
 */
@Getter
@AllArgsConstructor
public enum JobQueueStageEnum {
    DB(0, "已落库待入队"),
    INQUEUE(1, "内存队列中"),
    SUBMITTED(2, "已提交执行"),
    NORESOURCE(3, "资源不足待重试");

    private final Integer code;
    private final String desc;

    public static JobQueueStageEnum getByCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (JobQueueStageEnum value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
