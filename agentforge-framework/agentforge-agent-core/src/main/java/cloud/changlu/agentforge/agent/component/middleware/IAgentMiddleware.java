package cloud.changlu.agentforge.agent.component.middleware;

import cloud.changlu.agentforge.agent.component.governance.interrupt.domain.AgentSuspendInfo;
import cloud.changlu.agentforge.agent.component.governance.interrupt.domain.InterruptResumeContext;
import cloud.changlu.agentforge.agent.domain.pojo.AgentChatContext;
import cloud.changlu.agentforge.agent.domain.vo.StepResult;
import cloud.changlu.agentforge.agent.domain.vo.StopResult;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.model.chat.response.ChatResponse;

import java.util.List;

/**
 * @description Agent中间件接口，用于在Agent执行的不同阶段插入自定义逻辑，参考LangChain的AgentMiddleware设计
 * @author changlu
 * @date 2026/9/16
 */
public interface IAgentMiddleware {

    /**
     * 在Agent初始化完成时调用，此时AgentChatContext已经构建完毕。 用于执行中间件的初始化操作，例如注册监听器、加载配置、记录会话开始信息
     *
     * @param chatContext 聊天上下文（已完整构建）
     */
    default void onInitComplete(AgentChatContext chatContext) {}

    // ===================== Loop生命周期相关回调 ===================== //

    /**
     * 在单轮loop开始前调用
     *
     * @param currentStep 当前步骤号
     * @param chatContext 聊天上下文
     */
    default void beforeLoop(int currentStep, AgentChatContext chatContext) {}

    /**
     * 在单轮loop结束后调用
     *
     * @param currentStep 当前步骤号
     * @param stepResult 当前轮执行结果
     * @param chatContext 聊天上下文
     */
    default void afterLoop(int currentStep, StepResult stepResult, AgentChatContext chatContext) {}

    /**
     * 在单轮loop执行异常时调用
     *
     * @param currentStep 当前步骤号
     * @param error 当前轮异常
     * @param chatContext 聊天上下文
     */
    default void onLoopError(int currentStep, Throwable error, AgentChatContext chatContext) {}

    // ===================== 中断与恢复相关回调 ===================== //

    /**
     * 权限审核 / AskUser 中断被冻结时调用，流式与非流式入口都会触发。 可用于向外部系统推送中断事件。
     *
     * @param currentStep 当前步骤号
     * @param suspendInfo 挂起信息（批次ID与全部中断项）
     * @param chatContext 聊天上下文
     */
    default void onInterruptRequested(
            int currentStep, AgentSuspendInfo suspendInfo, AgentChatContext chatContext) {}

    /**
     * 中断恢复已被抢占、但尚未执行任何工具副作用前调用。
     *
     * @param resumeContext 恢复上下文，可读取审批动作和 AskUser 结构化答案
     * @param chatContext 聊天上下文
     */
    default void onBeforeInterruptResume(
            InterruptResumeContext resumeContext, AgentChatContext chatContext) {}

    /**
     * 中断恢复已应用完冻结批次并写回 ChatMemory 后调用。
     *
     * @param resumeContext 恢复上下文
     * @param chatContext 聊天上下文
     */
    default void onAfterInterruptResume(
            InterruptResumeContext resumeContext, AgentChatContext chatContext) {}

    /**
     * 中断恢复应用阶段发生异常时调用，异常仍会继续向上抛出。
     *
     * @param resumeContext 恢复上下文
     * @param error 恢复应用过程中的异常
     * @param chatContext 聊天上下文
     */
    default void onInterruptResumeError(
            InterruptResumeContext resumeContext, Throwable error, AgentChatContext chatContext) {}

    // ===================== AI调用重试相关回调 ===================== //

    /**
     * 当AI调用触发重试时调用
     *
     * @param currentStep 当前步骤号
     * @param chatRequest 聊天请求
     * @param chatContext 聊天上下文
     * @param retryCount 当前重试次数（从1开始，1表示第一次重试）
     * @param maxRetries 最大重试次数
     * @param delayMs 本次重试前的退避等待时间
     * @param lastException 上一次尝试的异常
     */
    default void onAiCallRetry(
            int currentStep,
            ChatRequest chatRequest,
            AgentChatContext chatContext,
            int retryCount,
            int maxRetries,
            long delayMs,
            Exception lastException) {}

    // ===================== 工具执行相关回调 ===================== //

