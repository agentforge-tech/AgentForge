# AgentForge 适配Xinference接入核心实践

> 更新日期：2026-12-23  
> 适用模块：`agentforge-model-xinference`  
> 当前实现：`XinferenceChatModel`（Blocking）、`XinferenceStreamingChatModel`（SSE）  
> Wire API：Xinference OpenAI-compatible Chat Completions  
> 维护者：changlu

一句话结论：Xinference Provider 不是「OpenAI Provider 换 baseUrl」，而是在 OpenAI 协议主干之上，补齐**思考控制**（`disableThinking` / `reasoningEffort` 成对开关）、**双字段思考内容归一化**（`reasoning_content` / `thinking`）与**关闭思考后的答案回填**；协议本身见《Xinference协议01、Xinference底层协议快速理解》，本文讲 AgentForge 的实现与边界。

---

# 一、背景与问题引入

## 1.1、场景驱动：私有化 Chat 模型的最后一公里

> AgentForge 的 Agent Runtime 只依赖 `ChatModel` / `StreamingChatModel` 接口。私有化部署（内网 Xinference + Qwen/DeepSeek 系开源模型）是 AgentForge 的目标场景之一，此时 ChatModel 侧必须有人把 Xinference 的协议差异吃掉。

职责边界依旧是**协议翻译层**：

```text
Agent Runtime / Registry（LlmEnum.XINFERENCE）
      │  ChatRequest / ChatResponse（Provider 无关）
      ▼
XinferenceChatModel / XinferenceStreamingChatModel
      │  OpenAI-compatible + 思考控制 wire
      ▼
Xinference（vLLM / llama.cpp / transformers 引擎）
```

<br/>

## 1.2、问题引导：为什么不复用 OpenAiModel？

> **问题**：Xinference 对外是 OpenAI-compatible，`agentforge-model-openai` 理论上能通，为什么 registry 中 `XINFERENCE` 不指向 `OpenAiModel`，而是独立实现？

三个实测卡点（详见协议篇一、1.1 与三、3.3）：

1. **关不掉思考**：OpenAI 协议没有 `chat_template_kwargs`，思考型模型（Qwen4 等）每轮强制先「深度思考」，私有化低成本部署浪费大量 token 与时间；
2. **读不到思考**：`reasoning_content` / `thinking` 在 OpenAI Provider 中被丢弃，`AiMessage.thinking()` 永远为空；
3. **拿到空回复**：关闭思考后（如果靠 customParameters 硬塞开关），答案写在 `reasoning_content`、`content=null`，OpenAI Provider 归一化后正文为空。

结论：需要专用适配器把两个开关成对写入、把双字段思考内容归一化、把关闭思考后的答案回填正文。

<br/>

## 1.3、实现边界

- Wire API：`POST {baseUrl}/chat/completions`（默认 `http://127.0.0.1:9997/v1`，**必须带 `/v1` 前缀**）；
- 覆盖范围：非流式 + 流式（SSE）、Function Calling（含流式增量聚合）、多模态用户消息（text + image_url）、思考控制；
- 不覆盖：`system` role 多条消息合并、`developer` role、音频/视频多模态、非 `choices[0]` 的多候选、Embedding / Rerank（属其他模块契约）。

<br/>

## 1.4、Builder 参数

| Builder 参数 | 默认值 | 说明 |
|---|---|---|
| `baseUrl` | `http://127.0.0.1:9997/v1` | 内网/远程 Xinference 地址，带 `/v1` |
| `apiKey` | `null` | 非空时发送 `Authorization: Bearer ...`（`xf-xxxx`）；未开启鉴权可留空 |
| `modelName` | `null` | Xinference 内启动的模型名，请求前必须有值 |
| `temperature` / `topP` / `maxTokens` | `null` | 采样参数，非空才发送 |
| `stopSequences` | `null` | 映射 `stop` |
| `returnThinking` | `true` | 是否把思考内容透传给调用方（`AiMessage.thinking()` / `onPartialThinking`） |
| `disableThinking` | `null`（不下发） | 请求侧关闭思考；`true` 时成对下发 `chat_template_kwargs.enable_thinking=false` + `reasoning_effort=off` |
| `reasoningEffort` | `null` | 显式指定 `off/none/low/medium/high/xhigh`；优先级高于 `disableThinking` 的兜底值 |
| `customParameter` | 空 | 透传 Provider 扩展顶层字段 |
| `customHeader` | 空 | 追加自定义 HTTP Header（如 User-Agent） |
| `httpTransport` | `JdkHttpTransport` | HTTP SPI |
| `connectTimeoutMillis` | `10000` | 连接超时 |
| `readTimeoutMillis` | `60000` | 读取超时 |

