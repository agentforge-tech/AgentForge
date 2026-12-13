package cloud.changlu.agentforge.service.schedule.domain.vo;

import cloud.changlu.agentforge.service.schedule.enums.JobStatusEnum;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;

/** 周期实例详情：在基础属性之外补充实例名称（job_name）与所属任务名称。 */
@Data
public class ScheduleJobDetailVo {

    private static final DateTimeFormatter CYC_TIME_SOURCE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter CYC_TIME_TARGET_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy年MM月dd日 HH时mm分");

    private Long id;
    private String aid;
    private Long taskId;
    private String userId;
    private String jobId;
    private String applicationId;

    /** 实例名称，对应 schedule_job.job_name。 */
    private String jobName;

    /** 所属任务名称，来自 schedule_task_shade.task_name。 */
    private String taskName;

    private String cycTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date execStartTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date execEndTime;

    private Integer status;
    private String statusDesc;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    public void setCycTime(String cycTime) {
        this.cycTime = formatCycTime(cycTime);
    }

    public void setStatus(Integer status) {
        this.status = status;
        JobStatusEnum statusEnum = JobStatusEnum.getByCode(status);
        this.statusDesc = statusEnum == null ? null : statusEnum.getDesc();
    }

    private String formatCycTime(String cycTime) {
        if (cycTime == null || cycTime.trim().isEmpty()) {
            return cycTime;
        }
        try {
            return LocalDateTime.parse(cycTime, CYC_TIME_SOURCE_FORMATTER)
                    .format(CYC_TIME_TARGET_FORMATTER);
        } catch (DateTimeParseException e) {
            return cycTime;
        }
    }
}
