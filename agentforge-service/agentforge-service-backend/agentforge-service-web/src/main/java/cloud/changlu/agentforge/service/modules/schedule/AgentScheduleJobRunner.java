package cloud.changlu.agentforge.service.modules.schedule;

import cloud.changlu.agentforge.agent.domain.vo.ChatResult;
import cloud.changlu.agentforge.agent.enums.AgentRunState;
import cloud.changlu.agentforge.service.modules.agent.domain.config.AgentRuntimeConfig;
import cloud.changlu.agentforge.service.modules.agent.domain.req.AgentChatReq;
import cloud.changlu.agentforge.service.modules.agent.enums.AgentRunScene;
import cloud.changlu.agentforge.service.modules.agent.runtime.base.IAgentManager;
import cloud.changlu.agentforge.service.modules.agent.runtime.context.AgentInitContext;
import cloud.changlu.agentforge.service.modules.agent.runtime.factory.AgentManagerFactory;
import cloud.changlu.agentforge.service.modules.agent.service.impl.AgentRuntimeConfigResolver;
import cloud.changlu.agentforge.service.schedule.domain.model.AgentTaskConfModel;
import cloud.changlu.agentforge.service.schedule.domain.vo.JobClient;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobRunResultVo;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleRunState;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleTaskTypeEnum;
import cloud.changlu.agentforge.service.schedule.service.ScheduleJobRunner;
import cloud.changlu.agentforge.service.schedule.service.impl.ScheduleTaskSupport;
import cloud.changlu.agentforge.service.schedule.utils.ScheduleJobUtils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Agent 调度任务执行器（task_type=1）：把已提交的周期任务实例接到现有 Agent 运行时链路执行。
 *
 * <p>声明为 {@link ScheduleJobRunner} 的 Bean 后会覆盖自动配置中的默认空执行器。 执行时按最新的 Agent 配置（当前配置表）初始化 Agent，
 * 从受理时生成的 applicationId 拆出 memoryId/executionId 作为会话与执行标识（trace 快照按 memoryId 落库、executionId
 * 与调度记录一一对应）， 一次性同步执行并回填结果与运行状态。
 *
 * <p>本 Runner 只依赖自包含的执行载荷 {@link JobClient}：把其中的原始 taskConf JSON 解析为 {@link
 * AgentTaskConfModel}（Agent 自身的任务配置模型），不接触 schedule 侧 DB POJO，与调度框架解耦。
 */
@Component
public class AgentScheduleJobRunner implements ScheduleJobRunner {

    private static final Logger log = LoggerFactory.getLogger(AgentScheduleJobRunner.class);

    private final AgentRuntimeConfigResolver runtimeConfigResolver;
    private final AgentManagerFactory agentManagerFactory;
    private final ScheduleTaskSupport scheduleTaskSupport;

    public AgentScheduleJobRunner(
            AgentRuntimeConfigResolver runtimeConfigResolver,
            AgentManagerFactory agentManagerFactory,
            ScheduleTaskSupport scheduleTaskSupport) {
        this.runtimeConfigResolver = runtimeConfigResolver;
        this.agentManagerFactory = agentManagerFactory;
        this.scheduleTaskSupport = scheduleTaskSupport;
    }

    @Override
    public boolean supports(Integer taskType) {
        return ScheduleTaskTypeEnum.AGENT.getCode().equals(taskType);
    }