> **重点**：`disableThinking` 缺省是**三态的 `null`**（不下发任何开关，保持服务端默认），而不是 `false`——把 `enable_thinking=true` 显式写给不支持该字段的服务端只会增加失败面。`returnThinking` 控制「思考内容是否回传」，`disableThinking` 控制「模型是否思考」，两者语义独立。

---

# 二、模块设计

## 2.1、模块结构

```text
agentforge-model-xinference（新增模块，依赖 model-api + model-core）
├── chat/XinferenceChatModel.java           # 非流式 ChatModel
├── chat/XinferenceStreamingChatModel.java  # 流式 StreamingChatModel（SSE）
└── chat/XinferenceProtocol.java            # 线协议工具类（包级私有）
```

`XinferenceProtocol` 是无状态的纯函数集合（消息序列化 / 工具序列化 / tool_calls 解析 / 思考内容提取），非流式与流式共用，**包级私有**——它是适配器的实现细节，不属于 AgentForge 公共 API，避免被外部依赖后无法演进。

<br/>

## 2.2、registry 接入

```java
// LlmEnum：厂商注册
XINFERENCE(5, "Xinference", XinferenceModel.class)

// XinferenceModel：按 properties 装配 ChatModel / StreamingChatModel
timeout / temperature / topP / maxTokens
returnThinking / disableThinking / reasoningEffort / userAgent
```

properties 配置示例（`baseUrl` 带 `/v1` 前缀）：

```properties
llm.url=http://172.16.x.x:9997/v1
llm.modelName=Qwen3-xB-A3B
llm.apiKey=xf-xxxx
llm.props.disableThinking=true
llm.props.reasoningEffort=off
llm.props.returnThinking=false
```

> **注意**：具体 properties key 以 `LlmConstant` 常量为准（`disableThinking` / `reasoningEffort` / `returnThinking`）；`XinferenceModel` 内同步/流式共用一套装配逻辑，避免两份实现漂移。

---

# 三、实现思路与映射

## 3.1、HTTP Headers

```http
Content-Type: application/json
Accept: application/json          # 非流式
Accept: text/event-stream         # 流式
Authorization: Bearer ${apiKey}   # apiKey 非空时
```

之后追加 `customHeaders`（registry 可注入 `userAgent`——部分网关会拒绝 JDK 默认的 `Java/1.x` 签名，详见《协议层坑点记录》User-Agent 一文）。

<br/>

## 3.2、消息映射（XinferenceProtocol.serialize）

| AgentForge | wire role | content / 关键字段 |
|---|---|---|
| `SystemMessage` | `system` | `message.text()` |
| `UserMessage`（单文本） | `user` | `message.text()` |
| `UserMessage`（多 `Content`） | `user` | `content[]`：`TextContent → {"type":"text"}`、`ImageContent → {"type":"image_url","image_url":{url,detail}}` |
| `AiMessage`（纯文本） | `assistant` | `message.text()` |
| `AiMessage`（含工具调用） | `assistant` | `content`（可为空）+ `tool_calls[]` **原样回传** |
| `ToolExecutionResultMessage` | `tool` | `tool_call_id = message.id()`，`content = message.text()` |

多模态细节：`ImageContent` 为 URL 时直传 `url`，否则转 base64 `data URI`；`detailLevel` 非 `AUTO` 时写入 `detail`。未知 `Content` 类型**显式抛 `IllegalArgumentException`**——静默丢弃会让模型「看不到图」且无从排查。

