package cloud.changlu.agentforge.service.modules.agent.middleware;

import cloud.changlu.agentforge.agent.component.middleware.IStreamingIAgentMiddleware;
import cloud.changlu.agentforge.agent.domain.pojo.AgentChatContext;
import cloud.changlu.agentforge.agent.domain.vo.StopResult;
import cloud.changlu.agentforge.agent.stream.PartialThinking;
import cloud.changlu.agentforge.model.chat.message.ToolExecutionRequest;
import cloud.changlu.agentforge.model.chat.request.ChatRequest;
import cloud.changlu.agentforge.service.modules.agent.runtime.context.ServiceAgentContextAccessor;
import cloud.changlu.agentforge.service.modules.agent.runtime.context.ServiceAgentExecutionContext;
import cloud.changlu.agentforge.service.modules.session.dao.AgentSessionMapper;
import cloud.changlu.agentforge.service.modules.session.dao.AgentSessionMessageMapper;
import cloud.changlu.agentforge.service.modules.session.enums.SessionMessageStatusEnum;
import cloud.changlu.agentforge.service.modules.session.enums.SessionStatusEnum;
import cloud.changlu.agentforge.service.modules.session.enums.SessionStatusTransfer;
import cloud.changlu.agentforge.service.protocol.StreamEventResponse;
import cloud.changlu.agentforge.service.protocol.ToolCallResult;
import cloud.changlu.agentforge.service.protocol.processor.AiResponseProcessor;
import cloud.changlu.agentforge.service.protocol.processor.retry.AiRetryProcessor;
import cloud.changlu.agentforge.service.protocol.processor.think.AiThinkProcessor;
import cloud.changlu.agentforge.service.protocol.processor.tool.AiToolCallProcessor;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 会话生命周期中间件：唯一负责 AI 消息创建后的状态推进、事件收集与一次性收口。
 *
 * <p>会话与 USER/AI 占位消息在请求初始化阶段完成；这里的职责边界是：
 *
 * <ul>
 *   <li>{@code onInitComplete}：AI 消息 1 → 2，写 started_at，会话 0/2/3 → 1
 *   <li>流式期间：事件只在内存聚合，不写库
 *   <li>{@code onStop}/{@code onStopWithError}：一次性写 content/events/elapsed_ms/终态，会话回 2
 * </ul>
 */
public class SessionLifecycleMiddleware implements IStreamingIAgentMiddleware {

    private static final Logger log = LoggerFactory.getLogger(SessionLifecycleMiddleware.class);

    /** 运行中事件快照的最小落库间隔，避免逐 token 写库；append 等关键事件会强制立即落库。 */
    private static final long EVENT_PERSIST_INTERVAL_MS = 800L;

    /** 本轮 AI 消息顺序号。 */
    public static final String EXT_SEQ_NUM = "session.seqNum";

    private final AgentSessionMapper agentSessionMapper;
    private final AgentSessionMessageMapper agentSessionMessageMapper;
    private final ObjectMapper objectMapper;
    private final ServiceAgentContextAccessor contextAccessor;
    private final Map<Object, RunState> states = new ConcurrentHashMap<>();

    public SessionLifecycleMiddleware(
            AgentSessionMapper agentSessionMapper,
            AgentSessionMessageMapper agentSessionMessageMapper,
            ObjectMapper objectMapper,
            ServiceAgentContextAccessor contextAccessor) {
        this.agentSessionMapper = agentSessionMapper;
        this.agentSessionMessageMapper = agentSessionMessageMapper;
        this.objectMapper = objectMapper;
        this.contextAccessor = contextAccessor;
    }

    /** 二段式任务入队前预注册运行状态，使线程池拒绝或初始化异常也能可靠收口占位消息。 */
    public void registerRun(Object memoryId, String sessionId, Long aiMessageId) {
        if (memoryId == null || aiMessageId == null) return;
        states.putIfAbsent(memoryId, new RunState(memoryId, sessionId, aiMessageId));
    }

