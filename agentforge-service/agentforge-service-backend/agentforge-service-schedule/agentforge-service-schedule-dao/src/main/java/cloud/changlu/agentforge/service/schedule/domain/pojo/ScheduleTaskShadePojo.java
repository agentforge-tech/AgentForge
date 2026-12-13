package cloud.changlu.agentforge.service.schedule.domain.pojo;

import cloud.changlu.agentforge.service.schedule.common.BaseEntity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.util.Date;

@Data
@Builder
@EqualsAndHashCode(callSuper = false)
@NoArgsConstructor
@AllArgsConstructor
public class ScheduleTaskShadePojo extends BaseEntity {

    private Long id;
    private Long taskId;

    /** 任务类型：1=Agent，见 ScheduleTaskTypeEnum。 */
    private Integer taskType;

    /** 任务执行配置 JSON，结构由 taskType 决定；AGENT 类型为 {aid, pointDesc}。 */
    private String taskConf;

    /** Agent 唯一标识，task_conf.aid 的可索引冗余列。 */
    private String aid;

    private String taskName;
    private String userId;
    private String scheduleConf;
    private Integer scheduleType;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date commitTime;

    private Integer isDeleted;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date modifyTime;
}
