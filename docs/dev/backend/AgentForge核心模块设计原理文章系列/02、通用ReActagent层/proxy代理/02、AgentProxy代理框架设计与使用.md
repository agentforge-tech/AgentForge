# AgentForge AgentProxy 代理框架设计与使用

## 1. 先看怎么用

AgentProxy 把一个 Java 接口方法转换为一次 `ReActAgent.run`。与直接使用 ModelProxy 不同，它会把问题交给完整的 Agent Loop，由 Agent 自己决定是否调用工具、如何读写会话记忆以及何时结束任务。

### 1.1 注解接口代理

```java
import cloud.changlu.agentforge.agent.ReActAgent;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AICall;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AiParameterName;
import cloud.changlu.agentforge.agent.proxy.scense.agent.AgentAIProxyFactory;

public interface OrderAgent {
    @AICall(
            systemPrompt = "你是订单服务助手，可以查询订单和物流工具",
            question = "请处理订单 {orderId} 的问题：{question}",
            retryCount = 1)
    String handle(@AiParameterName("orderId") String orderId,
                  @AiParameterName("question") String question);
}

ReActAgent agent = ReActAgent.builder()
        .agentName("order-agent")
        .systemPrompt("你是订单服务助手")
        .chatModel(chatModel)
        .chatMemoryProvider(new MessageWindowChatMemoryProvider(50))
        .toolService(orderToolService)
        .build();

OrderAgent orderAgent = AgentAIProxyFactory.create(OrderAgent.class, agent);
String answer = orderAgent.handle("A1001", "物流到哪里了？");
```

如果接口参数中有名为 `sessionId` 或 `memoryId` 的字符串参数，AgentProxy 会使用它作为会话记忆 ID；没有时自动生成一次性会话 ID。返回 `String` 时返回 Agent 的原始回答，返回 POJO/集合/基础类型时沿用公共 JSON 解析流程。

### 1.2 结构化返回

```java
public interface TicketAgent {
    @AICall(question = "分析工单 {content}")
    TicketAnalysis analyze(@AiParameterName("content") String content);
}

public class TicketAnalysis {
    private String priority;
    private boolean needHuman;
    // 提供无参构造器和与 JSON key 对应的字段
}
```

AgentProxy 会在问题中追加返回结构说明和“只返回 JSON”的约束。需要完全自定义约束时，可在 `@AICall(jsonSchema = "...")` 中直接提供文本。

### 1.3 运行时配置的方法执行器

不希望为每个能力声明 Java 接口时，可以使用 `AgentMethodExecutor`：

```java
AgentMethodDefinition definition = AgentMethodDefinition.builder()
        .methodCode("ticket-summary")
        .description("总结客户工单")
        .promptTemplate("请总结以下内容：{{content}}")
        .inputParameters(Collections.singletonList(
                AgentMethodParameter.builder()
                        .paramName("content")
                        .dataType(AgentMethodDataType.STRING)
                        .required(true)
                        .build()))
        .outputParameters(Arrays.asList(
                AgentMethodParameter.builder().paramName("summary").dataType(AgentMethodDataType.STRING).required(true).build(),
                AgentMethodParameter.builder().paramName("urgent").dataType(AgentMethodDataType.BOOLEAN).required(true).build()))
        .build();

AgentMethodExecuteResult result = new AgentMethodExecutor().execute(
        AgentMethodExecuteRequest.builder()
                .reActAgent(agent)
                .methodDefinition(definition)
                .sessionId("ticket-session-1")
                .inputValues(Collections.<String, Object>singletonMap("content", text))
                .build());
```

`AgentMethodExecutor` 面向数据库、管理后台或低代码配置，负责输入规范化、问题拼装、Agent 调用、结构化输出提取和浅层类型校验。

## 2. AgentProxy 与 ModelProxy 的区别

| 能力 | ModelProxy | AgentProxy |
| --- | --- | --- |
| 调用对象 | `ChatModel` / `StreamingChatModel` | `ReActAgent` |
| 一次调用 | 一次模型请求 | 多轮 think → tool → act 循环 |
| 工具调用 | 不负责 | 由 Agent 工具服务统一处理 |
| 记忆 | 调用方传入消息 | 通过 `memoryId` 使用 `ChatMemoryProvider` |
| 取消/中断/恢复 | 不负责 | 复用 Agent 的运行控制和权限中断能力 |
| 典型用途 | 抽取、分类、摘要 | 任务执行、工具编排、复杂问答 |

两者共用 `proxy/common` 的注解、模板、JSON 转换和 schema 描述，但不共享场景处理器，避免把 Agent 状态机耦合进简单模型调用。

## 3. AgentProxy 的核心流程

### 3.1 注解代理流程

1. `AgentAIProxyFactory` 校验目标是接口，并创建 JDK 动态代理。
2. `AgentAIProxyHandler` 使用 `AIProxySupport.buildVariables` 收集参数，识别 `sessionId`/`memoryId`，渲染系统提示词和问题模板。
3. 对非字符串返回值追加 schema 和 JSON 约束。
4. 保存目标会话的原始消息快照，构造 `AgentRequest(memoryId, question)` 调用 `ReActAgent.run`。
5. Agent 返回后，通过公共转换器将回答转换为接口声明的返回类型。

每次重试会使用 `sessionId__retry_N` 的隔离会话，并回填调用前的历史消息，避免失败的中间消息污染原始会话。

### 3.2 运行时方法执行流程

`AgentMethodExecutor` 将配置模型拆成四个阶段：

- 输入规范化：按 `AgentMethodParameter` 校验必填项、补默认值，并转换 STRING/INTEGER/NUMBER/BOOLEAN/ARRAY/OBJECT。
- Prompt 构造：拼接任务说明、模板变量和输出字段说明。
- Agent 执行：通过 `AgentRequest` 进入标准 ReAct Loop。
- 输出处理：无输出定义时返回原文；有输出定义时抽取 JSON 对象并校验必填字段和基础类型。

该执行器不处理 Webhook、鉴权、异步任务状态和发布流程，平台层可以在它外部继续包装这些能力。

## 4. 会话、重试和错误边界

- 显式传入 `sessionId`/`memoryId` 时，调用会复用该会话记忆；否则生成 `agent_proxy_...` 的临时 ID。
- `retryCount` 是失败后的重试次数，等待时间由 `AiCallRetrySupport` 统一处理。
- Agent 的取消、中断等待、最大步数等最终状态由 `ReActAgent` 负责；代理层只负责将失败包装为 `AgentException`，不绕过 Agent 的状态机。
- Agent 返回失败状态时，运行时方法执行器不强行解析结构化结果，保留原始运行状态供上层处理。

## 5. 使用建议与扩展点

1. 需要工具编排、长期记忆或权限审批时使用 AgentProxy；简单的一次性模型调用使用 ModelProxy。
2. 接口参数优先使用 `@AiParameterName`，避免未开启 `-parameters` 时出现 `arg0` 等编译器参数名。
3. 结构化返回对象提供无参构造器，并让字段名与模型 JSON key 对齐。
4. 需要自定义模板语法时，可扩展 `AIProxySupport.renderTemplate`；需要更复杂的输出协议时，可替换公共 JSON 转换器而不修改两个场景的工厂 API。
5. 业务层只依赖 `AgentAIProxyFactory` 和接口，不要直接依赖 `AgentAIProxyHandler`，以便后续增加异步代理或流式 Agent 代理实现。
