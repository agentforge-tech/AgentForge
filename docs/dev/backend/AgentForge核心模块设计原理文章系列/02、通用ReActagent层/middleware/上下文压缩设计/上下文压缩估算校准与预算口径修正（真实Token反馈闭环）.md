# AgentForge 上下文压缩 Middleware 优化设计：真实 Token 反馈校准（零新增配置）

> 文档定位：本文是《内置 middleware 扩展：上下文压缩 middleware（阈值比例压缩机制）》的续篇与修订，说明 2026-12-24 线上事故暴露的估算失真问题、四项框架层优化（真实 Token 反馈校准、失败兜底、估算口径补全、压缩分档策略）的设计原理与实现。**最终方案零新增配置参数**。
>
> 实现位置：`agentforge-framework/agentforge-agent-core/src/main/java/cloud/changlu/agentforge/agent/extend/middlewares/compact/`（`CompactSummarizationMiddleware`、`TokenStatsUtil`、`CompactConfig`）。
>
> 前置文档：《内置 middleware 扩展：上下文压缩 middleware（阈值比例压缩机制）》（原设计，本文修正其第六章「Token 估算设计」的核心假设）。

---

## 一、事故背景（2026-12-24 16:36 ~ 16:43）

### 1.1 现象

一个长会话（混合 HTML/JSON 类结构化内容，JSON 密集）在上下文约 3 万真实 token 时，连续 7 分钟所有请求失败。上游模型服务（上下文窗口 32768）对超出上下文的请求返回 HTTP 200 + 流式帧内 `{"error": ...}`，网关归类为 INVALID_RESPONSE 并熔断唯一渠道 30 秒，形成「失败 → 熔断 → 503 暂无可用渠道 → 重试再失败」循环。

### 1.2 关键矛盾：判定值与真实值严重失真

事故会话的 usage 数据（上游真实值 vs 本地估算值）：

| 时间点 | 本地估算（压缩判定用） | 上游真实 inputTokens | 误差 |
| --- | --- | --- | --- |
| step 1 | 3615 / 32000 = 11% | 7158 | 低估 50% |
| step 7 | 10814 / 32000 = 34% | 15228 | 低估 29% |
| 最后成功一步 | 17436 / 32000 = **54%** | **29515（92%）** | **低估 70%** |
| 下一请求 | 判定 54% → 不压缩 | ~31.5K → 撞 n_ctx 失败 | — |

压缩阈值是 80%，本地估算全程停在 54%，`needCompress()` 永远返回 false——**压缩中间件的判定逻辑本身没有 bug，是喂给它的数字失真了**。

### 1.3 根因三层

1. **字符折算法对结构化内容低估**：`estimateTextTokens` 假设中文 1 字 = 1 token、英文 4 字符 = 1 token。但会话中的密集 JSON 工具输出、HTML、表格数据在 BPE 分词下约 2~2.5 字符/token——比中文假设稠密 1.7 倍以上。同时中文实际约 1.5~1.7 字/token，纯中文反而高估。**两类内容失真方向相反，估算值完全不可信**。
2. **`needCompress` 只算 messages**：漏掉 tools schema（十几个工具的 JSON Schema，数 K token）、system 扩展、以及 max_tokens 输出预留。上游有效输入预算实为 `n_ctx − max_tokens = 32768 − 4096 ≈ 28.7K`，而判定基数是 32000——「prompt 单看没超、加上输出预留就爆」。
3. **真实值已回传但未被利用**：`afterModelCall` 的 `ChatResponse.tokenUsage().inputTokens()` 每轮都能拿到网关回传的真实分词数，但原设计中它只用于展示（usage 事件），判定仍用纯字符估算。原设计文档第六章明确写了「真实 inputTokens 可用于监控和校准，但不能直接用于本次调用前判断」——这句话对「上一轮的值校准下一轮的估算」同样适用且有价值，但当时没有实现。

### 1.4 为什么必须改在框架层

压缩判定的唯一决策点是 `CompactSummarizationMiddleware.beforeModelCall()`，应用层子类只覆盖生命周期钩子推事件，判定完全复用父类。校准所需的真实数据（tokenUsage）框架层在 `afterModelCall` 自闭环就能拿到，无需应用层喂数据。因此修正在框架层可以让所有接入方同时受益。

---

## 二、优化方案总览

