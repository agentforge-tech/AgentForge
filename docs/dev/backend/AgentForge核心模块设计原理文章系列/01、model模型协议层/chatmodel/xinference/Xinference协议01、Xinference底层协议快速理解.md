# Xinference 底层协议快速理解

> 更新日期：2026-12-23  
> 适用场景：理解 `agentforge-model-xinference` 所对接的 Xinference Chat Completions wire protocol  
> 维护者：changlu

一句话结论：Xinference 是开源模型推理与分发平台，对外暴露 **OpenAI-compatible Chat Completions**（`POST {baseUrl}/chat/completions`）。协议主干与 OpenAI 一致（`messages` / `tools` / `tool_calls` / SSE），差异集中在**推理（思考）控制**：`reasoning_effort`、`chat_template_kwargs.enable_thinking` 与 `reasoning_content` / `thinking` 双字段思考回传。AgentForge 如何把这些映射成统一 `ChatRequest` / `ChatResponse`，见《Xinference协议02、AgentForge 适配Xinference接入核心实践》。

---

# 一、背景与问题引入

## 1.1、场景驱动：为什么私有化部署绕不开 Xinference

> AgentForge 主张「模型可私有化」：企业内网部署（vLLM / llama.cpp 引擎 + GGUF 模型）时，Xinference 是最常用的分发与托管入口——统一启动模型、统一暴露 OpenAI-compatible 接口、统一鉴权。

FIM（代码补全）侧 AgentForge 已通过 Xinference 打通（见关联文档《AgentForge 接入 OpenAI-compatible FIM》）。但 ChatModel 侧若直接复用 `agentforge-model-openai`，会遇到三类问题：

1. 思考开关发不出去：OpenAI 协议没有 `chat_template_kwargs`，关不掉思考模型；
2. 思考内容读不到：`reasoning_content` / `thinking` 双字段在 OpenAI Provider 中被丢弃；
3. 关闭思考后的空正文：部分引擎把答案写进 `reasoning_content`、`content` 为 `null`，OpenAI Provider 会得到空回复。

因此 Xinference 需要独立 Provider，而不是「OpenAI Provider + 改 baseUrl」。

<br/>

## 1.2、问题引导：Xinference 的 wire 到底长什么样？

> **问题**：与 OpenAI 官方协议相比，Xinference 的请求、响应、流式各有哪些字段差异？思考开关如何表达、思考内容如何回传？

本文按「请求 → 思考控制 → 响应 → 流式 → 工具调用」的顺序把协议讲清。

<br/>

## 1.3、协议定位

```http
POST {baseUrl}/chat/completions
```

默认：

```text
baseUrl = http://127.0.0.1:9997/v1
→ 实际地址 http://127.0.0.1:9997/v1/chat/completions
```

> **注意**：`baseUrl` 必须带 `/v1` 前缀（适配器会自行拼接 `/chat/completions`）。

官方参考：

- https://inference.readthedocs.io/en/latest/reference/api.html（REST API）
- OpenAI-compatible 说明：https://inference.readthedocs.io/（部署文档内 "OpenAI compatible" 章节）

---

# 二、请求协议

## 2.1、Headers

```http
Content-Type: application/json
Accept: application/json
Authorization: Bearer ${apiKey}   # 开启鉴权时必填；未开启可省略
```

> **重点**：Xinference 鉴权可选。开启鉴权后 API Key 形如 `xf-xxxx`，同样走标准 `Authorization: Bearer`。

<br/>

## 2.2、请求体：messages（与 OpenAI 一致）

| role | 关键字段 | 含义 |
|---|---|---|
| `system` | `content` | 系统提示 |
| `user` | `content` 或 `content[]` | 用户输入（多模态时为数组） |
| `assistant` | `content` / `tool_calls[]` | 模型回复，可携带工具调用 |
| `tool` | `tool_call_id` + `content` | 工具执行结果回填 |

```json
{
  "model": "Qwen3-xB-A3B",
  "messages": [
    { "role": "system", "content": "You are a concise Java assistant." },
    { "role": "user", "content": "What is CAS?" }
  ]
}
```

> **注意**：`model` 填的是 Xinference 内启动模型时的**模型名（model UID / name）**，不是 HuggingFace 仓库名。

<br/>

## 2.3、请求体：采样与工具参数（与 OpenAI 一致）

