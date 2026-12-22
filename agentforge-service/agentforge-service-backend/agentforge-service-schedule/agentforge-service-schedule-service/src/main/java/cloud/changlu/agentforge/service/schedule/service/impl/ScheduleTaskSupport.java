package cloud.changlu.agentforge.service.schedule.service.impl;

import cloud.changlu.agentforge.service.schedule.domain.model.AgentTaskConfModel;
import cloud.changlu.agentforge.service.schedule.domain.model.ScheduleConfModel;
import cloud.changlu.agentforge.service.schedule.domain.pojo.AiAgentTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleTaskShadePojo;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskSubmitReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskUpsertReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleTaskStatusEnum;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleTaskTypeEnum;
import cloud.changlu.agentforge.service.schedule.exception.ScheduleValidationException;
import cloud.changlu.agentforge.service.schedule.service.ScheduleAccessControl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Component
public class ScheduleTaskSupport {

    private static final String ADMIN_USER_ID = "1";
    private static final DateTimeFormatter NEXT_EXECUTION_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired private ScheduleAccessControl scheduleAccessControl;

    @Autowired private ObjectMapper objectMapper;

    public void validateTaskReq(ScheduleTaskUpsertReq req) {
        if (req == null) {
            throw new ScheduleValidationException("请求参数不能为空");
        }
        if (!StringUtils.hasText(req.getAid())) {
            throw new ScheduleValidationException("aid不能为空");
        }
        if (!StringUtils.hasText(req.getTaskName())) {
            throw new ScheduleValidationException("任务名称不能为空");
        }
        if (!StringUtils.hasText(req.getTaskConf())) {
            throw new ScheduleValidationException("任务执行配置不能为空");
        }
        parseTaskConf(req.getTaskConf());
        if (req.getScheduleType() != null
                && ScheduleTaskStatusEnum.getByCode(req.getScheduleType()) == null) {
            throw new ScheduleValidationException("任务调度状态非法");
        }
        parseScheduleConf(req.getScheduleConf());
    }

    public ScheduleConfModel parseScheduleConf(String scheduleConf) {
        if (!StringUtils.hasText(scheduleConf)) {
            throw new ScheduleValidationException("调度配置不能为空");
        }
        try {
            return objectMapper.readValue(scheduleConf, ScheduleConfModel.class);
        } catch (Exception e) {
            throw new ScheduleValidationException("调度配置JSON解析失败", e);
        }
    }

    /**
     * 任务执行配置统一封装入口：Agent 类型（task_type=1）时为 {@code {aid, pointDesc}}。
     *
     * <p>所有 task_conf 的序列化收口在此，禁止在业务代码中手工拼接 JSON。
     */
    public String buildTaskConf(String aid, String pointDesc) {
        if (!StringUtils.hasText(aid) || !StringUtils.hasText(pointDesc)) {
            throw new ScheduleValidationException("任务执行配置aid与pointDesc均不能为空");
        }
        AgentTaskConfModel conf = new AgentTaskConfModel();
        conf.setAid(aid);
        conf.setPointDesc(pointDesc);
        try {
            return objectMapper.writeValueAsString(conf);
        } catch (Exception e) {
            throw new ScheduleValidationException("任务执行配置JSON序列化失败", e);
        }
    }

    /**
     * 任务执行配置统一解析入口：按 task_type 解析 task_conf，字段缺失时抛校验异常。
     *
     * <p>所有 task_conf 的反序列化收口在此，执行侧/实例生成侧共用。
     */
    public AgentTaskConfModel parseTaskConf(ScheduleTaskShadePojo task) {
        if (task == null) {
            throw new ScheduleValidationException("周期任务不能为空");
        }
        Integer taskType =
                task.getTaskType() == null
                        ? ScheduleTaskTypeEnum.AGENT.getCode()
                        : task.getTaskType();
        if (!ScheduleTaskTypeEnum.AGENT.getCode().equals(taskType)) {
            throw new ScheduleValidationException("暂不支持的任务类型: " + taskType);
        }
        if (!StringUtils.hasText(task.getTaskConf())) {
            throw new ScheduleValidationException("任务执行配置不能为空, taskId=" + task.getId());
        }
        try {
            return parseTaskConf(task.getTaskConf());
        } catch (ScheduleValidationException e) {
            throw new ScheduleValidationException(e.getMessage() + ", taskId=" + task.getId(), e);
        }
    }