| # | 优化项 | 解决的问题 | 层级 |
| --- | --- | --- | --- |
| 1 | **估算校准（Calibration）**：用上一轮真实 inputTokens 与估算值的滑动比值校准下一轮判定 | 字符估算对 JSON/HTML 类内容低估 ~70%，导致 80% 阈值永远到不了 | 框架层 |
| 2 | **失败兜底（Error-Triggered Compact）**：模型调用失败且错误呈上下文类特征 / 用量逼近上限时，强制压缩一次 | 校准再准也有盲区（首轮无样本、错误文案无特征词），保证不进死循环 | 框架层 |
| 3 | **估算口径补全**：`TokenStatsUtil` 补入 tools schema（`estimateToolsTokens`）与 AI 消息 tool call arguments（`toolCallArgumentsTokens`），口径从「messages 正文字符」扩展为「messages + tools + tool_calls 参数」 | 两处结构性漏算：漏 tools（~3.6K~11.5K）、漏 tool call arguments（34 次调用 5,715 token），本地 14K vs 网关 25.8K | 框架层 |
| 4 | **压缩分档策略**：按水位分两档——过阈值未超限走正常预算压缩，已超限走**同一套压缩流程但预算收紧**（60% 水位） | 一律按同一预算压：已超限时压完仍在 100% 以上 → 下一轮再超限 → 反复压缩 | 框架层 |

三项框架层改动的关系：**工具 schema 计入解决「口径缺一块」，校准解决「数字不准」，失败兜底解决「万一还是漏」**。

**第二次事故（同日 22:02~22:18）暴露的缺口**：第一轮优化（校准 + 关键词兜底）上线后，一个会话在服务重启后第一轮就失败 → 校准内存样本丢失（ratio=1.00）→ 失败轮无成功样本可采 → 兜底关键词又匹配不到（上游只报泛化错误）→ 死循环。进一步排查发现根因是**本地估算漏算 tools schema**：界面显示 14,144/27,000 = 52%，网关实算 25,813（含 21 个工具 schema ~11.5K），本地口径永远到不了 80% 阈值。本次补齐第 3 项并增强第 2 项兜底。

**设计取舍（重要）**：过程中曾设计过「输出预留 + 工具 schema 开销」两个显式预算参数（`maxOutputTokens`/`toolsSchemaTokens`），最终放弃。原因：这两个参数需要调用方理解「窗口输入输出共享」「schema 计入请求」等背景知识，配置心智成本高，且其效果与校准机制重叠——**模型返回的真实 inputTokens 已经包含输出预留后实际可用的输入量与全部 schema 开销**，比值校准天然把这些系统性偏差一并吸收。最终方案对使用者零感知：不传新参数、不改配置，行为自动变准。

---

## 三、设计一：估算校准（真实 Token 反馈闭环）

### 3.1 核心思想

每轮模型调用后，框架层记录「当时发给模型的 messages 估算值」与「网关返回的真实 inputTokens」，计算校准比值。下一轮判定时：

```text
effectiveTokens = estimateTokens(messages) × calibrationRatio
```

- JSON/HTML 密集会话：ratio ≈ 1.7，自动放大估算，提前触发压缩；
- 纯中文会话：ratio ≈ 0.6~0.7，自动缩小估算，避免误触发；
- 纯英文会话：ratio ≈ 1.0，与原行为一致；
- 首轮（无样本）：ratio = 1.0，退化为原估算行为。

### 3.2 校准比值计算

```java
// afterModelCall 记录样本
sampleRatio = 真实 inputTokens / 当次估算 tokens

// 滑动平均收敛（抗单轮抖动）：
calibrationRatio = calibrationRatio + SAMPLE_ALPHA × (sampleRatio − calibrationRatio)
// SAMPLE_ALPHA = 0.3，初始 1.0，限制在 [0.5, 3.0]
```

样本有效性约束：
- 估算值 < 1000 token 的轮次不采样（分母太小，比值噪声大）；
- 真实 inputTokens ≤ 0 不采样（部分协议失败时不返回 usage）；
- 比值超出 [0.25, 4.0] 的样本直接丢弃（协议异常或缓存口径差异过大，视为脏数据）；
- **压缩发生后清零样本**（压缩后上下文构成完全变化，旧比值失效，重新学习）。

### 3.3 安全校界

校准比值 clamp 在 **[0.5, 3.0]**：
- 下界 0.5：防止估算被缩到一半以下、永远触发不了压缩；
- 上界 3.0：防止脏样本把估算放大 3 倍、每轮都压缩导致会话记忆被反复摘要。

### 3.4 校准是「学出来的每会话特征」

ratio 按 memoryId 分片存储（每个会话独立学习）。一个会话从 JSON 密集转向纯文本闲聊，ratio 会在几轮内向 1.0 回落——滑动平均天然适应内容构成漂移。

---

## 四、设计取舍：预算口径为什么不做显式参数

