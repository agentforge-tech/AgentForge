package cloud.changlu.agentforge.service.schedule.domain.dto;

import lombok.Data;

/** 按 queue_resource_name 分组的各阶段队列深度统计。 */
@Data
public class ScheduleJobQueueSummaryDto {

    private String queueResourceName;
    private Integer total;
    private Integer dbCount;
    private Integer inQueueCount;
    private Integer submittedCount;
    private Integer noResourceCount;
}
