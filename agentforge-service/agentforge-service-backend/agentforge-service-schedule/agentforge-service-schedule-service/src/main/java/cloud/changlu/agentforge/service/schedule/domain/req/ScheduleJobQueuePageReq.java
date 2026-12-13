package cloud.changlu.agentforge.service.schedule.domain.req;

import lombok.Data;

/** 调度任务队列分页查询请求。 */
@Data
public class ScheduleJobQueuePageReq {

    private Integer currentPage = 1;
    private Integer pageSize = 10;
    private String jobId;
    private String queueResourceName;
    private Integer stage;
}