早期设计中有「有效预算 = maxContextTokens − 输出预留 − 工具 schema 开销」的显式口径，后删除，原因如下。

### 4.1 三层原因

1. **校准已覆盖**：模型返回的真实 `inputTokens` 是「实际进入分词器的全部 prompt」，天然包含 tools schema、system 扩展；而「撞限位置比输入上限更靠前」的本质是输出占用了窗口——上游在超限时会拒绝整个请求，校准比值会把「估算 → 真实可用输入」的整体偏差一次吸收，不需要拆分归因；
2. **参数心智成本**：`maxOutputTokens`/`toolsSchemaTokens` 要求调用方理解窗口共享机制并自行估算 schema 序列化大小，误配反而引入新故障面；
3. **简单性优先**：校准 + 兜底两项已经闭环（数字不准 → 校准修正；校准漏了 → 兜底救回），显式预算属于第三重冗余防护，收益边际递减。

### 4.2 效果验算（事故场景，32K 模型 + 80% 阈值）

| 方案 | 触发条件 | 事故会话（估算 17.4K，真实 29.5K） |
| --- | --- | --- |
| 原实现 | 估算 ≥ 25600 | 17.4K → 永不触发 → 撞限死循环 |
| **仅校准** | 估算 × ratio ≥ 25600 | 17.4K × 1.7 ≈ 29.6K → **触发** ✅ |
| （弃用）校准 + 预算 | 估算 × ratio ≥ 22323 | 提前一轮触发，但多两个参数 |

校准单独即可解决事故场景；预算参数只带来「提前一轮压缩」的边际收益，不值得复杂度。

## 五、设计二：失败兜底（Error-Triggered Compact）

### 5.1 触发条件（双信号：关键词 + 用量逼近上限）

`onModelCallError` 捕获到模型调用异常时，满足**任一**信号即标记强制压缩：

**信号 A：错误文案是上下文类特征**（与首版相同）：

```java
isContextExhaustedError(Throwable error):
  错误消息/原因链（5 层）匹配（大小写不敏感）：
    "context length" / "context_length" / "maximum context" / "context window"
    "too many tokens" / "token limit" / "prompt is too long" / "input too long"
```

**信号 B：用量逼近上限（通用兜底，2026-12-24 晚间补充）**：

```java
isUsageNearLimit(chatRequest, memoryId):
  校准后用量 = estimate(messages + tools) × calibrationRatio(memoryId)
  当 校准后用量 ≥ maxContextTokens × 90%  → 视为上下文过载
```

**为什么必须加信号 B**：某些上游推理引擎超限时只返回泛化错误（如 `{"error": "The chat completion request failed..."}`），被归为「上游响应格式异常」/ HTTP 502，错误链里**没有任何 context 关键词**——信号 A 恒 false。此时看用量：该请求本地 52% 但工具计入后 95.6% ≥ 90%，信号 B 命中 → 强制压缩 → 跳出死循环。

匹配则标记该 memoryId 需要**强制压缩**，下一次 `beforeModelCall` 无视阈值判定直接执行压缩（压缩后若仍失败，走原有重试与失败链路，不无限循环）。

### 5.2 为什么放在框架层

事故链路的最后一环是「失败 → 全量重发 → 必然再失败」的死循环，唯一出路是压缩上下文。这个兜底与协议无关（错误特征字符串覆盖主流厂商与常见的流内报错），放框架层所有接入方共享。

### 5.3 防循环约束

- 强制压缩每会话至多一次/轮（压缩标记消费后清除）；
- 若压缩后上下文估算值仍超预算（极端场景：最近窗口本身就超限），不再二次压缩，按原逻辑抛错——避免「压缩 → 仍超 → 再压缩」循环。

---

## 六、设计三：估算口径补全（结构性漏算修复）

### 6.1 问题：统计范围漏了三块内容

`TokenStatsUtil` 的字符折算法本身没算错，但**喂给它的统计范围少了几块真实输入**。第一次修复（补 tools）上线后实测仍偏低，进一步排查发现共**三处结构性漏算**：

| # | 漏算内容 | 为什么会漏 | 实测体量（事故会话） |
| --- | --- | --- | ---: |
| 1 | **tools 定义**（name + description + parameters JSON Schema） | `estimateTotalTokens(messages)` 只遍历 messages，不看 `parameters().tools()` | ~3.6K（本地口径）/ 11.5K（网关口径） |
| 2 | **AI 消息的 tool call 参数**（arguments JSON） | `estimateMessageTokens` 对 AI 消息只按「调用个数 × 20 token」固定加成，不计参数文本 | **5,715（34 次调用，22,860 字符）** |
| 3 | 多模态 / system 扩展的附加开销 | 图片已按 1000/张估算；其余少量 | 少量 |

