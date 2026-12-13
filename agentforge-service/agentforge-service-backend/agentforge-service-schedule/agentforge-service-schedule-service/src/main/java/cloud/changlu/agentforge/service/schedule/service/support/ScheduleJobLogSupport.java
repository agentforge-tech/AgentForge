package cloud.changlu.agentforge.service.schedule.service.support;

import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobExpandMapper;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobMapper;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobExpandPojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.enums.JobStatusEnum;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

@Component
@Slf4j
public class ScheduleJobLogSupport {

    @Autowired private ScheduleJobExpandMapper scheduleJobExpandMapper;

    @Autowired private ScheduleJobMapper scheduleJobMapper;

    public void appendExpandLog(ScheduleJobPojo job, JobStatusEnum statusEnum, String logInfo) {
        upsertExpandLog(job, statusEnum, logInfo, null, null);
    }

    public int updateJobStatus(
            ScheduleJobPojo job,
            List<Integer> fromStatuses,
            JobStatusEnum jobToStatus,
            Date execStartTime,
            Date execEndTime) {
        updateApplicationIdIfPresent(job);
        ScheduleJobPojo current = scheduleJobMapper.selectById(job.getId());
        Integer currentStatus = current == null ? null : current.getStatus();
        logStatusChange(
                "准备更新任务状态", job.getJobId(), currentStatus, jobToStatus.getCode(), fromStatuses);
        if (execStartTime != null || execEndTime != null) {
            int updated =
                    scheduleJobMapper.updateStatusAndTimesCas(
                            job.getId(),
                            fromStatuses,
                            jobToStatus.getCode(),
                            execStartTime,
                            execEndTime);
            logStatusChange(
                    "任务状态更新结果",
                    job.getJobId(),
                    currentStatus,
                    jobToStatus.getCode(),
                    fromStatuses,
                    updated);
            return updated;
        }
        int updated =
                scheduleJobMapper.updateStatusCas(job.getId(), fromStatuses, jobToStatus.getCode());
        logStatusChange(
                "任务状态更新结果",
                job.getJobId(),
                currentStatus,
                jobToStatus.getCode(),
                fromStatuses,
                updated);
        return updated;
    }

    /** 受理成功后回写运行会话标识（applicationId 挂 JobClient，避免副作用修改 POJO）。 */
    public void updateApplicationId(ScheduleJobPojo job, String applicationId) {
        if (job == null || job.getId() == null || !StringUtils.hasText(applicationId)) {
            return;
        }
        scheduleJobMapper.updateById(
                ScheduleJobPojo.builder().id(job.getId()).applicationId(applicationId).build());
    }

    private void updateApplicationIdIfPresent(ScheduleJobPojo job) {
        if (job == null || job.getId() == null || !StringUtils.hasText(job.getApplicationId())) {
            return;
        }
        scheduleJobMapper.updateById(
                ScheduleJobPojo.builder()
                        .id(job.getId())
                        .applicationId(job.getApplicationId())
                        .build());
    }

    public int updateJobStatusAndExpandLog(
            ScheduleJobPojo job,
            List<Integer> fromStatuses,
            JobStatusEnum jobToStatus,
            JobStatusEnum expandStatus,
            String logInfo,
            Date execStartTime,
            Date execEndTime) {
        int updated = updateJobStatus(job, fromStatuses, jobToStatus, execStartTime, execEndTime);
        if (updated > 0) {
            upsertExpandLog(job, expandStatus, logInfo, execStartTime, execEndTime);
        }
        return updated;
    }

    public void upsertExpandLog(
            ScheduleJobPojo job,
            JobStatusEnum statusEnum,
            String logInfo,
            Date execStartTime,
            Date execEndTime) {
        ScheduleJobExpandPojo latest = scheduleJobExpandMapper.selectLatestByJobId(job.getJobId());
        ScheduleJobExpandPojo expandPojo =
                ScheduleJobExpandPojo.builder()
                        .jobId(job.getJobId())
                        .userId(job.getUserId())
                        .logInfo(logInfo)
                        .execStartTime(execStartTime)
                        .execEndTime(execEndTime)
                        .status(statusEnum.getCode())
                        .isDeleted(0)
                        .build();
        if (latest == null) {
            scheduleJobExpandMapper.insert(expandPojo);
            return;
        }
        expandPojo.setId(latest.getId());
        scheduleJobExpandMapper.updateById(expandPojo);
    }

    private void logStatusChange(
            String prefix,
            String jobId,
            Integer beforeStatus,
            Integer afterStatus,
            List<Integer> fromStatuses) {
        logStatusChange(prefix, jobId, beforeStatus, afterStatus, fromStatuses, null);
    }

    private void logStatusChange(
            String prefix,
            String jobId,
            Integer beforeStatus,
            Integer afterStatus,
            List<Integer> fromStatuses,
            Integer updated) {
        log.info(
                "{}: jobId={}, beforeStatus={}({}), afterStatus={}({}), fromStatuses={}, updated={}",
                prefix,
                jobId,
                beforeStatus,
                statusDesc(beforeStatus),
                afterStatus,
                statusDesc(afterStatus),
                fromStatuses == null
                        ? null
                        : fromStatuses.stream().map(this::statusDesc).collect(Collectors.toList()),
                updated);
    }

    private String statusDesc(Integer status) {
        JobStatusEnum jobStatusEnum = JobStatusEnum.getByCode(status);
        if (jobStatusEnum == null) {
            return "UNKNOWN";
        }
        return jobStatusEnum.getDesc();
    }
}
