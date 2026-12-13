package cloud.changlu.agentforge.service.schedule.service.impl;

import cloud.changlu.agentforge.service.schedule.common.pager.PageQuery;
import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobExpandMapper;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobMapper;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleTaskShadeMapper;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobExpandPojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.domain.query.ScheduleJobQuery;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleJobPageReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobDetailVo;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobVo;
import cloud.changlu.agentforge.service.schedule.enums.JobStatusEnum;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleTaskStatusEnum;
import cloud.changlu.agentforge.service.schedule.exception.ScheduleValidationException;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleRuntimeProperties;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobService;
import cloud.changlu.agentforge.service.schedule.service.ScheduleAccessControl;
import cloud.changlu.agentforge.service.schedule.service.ScheduleJobDispatcher;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ScheduleJobServiceImpl implements IScheduleJobService {

    private static final ZoneId DEFAULT_ZONE_ID = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter CYC_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String TIME_FIELD_CYC = "cycTime";
    private static final String TIME_FIELD_EXEC_START = "execStartTime";
    private static final String TIME_FIELD_EXEC_END = "execEndTime";

    @Autowired private ScheduleJobMapper scheduleJobMapper;

    @Autowired private ScheduleJobExpandMapper scheduleJobExpandMapper;

    @Autowired private ScheduleTaskShadeMapper scheduleTaskShadeMapper;

    @Autowired private ScheduleJobDispatcher scheduleJobDispatcher;

    @Autowired private ScheduleRuntimeProperties runtimeProperties;

    @Autowired private ScheduleAccessControl scheduleAccessControl;

    @Override
    public PageResult<List<ScheduleJobVo>> pageJobs(ScheduleJobPageReq req) {
        if (req == null) {
            throw new ScheduleValidationException("分页参数不能为空");
        }
        if (req.getCurrentPage() == null) {
            req.setCurrentPage(1);
        }
        if (req.getPageSize() == null) {
            req.setPageSize(10);
        }
        ScheduleJobQuery query = new ScheduleJobQuery();
        query.setAid(req.getAid());
        if (scheduleAccessControl.isAdminUser()) {
            query.setUserId(scheduleAccessControl.getCurrentUserId());
        } else {
            List<String> manageableAids = scheduleAccessControl.listManageableAgentAids();
            if (manageableAids.isEmpty()) {
                PageQuery<ScheduleJobQuery> emptyPageQuery =
                        new PageQuery<>(req.getCurrentPage(), req.getPageSize());
                emptyPageQuery.setModel(query);
                return new PageResult<>(new ArrayList<>(), 0, emptyPageQuery);
            }
            query.setAids(manageableAids);
        }
        query.setJobName(req.getJobname());
        query.setTaskId(req.getTaskId());
        query.setStatus(req.getStatus());
        query.setStatuses(req.getStatuses());
        applyTimeRange(req, query);

        PageQuery<ScheduleJobQuery> pageQuery =
                new PageQuery<>(req.getCurrentPage(), req.getPageSize());
        pageQuery.setModel(query);
        Integer totalCount = scheduleJobMapper.getPageCount(query);
        List<ScheduleJobVo> result = new ArrayList<>();
        if (totalCount != null && totalCount > 0) {
            Map<Long, String> taskNameCache = new HashMap<>();
            result =
                    scheduleJobMapper.selectPageList(pageQuery).stream()
                            .map(item -> toJobVo(item, taskNameCache))
                            .collect(Collectors.toList());
        }
        return new PageResult<>(result, totalCount == null ? 0 : totalCount, pageQuery);
    }

    @Override
    public ScheduleJobDetailVo getJobDetail(Long id) {
        if (id == null) {
            throw new ScheduleValidationException("实例ID不能为空");
        }
        ScheduleJobPojo job = scheduleJobMapper.selectById(id);
        if (job == null) {
            throw new ScheduleValidationException("实例不存在");
        }
        scheduleAccessControl.validateCanManageAgent(job.getAid(), "无权查看当前实例");
        ScheduleJobDetailVo vo = new ScheduleJobDetailVo();
        BeanUtils.copyProperties(job, vo);
        vo.setTaskName(resolveTaskName(job.getTaskId(), job.getJobName(), new HashMap<>()));
        vo.setStatus(job.getStatus());
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer rerunJob(Long id) {
        if (id == null) {
            throw new ScheduleValidationException("实例ID不能为空");
        }
        ScheduleJobPojo job = scheduleJobMapper.selectById(id);
        if (job == null) {
            throw new ScheduleValidationException("实例不存在");
        }
        scheduleAccessControl.validateCanManageAgent(job.getAid(), "无权操作当前实例");
        if (!JobStatusEnum.canRerun(job.getStatus())) {
            throw new ScheduleValidationException("仅运行完成、运行失败、运行失败-服务重启、已冻结状态的实例允许重跑");
        }

        ScheduleJobExpandPojo expandPojo =
                ScheduleJobExpandPojo.builder()
                        .jobId(job.getJobId())
                        .userId(job.getUserId())
                        .status(JobStatusEnum.WAIT_SUBMIT.getCode())
                        .isDeleted(0)
                        .build();
        scheduleJobExpandMapper.insert(expandPojo);

        int updated = scheduleJobMapper.resetForRerun(id, JobStatusEnum.WAIT_SUBMIT.getCode());
        if (updated <= 0) {
            throw new ScheduleValidationException("重跑实例失败");
        }
        return updated;
    }

    @Override
    public String getJobLogInfo(String jobId) {
        if (!StringUtils.hasText(jobId)) {
            throw new ScheduleValidationException("实例ID不能为空");
        }
        scheduleAccessControl.validateCanManageScheduleJobByJobId(jobId, "无权查看当前实例日志");
        ScheduleJobExpandPojo expandPojo = scheduleJobExpandMapper.selectLatestByJobId(jobId);
        if (expandPojo == null) {
            return null;
        }
        return expandPojo.getLogInfo();
    }

    @Override
    public void dispatchDueJobs() {
        LocalDateTime now = LocalDateTime.now(DEFAULT_ZONE_ID);
        String start = formatCycTime(now.minusDays(3));
        String end = formatCycTime(now);
        int batchSize = runtimeProperties.getDispatchBatchSize();
        log.info("开始轮询分发待调度实例, start={}, end={}, batchSize={}", start, end, batchSize);
        while (true) {
            List<ScheduleJobPojo> dueJobs =
                    scheduleJobMapper.selectDueJobs(
                            start,
                            end,
                            Arrays.asList(JobStatusEnum.WAIT_SUBMIT.getCode()),
                            batchSize);
            if (CollectionUtils.isEmpty(dueJobs)) {
                log.info("本轮无待分发实例, start={}, end={}", start, end);
                return;
            }
            log.info("查询到待分发实例, count={}", dueJobs.size());
            for (ScheduleJobPojo job : dueJobs) {
                // 判断是否任务是否满足条件入队
                if (!isPutQueue(job)) {
                    continue;
                }
                log.info(
                        "待分发实例抢占成功，准备入Agent队列, jobId={}, taskId={}, aid={}",
                        job.getJobId(),
                        job.getTaskId(),
                        job.getAid());
                scheduleJobDispatcher.dispatch(job);
            }
            if (dueJobs.size() < batchSize) {
                log.info("本轮分发结束, fetchedCount={}, batchSize={}", dueJobs.size(), batchSize);
                return;
            }
        }
    }

    private boolean isPutQueue(ScheduleJobPojo job) {
        // check 任务是否被冻结
        ScheduleTaskShadePojo scheduleTask = scheduleTaskShadeMapper.selectById(job.getTaskId());
        if (scheduleTask != null
                && ScheduleTaskStatusEnum.FROZEN.getCode().equals(scheduleTask.getScheduleType())) {
            scheduleJobMapper.updateStatusCas(
                    job.getId(),
                    Arrays.asList(JobStatusEnum.WAIT_SUBMIT.getCode()),
                    JobStatusEnum.FROZEN.getCode());
            log.info(
                    "调度任务已冻结，实例置为冻结状态, jobId={}, taskId={}, aid={}",
                    job.getJobId(),
                    job.getTaskId(),
                    job.getAid());
            return false;
        }
        return true;
    }

    private ScheduleJobVo toJobVo(ScheduleJobPojo pojo, Map<Long, String> taskNameCache) {
        ScheduleJobVo vo = new ScheduleJobVo();
        BeanUtils.copyProperties(pojo, vo);
        vo.setTaskName(resolveTaskName(pojo.getTaskId(), pojo.getJobName(), taskNameCache));
        vo.setStatus(pojo.getStatus());
        return vo;
    }

    private String resolveTaskName(
            Long taskId, String fallbackJobName, Map<Long, String> taskNameCache) {
        if (taskId == null) {
            return fallbackJobName;
        }
        if (taskNameCache.containsKey(taskId)) {
            String cachedTaskName = taskNameCache.get(taskId);
            return StringUtils.hasText(cachedTaskName) ? cachedTaskName : fallbackJobName;
        }
        ScheduleTaskShadePojo scheduleTask = scheduleTaskShadeMapper.selectById(taskId);
        String taskName = scheduleTask == null ? null : scheduleTask.getTaskName();
        taskNameCache.put(taskId, taskName);
        return StringUtils.hasText(taskName) ? taskName : fallbackJobName;
    }

    private String formatCycTime(LocalDateTime time) {
        return time.format(CYC_TIME_FORMATTER);
    }

    /**
     * 解析通用时间范围筛选。优先使用 timeField/startTime/endTime；未提供时兼容旧版 startCycTime/endCycTime。 结束时间采用“加 1 秒 +
     * 小于”的半开区间，避免跨 MySQL DATETIME 与 SQLite 文本时间在秒边界上的漏查。
     */
    private void applyTimeRange(ScheduleJobPageReq req, ScheduleJobQuery query) {
        boolean hasNewRange =
                StringUtils.hasText(req.getStartTime())
                        || StringUtils.hasText(req.getEndTime())
                        || StringUtils.hasText(req.getTimeField());
        if (!hasNewRange) {
            validateCycTime(req.getStartCycTime(), "开始业务时间");
            validateCycTime(req.getEndCycTime(), "结束业务时间");
            validateCycTimeRange(req.getStartCycTime(), req.getEndCycTime());
            query.setStartCycTime(req.getStartCycTime());
            query.setEndCycTime(req.getEndCycTime());
            return;
        }
        String timeField = normalizeTimeField(req.getTimeField());
        LocalDateTime startAt = parseDateTime(req.getStartTime(), "开始时间");
        LocalDateTime endAt = parseDateTime(req.getEndTime(), "结束时间");
        if (startAt != null && endAt != null && startAt.isAfter(endAt)) {
            throw new ScheduleValidationException("开始时间不能大于结束时间");
        }
        query.setTimeField(timeField);
        if (TIME_FIELD_CYC.equals(timeField)) {
            query.setStartTime(startAt == null ? null : startAt.format(CYC_TIME_FORMATTER));
            query.setEndTime(
                    endAt == null ? null : endAt.plusSeconds(1).format(CYC_TIME_FORMATTER));
        } else {
            query.setStartTime(startAt == null ? null : startAt.format(DATE_TIME_FORMATTER));
            query.setEndTime(
                    endAt == null ? null : endAt.plusSeconds(1).format(DATE_TIME_FORMATTER));
        }
    }

    private String normalizeTimeField(String timeField) {
        if (!StringUtils.hasText(timeField)) {
            return TIME_FIELD_EXEC_START;
        }
        String value = timeField.trim();
        if (TIME_FIELD_CYC.equals(value)
                || TIME_FIELD_EXEC_START.equals(value)
                || TIME_FIELD_EXEC_END.equals(value)) {
            return value;
        }
        throw new ScheduleValidationException("不支持的时间筛选字段：" + timeField);
    }

    private LocalDateTime parseDateTime(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim(), DATE_TIME_FORMATTER);
        } catch (Exception e) {
            throw new ScheduleValidationException(fieldName + "格式非法，请使用yyyy-MM-dd HH:mm:ss");
        }
    }

    private void validateCycTime(String cycTime, String fieldName) {
        if (!StringUtils.hasText(cycTime)) {
            return;
        }
        if (cycTime.length() != 14 || !cycTime.chars().allMatch(Character::isDigit)) {
            throw new ScheduleValidationException(fieldName + "格式非法，请使用yyyyMMddHHmmss");
        }
    }

    private void validateCycTimeRange(String startCycTime, String endCycTime) {
        if (!StringUtils.hasText(startCycTime) || !StringUtils.hasText(endCycTime)) {
            return;
        }
        if (startCycTime.compareTo(endCycTime) > 0) {
            throw new ScheduleValidationException("开始业务时间不能大于结束业务时间");
        }
    }
}