事故实测三方数字（同一个请求，32K 上下文模型）：

| 来源 | 数值 | 计算方式 |
| --- | ---: | --- |
| 本地估算（修复前） | 14,301 | 字符折算，**只算 messages 正文字符** |
| 本地估算（仅补 tools，实测） | 17,904 | messages 14,322 + tools 3,575（**仍偏低 7.9K**） |
| 网关估算（`request.start`） | 25,829 | (messages + tools 字符总数) ÷ 4，**含 tool_calls 参数** |
| 上游真实回传 | 23,322（上一成功轮） | 模型分词器实测 |

**关键发现**：只补 tools 后，`estimate: 17883 (messages 14308 + tools 3575)`，仍然只有网关的 69% —— 因为 **AI 消息里的 tool call arguments 一次都没算进去**。该会话 34 次工具调用累计 22,860 字符（约 5,715 token），其中包含内联脚本、SQL、命令参数等大块文本，全部被「个数 × 20 token」的固定加成忽略了。

**为什么 tools 只算出 3,575 而网关差 11.5K**：网关是「整串 JSON 序列化字符数 ÷ 4」，本地是逐工具拼接后按字符类型折算（中文 4/字符，英文 1/字符 ÷ 4），且不含 JSON 结构包装（`{"type":"function","function":{...}}` 的嵌套括号、引号、字段名模板），因此本地值偏小；这部分结构包装开销由校准比值吸收。

### 6.2 实现

`TokenStatsUtil` 的改动（**零新增配置参数**）：

```java
// ① 估算工具 schema 开销：name + description + parameters.toMap() 序列化文本 → 字符折算
public static int estimateToolsTokens(List<ToolSpecification> tools)

// ② 带工具的总量估算（判定与采样统一走这个口径）
public static int estimateTotalTokens(List<ChatMessage> messages, List<ToolSpecification> tools)
    = estimateTotalTokens(messages) + estimateToolsTokens(tools)

// ③ 补入 AI 消息 tool call 的 arguments 文本（原先只按「个数 × 20」固定加成）
private static int toolCallArgumentsTokens(AiMessage aiMessage)
    // 复用 estimateMessageTokens → AI 分支调用，逐个 toolExecutionRequest 折算 name + arguments
```

**③ 的细节**：`estimateMessageTokens` 的 AI 分支原实现是
`tokens += aiMessage.toolExecutionRequests().size() * TOOL_CALL_EXTRA(20)`，
只表示「有工具调用」的结构开销，**参数内容完全不计**。修复后额外累加每个 tool call 的
`request.name()` 与 `request.arguments()` 的字符折算值。一次写文件的脚本类调用可达 2~3K token，
多次调用累积后是量级最大的一块漏算。

`CompactSummarizationMiddleware` 两处统一改用带 tools 的口径（从 `chatRequest.parameters().tools()` 取实时工具列表，无需应用层传参）：

- `beforeModelCall`：`rawEstimate = messages + tools`，日志输出 `estimate: X (messages M + tools T)`；
- `afterModelCall` 采样：`sampleRatio = 真实 inputTokens / estimate(messages + tools)`——**采样与判定必须同口径**，否则（真实含 tools、估算不含）比值会被虚高 ~1.8 倍。

应用层 `ContextUsageMiddleware` 同步计入 tools，界面「上下文占用」与网关口径对齐。

### 6.3 效果（三步递进，实测数据）

| 阶段 | 本地估算 | 占 27000 上限 | 是否过 80% 阈值 |
| --- | ---: | ---: | --- |
| 修复前（只算 messages） | 14,301 | 53.0% | ❌ 不压缩 → 撞限失败 |
| 第一步：补 tools schema | 17,904（m 14,322 + t 3,575） | 66.3% | ❌ 仍不压缩 |
| 第二步：补 tool call arguments（+5,715） | **23,612** | **87.5%** | ✅ **触发压缩** |
| 网关估算（参照） | 25,829 | 95.7% | — |
| 上游真实（参照） | 23,322 | 86.4% | — |

**结论**：两处漏算都补齐后，本地估算 23,612 与网关 25,829、上游真实 23,322 落在同一量级（残差约 8%，为 tool_calls JSON 结构包装开销，由校准比值吸收），**压缩在首轮即可触发**。