    /**
     * 任务执行配置 JSON 解析（Runner 侧入口）：{@code JobClient} 载荷只携带原始 taskConf 字符串， 由各 Runner
     * 自行调用本方法解析为自己的配置模型，避免调度框架耦合具体任务配置类。
     */
    public AgentTaskConfModel parseTaskConf(String taskConf) {
        if (!StringUtils.hasText(taskConf)) {
            throw new ScheduleValidationException("任务执行配置不能为空");
        }
        AgentTaskConfModel conf;
        try {
            conf = objectMapper.readValue(taskConf, AgentTaskConfModel.class);
        } catch (Exception e) {
            throw new ScheduleValidationException("任务执行配置JSON解析失败", e);
        }
        if (conf == null || !StringUtils.hasText(conf.getAid())) {
            throw new ScheduleValidationException("任务执行配置aid缺失");
        }
        if (!StringUtils.hasText(conf.getPointDesc())) {
            throw new ScheduleValidationException("任务执行配置pointDesc缺失");
        }
        return conf;
    }

    /**
     * 草稿 POJO 组装提交请求：把草稿记录的字段封装为提交请求对象（含 taskConf 兜底构建）。
     *
     * <p>草稿表未存 task_conf，因此此处按 Agent 类型构建；外部调用方（如后续 MCP 类型）可自行传入 taskConf 覆盖。
     */
    public ScheduleTaskSubmitReq buildSubmitReq(AiAgentTaskShadePojo agentTask) {
        if (agentTask == null || agentTask.getId() == null) {
            throw new ScheduleValidationException("调度任务不存在");
        }
        String taskConf = agentTask.getTaskConf();
        AgentTaskConfModel taskConfModel = parseTaskConf(taskConf);
        ScheduleTaskSubmitReq req = new ScheduleTaskSubmitReq();
        req.setTaskId(agentTask.getId());
        req.setTaskConf(taskConf);
        req.setAid(
                StringUtils.hasText(agentTask.getAid())
                        ? agentTask.getAid()
                        : taskConfModel.getAid());
        req.setTaskName(agentTask.getTaskName());
        req.setUserId(agentTask.getUserId());
        req.setPointDesc(taskConfModel.getPointDesc());
        req.setScheduleConf(agentTask.getScheduleConf());
        req.setScheduleType(agentTask.getScheduleType());
        return req;
    }

    /** 提交请求结构校验：字段齐全且合法后才能进入克隆构建。 */
    public void validateSubmitReq(ScheduleTaskSubmitReq req) {
        if (req == null) {
            throw new ScheduleValidationException("提交请求不能为空");
        }
        if (req.getTaskId() == null) {
            throw new ScheduleValidationException("任务ID不能为空");
        }
        if (!StringUtils.hasText(req.getAid())) {
            throw new ScheduleValidationException("aid不能为空");
        }
        if (!StringUtils.hasText(req.getTaskName())) {
            throw new ScheduleValidationException("任务名称不能为空");
        }
        if (!StringUtils.hasText(req.getTaskConf())) {
            throw new ScheduleValidationException("任务执行配置不能为空");
        }
        parseTaskConf(req.getTaskConf());
        if (req.getScheduleType() != null
                && ScheduleTaskStatusEnum.getByCode(req.getScheduleType()) == null) {
            throw new ScheduleValidationException("任务调度状态非法");
        }
        parseScheduleConf(req.getScheduleConf());
    }

