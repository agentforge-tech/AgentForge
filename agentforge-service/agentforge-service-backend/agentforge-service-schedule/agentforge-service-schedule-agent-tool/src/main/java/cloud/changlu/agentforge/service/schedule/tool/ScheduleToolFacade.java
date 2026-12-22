package cloud.changlu.agentforge.service.schedule.tool;

import cloud.changlu.agentforge.service.schedule.tool.domain.context.ScheduleAgentToolContext;
import cloud.changlu.agentforge.service.schedule.tool.exception.ScheduleToolException;
import cloud.changlu.agentforge.service.schedule.tool.domain.schedule.ScheduleSpec;
import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleJobPageReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskPageReq;
import cloud.changlu.agentforge.service.schedule.domain.model.AgentTaskConfModel;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskUpsertReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobVo;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.text.SimpleDateFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 定时任务 Tool 与现有调度领域 Service 之间的安全适配层。
 *
 * <p>负责绑定当前 Agent 上下文、编译结构化周期、实现 PATCH 更新、执行乐观版本检查、 限制分页和日志大小，并把领域返回值转换为统一 Tool Result。实际增删改查全部复用现有
 * Schedule Service，确保页面端已有的权限、事务和领域规则继续生效，不绕过 Service 访问 Mapper。
 *
 * <p>审批通过后仍会在这里重新校验目标归属和版本：任务或实例必须属于当前 {@code aid}， 等待审批期间数据发生变化则返回 {@code SCHEDULE_CONFLICT}，要求
 * Agent 重新查询并发起审批。本类保持 JDK8 语法。
 */
public class ScheduleToolFacade {
    // Tool 层统一限制分页和日志体积，避免模型一次调用把大结果塞满上下文窗口。
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_LOG_LENGTH = 12000;
    private final ScheduleAgentToolContext context;
    private final cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService
            agentTaskService;
    private final cloud.changlu.agentforge.service.schedule.service.IScheduleTaskShadeService
            taskService;
    private final cloud.changlu.agentforge.service.schedule.service.IScheduleJobService jobService;
    private final ScheduleExpressionCompiler compiler;
    private final ScheduleToolTransactionService transactionService;
    private final ObjectMapper objectMapper;

    public ScheduleToolFacade(
            ScheduleAgentToolContext context,
            cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService
                    agentTaskService,
            cloud.changlu.agentforge.service.schedule.service.IScheduleTaskShadeService
                    taskService,
            cloud.changlu.agentforge.service.schedule.service.IScheduleJobService jobService,
            ScheduleExpressionCompiler compiler,
            ScheduleToolTransactionService transactionService,
            ObjectMapper objectMapper) {
        this.context = context;
        this.agentTaskService = agentTaskService;
        this.taskService = taskService;
        this.jobService = jobService;
        this.compiler = compiler;
        this.transactionService = transactionService;
        this.objectMapper = objectMapper;
    }

    public Long trustedUserId() {
        return context.getUserId();
    }

    /** 查询当前 Agent 下的任务；分页大小会被限制在安全范围内。 */
    public Object listTasks(String taskName, Integer page, Integer pageSize) {
        ScheduleTaskPageReq req = new ScheduleTaskPageReq();
        req.setAid(context.getAid());
        req.setTaskName(taskName);
        req.setCurrentPage(page(page));
        req.setPageSize(size(pageSize));
        return ok("查询成功", agentTaskService.pageTasks(req));
    }

    /** 创建并提交生效一个任务。 任务归属固定使用可信上下文中的 aid，领域 Service 会再次检查当前操作者权限。 */
    public Object create(String name, String prompt, ScheduleSpec schedule, Boolean enabled) {
        requireText(name, "taskName");
        requireText(prompt, "prompt");
        ScheduleTaskUpsertReq req = new ScheduleTaskUpsertReq();
        req.setAid(context.getAid());
        req.setTaskName(name.trim());
        req.setTaskConf(buildTaskConf(context.getAid(), prompt.trim()));
        req.setScheduleConf(compiler.compile(schedule));
        req.setScheduleType(Boolean.FALSE.equals(enabled) ? 1 : 0);
        // 不直接访问 Mapper：复用领域 Service，确保页面端已有的操作者权限和业务校验仍然生效。
        Long id = transactionService.upsertAndSubmit(req);
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("taskId", id);
        data.put("enabled", !Boolean.FALSE.equals(enabled));
        data.put("timezone", context.getTimezone());
        data.put(
                "nextExecutions",
                compiler.nextExecutions(schedule, context.getTimezone(), 3));
        return ok("已创建并提交定时任务", data);
    }

