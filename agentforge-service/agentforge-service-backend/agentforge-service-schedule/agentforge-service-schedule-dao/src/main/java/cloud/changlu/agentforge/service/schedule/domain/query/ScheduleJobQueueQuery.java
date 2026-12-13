package cloud.changlu.agentforge.service.schedule.domain.query;

import lombok.Data;

import java.util.List;

/** schedule_job_queue 分页查询条件。 */
@Data
public class ScheduleJobQueueQuery {

    private Long id;
    private String aid;
    private List<String> aids;
    private Long taskId;
    private String jobId;
    private String queueResourceName;
    private Integer stage;
    private List<Integer> stages;
}