| 字段 | 说明 |
|---|---|
| `temperature` | 采样温度 |
| `max_tokens` | 最大生成 token |
| `top_p` | 核采样 |
| `stop` | 停止序列 |
| `tools[]` | 工具声明：`{"type":"function","function":{name,description,parameters,strict}}` |
| `tool_choice` | `"auto"` / `"none"` / `"required"` / `{"type":"function","function":{"name":X}}` |

<br/>

## 2.4、请求体：Xinference 独有——推理（思考）控制

这是与 OpenAI 官方协议最大的差异点，也是独立 Provider 的核心动因：

```json
{
  "reasoning_effort": "off",
  "chat_template_kwargs": { "enable_thinking": false }
}
```

| 字段 | 取值 | 作用 |
|---|---|--- |
| `reasoning_effort` | `off` / `none` / `low` / `medium` / `high` / `xhigh` | 推理强度。**单独下发不一定生效**（实测） |
| `chat_template_kwargs.enable_thinking` | `true` / `false` | chat 模板级思考开关；llama.cpp 引擎下是**真正生效的关键开关** |

> **重点（实测结论）**：在 llama.cpp 引擎 + GGUF 模型（如 Qwen4）上，**仅设置 `reasoning_effort=off` 不足以关闭思考，必须同时下发 `chat_template_kwargs.enable_thinking=false`**。两开关成对下发才能可靠关闭。反之，把 `enable_thinking=true` 显式写给不支持该字段的服务，只会增加失败面——所以「不发」比「显式发 true」更稳。

真实请求样例（关闭思考，与 AgentForge `disableThinking=true` 等价）：

```json
{
  "model": "Qwen3-xB-A3B",
  "messages": [{ "role": "user", "content": "请计算1+1，只回复数字。" }],
  "max_tokens": 128,
  "temperature": 0.1,
  "reasoning_effort": "off",
  "chat_template_kwargs": { "enable_thinking": false },
  "stream": false
}
```

---

# 三、响应协议

## 3.1、非流式 chat.completion

```json
{
  "id": "chatcmpl-1",
  "object": "chat.completion",
  "created": 1797944640,
  "model": "Qwen3-xB-A3B",
  "system_fingerprint": "b13007",
  "choices": [
    {
      "index": 0,
      "message": { "role": "assistant", "content": "CAS means Compare-And-Swap." },
      "finish_reason": "stop"
    }
  ],
  "usage": {
    "prompt_tokens": 203,
    "completion_tokens": 39,
    "total_tokens": 242,
    "prompt_tokens_details": { "cached_tokens": 0 }
  }
}
```

> **注意**：`system_fingerprint` 是 llama.cpp 系引擎特征字段（另有 `timings` 等），OpenAI Provider 不会透传——Xinference Provider 将其收入 metadata。

<br/>

## 3.2、思考内容回传：`reasoning_content` 与 `thinking` 双字段

| 字段 | 出现于 | 说明 |
|---|---|---|
| `reasoning_content` | DeepSeek 风格实现（`message` / `delta` 内） | 思考文本，主流形态 |
| `thinking` | 部分实现 | 思考文本的另一种字段名 |

```json
{
  "choices": [
    {
      "message": {
        "role": "assistant",
        "reasoning_content": "用户在问 CAS……需要解释比较并交换……",
        "content": "CAS（Compare-And-Swap）是一种无锁原子操作……"
      }
    }
  ]
}
```

> **重点**：解析时必须**两个字段都尝试**：先取 `reasoning_content`，为空再取 `thinking`。只认其中一个字段，换一个引擎部署就丢思考内容。

<br/>

## 3.3、坑点：关闭思考后，答案可能写进 `reasoning_content`

实测（llama.cpp 引擎 + GGUF）：请求侧关闭思考后，部分部署**不再走思考阶段**，却把最终答案整体塞进 `reasoning_content`，`content` 恒为空（流式则是 `"content": null`）：

```json
{
  "choices": [
    {
      "message": {
        "role": "assistant",
        "reasoning_content": "2",
        "content": null
      }
    }
  ]
}
```

> **重点**：请求侧已关闭思考时，`reasoning_content` 承载的就是**答案**，应回填为正文；未关闭思考时它才是「思考过程」。同一字段、两种语义，必须结合请求侧开关判断——这是 Xinference Provider 特有的归一化逻辑，OpenAI Provider 完全不需要。

<br/>

## 3.4、usage 与缓存命中

字段与 Chat Completions 一致：`prompt_tokens` / `completion_tokens` / `total_tokens` / `prompt_tokens_details.cached_tokens`。llama.cpp 引擎同样填充 `cached_tokens`（对应 `timings.cache_n`），口径为「`cached_tokens` 是 `prompt_tokens` 的子集，不叠加」。

