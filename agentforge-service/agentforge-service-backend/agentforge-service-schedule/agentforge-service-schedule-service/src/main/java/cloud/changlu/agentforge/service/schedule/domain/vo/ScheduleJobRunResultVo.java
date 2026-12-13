package cloud.changlu.agentforge.service.schedule.domain.vo;

import cloud.changlu.agentforge.service.schedule.enums.ScheduleRunState;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ScheduleJobRunResultVo {

    /** Agent对话返回结果 */
    private String res;

    /** 本次运行关联会话ID */
    private String sessionId;

    /** 业务运行状态 */
    private ScheduleRunState state;

    /** 业务运行状态编码 */
    public Integer getStateCode() {
        return state == null ? null : state.getCode();
    }

    /** 业务运行状态描述 */
    public String getStateDesc() {
        return state == null ? null : state.getDesc();
    }
}
