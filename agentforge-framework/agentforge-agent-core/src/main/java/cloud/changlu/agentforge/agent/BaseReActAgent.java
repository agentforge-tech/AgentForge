package cloud.changlu.agentforge.agent;

import cloud.changlu.agentforge.agent.component.governance.PermissionInterruptModule;
import cloud.changlu.agentforge.agent.component.state.control.AgentRunControl;
import cloud.changlu.agentforge.agent.component.tool.AgentToolExecutor;
import cloud.changlu.agentforge.agent.domain.pojo.AgentChatContext;
import cloud.changlu.agentforge.agent.domain.vo.StepResult;
import cloud.changlu.agentforge.agent.domain.vo.ThinkResult;
import cloud.changlu.agentforge.agent.enums.AgentRunState;
import cloud.changlu.agentforge.agent.enums.StepState;
import cloud.changlu.agentforge.agent.exception.CancelException;
import cloud.changlu.agentforge.agent.stream.ReActTokenStream;
import cloud.changlu.agentforge.agent.stream.TokenStream;
import cloud.changlu.agentforge.model.chat.StreamingChatModel;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.tool.spec.ToolSpecification;

import java.util.List;

/**
 * BaseReActAgent implements the ReAct (Reasoning and Acting) framework, enabling agents to
 * interleave reasoning and actions. It extends the base Agent class and provides abstract methods
 * for thinking and acting.
 *
 * @author changlu
 * @date 2026/9/16
 */
public abstract class BaseReActAgent extends Agent {

    protected abstract StreamingChatModel getStreamChatModel();

    protected abstract AgentToolExecutor getToolExecutor();

    /** 权限与中断模块；未启用时返回 null。 */
    protected PermissionInterruptModule getPermissionInterruptModule() {
        return null;
    }

    protected abstract List<ToolSpecification> getToolSpecifications();

    protected abstract ThinkResult think(int currentStep, AgentChatContext chatContext);

    protected abstract StepResult act(
            int currentStep, List<ToolExecutionRequest> curActTools, AgentChatContext chatContext);

    @Override
    protected StepResult step(int currentStep, AgentChatContext chatContext) {
        // 初始检查
        checkIsCancelled(chatContext);
        // 思考！
        ThinkResult think = think(currentStep, chatContext);
        // 思考后立即检查
        checkIsCancelled(chatContext);

        Boolean isFinish = think.getIsFinish();
        if (isFinish != null && isFinish) {
            // 若是在初步思考中结束，那就说明不需要进行下一步执行了，直接拿到返回结果
            String res = think.getRunRes();
            AgentRunState runState =
                    think.getState() == null ? AgentRunState.SUCCESS : think.getState();
            return StepResult.toStop(res, runState);
        }

        Boolean shouldAct = think.getNeedAct() != null && think.getNeedAct();
        if (shouldAct) {
            // 行动！
            return act(currentStep, think.getCurActTools(), chatContext);
        }
        return StepResult.builder().state(StepState.RUNNING).res("任务未结束，继续执行下一步，暂无行动指南").build();
    }

    @Override
    protected TokenStream stepStream(AgentChatContext chatContext, AgentRunControl control) {
        return new ReActTokenStream(
                chatContext,
                getStreamChatModel(),
                getToolExecutor(),
                getToolSpecifications(),
                getAgentSettings(),
                getMiddlewareManager(),
                control,
                runRegistry,
                getPermissionInterruptModule());
    }

    // check任务是否被取消
    private void checkIsCancelled(AgentChatContext chatContext) {
        AgentRunControl control = runControl(chatContext);
        if (control != null && control.isCancellationRequested()) {
            throw new CancelException(
                    String.format(
                            "会话：%s 进行问答：%s 在此步think前中断",
                            chatContext.getMemoryId(), chatContext.getQuestion()));
        }
    }
}