**为什么第一步（只补 tools）还不够**：补完 tools 后日志显示 `estimate: 17890 (messages 14315 + tools 3575)`，仍只有 66.3%，距 80% 阈值差 3,700。正是这个「补了还不到线」的实测结果，驱动了第二步的排查——最终定位到 AI 消息的 tool call arguments 从未被计入。

### 6.4 校准与 tools 的关系（重要）

口径补全后，`sampleRatio = 真实 / estimate(messages + tools + tool call arguments)` 的理论值趋近 1.0（纯文本）/ 1.05~1.15（JSON 密集），不再出现 1.64 的虚高。

**分工明确**：
- **口径补全**（本节三项）解决「结构性漏算」——统计范围少了东西，比值再准也补不回缺失的部分，必须补；
- **校准比值**保留，负责吸收「残余偏差」——BPE 分词器密度差（中文 1.5 字/token vs 假设 1 字）、JSON 结构包装（`{"type":"function",...}` 模板字符）、system 扩展、多协议口径差。

**为什么两者都要**：只有校准 → 首轮无样本（比例 1.0）、重启后丢样本时照样低估；只有口径补全 → 仍受分词器密度影响（JSON 密集低估 30%+）。两者叠加后，首轮估算即准确、后续轮次继续收敛。

**一个教训**：第一次修复（只补 tools）上线后实测只到 66%，如果只看日志不追查询，会误以为「已经生效但阈值没到」。**必须用「本地估算 ÷ 网关估算 ÷ 上游真实」三方对照验证，不能只看单侧数字**。

---

## 七、设计四：压缩分档策略（过阈值 vs 超上限）

### 7.1 为什么必须分档

原实现只有「要不要压」一个判断（用量 ≥ `compressThreshold` 就压），压完就用同一套规则。问题是**过阈值**和**超上限**是两种完全不同的处境：

| 水位 | 处境 | 该做什么 |
| --- | --- | --- |
| `阈值(80%) ≤ 用量 < 100%` | 请求**还能正常发出去**，只是快满了 | 正常压缩即可：保留最近窗口 + 历史摘要，语义完整优先 |
| `用量 ≥ 100%`（或上一轮已因此失败） | 请求**发出去必然失败**（上游直接拒绝/流内报错） | 必须压得**更狠**：同一套流程，但预算基数收紧到 60% 水位 |

若不分档、一律按 80% 阈值的预算压：当前 120% 时压完可能仍在 100% 以上（摘要本身有体积 + 保留窗口按 40% 算），下一轮立刻再次超限 → 又压一次 → **反复压缩、每轮都在压缩上烧钱**，且每轮的对话质量都被摘要反复改写。

### 7.2 分档设计（复用同一套流程，只调预算基数）

两档**共用同一套实现**，没有第二套压缩/裁剪算法：

| | 一档（过阈值） | 二档（超上限 / 失败兜底） |
| --- | --- | --- |
| 触发条件 | `compressThreshold% ≤ usage < 100%` | `usage ≥ maxContextTokens` 或 `forced` 标记 |
| 调用 | `performCompression(messages, ctx)` | `compressWithTightBudget(messages, ctx, toolsTokens)` |
| 预算基数 | `maxContextTokens` | `maxContextTokens × 60% − toolsTokens` |
| 保留窗口 | `keepRatio%`（40%） × 预算 | 同公式，但预算只有 60% → 窗口更小 |
| 摘要输入裁剪 | `truncateByCategory`（30%/50% × 预算） | 同一方法，预算收紧后上限同步变小 |
| 摘要输出上限 | 30% × 预算 | 同一公式，随预算收紧 |
| 行为 | 保留 system + 最近窗口，其余摘要 | 同上流程，但窗口与摘要都按更紧预算收缩 |

**实现要点（全是复用，没有新增算法）**：

```java
// 唯一实现，加一个 budgetTokens 重载 —— 一档/二档只是预算不同
private List<ChatMessage> performCompression(
        List<ChatMessage> messages, AgentChatContext chatContext, int budgetTokens) {
    int keepTokens = (int) ((long) budgetTokens * config.getKeepRatio() / 100L);
    KeepResult keepResult = selectRecentGroupsFromEnd(otherMessages, keepTokens);
    ...
    result.add(generateSummary(keepResult.getCompressMessages(), chatContext, budgetTokens));
    ...
}

// 二档入口：算收紧后的预算，然后调同一个 performCompression
private List<ChatMessage> compressWithTightBudget(messages, ctx, toolsTokens) {
    int target = (int) ((long) config.getMaxContextTokens() * HARD_TRIM_TARGET_PERCENT / 100L); // 60%
    int budget = Math.max(target - toolsTokens, MIN_TOOL_RESULT_TOKENS);   // 扣掉 tools schema
    return performCompression(messages, chatContext, budget);              // ← 复用
}

// 唯一裁剪实现，同样加 budgetTokens 重载
private List<ChatMessage> truncateByCategory(List<ChatMessage> messages, int budgetTokens) {
    int maxSystemTokens = (int) ((long) budgetTokens * config.getMaxSystemRatio() / 100L);
    int maxOtherTokens  = (int) ((long) budgetTokens * config.getMaxOtherRatio()  / 100L);
    ...
}
```