<br/>

## 3.3、推理控制映射（本 Provider 的核心增量）

`applyReasoningControls` 的写入规则（非流式与流式**逐字一致**）：

```text
1. reasoningEffort 显式配置 → 写入 reasoning_effort（不覆盖 customParameters 已有同名值）
2. disableThinking ≠ null →
   a. 合并已存在的 chat_template_kwargs（保留调用方显式字段）
   b. 调用方未显式指定 enable_thinking 时写入 enable_thinking = !disableThinking
   c. disableThinking=true 且未显式配置 reasoningEffort → 兜底写入 reasoning_effort="off"
3. disableThinking == null → 不下发任何思考开关
```

优先级（低 → 高）：

```text
服务端默认 < disableThinking 兜底 < reasoningEffort 显式 < customParameters 显式
```

> **重点**：实测 llama.cpp 引擎下 `enable_thinking=false` 是关键开关，`reasoning_effort=off` 供支持该参数的模型兜底，故 `disableThinking=true` 两者成对下发；而「开启思考」永远靠**不下发**实现，不显式发 `true`。

<br/>

## 3.4、参数与响应映射

| AgentForge 参数 | wire 字段 | 行为 |
|---|---|---|
| `modelName` | `model` | 必填；为空本地失败 |
| `temperature` / `topP` / `maxTokens` / `stopSequences` | `temperature` / `top_p` / `max_tokens` / `stop` | 非空才发送 |
| `tools` | `tools[]` | 与 OpenAI 同构 |
| `toolChoice` | `tool_choice` | `AUTO→"auto"`、`NONE→"none"`、`REQUIRED→"required"`、`SPECIFIC→{type:function,function:{name}}` |
| `customParameters` | 顶层原样写入（先写） | 标准字段随后写入拥有最终优先级 |

| wire 响应 | AgentForge 字段 |
|---|---|
| `choices[0].message.content` | `AiMessage.text()` |
| `choices[0].message.reasoning_content` / `thinking` | `AiMessage.thinking()`（`returnThinking=true` 且未关闭思考时） |
| `choices[0].message.tool_calls[]` | `AiMessage.toolExecutionRequests()` |
| `choices[0].finish_reason` | `ChatResponse.finishReason()`（`stop→STOP`、`length→LENGTH`、`tool_calls/function_call→TOOL_EXECUTION`、`content_filter→CONTENT_FILTER`、其他→OTHER） |
| `usage.*` | `TokenUsage`（`prompt_tokens_details.cached_tokens → cachedTokens`，缺省 0） |
| `id` / `model` / `created` / `system_fingerprint` | `metadata`（llama.cpp 系字段一并透传） |

<br/>

## 3.5、思考内容归一化（本 Provider 的核心增量）

非流式 `parseResponse` 的处理链：

```text
text          = extractContent(message.content)        # 缺失→""
reasoning     = extractThinking(message)               # reasoning_content → thinking 双字段
if (text 为空 && thinkingDisabled && reasoning ≠ null):
    text = reasoning        # 3.3 坑点：关闭思考后答案写进了 reasoning_content → 回填正文
thinking      = returnThinking && !thinkingDisabled ? reasoning : null
messageText   = 有 tool_calls ? (text 为空 ? null : text) : text
```

流式 `applyChunk` 同构：`delta.content` 为 `null` 且已关闭思考时，`delta.reasoning_content` 增量直接走 `onPartialResponse`（否则对话 UI 只能空屏）；未关闭思考时走 `onPartialThinking`。

> **重点**：同一字段（`reasoning_content`）两种语义（思考 vs 关闭思考后的答案），**必须结合请求侧开关判断**。这是 OpenAI Provider 完全不需要的逻辑，也是独立适配器的最大价值点。

<br/>

## 3.6、流式实现

**请求**：同 Endpoint，强制 `stream=true` + `stream_options.include_usage=true`（`stream` 是此模型的固有属性，**不允许被 customParameters 覆盖**）。