---

# 四、流式协议（SSE）

请求固定携带：

```json
{ "stream": true, "stream_options": { "include_usage": true } }
```

响应为 SSE：

```text
data: {"choices":[{"index":0,"delta":{"role":"assistant","content":"Hel"},"finish_reason":null}]}

data: {"choices":[{"index":0,"delta":{"content":"lo"}}]}

data: {"choices":[],"usage":{"prompt_tokens":20,"completion_tokens":2,"total_tokens":22}}

data: [DONE]
```

> **重点**：Xinference 支持 `stream_options.include_usage`，实测会在 `choices=[]` 的尾帧返回 `usage`；解析顺序应为「先读 usage，再判断 choices 是否为空」。

<br/>

## 4.1、思考内容的流式增量

思考文本随 `delta.reasoning_content`（或 `delta.thinking`）分片下发：

```text
data: {"choices":[{"index":0,"delta":{"reasoning_content":"用户在问"}}]}
data: {"choices":[{"index":0,"delta":{"reasoning_content":"1+1……"}}]}
data: {"choices":[{"index":0,"delta":{"content":"2"}}]}
```

坑点同 3.3：关闭思考的流式路径下，`delta.content` 可能为 `null`，答案全在 `delta.reasoning_content` 里。

<br/>

## 4.2、工具调用的流式增量（按 index 聚合）

规则与 OpenAI 一致，已对真实 Xinference 实例验证：

```text
chunk: {"index":0,"id":"call_1","type":"function","function":{"name":"get_weather","arguments":""}}
chunk: {"index":0,"function":{"arguments":"{\"city\":"}}
chunk: {"index":0,"function":{"arguments":"\"杭州\"}"}}
        │
        ▼ merge by index
ToolRequest(id=call_1, name=get_weather, arguments={"city":"杭州"})
```

| delta 字段 | 聚合方式 |
|---|---|
| `index` | 分桶键（首个分片携带） |
| `id` | 覆盖式写入当前桶 |
| `function.name` | 首个分片携带完整名 |
| `function.arguments` | 逐片追加原文 |

> **注意**：部分兼容网关不下发 `index`，此时以「出现新的非空 `id`」作为新一次调用的起点（fallback 分桶），避免把同一次调用的参数增量错拆成多次调用。

---

# 五、工具调用（Function Calling）wire 细节

## 5.1、assistant 发起调用

```json
{
  "role": "assistant",
  "content": "",
  "tool_calls": [
    {
      "type": "function",
      "id": "t3LyClcPdfzD0MFfPJESqrlKHAbKeIoE",
      "function": { "name": "get_weather", "arguments": "{\"city\":\"北京\",\"unit\":\"celsius\"}" }
    }
  ]
}
```

> **重点**：Xinference 的函数调用与 OpenAI 完全同构：`id` 位置在 `tool_calls[]` 项顶层（OpenAI 官方同位），`arguments` 是**字符串**（JSON 文本）。实测样本中 `content` 为**空串**（而非 OpenAI 的 `null`）——解析时两者都要兼容。

<br/>

## 5.2、tool 结果回填

```json
{ "role": "tool", "tool_call_id": "t3LyClcPdfzD0MFfPJESqrlKHAbKeIoE", "content": "{\"temperature\":5}" }
```

`tool_call_id` 必须与发起时的 `id` 一一对应。历史轮次里 assistant 的 `tool_calls` 必须**原样回传**，否则模型无法把 tool 结果与调用对上。

<br/>

## 5.3、多工具调用

一次响应可返回多个 `tool_calls`（流式时 `index` 0、1、… 递增），逐个执行并分别以 `tool` role 回填。

---

# 六、完整调用演练：关闭思考 + function calls（curl）

场景：内网 Xinference（llama.cpp 引擎 + Qwen4 GGUF），用户问 **"杭州今天天气怎么样？"**，声明一个 `get_weather` 工具，要求关闭思考直答。下面从 curl 构造到返回，非流式 / 流式都演示一遍。

<br/>

## 6.1、声明 tools

```json
"tools": [
  {
    "type": "function",
    "function": {
      "name": "get_weather",
      "description": "查询指定城市的当前天气",
      "parameters": {
        "type": "object",
        "properties": { "city": { "type": "string", "description": "城市名" } },
        "required": ["city"]
      }
    }
  }
]
```

