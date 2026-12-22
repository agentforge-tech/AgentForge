package cloud.changlu.agentforge.service.schedule.domain.vo;

import cloud.changlu.agentforge.service.schedule.domain.model.ScheduleConfModel;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.util.Date;

@Data
public class ScheduleTaskVo {

    private Long id;
    private Long taskId;
    private String aid;
    private String taskName;
    private String userId;
    private String username;
    private String pointDesc;
    private String taskConf;
    private Long modelId;
    private Long workspaceId;
    private String scheduleConf;
    private Integer scheduleType;
    private Integer isCommit;
    private ScheduleConfModel scheduleConfObj;

    /** 按服务端 Quartz 规则计算的下一次计划执行时间。 */
    private String nextExecutionTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date commitTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date modifyTime;
}
