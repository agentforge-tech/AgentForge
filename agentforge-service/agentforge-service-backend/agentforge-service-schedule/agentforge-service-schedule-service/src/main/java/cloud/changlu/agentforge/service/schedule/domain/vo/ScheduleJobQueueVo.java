package cloud.changlu.agentforge.service.schedule.domain.vo;

import cloud.changlu.agentforge.service.schedule.enums.JobQueueStageEnum;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

/** schedule_job_queue 队列表展示 VO。 */
@Data
public class ScheduleJobQueueVo {

    private Long id;
    private String jobId;
    private String queueResourceName;
    private Long taskId;
    private String taskName;
    private String aid;
    private Integer stage;
    private String stageDesc;
    private Integer retryCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date nextRetryTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date modifyTime;

    public void setStage(Integer stage) {
        this.stage = stage;
        JobQueueStageEnum stageEnum = JobQueueStageEnum.getByCode(stage);
        this.stageDesc = stageEnum == null ? null : stageEnum.getDesc();
    }
}