<br/>

## 6.2、非流式 · 第一轮：模型决定调用工具（思考关闭）

```bash
curl -sS http://127.0.0.1:9997/v1/chat/completions \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer xf-xxxx' \
  -d '{
    "model": "Qwen3-xB-A3B",
    "messages": [ { "role": "user", "content": "杭州今天天气怎么样？" } ],
    "tools": [ { "type": "function", "function": {
        "name": "get_weather",
        "description": "查询指定城市的当前天气",
        "parameters": { "type": "object",
          "properties": { "city": { "type": "string", "description": "城市名" } },
          "required": ["city"] } } } ],
    "tool_choice": "auto",
    "reasoning_effort": "off",
    "chat_template_kwargs": { "enable_thinking": false }
  }'
```

**返回（注意 `finish_reason=tool_calls`，实测 `content` 为空串）：**

```json
{
  "id": "chatcmpl-1",
  "object": "chat.completion",
  "created": 1797944640,
  "model": "Qwen3-xB-A3B",
  "system_fingerprint": "b13007",
  "choices": [
    {
      "index": 0,
      "finish_reason": "tool_calls",
      "message": {
        "role": "assistant",
        "content": "",
        "tool_calls": [
          {
            "type": "function",
            "id": "t3LyClcPdfzD0MFfPJESqrlKHAbKeIoE",
            "function": { "name": "get_weather", "arguments": "{\"city\":\"杭州\"}" }
          }
        ]
      }
    }
  ],
  "usage": { "prompt_tokens": 203, "completion_tokens": 39, "total_tokens": 242,
    "prompt_tokens_details": { "cached_tokens": 0 } }
}
```

<br/>

## 6.3、非流式 · 第二轮：回填工具结果，得到最终答案

```bash
curl -sS http://127.0.0.1:9997/v1/chat/completions \
  -H 'Content-Type: application/json' \
  -H 'Authorization: Bearer xf-xxxx' \
  -d '{
    "model": "Qwen3-xB-A3B",
    "messages": [
      { "role": "user", "content": "杭州今天天气怎么样？" },
      { "role": "assistant", "content": "",
        "tool_calls": [
          { "type": "function", "id": "t3LyClcPdfzD0MFfPJESqrlKHAbKeIoE",
            "function": { "name": "get_weather", "arguments": "{\"city\":\"杭州\"}" } } ] },
      { "role": "tool", "tool_call_id": "t3LyClcPdfzD0MFfPJESqrlKHAbKeIoE",
        "content": "{\"temperature\":8,\"text\":\"晴\"}" }
    ],
    "reasoning_effort": "off",
    "chat_template_kwargs": { "enable_thinking": false }
  }'
```

**返回（关闭思考路径下，答案在 `reasoning_content`、正文 `content` 为 `null`——见 3.3 坑点）：**

```json
{
  "id": "chatcmpl-2",
  "model": "Qwen3-xB-A3B",
  "choices": [
    {
      "index": 0,
      "finish_reason": "stop",
      "message": { "role": "assistant", "content": null, "reasoning_content": "杭州今天 8℃，晴。" }
    }
  ],
  "usage": { "prompt_tokens": 401, "completion_tokens": 12, "total_tokens": 413 }
}
```

> **重点**：这就是 3.3 坑点的实例——若直接把 `content` 当答案，调用方拿到的是 `null`。AgentForge Provider 在 `disableThinking=true` 时会把该 `reasoning_content` 回填为正文。

<br/>

## 6.4、流式 · 第一轮：tool_calls 增量

请求体同 6.2，追加 `"stream": true, "stream_options": {"include_usage": true}`。

```text
data: {"choices":[{"index":0,"delta":{"role":"assistant","content":"","tool_calls":[{"index":0,"id":"call_1","type":"function","function":{"name":"get_weather","arguments":""}}]},"finish_reason":null}]}

data: {"choices":[{"index":0,"delta":{"tool_calls":[{"index":0,"function":{"arguments":"{\"city\":"}}]},"finish_reason":null}]}

data: {"choices":[{"index":0,"delta":{"tool_calls":[{"index":0,"function":{"arguments":"\"杭州\"}"}}]},"finish_reason":null}]}

data: {"choices":[{"index":0,"delta":{},"finish_reason":"tool_calls"}]}

data: {"choices":[],"usage":{"prompt_tokens":203,"completion_tokens":39,"total_tokens":242}}

data: [DONE]
```

