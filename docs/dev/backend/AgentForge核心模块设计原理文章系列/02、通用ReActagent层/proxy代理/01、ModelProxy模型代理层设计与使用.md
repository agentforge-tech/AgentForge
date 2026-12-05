# AgentForge ModelProxy 模型代理层设计与使用

## 1. 先看怎么用

ModelProxy 用于把一个 Java 接口声明转换为对 `ChatModel` 的调用。业务代码只需要定义接口、`@AICall` 提示词和返回类型，不需要在每个方法里重复组装 `ChatRequest`、提取 JSON 或做 POJO 转换。

### 1.1 同步模型代理

```java
import cloud.changlu.agentforge.agent.proxy.common.annotation.AICall;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AiFieldDescription;
import cloud.changlu.agentforge.agent.proxy.common.annotation.AiParameterName;
import cloud.changlu.agentforge.agent.proxy.scense.model.AIProxyFactory;
import cloud.changlu.agentforge.model.chat.ChatModel;

public interface WeatherModel {
    @AICall(
            systemPrompt = "你是天气助手",
            question = "请查询{name}的天气",
            retryCount = 2,
            retryInterval = 100)
    WeatherResult query(@AiParameterName("name") String city);
}

public class WeatherResult {
    @AiFieldDescription(value = "天气描述", example = "晴")
    private String description;

    @AiFieldDescription(value = "温度（摄氏度）")
    private int temperature;

    public String getDescription() { return description; }
    public int getTemperature() { return temperature; }
}

ChatModel chatModel = ...; // OpenAI、Anthropic、DashScope 或自定义实现
WeatherModel weather = AIProxyFactory.createAiProxy(WeatherModel.class, chatModel);
WeatherResult result = weather.query("杭州");
```

当模型返回 `{"description":"晴","temperature":26}` 时，ModelProxy 会把 JSON 映射为 `WeatherResult`。返回 `String` 时保留原始文本，返回 `void` 时忽略响应内容；`List<T>`、`Map<K,V>`、数组、枚举和基础类型也可以作为返回值。

### 1.2 流式模型代理

```java
import cloud.changlu.agentforge.agent.proxy.scense.model.AIProxyFactory;
import cloud.changlu.agentforge.agent.proxy.scense.model.stream.StreamingCallback;

public interface StreamingWeatherModel {
    @AICall(question = "用一句话说明{name}今天的天气")
    void explain(@AiParameterName("name") String city,
                 StreamingCallback<String> callback);
}

StreamingWeatherModel weather = AIProxyFactory.createAiStreamProxy(
        StreamingWeatherModel.class, streamingChatModel);
weather.explain("杭州", new StreamingCallback<String>() {
    @Override public void onNext(String token) { System.out.print(token); }
    @Override public void onComplete() { System.out.println("\n完成"); }
    @Override public void onError(Throwable error) { error.printStackTrace(); }
});
```

流式方法最后一个参数必须是 `StreamingCallback<T>`。`onNext` 接收模型增量文本，`onComplete` 表示本轮成功完成，`onError` 表示底层模型失败。流式场景不把响应重新解析成 POJO，若需要结构化结果应在回调层累积文本后自行解析。

### 1.3 传入已有对话消息

`ChatMessage` 或 `List<ChatMessage>` 参数不会被当作模板变量，而会直接加入本次请求的消息列表。这样可以在接口代理中复用已有的系统消息、历史消息或多模态消息。

```java
@AICall(question = "继续回答")
String continueChat(List<ChatMessage> history);
```

普通参数使用 `@AiParameterName` 命名；模板支持 `{name}`、`{{name}}` 和 `${name}` 三种形式。复杂参数会以 JSON 文本形式渲染。

## 2. 适用场景与边界

ModelProxy 适合“一个接口方法对应一次模型调用”的能力，例如分类、抽取、摘要、问答和结构化信息生成。它直接依赖 `ChatModel`/`StreamingChatModel` 的 provider-neutral 协议，因此业务层不需要感知具体模型供应商。

它不负责 Agent 的工具循环、长期记忆、权限中断和任务恢复；需要这些能力时应使用同目录下的 AgentProxy。ModelProxy 的重试只覆盖一次模型请求及响应转换，不会创建 Agent 会话。

## 3. 核心设计

### 3.1 三段式调用流程

1. `AIProxyFactory` 使用 JDK `Proxy` 为接口创建代理。
2. `AIProxyHandler` 读取 `@AICall`，通过 `AIProxySupport` 收集参数、渲染模板并组装 `SystemMessage`、历史消息和 `UserMessage`。
3. 处理器创建 `ChatRequest` 调用 `ChatModel`，再由公共 JSON 转换器把响应映射到方法返回类型。

流式处理器使用相同的参数渲染规则，但改为调用 `StreamingChatModel`，把 provider-neutral 的 `StreamingChatResponseHandler` 生命周期转发给 `StreamingCallback`。

### 3.2 公共能力为什么放在 `proxy/common`

以下能力同时被 ModelProxy 和 AgentProxy 使用，因此位于 `cloud.changlu.agentforge.agent.proxy.common`：

- `AIProxySupport`：参数收集、模板渲染、JSON 提取、JSON 到 Java 类型转换。
- `JSONSchemaGenerator`：基于反射和 `@AiFieldDescription` 生成发送给模型的结构化输出说明。
- `AICall`、`AiParameterName`、`AiFieldDescription`：代理声明注解。
- `VariableContext`、`AICallLogInfo`、`TemplateRendererType`：变量、调用日志和渲染策略模型。

这样两个代理场景共享行为，但场景入口仍然分离：ModelProxy 位于 `proxy/scense/model`，AgentProxy 位于 `proxy/scense/agent`。

### 3.3 结构化返回与容错

非字符串返回值会自动追加“只返回 JSON”的提示，并优先使用 `@AICall(jsonSchema = "...")`；未显式提供时，反射读取返回类型字段和 `@AiFieldDescription` 生成说明。响应解析支持从 Markdown 代码块或自然语言前后文本中提取对象/数组，再通过 AgentForge 自带的轻量 JSON 编解码器映射：

- 基础类型、枚举、数组和集合按泛型递归转换。
- Map 递归转换键和值。
- 普通 POJO 使用无参构造器和字段名映射，支持私有字段。
- 解析失败会尝试修复模型常见的字符串内未转义双引号，并抛出 `AgentException`。

### 3.4 重试与消息顺序

`retryCount` 表示失败后的重试次数，`retryInterval` 是首次等待时间，后续按 AgentForge 的退避策略递增。每次重试使用同一份已构造消息，不修改业务侧传入的集合。消息顺序固定为：系统消息 → 参数中的已有消息 → 注解生成的用户消息。

## 4. 扩展建议

- 自定义模型只需要实现 `ChatModel` 或 `StreamingChatModel`，不需要适配代理层。
- 需要严格 schema 时直接填写 `jsonSchema`，避免依赖反射推断。
- 返回对象建议提供无参构造器，并使用字段名与 JSON key 保持一致。
- 若接口需要 Agent 工具调用或记忆能力，不要在 ModelProxy 中自行维护状态，改用 AgentProxy。
