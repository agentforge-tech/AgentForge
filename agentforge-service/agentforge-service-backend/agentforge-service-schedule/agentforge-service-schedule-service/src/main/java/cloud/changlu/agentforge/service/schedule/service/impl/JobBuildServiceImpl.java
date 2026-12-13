package cloud.changlu.agentforge.service.schedule.service.impl;

import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobBuildTriggerMapper;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobMapper;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleTaskShadeMapper;
import cloud.changlu.agentforge.service.schedule.domain.model.AgentTaskConfModel;
import cloud.changlu.agentforge.service.schedule.domain.model.ScheduleConfModel;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobBuildTriggerPojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.enums.JobStatusEnum;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleBuildStatusEnum;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleCronTypeEnum;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleTypeEnum;
import cloud.changlu.agentforge.service.schedule.exception.ScheduleValidationException;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleRuntimeProperties;
import cloud.changlu.agentforge.service.schedule.service.IJobBuildService;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@Service
public class JobBuildServiceImpl implements IJobBuildService {

    private static final ZoneId DEFAULT_ZONE_ID = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter CYC_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Autowired private ScheduleTaskShadeMapper scheduleTaskShadeMapper;

    @Autowired private ScheduleJobMapper scheduleJobMapper;

    @Autowired private ScheduleJobBuildTriggerMapper scheduleJobBuildTriggerMapper;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private ScheduleRuntimeProperties runtimeProperties;

