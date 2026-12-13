package cloud.changlu.agentforge.service.schedule.domain.req;

import lombok.Data;

@Data
public class ScheduleTaskUpsertReq {

    private Long id;
    private String aid;
    private String taskName;
    private String pointDesc;
    private String scheduleConf;
    private Integer scheduleType;
}
