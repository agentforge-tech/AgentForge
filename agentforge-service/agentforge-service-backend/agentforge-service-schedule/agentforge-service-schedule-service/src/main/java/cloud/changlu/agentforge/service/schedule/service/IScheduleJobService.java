package cloud.changlu.agentforge.service.schedule.service;

import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleJobPageReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobDetailVo;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobVo;

import java.util.List;

public interface IScheduleJobService {

    PageResult<List<ScheduleJobVo>> pageJobs(ScheduleJobPageReq req);

    /** 查询单个周期实例的基础属性，供实例详情侧栏展示。 */
    ScheduleJobDetailVo getJobDetail(Long id);

    Integer rerunJob(Long id);

    void dispatchDueJobs();

    String getJobLogInfo(String jobId);
}
