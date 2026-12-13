package cloud.changlu.agentforge.service.schedule.service;

import java.time.LocalDate;

public interface IJobBuildService {

    int buildImmediateInstances(Long taskId);

    int buildTaskInstances(Long taskId, LocalDate targetDate, boolean rebuild);

    int buildNextDayInstances();

    int buildTargetDayInstances(LocalDate targetDate);
}
