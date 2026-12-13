package cloud.changlu.agentforge.service.schedule.service;

import java.util.Collection;
import java.util.Map;

/** 宿主用户目录适配点，仅用于给调度任务展示用户名。 */
public interface ScheduleUserDirectory {

    Map<String, String> findUsernames(Collection<String> userIds);
}
