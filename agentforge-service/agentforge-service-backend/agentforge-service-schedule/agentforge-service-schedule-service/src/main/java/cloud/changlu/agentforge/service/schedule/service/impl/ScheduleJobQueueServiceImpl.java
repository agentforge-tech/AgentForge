package cloud.changlu.agentforge.service.schedule.service.impl;

import cloud.changlu.agentforge.service.schedule.common.pager.PageQuery;
import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleJobQueueMapper;
import cloud.changlu.agentforge.service.schedule.dao.ScheduleTaskShadeMapper;
import cloud.changlu.agentforge.service.schedule.domain.dto.ScheduleJobQueueSummaryDto;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobQueuePojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.domain.query.ScheduleJobQueueQuery;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleJobQueuePageReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobQueueVo;
import cloud.changlu.agentforge.service.schedule.exception.ScheduleValidationException;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobQueueService;
import cloud.changlu.agentforge.service.schedule.service.ScheduleAccessControl;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ScheduleJobQueueServiceImpl implements IScheduleJobQueueService {

    @Autowired private ScheduleJobQueueMapper scheduleJobQueueMapper;

    @Autowired private ScheduleTaskShadeMapper scheduleTaskShadeMapper;

    @Autowired private ScheduleAccessControl scheduleAccessControl;

    @Override
    public PageResult<List<ScheduleJobQueueVo>> pageJobQueues(ScheduleJobQueuePageReq req) {
        if (req == null) {
            throw new ScheduleValidationException("分页参数不能为空");
        }
        if (req.getCurrentPage() == null) {
            req.setCurrentPage(1);
        }
        if (req.getPageSize() == null) {
            req.setPageSize(10);
        }
        ScheduleJobQueueQuery query = buildQuery(req);
        if (query == null) {
            PageQuery<ScheduleJobQueueQuery> emptyPageQuery =
                    new PageQuery<>(req.getCurrentPage(), req.getPageSize());
            emptyPageQuery.setModel(new ScheduleJobQueueQuery());
            return new PageResult<>(new ArrayList<>(), 0, emptyPageQuery);
        }
        PageQuery<ScheduleJobQueueQuery> pageQuery =
                new PageQuery<>(req.getCurrentPage(), req.getPageSize());
        pageQuery.setModel(query);
        Integer totalCount = scheduleJobQueueMapper.getPageCount(query);
        List<ScheduleJobQueueVo> result = new ArrayList<>();
        if (totalCount != null && totalCount > 0) {
            Map<Long, String> taskNameCache = new HashMap<>();
            result =
                    scheduleJobQueueMapper.selectPageList(pageQuery).stream()
                            .map(item -> toQueueVo(item, taskNameCache))
                            .collect(Collectors.toList());
        }
        return new PageResult<>(result, totalCount == null ? 0 : totalCount, pageQuery);
    }

    @Override
    public List<ScheduleJobQueueSummaryDto> summarizeJobQueues(ScheduleJobQueuePageReq req) {
        ScheduleJobQueueQuery query = buildQuery(req == null ? new ScheduleJobQueuePageReq() : req);
        if (query == null) {
            return new ArrayList<>();
        }
        List<ScheduleJobQueueSummaryDto> list = scheduleJobQueueMapper.selectSummary(query);
        return list == null ? new ArrayList<>() : list;
    }

    /** 组装查询条件；非管理员但没有任何可管理 Agent 时返回 null 表示无可见数据。 */
    private ScheduleJobQueueQuery buildQuery(ScheduleJobQueuePageReq req) {
        ScheduleJobQueueQuery query = new ScheduleJobQueueQuery();
        if (!scheduleAccessControl.isAdminUser()) {
            List<String> manageableAids = scheduleAccessControl.listManageableAgentAids();
            if (manageableAids == null || manageableAids.isEmpty()) {
                return null;
            }
            query.setAids(manageableAids);
        }
        query.setJobId(req.getJobId());
        query.setQueueResourceName(req.getQueueResourceName());
        query.setStage(req.getStage());
        return query;
    }

    private ScheduleJobQueueVo toQueueVo(
            ScheduleJobQueuePojo pojo, Map<Long, String> taskNameCache) {
        ScheduleJobQueueVo vo = new ScheduleJobQueueVo();
        BeanUtils.copyProperties(pojo, vo);
        vo.setTaskName(resolveTaskName(pojo.getTaskId(), taskNameCache));
        vo.setStage(pojo.getStage());
        return vo;
    }

    private String resolveTaskName(Long taskId, Map<Long, String> taskNameCache) {
        if (taskId == null) {
            return null;
        }
        if (taskNameCache.containsKey(taskId)) {
            return taskNameCache.get(taskId);
        }
        ScheduleTaskShadePojo scheduleTask = scheduleTaskShadeMapper.selectById(taskId);
        String taskName = scheduleTask == null ? null : scheduleTask.getTaskName();
        taskNameCache.put(taskId, taskName);
        return StringUtils.hasText(taskName) ? taskName : null;
    }
}
