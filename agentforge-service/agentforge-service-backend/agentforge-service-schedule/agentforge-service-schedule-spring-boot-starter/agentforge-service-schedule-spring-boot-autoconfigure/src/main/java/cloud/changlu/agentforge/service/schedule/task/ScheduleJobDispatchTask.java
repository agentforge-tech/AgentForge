package cloud.changlu.agentforge.service.schedule.task;

import cloud.changlu.agentforge.service.schedule.runtime.ScheduleRuntimeProperties;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobService;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;

@Slf4j
@Component
public class ScheduleJobDispatchTask {

    @Autowired private IScheduleJobService scheduleJobService;

    @Autowired private ScheduleRuntimeProperties runtimeProperties;

    @Value("${agent.schedule.dispatch-fixed-delay-ms:1000}")
    private long fixedDelayMs;

    @PostConstruct
    public void init() {
        log.info("ScheduleJobDispatchTask initialized, fixedDelayMs={}", fixedDelayMs);
    }

    @Scheduled(fixedDelayString = "${agent.schedule.dispatch-fixed-delay-ms:1000}")
    public void dispatchDueJobs() {
        // 通过 EnvironmentContext 获取开关状态
        if (!runtimeProperties.isDispatchEnabled()) {
            log.debug("Schedule dispatch is disabled, skipping this execution");
            return;
        }
        log.info("触发周期实例分发定时任务");
        scheduleJobService.dispatchDueJobs();
        log.info("周期实例分发定时任务执行结束");
    }
}