    /** 按 PATCH 语义更新任务并重新提交。 未传字段沿用服务端当前值，expectedModifyTime 不一致时拒绝执行，防止审批期间覆盖他人修改。 */
    public Object update(
            Long id, String name, String prompt, ScheduleSpec schedule, String expectedModifyTime) {
        ScheduleTaskVo old = task(id);
        checkVersion(old, expectedModifyTime);
        ScheduleTaskUpsertReq req = new ScheduleTaskUpsertReq();
        req.setId(id);
        req.setAid(context.getAid());
        // PATCH 语义：模型未明确传入的字段必须沿用服务端当前值，不能被 null 意外清空。
        req.setTaskName(name == null ? old.getTaskName() : name.trim());
        req.setTaskConf(
                prompt == null
                        ? old.getTaskConf()
                        : buildTaskConf(context.getAid(), prompt.trim()));
        req.setScheduleConf(schedule == null ? old.getScheduleConf() : compiler.compile(schedule));
        req.setScheduleType(old.getScheduleType());
        transactionService.upsertAndSubmit(req);
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("taskId", id);
        data.put("timezone", context.getTimezone());
        if (schedule != null) {
            data.put(
                    "nextExecutions",
                    compiler.nextExecutions(schedule, context.getTimezone(), 3));
        }
        return ok("已更新并重新提交定时任务", data);
    }

    /** 冻结或恢复当前 Agent 的任务，并在修改前执行乐观版本检查。 */
    public Object setState(Long id, Boolean enabled, String expectedModifyTime) {
        if (enabled == null) {
            throw new ScheduleToolException("enabled不能为空");
        }
        ScheduleTaskVo old = task(id);
        checkVersion(old, expectedModifyTime);
        transactionService.updateState(id, enabled);
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("taskId", id);
        data.put("enabled", enabled);
        return ok(enabled ? "已恢复定时任务" : "已冻结定时任务", data);
    }

    /** 永久删除当前 Agent 的任务；目标归属和版本均在执行前重新校验。 */
    public Object delete(Long id, String expectedModifyTime) {
        ScheduleTaskVo old = task(id);
        checkVersion(old, expectedModifyTime);
        transactionService.delete(id);
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("taskId", id);
        return ok("已删除定时任务", data);
    }

    /** 查询指定 Agent 任务的运行实例。 Facade 会先把外部使用的 Agent 任务 ID 转换为内部周期任务 ID，避免模型理解表关联。 */
    public Object listRuns(
            Long agentTaskId,
            List<Integer> statuses,
            String start,
            String end,
            Integer page,
            Integer pageSize) {
        ScheduleTaskVo task = task(agentTaskId);
        ScheduleJobPageReq req = new ScheduleJobPageReq();
        req.setAid(context.getAid());
        req.setTaskId(task.getTaskId());
        req.setStatuses(statuses);
        req.setStartCycTime(start);
        req.setEndCycTime(end);
        req.setCurrentPage(page(page));
        req.setPageSize(size(pageSize));
        return ok("查询成功", jobService.pageJobs(req));
    }

    /** 提交实例异步重跑。 返回成功仅表示进入重跑队列，不代表实例已经执行完成；调用方应随后查询结果。 */
    public Object rerun(Long runId) {
        // 领域 Service 只校验“用户可管理该实例所属 Agent”；这里再收紧为当前会话 aid，防止跨 Agent。
        run(runId, null);
        transactionService.rerun(runId);
        // rerun 是异步提交，返回文案刻意不声称任务已经执行完成。
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("runId", runId);
        return ok("已提交重跑，请稍后查询运行结果", data);
    }