**为什么二档用「收紧预算」而不是「直接丢弃老消息」**：

丢弃老消息（硬裁剪）虽然立刻把总量压下去，但会**丢掉任务上下文**（做过什么、改过哪些文件、为什么这么改），模型下一轮可能重复劳动或回滚已有改动。走同一套「最近窗口保留 + 早期历史摘要」的流程，压下去的同时**保住长期语义**——区别只是窗口小一点、摘要上限小一点。

**为什么裁剪预算要扣掉 tools**：二档的预算基数是 60% × maxContextTokens，而 tools schema 也要占位置（实测 21 个工具 3.6K）；不扣掉的话，压完 messages 的预算再加上 tools 又超了。

**顺序：先裁剪、后压缩**（仅指二档）：`generateSummary` 内部本来就会调 `truncateByCategory` 裁剪摘要输入；二档额外把「正在超限的原始上下文」也先用同一套 `truncateByCategory` 裁一遍，避免被裁历史里单个超大 tool 结果让摘要输入爆炸。

**边界（防循环）**：压缩后仍未压进安全区，只记日志不再二次压缩——否则会陷入「压缩 → 没压下去 → 再压缩」的循环；最终由后续 `onModelCallError` 兜底与上游返回结果决定行为。

### 7.3 日志可观测性

```text
compact triggered, step=1, tier=2 (over limit, tight budget compress), effectiveTokens=32000/27000, ...
compact tier 2, tighten budget to 12500 (target 60% of 27000 minus tools 3700)
```

`tier` 字段一眼区分哪一档在生效；二档额外打印收紧后的预算明细（目标水位、tools 扣除）。

---

## 八、实现结构

### 8.1 CompactConfig：零改动

五个参数维持原样（`maxContextTokens`/`compressThreshold`/`keepRatio`/`maxSystemRatio`/`maxOtherRatio`），调用方无感知升级。

### 8.2 CompactSummarizationMiddleware 新增状态与方法

```java
// —— 校准状态（按 memoryId 分片，volatile 只读快照整体替换）——
private final Map<Object, Calibration> calibrations;

private static final class Calibration {
    final double ratio;      // 当前校准比值，clamp 在 [0.5, 3.0]
}

// —— 新增/覆盖回调 ——
@Override afterModelCall(...)    // 采样：真实 inputTokens / estimate(messages + tools)，滑动平均收敛
@Override onModelCallError(...)  // 兜底：上下文类错误关键词 OR 用量 ≥90% → 标记强制压缩

// —— 判定入口（唯一改动点）——
beforeModelCall():
  rawEstimate = estimate(messages + tool call args) + estimateToolsTokens(tools)   // 完整口径
  ratio = calibrationRatio(memoryId)                    // 无样本 = 1.0
  effectiveTokens = rawEstimate × ratio
  needCompress = (effectiveTokens / maxContextTokens ≥ threshold%) || forceCompactMark
  overLimit = forced || effectiveTokens ≥ maxContextTokens      // 分档判定
  // 分档执行：两档共用同一套 performCompression，只是预算基数不同
  compressed = overLimit
      ? compressWithTightBudget(messages, ctx, toolsTokens)   // 预算 = 60% × max − tools
      : performCompression(messages, ctx)                     // 预算 = maxContextTokens
  压缩成功后 → calibrations.remove(memoryId)            // 上下文构成已变，重新学习
```

`TokenStatsUtil` 新增方法：

```java
estimateToolsTokens(List<ToolSpecification> tools)                          // name+description+schema 字符折算
estimateTotalTokens(List<ChatMessage> messages, List<ToolSpecification> tools)  // messages + tools
toolCallArgumentsTokens(AiMessage aiMessage)                                // AI 消息内 tool call 的 arguments 文本
```

`CompactSummarizationMiddleware` 新增/重载的私有方法（分档）：

```java
performCompression(messages, ctx)                       // 一档：预算 = maxContextTokens
performCompression(messages, ctx, budgetTokens)         // 唯一实现（上面一行委托给它）
compressWithTightBudget(messages, ctx, toolsTokens)     // 二档入口：算收紧预算 → 调同一个 performCompression
generateSummary(messages, ctx, budgetTokens)            // 摘要生成：按同一预算裁剪输入/限制输出
truncateByCategory(messages, budgetTokens)              // 唯一裁剪实现：system / 其他两级预算
```