    @Autowired private ScheduleTaskSupport scheduleTaskSupport;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int buildImmediateInstances(Long taskId) {
        ScheduleTaskShadePojo task = getValidScheduleTask(taskId);
        log.info(
                "开始生成立即实例, taskId={}, aid={}, taskName={}",
                task.getId(),
                task.getAid(),
                task.getTaskName());
        ScheduleConfModel confModel = parseScheduleConf(task.getScheduleConf());
        if (!Objects.equals(confModel.getScheduleType(), ScheduleTypeEnum.IMMEDIATE.getCode())) {
            log.info(
                    "跳过立即实例生成, taskId={}, aid={}, scheduleType={}",
                    task.getId(),
                    task.getAid(),
                    confModel.getScheduleType());
            return 0;
        }
        LocalDateTime now =
                LocalDateTime.now(DEFAULT_ZONE_ID)
                        .plusMinutes(runtimeProperties.getCleanupLeadMinutes());
        LocalDateTime endOfDay = LocalDate.now(DEFAULT_ZONE_ID).atTime(LocalTime.MAX);
        int count = rebuildJobsByRange(task, now, endOfDay);
        log.info(
                "立即实例生成完成, taskId={}, aid={}, count={}, start={}, end={}",
                task.getId(),
                task.getAid(),
                count,
                now,
                endOfDay);
        return count;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int buildTaskInstances(Long taskId, LocalDate targetDate, boolean rebuild) {
        ScheduleTaskShadePojo task = getValidScheduleTask(taskId);
        log.info(
                "开始生成指定日期实例, taskId={}, aid={}, targetDate={}, rebuild={}",
                task.getId(),
                task.getAid(),
                targetDate,
                rebuild);
        LocalDateTime start = targetDate.atStartOfDay();
        LocalDateTime end = targetDate.atTime(LocalTime.MAX);
        int count =
                rebuild
                        ? rebuildJobsByRange(task, start, end)
                        : buildJobsByRange(task, start, end, false);
        log.info(
                "指定日期实例生成完成, taskId={}, aid={}, targetDate={}, rebuild={}, count={}",
                task.getId(),
                task.getAid(),
                targetDate,
                rebuild,
                count);
        return count;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int buildNextDayInstances() {
        log.info("开始执行次日实例生成任务");
        return buildTargetDayInstances(LocalDate.now(DEFAULT_ZONE_ID).plusDays(1));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int buildTargetDayInstances(LocalDate targetDate) {
        if (targetDate == null) {
            throw new ScheduleValidationException("日期不能为空");
        }
        log.info("开始执行指定日期全局实例生成任务, targetDate={}", targetDate);
        LocalDateTime dayStart = targetDate.atStartOfDay();
        LocalDateTime nextDayStart = targetDate.plusDays(1).atStartOfDay();
        Date startTime = Date.from(dayStart.atZone(DEFAULT_ZONE_ID).toInstant());
        Date endTime = Date.from(nextDayStart.atZone(DEFAULT_ZONE_ID).toInstant());
        ScheduleJobBuildTriggerPojo trigger =
                scheduleJobBuildTriggerMapper.selectLatestByTimeRangeAndStatus(
                        startTime, endTime, ScheduleBuildStatusEnum.BUILD_FAILED.getCode());
        boolean reused = trigger != null;
        if (trigger == null) {
            trigger =
                    ScheduleJobBuildTriggerPojo.builder()
                            .triggerTime(new Date())
                            .buildStatus(ScheduleBuildStatusEnum.BUILDING.getCode())
                            .isDeleted(0)
                            .build();
            scheduleJobBuildTriggerMapper.insert(trigger);
            log.info(
                    "未找到当天失败构建记录，创建新的构建触发记录, targetDate={}, triggerId={}",
                    targetDate,
                    trigger.getId());
        } else {
            scheduleJobBuildTriggerMapper.updateById(
                    ScheduleJobBuildTriggerPojo.builder()
                            .id(trigger.getId())
                            .triggerTime(new Date())
                            .buildStatus(ScheduleBuildStatusEnum.BUILDING.getCode())
                            .errorMsg(null)
                            .build());
            log.info("复用当天失败构建记录并重置为构建中, targetDate={}, triggerId={}", targetDate, trigger.getId());
        }

        try {
            int deletedCount = deleteTargetDayInstances(targetDate);
            log.info(
                    "指定日期全局实例删除完成, targetDate={}, deletedCount={}, reusedTrigger={}",
                    targetDate,
                    deletedCount,
                    reused);
            List<ScheduleTaskShadePojo> tasks =
                    scheduleTaskShadeMapper.selectList(new ScheduleTaskShadePojo());
            int total = 0;
            for (ScheduleTaskShadePojo task : tasks) {
                log.info(
                        "开始为任务生成指定日期实例, taskId={}, aid={}, targetDate={}",
                        task.getId(),
                        task.getAid(),
                        targetDate);
                total += buildTaskInstances(task.getId(), targetDate, true);
            }
            scheduleJobBuildTriggerMapper.updateById(
                    ScheduleJobBuildTriggerPojo.builder()
                            .id(trigger.getId())
                            .buildStatus(ScheduleBuildStatusEnum.BUILD_SUCCESS.getCode())
                            .build());
            log.info(
                    "指定日期全局实例生成任务完成, triggerId={}, targetDate={}, totalCount={}",
                    trigger.getId(),
                    targetDate,
                    total);
            return total;
        } catch (Exception e) {
            log.error("生成指定日期全局周期实例失败", e);
            scheduleJobBuildTriggerMapper.updateById(
                    ScheduleJobBuildTriggerPojo.builder()
                            .id(trigger.getId())
                            .buildStatus(ScheduleBuildStatusEnum.BUILD_FAILED.getCode())
                            .errorMsg(cutErrorMsg(e.getMessage()))
                            .build());
            throw e;
        }
    }

    private int deleteTargetDayInstances(LocalDate targetDate) {
        LocalDateTime start = targetDate.atStartOfDay();
        LocalDateTime end = targetDate.plusDays(1).atStartOfDay();
        return scheduleJobMapper.deleteByTaskIdAndCycTimeRange(
                0L, formatCycTime(start), formatCycTime(end));
    }

    private int rebuildJobsByRange(
            ScheduleTaskShadePojo task, LocalDateTime start, LocalDateTime end) {
        int deletedCount =
                scheduleJobMapper.deleteByTaskIdAndCycTimeRange(
                        task.getId(), formatCycTime(start), formatCycTime(end));
        log.info(
                "删除旧周期实例完成, taskId={}, aid={}, deletedCount={}, start={}, end={}",
                task.getId(),
                task.getAid(),
                deletedCount,
                start,
                end);
        return buildJobsByRange(task, start, end, true);
    }

    private int buildJobsByRange(
            ScheduleTaskShadePojo task, LocalDateTime start, LocalDateTime end, boolean rebuild) {
        List<ScheduleJobPojo> jobs = generateJobs(task, start, end);
        if (CollectionUtils.isEmpty(jobs)) {
            log.info(
                    "未生成到任何周期实例, taskId={}, aid={}, rebuild={}, start={}, end={}",
                    task.getId(),
                    task.getAid(),
                    rebuild,
                    start,
                    end);
            return 0;
        }
        scheduleJobMapper.insertBatch(jobs);
        log.info(
                "生成调度实例完成, taskId={}, aid={}, rebuild={}, count={}",
                task.getId(),
                task.getAid(),
                rebuild,
                jobs.size());
        return jobs.size();
    }

    private List<ScheduleJobPojo> generateJobs(
            ScheduleTaskShadePojo task, LocalDateTime start, LocalDateTime end) {
        log.info(
                "开始计算周期实例列表, taskId={}, aid={}, start={}, end={}",
                task.getId(),
                task.getAid(),
                start,
                end);
        ScheduleConfModel confModel = parseScheduleConf(task.getScheduleConf());
        if (!Objects.equals(confModel.getCronType(), ScheduleCronTypeEnum.QUARTZ.getCode())) {
            throw new ScheduleValidationException("暂不支持的cron类型");
        }
        CronExpression cronExpression;
        try {
            cronExpression = CronExpression.parse(confModel.getConf());
        } catch (Exception e) {
            throw new ScheduleValidationException("cron表达式非法: " + confModel.getConf(), e);
        }

        // aid 优先取物理冗余列（与 task_conf 同源一致）；缺失时回退 task_conf 解析兜底。
        String aid = resolveTaskAid(task);
        List<ScheduleJobPojo> jobs = new ArrayList<>();
        LocalDateTime cursor = start.minusSeconds(1);
        while (true) {
            cursor = cronExpression.next(cursor);
            if (cursor == null || cursor.isAfter(end)) {
                break;
            }
            String jobId = UUID.randomUUID().toString().replace("-", "");
            jobs.add(
                    ScheduleJobPojo.builder()
                            .aid(aid)
                            .taskId(task.getId())
                            .userId(task.getUserId())
                            .jobId(jobId)
                            .jobName(
                                    buildJobName(
                                            task.getTaskName(), confModel.getScheduleType(), jobId))
                            .cycTime(formatCycTime(cursor))
                            .status(JobStatusEnum.WAIT_SUBMIT.getCode())
                            .isDeleted(0)
                            .build());
        }
        log.info("周期实例列表计算完成, taskId={}, aid={}, count={}", task.getId(), aid, jobs.size());
        return jobs;
    }

    /** aid 取值：物理冗余列优先，task_conf 解析兜底，保证实例生成不受单一来源缺失影响。 */
    private String resolveTaskAid(ScheduleTaskShadePojo task) {
        if (StringUtils.hasText(task.getAid())) {
            return task.getAid();
        }
        try {
            AgentTaskConfModel conf = scheduleTaskSupport.parseTaskConf(task);
            if (StringUtils.hasText(conf.getAid())) {
                return conf.getAid();
            }
        } catch (Exception e) {
            log.warn("task_conf解析aid兜底失败, taskId={}, reason={}", task.getId(), e.getMessage());
        }
        throw new ScheduleValidationException("任务aid缺失, taskId=" + task.getId());
    }

    private ScheduleTaskShadePojo getValidScheduleTask(Long taskId) {
        if (taskId == null) {
            throw new ScheduleValidationException("任务ID不能为空");
        }
        ScheduleTaskShadePojo task = scheduleTaskShadeMapper.selectById(taskId);
        if (task == null) {
            throw new ScheduleValidationException("已提交调度任务不存在");
        }
        return task;
    }

    private ScheduleConfModel parseScheduleConf(String scheduleConf) {
        if (!StringUtils.hasText(scheduleConf)) {
            throw new ScheduleValidationException("调度配置不能为空");
        }
        try {
            ScheduleConfModel confModel =
                    objectMapper.readValue(scheduleConf, ScheduleConfModel.class);
            if (ScheduleTypeEnum.getByCode(confModel.getScheduleType()) == null) {
                throw new ScheduleValidationException("scheduleType非法");
            }
            if (ScheduleCronTypeEnum.getByCode(confModel.getCronType()) == null) {
                throw new ScheduleValidationException("cronType非法");
            }
            if (!StringUtils.hasText(confModel.getConf())) {
                throw new ScheduleValidationException("cron表达式不能为空");
            }
            CronExpression.parse(confModel.getConf());
            return confModel;
        } catch (JsonProcessingException e) {
            throw new ScheduleValidationException("调度配置JSON解析失败", e);
        }
    }

    private String formatCycTime(LocalDateTime time) {
        return time.format(CYC_TIME_FORMATTER);
    }

    private String buildJobName(String taskName, Integer scheduleType, String jobId) {
        String baseTaskName = StringUtils.hasText(taskName) ? taskName : "任务";
        String typeCode = scheduleType == null ? "" : String.valueOf(scheduleType);
        // 用下划线拼接，中间部分也加下划线使格式统一
        String suffix = typeCode + "_" + jobId;
        int maxTaskNameLength = 128 - suffix.length();
        if (maxTaskNameLength <= 0) {
            return suffix.substring(Math.max(0, suffix.length() - 128));
        }
        if (baseTaskName.length() > maxTaskNameLength) {
            baseTaskName = baseTaskName.substring(0, maxTaskNameLength);
        }
        return baseTaskName + suffix;
    }

    private String cutErrorMsg(String errorMsg) {
        if (!StringUtils.hasText(errorMsg)) {
            return "未知异常";
        }
        return errorMsg.length() > 500 ? errorMsg.substring(0, 500) : errorMsg;
    }
}
