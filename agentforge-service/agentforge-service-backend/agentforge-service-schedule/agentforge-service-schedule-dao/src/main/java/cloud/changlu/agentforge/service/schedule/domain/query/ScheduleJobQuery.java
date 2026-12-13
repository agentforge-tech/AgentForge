package cloud.changlu.agentforge.service.schedule.domain.query;

import lombok.Data;

import java.util.List;

@Data
public class ScheduleJobQuery {

    private Long id;
    private String aid;
    private Long taskId;
    private String userId;
    private List<String> aids;
    private String jobId;
    private String jobName;
    private Integer status;
    private List<Integer> statuses;
    private String startCycTime;
    private String endCycTime;
    private String timeField;
    private String startTime;
    private String endTime;
    private Integer limit;
}