恒定阈值：`FORCE_COMPACT_USAGE_PERCENT = 90`（失败兜底的用量信号阈值）、`HARD_TRIM_TARGET_PERCENT = 60`（二档收紧后的目标水位）。

### 8.3 日志增强

```text
compact token stats, step=N
  , estimate=X (messages M + tools T), ratio=R, effective=E/max, usage=P% [, forced]

compact triggered, step=N [, (forced: context exhausted error)], tier=1|2, ...
  , effectiveTokens=E/max, rawEstimate=X, ratio=R, usage=P%

compact tier 2, tighten budget to B (target 60% of max minus tools T)
```

校准生效后每轮都能看到「估算值 → 校准值 → 使用率」链路数字，失真问题从「暗病」变成可观测指标。

## 九、与原设计文档的差异对照

| 原设计（第一篇） | 本文修订 |
| --- | --- |
| 「真实 inputTokens 可用于监控和校准，但不能直接用于本次调用前判断」 | 修订：**上一轮**的真实值用于校准**下一轮**的估算，不违背「本次调用前不能用本次值」的原则，且正是校准的最优数据源 |
| 启发式估算「应偏保守，宁可高估」 | 修订：事故证明它对 JSON/HTML 内容**系统性低估 70%**，「偏保守」假设不成立；引入反馈校准让估算自适应内容构成 |
| `needCompress(messages, maxContextTokens, threshold)` 原口径 | 签名与语义完全不变；中间件内部改传「估算 × 校准比值」作为 token 数（新增包内数值重载） |
| 无失败兜底 | 新增：上下文类错误 → 强制压缩（每会话一次/轮），打破「失败 → 全量重发 → 再失败」死循环 |
| CompactConfig 5 参数 | **维持 5 参数不变**（曾设计 +2 预算参数，最终删除，理由见第四章） |
| 估算口径只算 messages | **修订（第二次事故）**：`TokenStatsUtil` 新增 `estimateToolsTokens`，判定/采样/界面统一为 messages + tools；漏算 tools 会让本地 52% 与真实 95% 脱节 |
| 兜底只认错误关键词 | **修订（第二次事故）**：新增通用信号「校准后用量 ≥ 90% 上限」→ 强制压缩，不依赖错误文案 |
| 压缩只有「压/不压」两态 | **新增**：按水位分两档——过阈值（< 100%）正常预算压缩；超上限（≥ 100%）走同一套压缩但预算收紧到 60% 水位；两者复用同一 `performCompression`/`truncateByCategory`，仅 `budgetTokens` 不同 |

---

## 十、验证与效果

### 10.1 事故场景回放（32K 模型，首起事故会话数据）

| 版本 | 行为 |
| --- | --- |
| 原实现 | 估算 54% → 不压缩 → 上游 92% 撞限 → INVALID_RESPONSE → 熔断 → 503 循环 7 分钟 |
| 优化后 | step 2~3 时 ratio 收敛到 ~1.7，effective ≈ 12K~20K；step 7（估算 10.8K×1.7≈18.4K，接近触发线 22.3K）后提前触发压缩 → 会话继续，不撞限 |
| 极端兜底 | 即使校准失准撞限一次，onModelCallError 捕获上下文类错误 → 强制压缩 → 重试成功 |

### 10.2 第二次事故场景回放（32K 模型，含 21 个工具）

| 版本 | 行为 |
| --- | --- |
| 仅校准+关键词兜底（首版） | 重启后 ratio=1.00，本地 14.3K（53%）→ 不压缩 → 真实 25.8K 撞限；错误文案无关键词 → 兜底不触发 → 循环失败 7 次 |
| 第一次补齐（只加 tools schema） | 实测 `estimate: 17890 (messages 14315 + tools 3575)` = 66.3%，**仍不够**——暴露 AI 消息 tool call arguments 从未计入 |
| 第二次补齐（+ tool call arguments） | 本地估算 = 14,322 + 3,575 + 5,715 = **23,612（87.5%）≥ 80% → 首轮触发压缩**；即使漏判，失败时用量信号 ≥90% → 强制压缩 |
| 校准比值变化 | 采样口径改 messages+tools+args 后 ratio 从 1.64（虚高）回落到 ~1.0~1.15（接近真实） |

### 10.3 单测覆盖

