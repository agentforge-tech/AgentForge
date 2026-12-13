package cloud.changlu.agentforge.service.schedule.domain.vo;

import cloud.changlu.agentforge.service.schedule.enums.JobStatusEnum;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;

@Data
public class ScheduleJobVo {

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
    private String jobName;
    private String taskName;
    private String cycTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date execStartTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date execEndTime;

    private Integer status;
    private String statusDesc;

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