    @Override
    public ScheduleJobRunResultVo run(JobClient jobClient) {
        ScheduleJobRunResultVo result = new ScheduleJobRunResultVo();
        String jobId = jobClient == null ? null : jobClient.getJobId();
        if (!StringUtils.hasText(jobId)) {
            result.setState(ScheduleRunState.MODEL_CALL_ERROR);
            result.setRes("调度实例不能为空");
            return result;
        }
        // ★ 会话/执行标识必须取自受理时生成的 applicationId（memoryId + "_" + executionId）：
        // memoryId → AgentRequest.memoryId（trace 快照会话维度，稳定为 schedule_{jobId}）；
        // executionId → AgentRequest.executionId（与 schedule_job.applicationId 记录的执行一一对应）。
        // 不能把整串 applicationId 当 sessionId（memoryId 每次执行都变，trace 追踪散掉），
        // 也不能现场 createExecutionId 生成新执行 ID（与调度侧记录对不上，无法回查追踪）。
        String applicationId = jobClient.getApplicationId();
        String sessionId = ScheduleJobUtils.parseMemoryId(applicationId);
        String executionId = ScheduleJobUtils.parseExecutionId(applicationId);
        if (!StringUtils.hasText(sessionId)) {
            sessionId = ScheduleJobUtils.buildMemoryId(jobId);
        }
        if (!StringUtils.hasText(executionId)) {
            executionId = ScheduleJobUtils.buildExecutionId();
        }
        result.setSessionId(sessionId);

        // 载荷携带原始 taskConf JSON，由本 Runner 解析为 Agent 执行配置（任务模型解耦，校验收口在
        // ScheduleTaskSupport）。
        AgentTaskConfModel taskConf;
        try {
            taskConf = scheduleTaskSupport.parseTaskConf(jobClient.getTaskConf());
        } catch (RuntimeException e) {
            String message = e.getMessage() == null ? "调度任务配置非法" : e.getMessage();
            log.warn(
                    "调度任务配置解析失败, taskId={}, jobId={}, reason={}",
                    jobClient.getTaskId(),
                    jobId,
                    message);
            result.setState(ScheduleRunState.MODEL_CALL_ERROR);
            result.setRes(message);
            return result;
        }

        String aid =
                StringUtils.hasText(taskConf.getAid()) ? taskConf.getAid() : jobClient.getAid();
        log.info(
                "执行调度任务实例, aid={}, taskId={}, jobId={}, cycTime={}",
                aid,
                jobClient.getTaskId(),
                jobId,
                jobClient.getCycTime());

        try {
            // 使用当前最新的 Agent 配置（与编辑页一致），不强制要求已发布，便于初步阶段直接跑通。
            AgentRuntimeConfig config = runtimeConfigResolver.resolve(aid, true);
            IAgentManager<Object, Object> agentManager =
                    agentManagerFactory.getAgentManagerByType(config.getType());
            Object agent =
                    agentManager.getAgentAndInitAgent(
                            AgentInitContext.builder()
                                    .aid(config.getAid())
                                    .agentName(config.getName())
                                    .agentConfig(config.getAgentConfig())
                                    .debug(false)
                                    .scene(AgentRunScene.SCHEDULED.getCode())
                                    .channelId(AgentInitContext.WEBSITE_CHANNEL_ID)
                                    .build());

            AgentChatReq req = new AgentChatReq();
            req.setAid(config.getAid());
            // memoryId/executionId 均来自 applicationId 拆分（受理时已定），保证 trace 与调度记录可关联。
            req.setSessionId(sessionId);
            req.setMessage(taskConf.getPointDesc());
            req.setIsDebug(Boolean.FALSE);
            req.setUserId(resolveUserId(jobClient.getUserId()));
            req.setExecutionId(executionId);

            ChatResult chatResult = agentManager.ask(agent, req);
            result.setRes(chatResult == null ? null : chatResult.getRes());
            result.setState(toScheduleState(chatResult == null ? null : chatResult.getRunState()));
            log.info(
                    "调度任务实例执行完成, aid={}, taskId={}, jobId={}, state={}, answerLength={}",
                    aid,
                    jobClient.getTaskId(),
                    jobId,
                    result.getStateCode(),
                    result.getRes() == null ? 0 : result.getRes().length());
        } catch (Exception e) {
            log.error(
                    "调度任务实例执行失败, aid={}, taskId={}, jobId={}",
                    aid,
                    jobClient.getTaskId(),
                    jobId,
                    e);
            result.setState(ScheduleRunState.MODEL_CALL_ERROR);
            result.setRes(e.getMessage());
        }
        return result;
    }

    private Long resolveUserId(String userId) {
        if (!StringUtils.hasText(userId)) {
            return null;
        }
        try {
            return Long.valueOf(userId.trim());
        } catch (NumberFormatException e) {
            log.warn("调度任务 userId 不是有效数字，忽略用户上下文: {}", userId);
            return null;
        }
    }

    private ScheduleRunState toScheduleState(AgentRunState runState) {
        if (runState == null) {
            return ScheduleRunState.UNKNOWN;
        }
        switch (runState) {
            case SUCCESS:
                return ScheduleRunState.SUCCESS;
            case MODEL_CALL_ERROR:
                return ScheduleRunState.MODEL_CALL_ERROR;
            case CANCEL:
                return ScheduleRunState.CANCEL;
            case MAX_STEPS:
                return ScheduleRunState.MAX_STEPS;
            case WAITING_INTERRUPT:
            default:
                return ScheduleRunState.UNKNOWN;
        }
    }
}