**SSE 解析**（`XinferenceStreamState`，`synchronized` 保证取消与回调并发安全）：

- 忽略空行、`:` 注释、非 `data:` 行；`data: [DONE]` → complete；
- `delta.content` → 立即 `onPartialResponse` + 本地聚合；
- `delta.reasoning_content` / `thinking` → 按 3.5 规则路由到正文或 `onPartialThinking`；
- `delta.tool_calls[]` → **按 `index` 分桶累加**：首个分片带 `index/id/type/name`，后续只带 `arguments` 增量；无 `index` 时以「新非空 `id`」为新调用起点（fallback 分桶）；没有任何函数名的桶最终**直接跳过**，避免产出非法调用；
- usage 在任意帧出现即记录（实测在 `choices=[]` 尾帧）；
- 结束 → `handler.onCompleteResponse(完整 ChatResponse)`。

**取消**：`chatCancellable` 返回 `CancellationHandle`，底层 `httpCall.cancel()` 中断 SSE。

<br/>

## 3.7、响应结构异常

以下情况直接抛 `ModelException`（不静默返回空）：

```text
非流式：choices 不存在/为空、choices[0].message 不存在、HTTP 非 2xx
流式  ：HTTP 非 2xx（累积错误 body 后经 onError 返回）、chunk JSON 解析失败
```

---

# 四、实战代码

## 4.1、非流式（直连 Builder）

```java
XinferenceChatModel model =
        XinferenceChatModel.builder()
                .baseUrl("http://172.16.x.x:9997/v1")
                .apiKey("xf-xxxx")
                .modelName("Qwen3-xB-A3B")
                .disableThinking(true)
                .returnThinking(false)
                .temperature(0.1)
                .maxTokens(128)
                .build();

ChatRequest request =
        ChatRequest.builder()
                .message(UserMessage.from("请计算1+1，只回复数字。"))
                .build();

ChatResponse response = model.chat(request);
System.out.println(response.aiMessage().text());   // 2（而非 null）
```

**运行输出（真实实例）**

```shell
$ curl -sS http://172.16.x.x:9997/v1/chat/completions \
    -H 'Authorization: Bearer xf-xxxx' -H 'Content-Type: application/json' \
    -d '{"model":"Qwen3-xB-A3B","messages":[{"role":"user","content":"请计算1+1，只回复数字。"}],
         "max_tokens":128,"temperature":0.1,"reasoning_effort":"off",
         "chat_template_kwargs":{"enable_thinking":false},"stream":false}'

{"choices":[{"index":0,"finish_reason":"stop",
  "message":{"role":"assistant","content":null,"reasoning_content":"2"}}],
 "usage":{"prompt_tokens":18,"completion_tokens":3,"total_tokens":21}}
```

> **重点**：curl 原样请求时答案是 `reasoning_content="2"`、正文 `content=null`；适配器归一化后 `aiMessage().text()` 即 `"2"`。

<br/>

## 4.2、流式（含思考内容透传）

```java
XinferenceStreamingChatModel streaming =
        XinferenceStreamingChatModel.builder()
                .baseUrl("http://172.16.x.x:9997/v1")
                .modelName("Qwen3-xB-A3B")
                .disableThinking(true)
                .build();

streaming.chat(
        request,
        new StreamingChatResponseHandler() {
            @Override public void onPartialResponse(String partial) { System.out.print(partial); }

            @Override public void onPartialThinking(String partialThinking) { /* 关闭思考时不会进入 */ }

            @Override public void onCompleteResponse(ChatResponse response) {
                System.out.println("\n[finish=" + response.finishReason() + ", tokens="
                        + response.tokenUsage().totalTokens() + "]");
            }

            @Override public void onError(Throwable error) { error.printStackTrace(); }
        });
```

**运行输出（模拟终端）**

```shell
2
[finish=STOP, tokens=21]
```

<br/>

## 4.3、Function Calling（tools + 多轮回填）

