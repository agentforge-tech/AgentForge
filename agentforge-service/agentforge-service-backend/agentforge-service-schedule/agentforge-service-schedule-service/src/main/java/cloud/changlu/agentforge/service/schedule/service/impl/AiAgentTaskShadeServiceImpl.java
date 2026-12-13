package cloud.changlu.agentforge.service.schedule.service.impl;

import cloud.changlu.agentforge.service.schedule.common.pager.PageQuery;
import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.dao.AiAgentTaskShadeMapper;
import cloud.changlu.agentforge.service.schedule.domain.pojo.AiAgentTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.domain.query.ScheduleTaskQuery;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskPageReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskSubmitReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskUpsertReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleTaskStatusEnum;
import cloud.changlu.agentforge.service.schedule.exception.ScheduleValidationException;
import cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.ScheduleAccessControl;
import cloud.changlu.agentforge.service.schedule.service.ScheduleUserDirectory;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AiAgentTaskShadeServiceImpl implements IAiAgentTaskShadeService {

    @Autowired private AiAgentTaskShadeMapper aiAgentTaskShadeMapper;

    @Autowired private IScheduleTaskShadeService scheduleTaskShadeService;

    @Autowired private ScheduleTaskSupport scheduleTaskSupport;

    @Autowired private ScheduleUserDirectory scheduleUserDirectory;

    @Autowired private ScheduleAccessControl scheduleAccessControl;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long upsertTask(ScheduleTaskUpsertReq req) {
        scheduleTaskSupport.validateTaskReq(req);
        scheduleAccessControl.validateCanManageAgent(req.getAid(), "无权管理该Agent调度任务");
        AiAgentTaskShadePojo existing = null;
        if (req.getId() != null) {
            existing = aiAgentTaskShadeMapper.selectById(req.getId());
            if (existing == null) {
                throw new ScheduleValidationException("调度任务不存在");
            }
            scheduleAccessControl.validateCanManageAgent(existing.getAid(), "无权编辑该调度任务");
        }
        AiAgentTaskShadePojo pojo = new AiAgentTaskShadePojo();
        BeanUtils.copyProperties(req, pojo);
        String currentUserId = scheduleTaskSupport.getCurrentUserId();

        if (req.getId() == null) {
            pojo.setUserId(currentUserId);
            pojo.setScheduleType(
                    req.getScheduleType() == null
                            ? ScheduleTaskStatusEnum.NORMAL.getCode()
                            : req.getScheduleType());
            pojo.setIsCommit(0);
            pojo.setIsDeleted(0);
            aiAgentTaskShadeMapper.insert(pojo);
            return pojo.getId();
        }

        pojo.setUserId(existing.getUserId());
        pojo.setIsCommit(0);
        aiAgentTaskShadeMapper.updateById(pojo);
        return req.getId();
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
        PageQuery<ScheduleTaskQuery> pageQuery =
                new PageQuery<>(req.getCurrentPage(), req.getPageSize());
        pageQuery.setModel(query);

        Integer totalCount = aiAgentTaskShadeMapper.getPageCount(query);
        List<ScheduleTaskVo> result = new ArrayList<>();
        if (totalCount != null && totalCount > 0) {
            result =
                    aiAgentTaskShadeMapper.selectPageList(pageQuery).stream()
                            .map(scheduleTaskSupport::toTaskVo)
                            .collect(Collectors.toList());
            fillUsername(result);
        }
        return new PageResult<>(result, totalCount == null ? 0 : totalCount, pageQuery);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTask(Long id) {
        if (id == null) {
            throw new ScheduleValidationException("任务ID不能为空");
        }

        AiAgentTaskShadePojo agentTask = aiAgentTaskShadeMapper.selectById(id);
        if (agentTask == null) {
            throw new ScheduleValidationException("Agent任务不存在或已删除");
        }
        scheduleAccessControl.validateCanManageAgent(agentTask.getAid(), "无权删除该任务");

        aiAgentTaskShadeMapper.deleteById(id);
        scheduleTaskShadeService.deleteByAgentTaskId(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByAid(String aid) {
        if (!StringUtils.hasText(aid)) {
            return;
        }

        // Agent 真删时，先由周期任务层统一清理周期任务/周期实例，
        // 再回收 Agent 任务，保持删除职责按 service 分层收口。
        scheduleTaskShadeService.deleteByAid(aid);
        aiAgentTaskShadeMapper.deleteByAid(aid);
    }

    /**
     * 按草稿 ID 准备提交包装参数：读取数据库草稿并组装为完整的 {@link ScheduleTaskSubmitReq} （含 taskConf，当前为 Agent 类型 {@code
     * {aid, pointDesc}}）。
     *
     * <p>调用方（Controller / Agent 工具链）不感知草稿表结构，提交前从本方法取得 “准备好的包装参数”，再交由 {@code
     * IScheduleTaskShadeService#submitTask} 落库生效。
     */
    @Override
    public ScheduleTaskSubmitReq buildSubmitReq(Long taskId) {
        if (taskId == null) {
            throw new ScheduleValidationException("任务ID不能为空");
        }
        AiAgentTaskShadePojo agentTask = aiAgentTaskShadeMapper.selectById(taskId);
        if (agentTask == null) {
            throw new ScheduleValidationException("调度任务不存在");
        }
        scheduleAccessControl.validateCanManageAgent(agentTask.getAid(), "无权提交该调度任务");
        return scheduleTaskSupport.buildSubmitReq(agentTask);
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