    /** 查询当前 Agent 实例的运行日志，并对大日志进行截断以保护模型上下文。 */
    public Object result(String jobId) {
        requireText(jobId, "jobId");
        run(null, jobId);
        String log = jobService.getJobLogInfo(jobId);
        boolean truncated = log != null && log.length() > MAX_LOG_LENGTH;
        if (truncated) {
            log = log.substring(0, MAX_LOG_LENGTH) + "\n...[结果已截断]";
        }
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("jobId", jobId);
        data.put("result", log);
        data.put("truncated", truncated);
        return ok("查询成功", data);
    }

    private ScheduleTaskVo task(Long id) {
        if (id == null) {
            throw new ScheduleToolException("taskId不能为空");
        }
        // 现有领域接口没有按 Agent 任务 ID 查询 VO 的方法，因此遍历受限分页，并始终携带可信 aid。
        int current = 1;
        do {
            ScheduleTaskPageReq req = new ScheduleTaskPageReq();
            req.setAid(context.getAid());
            req.setCurrentPage(current);
            req.setPageSize(MAX_PAGE_SIZE);
            PageResult<List<ScheduleTaskVo>> page = agentTaskService.pageTasks(req);
            ScheduleTaskVo found = null;
            for (ScheduleTaskVo item : page.getData()) {
                if (Objects.equals(item.getId(), id)) {
                    found = item;
                    break;
                }
            }
            if (found != null) {
                return found;
            }
            if (current >= page.getTotalPage()) {
                break;
            }
            current++;
        } while (true);
        throw new ScheduleToolException("TASK_NOT_FOUND: 当前Agent下不存在该任务");
    }

    private ScheduleJobVo run(Long id, String jobId) {
        int current = 1;
        do {
            ScheduleJobPageReq req = new ScheduleJobPageReq();
            req.setAid(context.getAid());
            req.setCurrentPage(current);
            req.setPageSize(MAX_PAGE_SIZE);
            PageResult<List<ScheduleJobVo>> page = jobService.pageJobs(req);
            ScheduleJobVo found = null;
            for (ScheduleJobVo item : page.getData()) {
                boolean matched =
                        id != null
                                ? Objects.equals(item.getId(), id)
                                : Objects.equals(item.getJobId(), jobId);
                if (matched) {
                    found = item;
                    break;
                }
            }
            if (found != null) {
                return found;
            }
            if (current >= page.getTotalPage()) {
                break;
            }
            current++;
        } while (true);
        throw new ScheduleToolException("RUN_NOT_FOUND: 当前Agent下不存在该实例");
    }

    private void checkVersion(ScheduleTaskVo task, String expected) {
        // 审批可能停留较久；执行前比较修改时间，保证用户批准的是 Formatter 当时展示的版本。
        if (expected == null || expected.trim().isEmpty()) {
            throw new ScheduleToolException("expectedModifyTime不能为空，请先查询任务");
        }
        if (task.getModifyTime() == null) {
            throw new ScheduleToolException("SCHEDULE_CONFLICT: 任务缺少版本信息，请重新查询");
        }
        String actual = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(task.getModifyTime());
        String normalized = expected.replace('T', ' ');
        if (normalized.length() >= 19) {
            normalized = normalized.substring(0, 19);
        }
        if (!actual.equals(normalized)) {
            throw new ScheduleToolException("SCHEDULE_CONFLICT: 任务已变化，请重新查询并确认");
        }
    }

    private int page(Integer value) {
        return value == null ? 1 : Math.max(1, value);
    }

    private int size(Integer value) {
        return value == null ? 10 : Math.max(1, Math.min(MAX_PAGE_SIZE, value));
    }

    private void requireText(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new ScheduleToolException(field + "不能为空");
        }
    }

    private String buildTaskConf(String aid, String pointDesc) {
        AgentTaskConfModel conf = new AgentTaskConfModel();
        conf.setAid(aid);
        conf.setPointDesc(pointDesc);
        try {
            return objectMapper.writeValueAsString(conf);
        } catch (JsonProcessingException e) {
            throw new ScheduleToolException("TASK_CONF_SERIALIZE_FAILED: 任务执行配置序列化失败", e);
        }
    }

    private Map<String, Object> ok(String message, Object data) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("success", true);
        result.put("code", "OK");
        result.put("message", message);
        result.put("data", data);
        return result;
    }
}
