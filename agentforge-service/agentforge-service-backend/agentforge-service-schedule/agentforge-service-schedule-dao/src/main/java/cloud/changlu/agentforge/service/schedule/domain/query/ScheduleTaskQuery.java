package cloud.changlu.agentforge.service.schedule.domain.query;

import lombok.Data;

import java.util.List;

@Data
public class ScheduleTaskQuery {

    private Long id;
    private Long taskId;
    private String aid;
    private String userId;
    private List<String> aids;
    private String taskName;
    private String startCommitTime;
    private String endCommitTime;
}