    @Override
    public void onInitComplete(AgentChatContext chatContext) {
        RunState state = state(chatContext);
        if (state == null) {
            return;
        }
        Date now = new Date();
        // 把本轮 Framework executionId 落到消息上，停止时可用 (memoryId, executionId) 精确定位 Agent Run
        String executionId = chatContext.getExecutionId();
        safeRun(
                "mark running",
                () -> {
                    agentSessionMessageMapper.updateStarted(
                            state.aiMessageId,
                            SessionMessageStatusEnum.RUNNING.getCode(),
                            executionId,
                            now,
                            now);
                    agentSessionMapper.updateStatusBySessionId(
                            state.sessionId, SessionStatusEnum.RUNNING.getCode(), now);
                });
    }

    @Override
    public void onPartialThinking(
            int currentStep, PartialThinking partialThinking, AgentChatContext chatContext) {
        RunState state = state(chatContext);
        if (state == null || partialThinking == null || partialThinking.text() == null) {
            return;
        }
        state.collect(AiThinkProcessor.respThink(partialThinking.text(), false));
    }

    @Override
    public void onPartialResponse(
            int currentStep, String partialResponse, AgentChatContext chatContext) {
        RunState state = state(chatContext);
        if (state == null || partialResponse == null) {
            return;
        }
        state.content.append(partialResponse);
        state.collect(AiResponseProcessor.respText(partialResponse, false));
    }

    @Override
    public void beforeToolExecution(
            ToolExecutionRequest toolRequest, AgentChatContext chatContext) {
        RunState state = state(chatContext);
        if (state == null || toolRequest == null) {
            return;
        }
        state.toolStarted(toolRequest);
        ToolCallResult card = new ToolCallResult();
        card.setToolCallId(toolRequest.id());
        card.setToolName(toolRequest.name());
        card.setInputParams(toolRequest.arguments());
        card.setDescription("Tool execution in progress");
        state.collect(AiToolCallProcessor.toolCallCard(card, false));
    }

    @Override
    public String afterToolExecution(
            ToolExecutionRequest toolRequest, String toolResult, AgentChatContext chatContext) {
        RunState state = state(chatContext);
        if (state != null) {
            state.collectTool(toolRequest, toolResult, false);
        }
        return toolResult;
    }

    @Override
    public void onToolExecutionError(
            ToolExecutionRequest toolRequest, Throwable error, AgentChatContext chatContext) {
        RunState state = state(chatContext);
        if (state != null) {
            state.collectTool(toolRequest, message(error), true);
        }
    }

    @Override
    public void beforeConcurrentToolExecution(
            List<ToolExecutionRequest> toolRequests, AgentChatContext chatContext) {
        RunState state = state(chatContext);
        if (state == null || toolRequests == null) {
            return;
        }
        for (ToolExecutionRequest toolRequest : toolRequests) {
            state.toolStarted(toolRequest);
            ToolCallResult card = new ToolCallResult();
            card.setToolCallId(toolRequest.id());
            card.setToolName(toolRequest.name());
            card.setInputParams(toolRequest.arguments());
            card.setDescription("Tool execution in progress");
            state.collect(AiToolCallProcessor.toolCallCard(card, false));
        }
    }

    @Override
    public void onConcurrentToolExecutionComplete(
            ToolExecutionRequest toolRequest,
            String toolResult,
            Throwable error,
            AgentChatContext chatContext) {
        if (error != null) {
            return;
        }
        RunState state = state(chatContext);
        if (state != null && toolRequest != null) {
            state.collectTool(toolRequest, toolResult, false);
        }
    }

    @Override
    public void onStop(int currentStep, StopResult stopResult, AgentChatContext chatContext) {
        RunState state = state(chatContext);
        if (state != null) {
            // 正常、取消和最大步数停止都使用同一结束事件，保证历史事件以 resp_end 收尾。
            state.collect(AiResponseProcessor.respEnd(true));
        }
        SessionMessageStatusEnum status =
                SessionStatusTransfer.fromStopResult(
                        stopResult == null ? null : stopResult.getStopResultState());
        String fallback =
                stopResult == null
                        ? null
                        : (stopResult.getResult() != null
                                ? stopResult.getResult()
                                : stopResult.getReason());
        finish(chatContext, status, fallback);
    }

    @Override
    public void onStopWithError(int currentStep, Throwable error, AgentChatContext chatContext) {
        finish(chatContext, SessionMessageStatusEnum.FAILED, message(error));
    }