    /**
     * 在工具执行之前调用（单个工具）
     *
     * @param toolRequest 工具执行请求
     * @param chatContext 聊天上下文
     */
    default void beforeToolExecution(
            ToolExecutionRequest toolRequest, AgentChatContext chatContext) {}

    /**
     * 在工具执行之后调用（单个工具），可改写写回记忆的工具结果
     *
     * @param toolRequest 工具执行请求
     * @param toolResult 工具执行结果
     * @param chatContext 聊天上下文
     * @return 处理后的工具执行结果
     */
    default String afterToolExecution(
            ToolExecutionRequest toolRequest, String toolResult, AgentChatContext chatContext) {
        return toolResult;
    }

    /**
     * 在工具执行发生错误时调用
     *
     * @param toolRequest 工具执行请求
     * @param error 执行过程中抛出的异常
     * @param chatContext 聊天上下文
     */
    default void onToolExecutionError(
            ToolExecutionRequest toolRequest, Throwable error, AgentChatContext chatContext) {}

    /**
     * 在并发工具执行之前调用（一组工具）
     *
     * @param toolRequests 工具执行请求列表
     * @param chatContext 聊天上下文
     */
    default void beforeConcurrentToolExecution(
            List<ToolExecutionRequest> toolRequests, AgentChatContext chatContext) {}

    /**
     * 并发批次中的某一个工具执行完成时调用。该回调仅用于观测，结果的改写与消息顺序由 {@link #afterConcurrentToolExecution(List, List,
     * AgentChatContext)} 负责。
     *
     * @param toolRequest 工具执行请求
     * @param toolResult 工具执行结果
     * @param error 执行异常（成功时为 null）
     * @param chatContext 聊天上下文
     */
    default void onConcurrentToolExecutionComplete(
            ToolExecutionRequest toolRequest,
            String toolResult,
            Throwable error,
            AgentChatContext chatContext) {}

    /**
     * 在并发工具执行之后调用（一组工具），结果会沿中间件链依次传递
     *
     * @param toolRequests 工具执行请求列表
     * @param toolResults 工具执行结果列表（与 toolRequests 一一对应）
     * @param chatContext 聊天上下文
     * @return 处理后的结果列表（长度必须与 toolRequests 相同）
     */
    default List<String> afterConcurrentToolExecution(
            List<ToolExecutionRequest> toolRequests,
            List<String> toolResults,
            AgentChatContext chatContext) {
        return toolResults;
    }

    // ===================== 模型调用相关回调 ===================== //

    /**
     * 在模型调用之前调用
     *
     * @param currentStep 当前步骤号
     * @param chatRequest 聊天请求
     * @param chatContext 聊天上下文
     * @return 处理后的聊天请求（返回null将阻止调用）
     */
    default ChatRequest beforeModelCall(
            int currentStep, ChatRequest chatRequest, AgentChatContext chatContext) {
        return chatRequest;
    }

    /**
     * 在模型调用之后调用
     *
     * @param currentStep 当前步骤号
     * @param chatRequest 聊天请求
     * @param chatResponse 聊天响应
     * @param chatContext 聊天上下文
     * @return 处理后的聊天响应（返回null将使用原始响应）
     */
    default ChatResponse afterModelCall(
            int currentStep,
            ChatRequest chatRequest,
            ChatResponse chatResponse,
            AgentChatContext chatContext) {
        return chatResponse;
    }

    /**
     * 在模型调用发生错误时调用
     *
     * @param currentStep 当前步骤号
     * @param chatRequest 聊天请求
     * @param error 异常
     * @param chatContext 聊天上下文
     */
    default void onModelCallError(
            int currentStep,
            ChatRequest chatRequest,
            Throwable error,
            AgentChatContext chatContext) {}

    // ===================== Agent停止相关回调 ===================== //

    /**
     * 在Agent停止执行时调用（无论是正常结束、取消还是达到最大步数）
     *
     * @param currentStep 当前步骤号（停止时的步骤）
     * @param stopResult 停止结果（包含状态信息和运行结果）
     * @param chatContext 聊天上下文
     */
    default void onStop(int currentStep, StopResult stopResult, AgentChatContext chatContext) {}

    /**
     * 在Agent因错误而停止时调用
     *
     * @param currentStep 当前步骤号（错误发生时的步骤）
     * @param error 发生的异常
     * @param chatContext 聊天上下文
     */
    default void onStopWithError(int currentStep, Throwable error, AgentChatContext chatContext) {}
}