    /**
     * 提交请求转换为已提交周期任务：显式字段复制（不用 BeanUtils 全量复制）。
     *
     * <p>task_conf 优先取调用方传入的 {@code req.taskConf}（后续新任务类型由调用方按 task_type 组装传入）； 为空时按平铺字段兜底构建（当前
     * Agent 类型）。冗余列 aid 与 task_conf 同一请求来源写入，保证同源一致。
     */
    public ScheduleTaskShadePojo toScheduleTask(ScheduleTaskSubmitReq req) {
        validateSubmitReq(req);
        ScheduleTaskShadePojo task = new ScheduleTaskShadePojo();
        task.setTaskId(req.getTaskId());
        task.setTaskType(ScheduleTaskTypeEnum.AGENT.getCode());
        task.setTaskConf(resolveTaskConf(req));
        task.setAid(req.getAid());
        task.setTaskName(req.getTaskName());
        task.setUserId(req.getUserId());
        task.setScheduleConf(req.getScheduleConf());
        task.setScheduleType(
                req.getScheduleType() == null
                        ? ScheduleTaskStatusEnum.NORMAL.getCode()
                        : req.getScheduleType());
        task.setId(null);
        task.setIsDeleted(0);
        return task;
    }

    /**
     * task_conf 解析：优先调用方传入；为空时按平铺字段（aid + pointDesc）兜底构建。 传入值必须能解析为合法 AgentTaskConfModel，防止非法 JSON
     * 直接落库。
     */
    private String resolveTaskConf(ScheduleTaskSubmitReq req) {
        parseTaskConf(req.getTaskConf());
        return req.getTaskConf();
    }

    public ScheduleTaskVo toTaskVo(AiAgentTaskShadePojo pojo) {
        ScheduleTaskVo vo = new ScheduleTaskVo();
        BeanUtils.copyProperties(pojo, vo);
        fillScheduleInfo(vo, pojo.getScheduleConf());
        // 草稿的 Prompt 已收拢到 task_conf；列表/编辑回显保持平铺 pointDesc 字段供前端使用。
        try {
            AgentTaskConfModel conf = parseTaskConf(pojo.getTaskConf());
            vo.setPointDesc(conf.getPointDesc());
            vo.setModelId(conf.getModelId());
            vo.setWorkspaceId(conf.getWorkspaceId());
        } catch (ScheduleValidationException ignored) {
            // 不因个别脏数据阻断查询。
        }
        return vo;
    }

    public ScheduleTaskVo toTaskVo(ScheduleTaskShadePojo pojo) {
        ScheduleTaskVo vo = new ScheduleTaskVo();
        BeanUtils.copyProperties(pojo, vo);
        fillScheduleInfo(vo, pojo.getScheduleConf());
        // 周期任务的 Prompt 已收拢到 task_conf；列表回显保持平铺 pointDesc 字段供前端使用。
        try {
            AgentTaskConfModel conf = parseTaskConf(pojo);
            vo.setPointDesc(conf.getPointDesc());
            vo.setModelId(conf.getModelId());
            vo.setWorkspaceId(conf.getWorkspaceId());
        } catch (ScheduleValidationException ignored) {
            // 周期任务列表页不因个别脏数据阻断查询，pointDesc 留空。
        }
        return vo;
    }

    private void fillScheduleInfo(ScheduleTaskVo vo, String scheduleConf) {
        ScheduleConfModel conf = parseScheduleConf(scheduleConf);
        vo.setScheduleConfObj(conf);
        if (!StringUtils.hasText(conf.getConf())) {
            return;
        }
        try {
            LocalDateTime next = CronExpression.parse(conf.getConf()).next(LocalDateTime.now());
            if (next != null) {
                vo.setNextExecutionTime(next.format(NEXT_EXECUTION_FORMATTER));
            }
        } catch (IllegalArgumentException ignored) {
            // 配置保存时已有合法性校验；兼容历史异常数据时不阻断任务列表查询。
        }
    }

    public String getCurrentUserId() {
        return scheduleAccessControl.getCurrentUserId();
    }

    public boolean isAdminUser(String userId) {
        return ADMIN_USER_ID.equals(userId);
    }

    public boolean canOperateOwner(String ownerUserId) {
        String currentUserId = getCurrentUserId();
        return isAdminUser(currentUserId) || currentUserId.equals(ownerUserId);
    }

    public void validateCanOperateOwner(String ownerUserId, String noPermissionMessage) {
        if (!canOperateOwner(ownerUserId)) {
            throw new ScheduleValidationException(noPermissionMessage);
        }
    }
}