```java
ToolSpecification weatherTool =
        ToolSpecification.builder()
                .name("get_weather")
                .description("查询指定城市的当前天气")
                .parameters(
                        ToolParameters.builder()
                                .property("city", "string", "城市名", true)
                                .build())
                .build();

ChatRequest request =
        ChatRequest.builder()
                .message(UserMessage.from("杭州今天天气怎么样？"))
                .parameters(
                        DefaultChatRequestParameters.builder()
                                .addTool(weatherTool)
                                .toolChoice(ToolChoice.AUTO)
                                .build())
                .build();

// 第一轮：finishReason=TOOL_EXECUTION，拿到 ToolExecutionRequest
ChatResponse first = model.chat(request);
ToolExecutionRequest call = first.aiMessage().toolExecutionRequests().get(0);

// 第二轮：回填结果（assistant.tool_calls 原样回传由框架序列化负责）
ChatRequest second =
        ChatRequest.builder()
                .messages(first.requestMessagesWithToolResult(  // 伪代码：原始消息 + AiMessage + tool 结果
                        ToolExecutionResultMessage.from(call, "{\"temperature\":8,\"text\":\"晴\"}")))
                .build();
ChatResponse answer = model.chat(second);
System.out.println(answer.aiMessage().text());   // 杭州今天 8℃，晴。
```

> **注意**：`AiMessage`（含 `tool_calls`）与 `ToolExecutionResultMessage` 必须按序进入下一轮 `messages`，`XinferenceProtocol` 会把 `tool_calls` 原样回传、tool 结果转 `role=tool`；流式版行为一致（`tool_calls` 增量按 `index` 聚合）。

<br/>

## 4.4、registry 配置装配（推荐生产用法）

```java
// 通过 LlmEnum.XINFERENCE + properties 开箱装配，无需手写 Builder
ChatModel chatModel = LlmEnum.XINFERENCE.buildChatModel(llmBasicConfig);
StreamingChatModel streamingModel = LlmEnum.XINFERENCE.buildStreamChatModel(llmBasicConfig);
```

---

# 五、兼容性、错误与边界

## 5.1、HTTP 错误

非 2xx → `ModelException("Xinference request failed with HTTP " + statusCode, statusCode, body)`；IOException → `ModelException("Xinference request failed", cause)`。流式非 2xx 累积 body 并经 `handler.onError(...)` 返回；chunk 解析失败同样走 `onError`。

<br/>

## 5.2、协议差距（当前未映射）

`developer` role、音频/视频多模态 `content`、`logprobs`、structured outputs、`reasoning_effort` 之外的引擎私有参数、多 `choices` 候选、`timings` 中的性能计时（仅 `system_fingerprint` 进 metadata）。

> `customParameters` 可临时透传请求字段（如 `"cache_additional_prompt"` 之类引擎扩展）；但若返回结构需要框架理解，仍须正式扩展 Provider 类型。

<br/>

## 5.3、已知边界

- **思考开关语义依赖引擎**：`enable_thinking` 生效性取决于模型 chat 模板（Qwen 系支持）；不支持该字段的引擎收到字段通常忽略，但显式发 `true` 有失败面，故缺省不下发；
- **关闭思考后正文为 null 的归一化**只覆盖「正文为空、`reasoning_content` 非空」的组合；两者都非空时 `reasoning_content` 仍按思考处理（这是安全默认，未关闭思考时尤其正确）；
- **usage 尾帧**依赖 `stream_options.include_usage`；流被中断时最终 usage 可能缺失，`ChatResponse.tokenUsage()` 不保证存在；
- `customParameters` 显式写入 `chat_template_kwargs` / `reasoning_effort` 时，适配器不再覆盖（优先级最高，见 3.3）。

---

# 六、验证

## 6.1、单元回归（离线，默认执行）

```bash
mvn -pl agentforge-model/agentforge-model-xinference test
```

`XinferenceFunctionCallTest` / `XinferenceStreamingFunctionCallTest` 使用真实实例的响应样本（llama.cpp 引擎 + GGUF 模型实测报文）驱动 `CapturingTransport`，覆盖：单/多 `tool_calls` 解析、`tool_choice` 序列化、思考开关下发（成对/不覆盖显式配置）、关闭思考后答案回填、流式增量聚合与 usage 尾帧。

