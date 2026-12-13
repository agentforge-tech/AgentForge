package cloud.changlu.agentforge.service.schedule.task;

import cloud.changlu.agentforge.service.schedule.service.IJobBuildService;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ScheduleJobBuildTask {

    @Autowired private IJobBuildService jobBuildService;

    @Scheduled(cron = "0 0 22 * * ?")
    public void buildNextDayJobs() {
        log.info("触发次日周期实例生成定时任务");
        int count = jobBuildService.buildNextDayInstances();
        log.info("定时生成次日周期实例完成, count={}", count);
    }
}