- 校准比值收敛与 clamp 边界；
- 脏样本丢弃（比值超界、估算过小、真实值缺失）；
- 上下文类错误特征匹配与强制压缩标记；
- **工具 schema 计入估算**（`estimateToolsTokens` > 0、`messages + tools` 叠加、空工具不变）；
- **tool call arguments 计入估算**（AI 消息带大参数工具调用时，估算值随 arguments 文本显著上升）；
- **工具推过阈值**（messages 52% + tools → 超 80% 阈值）；
- **用量逼近上限兜底**（无关键词 + 用量 ≥90% → 标记强制压缩；用量低 + 无关键词 → 不标记）；
- **分档压缩**（二档收紧预算后总量显著下降且 ≤ 60% 水位；一档预算更松、保留窗口不少于二档）；
- 压缩后样本重置；
- 兼容性：不传任何新参数（本来也没有），无样本时 ratio=1，行为与原实现完全一致。

### 10.4 上线观察指标

`compact token stats` 日志中的 `ratio` 与 `usage`：健康状态应为 ratio 稳定收敛（1.0~1.15）、usage 在 80% 触发线附近出现 compact triggered；`force compact` 日志应极少出现（出现即说明校准漏了某类内容构成，需人工分析）。
`compact triggered` 的 `tier` 字段：`tier=1`（过阈值正常压缩）应为常态；`tier=2`（超上限收紧预算）出现说明上一轮已撞限，需排查为何没在 80% 触发（多为估算偏差或校准样本丢失）。

---

## 十一、边界与后续演进

1. **Anthropic 口径**：`TokenUsage` 的 Anthropic 实现中 `inputTokens` 不含 cache creation 部分，校准采样时对 inputTokens ≤ 0 或异常小的值直接丢弃，已覆盖多数口径坑；如后续需要更精确，可在 model 层提供 `isUsageComplete()` 标记；
2. **多模型切换**：memoryId 分片天然隔离会话，但同一会话中途换模型（分词器变化）时 ratio 会经历几轮重新收敛——滑动平均（α=0.3）下约 3~5 轮收敛完毕，可接受；
3. **tools 估算精确化（已落地一部分）**：框架层已提供 `estimateToolsTokens`（name + description + parameters.toMap() 字符折算），无需应用层传参；后续如需更精确可按真实分词器统计，暂不需要；
4. **校准样本持久化**：当前 ratio 仅内存（会话级），重启后重新学习 3~5 轮；如需跨重启保留，可挂 `ChatMemory` 元数据扩展点，暂不实现。

---

## 十二、时间线

| 时间 | 事件 |
| --- | --- |
| 2026-12-24 16:36 | 事故开始：首起事故会话上下文撞上游 n_ctx，INVALID_RESPONSE + 渠道熔断 |
| 2026-12-24 16:38~16:43 | 客户端重试 4 次全部失败，503 循环 |
| 2026-12-24 16:41~17:10 | 排查：网关日志定位流内 error → 服务器直连上游复现阈值 → usage 数据对比发现估算 54% vs 真实 92% |
| 2026-12-24 17:10 | 定位根因为框架层估算失真 + 预算口径不全，确定三项优化方案 |
| 2026-12-24 17:20 | 初版方案（含预算参数）输出并实施 |
| 2026-12-24 17:35 | 复盘参数复杂度：删除 maxOutputTokens/toolsSchemaTokens，收敛为「零新增参数」的校准 + 兜底方案，重跑测试全绿 |
| 2026-12-24 22:02~22:18 | 第二次事故：重启后校准样本丢失 + 错误文案无关键词 → 循环失败 7 次（同一请求） |
| 2026-12-24 22:30~22:40 | 排查：三套口径对比（本地 14.3K / 网关 25.8K / 真实 23.3K），定位漏算 tools schema（~11.5K） |
| 2026-12-24 22:45 | 优化第一轮：`estimateToolsTokens` 计入估算（判定/采样/界面同口径）+ 用量 ≥90% 通用兜底，单测 234 全绿 |
| 2026-12-24 22:51 | 实测复验：`estimate: 17890 (messages 14315 + tools 3575)` = 66.3%，未过 80% 阈值 → 继续排查 |
| 2026-12-24 23:00 | 定位第二处漏算：AI 消息 tool call arguments 从未计入（34 次调用 22,860 字符 ≈ 5,715 token）；补 `toolCallArgumentsTokens` 后本地 23,612（87.5%）✅ 过阈值 |
| 2026-12-24 23:20 | 评审补充：压缩按水位分档——过阈值走正常预算、超上限走收紧预算（60% 水位，同一套 `performCompression` 复用）；单测 237 全绿 |
