package cloud.changlu.agentforge.service.schedule.domain.req;

import lombok.Data;

import java.util.List;

@Data
public class ScheduleJobPageReq {

    private Integer currentPage = 1;
    private Integer pageSize = 10;
    private String aid;
    private String userId;
    private String jobname;
    private Long taskId;
    private Integer status;
    private List<Integer> statuses;
    private String startCycTime;
    private String endCycTime;

    /** 时间筛选字段：cycTime（计划时间）、execStartTime（开始时间）、execEndTime（结束时间）。 */
    private String timeField;

    /** 时间范围起始值，格式 yyyy-MM-dd HH:mm:ss，包含。 */
    private String startTime;

    /** 时间范围结束值，格式 yyyy-MM-dd HH:mm:ss，包含。 */
    private String endTime;
}
