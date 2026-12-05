package cloud.changlu.agentforge.agent;

import cloud.changlu.agentforge.agent.component.state.domain.AgentExecutionState;
import cloud.changlu.agentforge.agent.domain.req.AgentRequest;
import cloud.changlu.agentforge.agent.domain.vo.ChatResult;
import cloud.changlu.agentforge.agent.stream.TokenStream;

import java.util.Optional;

/**
 * @description IAgent agent接口实现
 * @author changlu
 * @date 2026/9/16
 */
public interface IAgent {

    /**
     * 任务运行
     *
     * @param request AgentRequest
     * @return ChatResult
     */
    ChatResult run(AgentRequest request);

    /**
     * 任务流式执行
     *
     * @param request AgentRequest
     * @return TokenStream
     */
    TokenStream runStream(AgentRequest request);

    /**
     * 取消正在执行的任务
     *
     * @param memoryId 会话ID，用于标识要取消的任务
     * @return boolean 是否成功取消
     */
    boolean cancel(Object memoryId, String executionId);

    String createExecutionId();

    Optional<AgentExecutionState> getExecutionState(Object memoryId, String executionId);

    /**
     * 清理会话上下文，释放资源
     *
     * @param memoryId 会话ID
     * @return boolean 是否清理成功
     */
    boolean clearContext(Object memoryId);
}