    /** 异常兜底：Controller 启动失败时也能收口。 */
    public void finishWithError(Object memoryId, Throwable error) {
        RunState state = memoryId == null ? null : states.get(memoryId);
        if (state == null) {
            return;
        }
        finishState(state, SessionMessageStatusEnum.FAILED, message(error));
    }

    /** 收集由其他业务中间件产生的事件，使实时流与历史重放使用同一份协议。 */
    public void collectEvent(Object memoryId, StreamEventResponse event) {
        RunState state = memoryId == null ? null : states.get(memoryId);
        if (state != null && event != null) {
            state.collect(event, true);
        }
    }

    /** HITL 挂起不收口 RunState，仅刷新事件并把会话置为等待人工处理。 */
    public void markWaitingForHitl(Object memoryId, StreamEventResponse event) {
        RunState state = memoryId == null ? null : states.get(memoryId);
        if (state == null) {
            return;
        }
        if (event != null) {
            state.collect(event, true);
        }
        Date now = new Date();
        safeRun(
                "mark waiting hitl",
                () -> {
                    agentSessionMessageMapper.updateStatus(
                            state.aiMessageId,
                            SessionMessageStatusEnum.WAITING_HITL.getCode(),
                            now);
                    agentSessionMapper.updateStatusBySessionId(
                            state.sessionId, SessionStatusEnum.WAITING_HITL.getCode(), now);
                });
    }

    /** 恢复原 RunState，不创建新 AI 消息。 */
    public void markResuming(Object memoryId, StreamEventResponse event) {
        RunState state = memoryId == null ? null : states.get(memoryId);
        if (state == null) {
            return;
        }
        if (event != null) {
            state.collect(event, true);
        }
        Date now = new Date();
        safeRun(
                "mark resuming hitl",
                () -> {
                    agentSessionMessageMapper.updateStatus(
                            state.aiMessageId, SessionMessageStatusEnum.RUNNING.getCode(), now);
                    agentSessionMapper.updateStatusBySessionId(
                            state.sessionId, SessionStatusEnum.RUNNING.getCode(), now);
                });
    }

    /** 等待 HITL 时用户主动停止，直接收口原 AI 消息。 */
    public void cancelWaitingForHitl(Object memoryId, StreamEventResponse event) {
        RunState state = memoryId == null ? null : states.get(memoryId);
        if (state == null) {
            return;
        }
        if (event != null) {
            state.collect(event, true);
        }
        finishState(state, SessionMessageStatusEnum.CANCELLED, "用户取消了等待中的人工交互");
    }

    /** 模型调用重试事件：记录“第几轮、第几次、等待秒数”，供历史重放与审计。 */
    @Override
    public void onAiCallRetry(
            int currentStep,
            ChatRequest chatRequest,
            AgentChatContext chatContext,
            int retryCount,
            int maxRetries,
            long delayMs,
            Exception lastException) {
        if (chatContext == null) {
            return;
        }
        collectEvent(
                chatContext.getMemoryId(),
                AiRetryProcessor.retry(currentStep, retryCount, maxRetries, delayMs));
    }

    private void finish(
            AgentChatContext chatContext, SessionMessageStatusEnum status, String fallbackContent) {
        RunState state = state(chatContext);
        if (state == null) {
            return;
        }
        finishState(state, status, fallbackContent);
    }

    private void finishState(
            RunState state, SessionMessageStatusEnum status, String fallbackContent) {
        if (state == null) {
            return;
        }
        try {
            synchronized (state) {
                if (!state.finished.compareAndSet(false, true)) {
                    return;
                }
                Date finishedAt = new Date();
                String content =
                        state.content.length() > 0
                                ? state.content.toString()
                                : (fallbackContent == null
                                        ? state.content.toString()
                                        : fallbackContent);
                long elapsed = Math.max(0L, finishedAt.getTime() - state.startedAt.getTime());
                String eventsJson = toJson(state.events);
                try {
                    agentSessionMessageMapper.finish(
                            state.aiMessageId,
                            status.getCode(),
                            content,
                            eventsJson,
                            elapsed,
                            finishedAt,
                            finishedAt);
                    agentSessionMapper.updateStatusBySessionId(
                            state.sessionId, SessionStatusEnum.FINISHED.getCode(), finishedAt);
                } catch (RuntimeException e) {
                    log.warn(
                            "会话收口写入失败, sessionId={}, aiMessageId={}",
                            state.sessionId,
                            state.aiMessageId,
                            e);
                }
            }
        } finally {
            states.remove(state.memoryId);
        }
    }