**聚合**（按 `tool_calls[].index` 分桶；`id` 覆盖、`name`/`arguments` 追加）：

```text
index=0 → id=call_1, name=get_weather, arguments={"city":"杭州"}
```

<br/>

## 6.5、流式 · 第二轮：回填后生成最终文本

请求体同 6.3，追加 `"stream": true, "stream_options": {"include_usage": true}`。

```text
data: {"choices":[{"index":0,"delta":{"role":"assistant","content":null}}]}

data: {"choices":[{"index":0,"delta":{"reasoning_content":"杭州今天"}}]}

data: {"choices":[{"index":0,"delta":{"reasoning_content":" 8℃，晴。"}}]}

data: {"choices":[{"index":0,"delta":{},"finish_reason":"stop"}]}

data: {"choices":[],"usage":{"prompt_tokens":401,"completion_tokens":12,"total_tokens":413}}

data: [DONE]
```

> **重点**：关闭思考的流式路径下，`delta.content` 为 `null`，答案以 `reasoning_content` 增量下发——若不归一化，对话 UI 只能空屏。

<br/>

## 6.6、演练要点小结

| 观测点 | OpenAI 官方 | Xinference（llama.cpp 引擎实测） |
|---|---|---|
| 关闭思考 | 不需要（无此概念） | `reasoning_effort=off` + `chat_template_kwargs.enable_thinking=false` 成对下发 |
| 思考内容 | `reasoning` 等字段，非标准 | `reasoning_content` 或 `thinking`，双字段兼容 |
| 关闭思考后的正文 | — | 可能在 `reasoning_content`，`content=null` |
| 工具调用 | `content=null` | `content=""`（空串）更常见 |
| usage 尾帧 | `choices=[]` + usage | 同样支持（实测） |
| 独有字段 | — | `system_fingerprint` / `timings` 等 llama.cpp 系字段 |

---

# 七、总结

1. **Endpoint**：`POST {baseUrl}/chat/completions`（`baseUrl` 带 `/v1` 前缀），鉴权可选，`Bearer xf-xxxx`。
2. **请求**：主干与 OpenAI 一致；独有 `reasoning_effort` 与 `chat_template_kwargs.enable_thinking`，**关闭思考必须两开关成对下发**。
3. **响应**：思考内容在 `reasoning_content` / `thinking` 双字段；**关闭思考后答案可能写进 `reasoning_content`**，需结合请求侧开关归一化；`system_fingerprint` 等 llama.cpp 系字段透传进 metadata。
4. **流式**：SSE `data:` chunk；`delta.content` 与 `delta.reasoning_content` 分片；`delta.tool_calls` 按 `index` 聚合；`choices=[]` 尾帧携带 usage；`[DONE]` 结束。
5. **工具**：与 OpenAI 完全同构（`tools` / `tool_choice` / `tool_calls` / `role=tool` 回填），注意 `content` 空串语义。

> AgentForge 如何把这些字段映射为统一类型，见《Xinference协议02、AgentForge 适配Xinference接入核心实践》。

---

# 参考资料

[1]. [Xinference 官方文档（REST API / OpenAI-compatible）](https://inference.readthedocs.io/)

[2]. [OpenAI Chat Completions API（协议主干参照）](https://developers.openai.com/api/reference/resources/chat/subresources/completions/methods/create)

[3]. [OpenAI Prompt caching（cached_tokens 口径）](https://platform.openai.com/docs/guides/prompt-caching)

[4]. 相关内部文档：[AgentForge 接入 OpenAI-compatible FIM：Xinference 与 vLLM 一套装配打通](../../fimmodel/openai/OpenAI%E5%8D%8F%E8%AE%AE01%E3%80%81AgentForge%20%E6%8E%A5%E5%85%A5%20OpenAI-compatible%20FIM%EF%BC%9AXinference%20%E4%B8%8E%20vLLM%20%E4%B8%80%E5%A5%97%E8%A3%85%E9%85%8D%E6%89%93%E9%80%9A.md)、[OpenAI 底层协议快速理解](../openai/OpenAI%E5%8D%8F%E8%AE%AE01%E3%80%81OpenAI%E5%BA%95%E5%B1%82%E5%8D%8F%E8%AE%AE%E5%BF%AB%E9%80%9F%E7%90%86%E8%A7%A3.md)

[5]. AgentForge 源码：`agentforge-model/agentforge-model-xinference`（含真实实例回归测试）

<br/>

整理者:长路 创建时间:2026.12.23 更新时间:2026.12.23