## 6.2、真实实例联调（默认跳过）

```bash
cd agentforge-model/agentforge-model-xinference/src/test/resources
cp live-endpoint.example.properties live-endpoint.properties
# 填入内网真实地址与凭据（该文件已被 gitignore，勿提交）
mvn -pl agentforge-model/agentforge-model-xinference test -Dtest=XinferenceLiveFunctionCallTest
```

覆盖：基础对话（内容/finishReason/usage/缓存 token）、关闭思考、真实 Function Call 与多轮回填、流式分片与工具增量合并。

## 6.3、curl 快速验证

```bash
bash docs/dev/backend/AgentForge核心模块设计原理文章系列/01、model模型协议层/chatmodel/xinference/verify-xinference-chat.sh
```

脚本依次执行：① 关闭思考的非流式工具调用（观察 `reasoning_effort=off` + `enable_thinking=false` 生效）；② `jq` 解析 `tool_calls`；③ 流式观察 `data:` 帧与 usage 尾帧。环境变量 `XINFERENCE_BASE_URL` / `XINFERENCE_MODEL` / `XINFERENCE_API_KEY` 覆盖默认值。

---

# 七、总结与演进

已落地：`chat_template_kwargs.enable_thinking` + `reasoning_effort` 成对思考开关、`reasoning_content` / `thinking` 双字段归一化、关闭思考后答案回填正文（非流式 + 流式）、`tools` / `tool_choice` / `tool_calls` 全链路（含流式按 `index` 聚合与无 `index` fallback）、多模态用户消息、registry 开箱装配（`LlmEnum.XINFERENCE`）。

后续演进方向：`reasoning_effort` 全量枚举校验、`timings` 性能数据进 metadata、多引擎（vLLM 与 llama.cpp）差异开关矩阵、Embedding / Rerank 对接（属其他契约）。

---

# 参考资料

[1]. [Xinference 官方文档（REST API / OpenAI-compatible）](https://inference.readthedocs.io/)

[2]. [OpenAI Chat Completions API（协议主干参照）](https://developers.openai.com/api/reference/resources/chat/subresources/completions/methods/create)

[3]. 相关内部文档：[Xinference 底层协议快速理解](Xinference%E5%8D%8F%E8%AE%AE01%E3%80%81Xinference%E5%BA%95%E5%B1%82%E5%8D%8F%E8%AE%AE%E5%BF%AB%E9%80%9F%E7%90%86%E8%A7%A3.md)、[ChatModel 核心协议层设计](../%E7%BB%9F%E4%B8%80ChatModel%E5%8D%8F%E8%AE%AE%E5%B1%8201%E3%80%81ChatModel%20%E6%A0%B8%E5%BF%83%E5%8D%8F%E8%AE%AE%E5%B1%82%E8%AE%BE%E8%AE%A1%EF%BC%9A%E7%BB%9F%E4%B8%80%20API%20%E5%A5%91%E7%BA%A6%E5%B0%81%E8%A3%85%E4%B8%8E%E5%A4%9A%E5%8D%8F%E8%AE%AE%E6%89%A9%E5%B1%95%E5%AE%9E%E7%8E%B0.md)、[AgentForge 适配OpenAI接入核心实践](../openai/OpenAI%E5%8D%8F%E8%AE%AE02%E3%80%81AgentForge%20%E9%80%82%E9%85%8DOpenAI%E6%8E%A5%E5%85%A5%E6%A0%B8%E5%BF%83%E5%AE%9E%E8%B7%B5.md)

[4]. AgentForge 源码：`agentforge-model/agentforge-model-xinference`（单元回归 + 真实实例联调用例）

[5]. GitHub Issue：[#11 Xinference 协议模型对接](https://github.com/agentforge-tech/AgentForge/issues/11)

<br/>

整理者:长路 创建时间:2026.12.23 更新时间:2026.12.23
