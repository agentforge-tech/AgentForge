package cloud.changlu.agentforge.service.schedule.domain.req;

import lombok.Data;

@Data
public class ScheduleTaskPageReq {

    private Integer currentPage = 1;
    private Integer pageSize = 10;
    private String aid;
    private String userId;
    private String taskName;

    /** 提交时间范围起始值，格式 yyyy-MM-dd HH:mm:ss，包含。 */
    private String startCommitTime;

    /** 提交时间范围结束值，格式 yyyy-MM-dd HH:mm:ss，包含。 */
    private String endCommitTime;
}
