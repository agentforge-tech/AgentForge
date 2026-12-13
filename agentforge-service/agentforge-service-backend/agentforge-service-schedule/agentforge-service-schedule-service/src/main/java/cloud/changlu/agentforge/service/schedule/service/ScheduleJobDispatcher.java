package cloud.changlu.agentforge.service.schedule.service;

import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;

/** Dispatches a due schedule instance to the host runtime. */
public interface ScheduleJobDispatcher {

    void dispatch(ScheduleJobPojo job);
}