    private String toJson(List<StreamEventResponse> events) {
        if (events == null || events.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(events);
        } catch (Exception e) {
            log.warn("会话事件序列化失败, size={}", events.size(), e);
            return null;
        }
    }

    private RunState state(AgentChatContext chatContext) {
        if (chatContext == null) {
            return null;
        }
        Object memoryId = chatContext.getMemoryId();
        if (memoryId == null) {
            return null;
        }
        RunState existing = states.get(memoryId);
        if (existing != null) {
            return existing;
        }
        ServiceAgentExecutionContext executionContext = contextAccessor.read(chatContext);
        if (executionContext.getSessionId() == null || executionContext.getAiMessageId() == null) {
            return null;
        }
        RunState created =
                new RunState(
                        memoryId,
                        executionContext.getSessionId(),
                        executionContext.getAiMessageId());
        RunState previous = states.putIfAbsent(memoryId, created);
        return previous == null ? created : previous;
    }

    private static Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String message(Throwable error) {
        if (error == null) {
            return "未知错误";
        }
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }

    private static void safeRun(String action, Runnable runnable) {
        try {
            runnable.run();
        } catch (RuntimeException e) {
            log.warn("会话中间件执行失败: {}", action, e);
        }
    }

    /** 单次运行状态。 */
    private final class RunState {
        private final Object memoryId;
        private final String sessionId;
        private final Long aiMessageId;
        private final Date startedAt = new Date();
        private final StringBuilder content = new StringBuilder();
        private final List<StreamEventResponse> events = new ArrayList<>();
        private final Map<String, Long> toolStartTimes = new ConcurrentHashMap<>();
        private final java.util.concurrent.atomic.AtomicBoolean finished =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        private long lastEventPersistAt = 0L;

        private RunState(Object memoryId, String sessionId, Long aiMessageId) {
            this.memoryId = memoryId;
            this.sessionId = sessionId;
            this.aiMessageId = aiMessageId;
        }

        /** 普通过程事件按最小间隔节流落库，避免逐 token 写库。 */
        private synchronized void collect(StreamEventResponse event) {
            collect(event, false);
        }

        /**
         * 收集事件并按需写入运行中快照。
         *
         * <p>{@code flush=true} 用于 append 等低频关键事件，保证其他页面能立即恢复页面状态。
         */
        private synchronized void collect(StreamEventResponse event, boolean flush) {
            if (event == null) {
                return;
            }
            events.add(event);
            long now = System.currentTimeMillis();
            if (!flush && now - lastEventPersistAt < EVENT_PERSIST_INTERVAL_MS) {
                return;
            }
            persistEvents();
        }

        private void persistEvents() {
            if (finished.get() || events.isEmpty()) {
                return;
            }
            String json = toJson(new ArrayList<>(events));
            if (json == null) {
                return;
            }
            lastEventPersistAt = System.currentTimeMillis();
            try {
                agentSessionMessageMapper.updateEvents(
                        aiMessageId, json, new Date(lastEventPersistAt));
            } catch (RuntimeException e) {
                log.warn("会话事件增量写入失败, sessionId={}, aiMessageId={}", sessionId, aiMessageId, e);
            }
        }

        private void toolStarted(ToolExecutionRequest request) {
            if (request.id() != null) {
                toolStartTimes.put(request.id(), System.currentTimeMillis());
            }
        }

        private void collectTool(ToolExecutionRequest request, String result, boolean failed) {
            long duration = 0L;
            if (request != null && request.id() != null) {
                Long start = toolStartTimes.remove(request.id());
                if (start != null) {
                    duration = System.currentTimeMillis() - start;
                }
            }
            ToolCallResult card = new ToolCallResult();
            if (request != null) {
                card.setToolCallId(request.id());
                card.setToolName(request.name());
                card.setInputParams(request.arguments());
            }
            card.setDescription(failed ? "Tool execution failed" : "Tool execution completed");
            card.setOutputResult(result);
            card.setDuration(duration);
            collect(AiToolCallProcessor.toolCallCard(card, true));
        }
    }
}
