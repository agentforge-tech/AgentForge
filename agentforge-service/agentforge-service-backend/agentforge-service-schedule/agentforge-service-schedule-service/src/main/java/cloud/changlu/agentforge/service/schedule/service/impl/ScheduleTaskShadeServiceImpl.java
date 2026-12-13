package cloud.changlu.agentforge.service.schedule.service.impl;

import cloud.changlu.agentforge.service.schedule.common.pager.PageQuery;
import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.dao.AiAgentTaskShadeMapper;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobMapper;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleTaskShadeMapper;
import cloud.changlu.agentforge.service.schedule.domain.pojo.AiAgentTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.domain.query.ScheduleTaskQuery;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskPageReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskSubmitReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleTaskStatusEnum;
import cloud.changlu.agentforge.service.schedule.exception.ScheduleValidationException;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleRuntimeProperties;
import cloud.changlu.agentforge.service.schedule.service.IJobBuildService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.ScheduleAccessControl;
import cloud.changlu.agentforge.service.schedule.service.ScheduleUserDirectory;
import cloud.changlu.agentforge.service.schedule.service.support.JobQueueSupport;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ScheduleTaskShadeServiceImpl implements IScheduleTaskShadeService {

    private static final ZoneId DEFAULT_ZONE_ID = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter CYC_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired private AiAgentTaskShadeMapper aiAgentTaskShadeMapper;

    @Autowired private ScheduleTaskShadeMapper scheduleTaskShadeMapper;

    @Autowired private ScheduleJobMapper scheduleJobMapper;

    @Autowired private IJobBuildService jobBuildService;

    @Autowired private ScheduleTaskSupport scheduleTaskSupport;

    @Autowired private ScheduleUserDirectory scheduleUserDirectory;

    @Autowired private ScheduleRuntimeProperties runtimeProperties;

    @Autowired private ScheduleAccessControl scheduleAccessControl;

    @Autowired private JobQueueSupport jobQueueSupport;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int submitTask(ScheduleTaskSubmitReq req) {
        // 请求对象由调用方准备（草稿 ID 或完整结构均可）；草稿存在性/权限在封装侧校验。
        scheduleTaskSupport.validateSubmitReq(req);
        log.info("开始提交调度任务, agentTaskId={}", req.getTaskId());
        // taskConf 未传时按平铺字段兜底构建（resolveTaskConf 内校验）。
        ScheduleTaskShadePojo task = scheduleTaskSupport.toScheduleTask(req);
        task.setCommitTime(new Date());
        ScheduleTaskShadePojo existingTask =
                scheduleTaskShadeMapper.selectByTaskId(req.getTaskId());
        if (existingTask == null) {
            scheduleTaskShadeMapper.insert(task);
            log.info(
                    "调度任务克隆完成, agentTaskId={}, scheduleTaskId={}, taskId={}, aid={}, taskName={}",
                    req.getTaskId(),
                    task.getId(),
                    task.getTaskId(),
                    task.getAid(),
                    task.getTaskName());
        } else {
            task.setId(existingTask.getId());
            scheduleTaskShadeMapper.updateById(task);
            log.info(
                    "调度任务更新完成, agentTaskId={}, scheduleTaskId={}, taskId={}, aid={}, taskName={}",
                    req.getTaskId(),
                    task.getId(),
                    task.getTaskId(),
                    task.getAid(),
                    task.getTaskName());
        }
        aiAgentTaskShadeMapper.updateById(
                AiAgentTaskShadePojo.builder().id(req.getTaskId()).isCommit(1).build());
        int count = jobBuildService.buildImmediateInstances(task.getId());
        log.info(
                "调度任务提交完成, agentTaskId={}, scheduleTaskId={}, immediateBuildCount={}",
                req.getTaskId(),
                task.getId(),
                count);
        return count;
    }

    @Override
    public PageResult<List<ScheduleTaskVo>> pageTasks(ScheduleTaskPageReq req) {
        if (req == null) {
            throw new ScheduleValidationException("分页参数不能为空");
        }
        if (req.getCurrentPage() == null) {
            req.setCurrentPage(1);
        }
        if (req.getPageSize() == null) {
            req.setPageSize(10);
        }

        ScheduleTaskQuery query = new ScheduleTaskQuery();
        query.setAid(req.getAid());
        if (scheduleAccessControl.isAdminUser()) {
            query.setUserId(scheduleTaskSupport.getCurrentUserId());
        } else {
            List<String> manageableAids = scheduleAccessControl.listManageableAgentAids();
            if (manageableAids.isEmpty()) {
                PageQuery<ScheduleTaskQuery> emptyPageQuery =
                        new PageQuery<>(req.getCurrentPage(), req.getPageSize());
                emptyPageQuery.setModel(query);
                return new PageResult<>(new ArrayList<>(), 0, emptyPageQuery);
            }
            query.setAids(manageableAids);
        }
        query.setTaskName(req.getTaskName());
        applyCommitTimeRange(req, query);
        PageQuery<ScheduleTaskQuery> pageQuery =
                new PageQuery<>(req.getCurrentPage(), req.getPageSize());
        pageQuery.setModel(query);

        Integer totalCount = scheduleTaskShadeMapper.getPageCount(query);
        List<ScheduleTaskVo> result = new ArrayList<>();
        if (totalCount != null && totalCount > 0) {
            result =
                    scheduleTaskShadeMapper.selectPageList(pageQuery).stream()
                            .map(scheduleTaskSupport::toTaskVo)
                            .collect(Collectors.toList());
            fillUsername(result);
        }
        return new PageResult<>(result, totalCount == null ? 0 : totalCount, pageQuery);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int offlineTask(Long id) {
        if (id == null) {
            throw new ScheduleValidationException("周期任务ID不能为空");
        }
        ScheduleTaskShadePojo scheduleTask = scheduleTaskShadeMapper.selectById(id);
        if (scheduleTask == null) {
            throw new ScheduleValidationException("周期任务不存在");
        }
        scheduleAccessControl.validateCanManageAgent(scheduleTask.getAid(), "无权下线该周期任务");
        int updated = offlineScheduleTask(scheduleTask);
        aiAgentTaskShadeMapper.updateById(
                AiAgentTaskShadePojo.builder().id(scheduleTask.getTaskId()).isCommit(0).build());
        return updated;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateScheduleTypeByAgentTaskId(Long agentTaskId, Integer scheduleType) {
        if (agentTaskId == null) {
            throw new ScheduleValidationException("Agent任务ID不能为空");
        }
        if (ScheduleTaskStatusEnum.getByCode(scheduleType) == null) {
            throw new ScheduleValidationException("任务调度状态非法");
        }
        ScheduleTaskShadePojo scheduleTask = scheduleTaskShadeMapper.selectByTaskId(agentTaskId);
        if (scheduleTask != null) {
            scheduleAccessControl.validateCanManageAgent(scheduleTask.getAid(), "无权更新该周期任务状态");
        }
        // AI 工作台的定时任务列表读取 Agent 任务表。冻结/恢复必须同时更新源任务与
        // 已提交周期任务，否则接口虽成功，刷新列表后状态、标签和操作按钮仍保持旧值。
        int updated =
                aiAgentTaskShadeMapper.updateById(
                        AiAgentTaskShadePojo.builder()
                                .id(agentTaskId)
                                .scheduleType(scheduleType)
                                .build());
        if (scheduleTask == null) {
            return updated;
        }
        updated +=
                scheduleTaskShadeMapper.updateById(
                        ScheduleTaskShadePojo.builder()
                                .id(scheduleTask.getId())
                                .scheduleType(scheduleType)
                                .build());
        return updated;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByAgentTaskId(Long agentTaskId) {
        if (agentTaskId == null) {
            throw new ScheduleValidationException("Agent任务ID不能为空");
        }

        ScheduleTaskShadePojo scheduleTask = scheduleTaskShadeMapper.selectByTaskId(agentTaskId);
        if (scheduleTask == null) {
            return;
        }

        offlineScheduleTask(scheduleTask);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByAid(String aid) {
        if (!StringUtils.hasText(aid)) {
            return;
        }

        // Agent 真删场景下，周期任务与周期实例都不应继续保留。
        // 这里统一做逻辑删除，避免 Agent 删除入口直接耦合多张调度表。
        scheduleTaskShadeMapper.deleteByAid(aid);
        scheduleJobMapper.deleteByAid(aid);
        jobQueueSupport.deleteByAid(aid);
    }

    /** 解析提交时间范围。结束时间采用“加 1 秒 + 小于”的半开区间，兼容 MySQL DATETIME 与 SQLite 文本时间。 */
    private void applyCommitTimeRange(ScheduleTaskPageReq req, ScheduleTaskQuery query) {
        LocalDateTime startAt = parseDateTime(req.getStartCommitTime(), "提交开始时间");
        LocalDateTime endAt = parseDateTime(req.getEndCommitTime(), "提交结束时间");
        if (startAt == null && endAt == null) {
            return;
        }
        if (startAt != null && endAt != null && startAt.isAfter(endAt)) {
            throw new ScheduleValidationException("提交开始时间不能大于提交结束时间");
        }
        query.setStartCommitTime(startAt == null ? null : startAt.format(DATE_TIME_FORMATTER));
        query.setEndCommitTime(
                endAt == null ? null : endAt.plusSeconds(1).format(DATE_TIME_FORMATTER));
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

    private String formatCycTime(LocalDateTime time) {
        return time.format(CYC_TIME_FORMATTER);
    }

    private int offlineScheduleTask(ScheduleTaskShadePojo scheduleTask) {
        int updated = scheduleTaskShadeMapper.deleteById(scheduleTask.getId());
        LocalDateTime start =
                LocalDateTime.now(DEFAULT_ZONE_ID)
                        .plusMinutes(runtimeProperties.getCleanupLeadMinutes());
        LocalDateTime end = LocalDate.now(DEFAULT_ZONE_ID).atTime(LocalTime.MAX);
        scheduleJobMapper.deleteByTaskIdAndCycTimeRange(
                scheduleTask.getId(), formatCycTime(start), formatCycTime(end));
        jobQueueSupport.deleteByTaskId(scheduleTask.getId());
        return updated;
    }

    private void fillUsername(List<ScheduleTaskVo> tasks) {
        List<String> userIds =
                tasks.stream()
                        .map(ScheduleTaskVo::getUserId)
                        .filter(StringUtils::hasText)
                        .distinct()
                        .collect(Collectors.toList());
        if (userIds.isEmpty()) {
            return;
        }
        Map<String, String> userMap = scheduleUserDirectory.findUsernames(userIds);
        tasks.forEach(
                task -> {
                    String username = userMap.get(task.getUserId());
                    if (username != null) {
                        task.setUsername(username);
                    }
                });
    }
}
