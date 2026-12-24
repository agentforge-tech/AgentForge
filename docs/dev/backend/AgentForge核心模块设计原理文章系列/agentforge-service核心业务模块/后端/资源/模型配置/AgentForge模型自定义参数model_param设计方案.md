# AgentForge 模型自定义参数（model_param）设计方案

> 文档定位：定义 `agentforge-service` 模型配置模块「自定义模型参数」的设计基线、字段契约、存储结构与扩展路径。
>
> 落地模块：`agentforge-service/agentforge-service-backend/agentforge-service-web`（模型模块）、`agentforge-service-ui`（模型管理页面）
>
> 参考实现：`AgentForge-Desktop` 仓库提交 `04cb8c63`（[issue_6][agentforge-desktop-server][自定义模型参数与上下文压缩]）中的 `ModelParam` 类与 `model_param` 列设计。
>
> 首版边界：仅对话模型（`model_type = 0 / chat`）落三个字段（最大输入 token、最大输出 token、是否支持图片识别）；embedding 等其他类别本期只预留扩展点，不实现消费效果。

---

## 1. 背景与目标

### 1.1 背景

`ai_model_config` 表当前只承载连接信息（协议、模型名、地址、密钥），缺少两类可声明的能力参数：

1. **容量参数**：输入/输出最大 token。运行期上下文裁剪、输出截断等能力无法按模型差异化配置，只能依赖框架 `LlmModelConfigRegistry` 的内置规格；
2. **模态参数**：是否支持图片识别。前端附件上传、图片消息渲染无法提前判断目标模型是否可接收图片，只能发送失败后再反馈。

同时，如果这些能力逐个以独立列的形式加在 `ai_model_config` 上，后续每新增一个可调参数（温度、是否支持工具、视频输入等）都要改表、改 Pojo、改 Mapper、改前端表单，链路长且互相耦合。

### 1.2 目标

- 新增一个 `model_param` 字段，类型为字符串，内容为 JSON 对象，**JSON 与类结构互转**（后端 `ModelParam` 类，参考 `04cb8c63` 的实现模式）；
- 首版收敛**三个单独字段**：
  1. `maxInputKTokens`：最大输入上下文（单位 K token）；
  2. `maxOutputKTokens`：最大输出 token（单位 K token）；
  3. `supportsImage`：是否支持图片识别（Boolean 三态）；
- 为空字段/为空对象统一表示「未配置」，运行期**回退框架注册表推断**，不阻断模型可用性；
- 效果设计上支持**按模型类别（`model_type`）扩展**：不同类别可以解析并消费不同的参数子集，后续新增可调参数只改 `ModelParam` 类，不改表结构。

### 1.3 非目标

- 不在本期实现上下文压缩、用量可视化等消费效果（桌面端已有实现，服务端按需跟进）；
- 不改变 `provider`/`model_type` 等既有列的语义；
- 不为 `supportsImage` 建独立列（与桌面平台 `af_model.supports_image` 的独立列做法不同，服务端走 JSON 内字段，避免多列漂移；两者通过投影链路对齐，见 §7.4）。

---

## 2. 总体设计

### 2.1 设计思路

采用「**一列收敛、JSON 承载、类结构收口、按类别消费**」的分层链路：

```text
前端 ModelsPage（结构化表单）
  └─ 提交前：参数对象 ──JSON.stringify──▶ model_param 字符串（全空时置 null）
        │
        ▼
ModelConfigController /api/model-config/upsert
        │
        ▼
ModelConfigServiceImpl.upsert()
  ├─ ModelConfigTransfer.toPojo(req)        # modelParam 原样透传
  ├─ normalizeModelParam(json)              # 合法性校验：必须是 JSON 对象；空对象落 null
  └─ ModelConfigMapper.insert / update      # model_param 列落库
        │
        ▼
ai_model_config.model_param  VARCHAR(500)
        │
        ▼
读取链路（page / getById）
  └─ ModelConfigVo / ModelConfigDetailVo 携带 modelParam 原始 JSON 字符串
        │
        ▼
消费侧（运行期，按 model_type 分派）
  └─ ModelParam.parse(json) → ModelParam 类实例
       ├─ chat：maxInputKTokens / maxOutputKTokens / supportsImage
       └─ 后续类别：各自消费自己的字段子集，未知字段一律忽略
```

### 2.2 与参考提交（04cb8c63）的对齐关系

| 维度 | AgentForge-Desktop（04cb8c63） | 本方案（agentforge-service） |
| --- | --- | --- |
| 存储列 | `af_model.model_param VARCHAR(500)` | `ai_model_config.model_param VARCHAR(500)` |
| Java 结构 | `ModelParam`（桌面 server 模块） | `ModelParam`（service 模块，同构设计，字段对齐） |
| 字段集合 | `maxInputKTokens` / `maxOutputKTokens` | 前两者 + `supportsImage`（本次新增三字段中的模态字段） |
| 图片能力 | 桌面本地 `supportsImage` 独立字段 | 收敛进 `model_param.supportsImage`（JSON 三态） |
| 校验 | `normalizeModelParam`：JSON 对象校验 + 空对象落 null | 同规则，另加字段级归一（见 §4.3） |
| 回退 | `LlmModelConfigRegistry` 注册表推断 | 同（框架 `LlmModelConfig` 已有 `maxInputKTokens`/`maxOutputKTokens`/`supportsImage`） |
| 前端 | `ResourceTable.vue` 的 `modelParams` 结构化编辑 | `ModelsPage.vue` 表单结构化编辑（本仓库自有页面风格） |

两端 JSON 字段名保持一致，保证后续桌面端直连 / 平台投影同步时无需字段翻译。

---

## 3. 数据结构设计

### 3.1 model_param JSON 契约

完整可用配置示例：

```json
{
  "maxInputKTokens": 200,
  "maxOutputKTokens": 8,
  "supportsImage": true
}
```

字段约定：

| 字段 | 类型 | 单位/取值 | 为空语义 |
| --- | --- | --- | --- |
| `maxInputKTokens` | Integer | K（千 token），正整数 | 按框架 `LlmModelConfigRegistry` 注册表推断 |
| `maxOutputKTokens` | Integer | K（千 token），正整数 | 同上 |
| `supportsImage` | Boolean | `true` / `false` | 未声明 → 回退注册表；注册表也未命中 → 按 provider 默认（Anthropic 协议视为视觉模型，其余文本） |

设计规则（沿用 04cb8c63 的契约）：

- 字段名 camelCase，语义稳定，不随 UI 文案变化；
- 所有字段均可空，**空 = 未配置 = 回退**，绝不用 `0`/`false` 表达「自动」；
- 未知字段一律忽略（`@JsonIgnoreProperties(ignoreUnknown = true)`），向前兼容旧客户端/新字段；
- 全部字段为空（含空对象 `{}`）时持久化为 `NULL`，不落空 JSON；
- 消费侧把 K 换算为实际 token（`× 1000`）并按 int 上限截断。

### 3.2 ModelParam 类（JSON 转类结构）

落地位置：`agentforge-service-web` 的 `cloud.changlu.agentforge.service.modules.model.domain.ModelParam`（与 `ModelConfigPojo` 同包）。

```java
package cloud.changlu.agentforge.service.modules.model.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 模型自定义参数（model_param JSON 的类结构）。
 *
 * <p>把「可调的模型参数」收拢到一个对象，避免在模型实体上不断追加散落列：
 *
 * <ul>
 *   <li>所有字段均可空，为空表示「未配置」，运行期回退框架 {@code LlmModelConfigRegistry} 推断；
 *   <li>容量字段以 K（千 token）为单位，运行期再换算为实际 token；
 *   <li>未知字段忽略（{@code ignoreUnknown}），旧版本读取新数据不报错。
 * </ul>
 *
 * <p>后续新增可调参数（温度、topP、是否支持工具、视频输入等）直接在本类追加字段即可，
 * 表结构、Mapper、接口结构均无需变更；不同 modelType 的消费差异见 §6。
 *
 * @author changlu
 * @since 2026-12-23
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ModelParam {

    /** 最大输入上下文，单位 K；为空表示按注册表推断。 */
    private Integer maxInputKTokens;

    /** 最大输出 token，单位 K；为空表示按注册表推断。 */
    private Integer maxOutputKTokens;

    /** 是否支持图片识别；null=未声明（回退注册表/provider 默认），true/false=显式声明。 */
    private Boolean supportsImage;

    // getter / setter 略（与现有 Pojo 手写风格一致）

    /** 无任何有效配置时视为空对象，持久化与传输时省略。不参与 JSON 序列化。 */
    @JsonIgnore
    public boolean isEmpty() {
        return maxInputKTokens == null
                && maxOutputKTokens == null
                && supportsImage == null;
    }

    /** 归一：非正数容量规整为 null；Boolean 不做归一（三态合法）。 */
    public void normalize() {
        if (maxInputKTokens != null && maxInputKTokens <= 0) {
            maxInputKTokens = null;
        }
        if (maxOutputKTokens != null && maxOutputKTokens <= 0) {
            maxOutputKTokens = null;
        }
    }
}
```

要点说明：

- `isEmpty()` 标注 `@JsonIgnore`，防止 Jackson 按 getter 命名规则把 `empty` 当属性序列化（04cb8c63 的 `ModelParamTest` 已验证过该坑，此处沿用）；
- `supportsImage` 是三态 Boolean：`null`（未声明）与 `false`（显式仅文本）语义不同，**不得**用 `boolean` 原始类型；
- `normalize()` 只处理容量字段；`supportsImage` 三态都合法，不需要归一。

### 3.3 序列化 / 反序列化边界

| 链路 | 载体 | 说明 |
| --- | --- | --- |
| 请求 / 响应 / 列表 VO | `String modelParam`（原始 JSON 字符串） | 与桌面平台投影一致：**原样透传**，由消费端解析，接口层不做结构强绑定 |
| 运行期消费 | `ModelParam` 类实例 | `ModelParamSupport.parse(json)` 统一解析，失败降级 null |
| 本地落库 | `VARCHAR(500)` 字符串 | 空对象落 `NULL` |

> 说明：接口层保留字符串透传（与 04cb8c63 的 `ModelProjectionVo.modelParam` 一致），好处是接口契约稳定——`ModelParam` 新增字段时旧客户端仍能拿到原始 JSON 自行解析；坏处是前端要自己 `JSON.parse`。前端在表单层做结构化收口（§5）。

---

## 4. 数据库与后端设计

### 4.1 DDL（增量脚本）

MySQL 增量：`agentforge-service/sql/increment/1.0.x/20261223000000_v1.0.x.sql`

```sql
-- 2026.12.23：ai_model_config 新增 model_param 列，承载模型自定义参数 JSON
-- （{"maxInputKTokens":200,"maxOutputKTokens":8,"supportsImage":true}）。
-- 为空表示按框架模型注册表推断；未知字段由消费端忽略，支持后续按 modelType 扩展。
USE `agentforge`;

ALTER TABLE `ai_model_config`
    ADD COLUMN `model_param` VARCHAR(500) DEFAULT NULL
    COMMENT '模型参数JSON：{"maxInputKTokens":200,"maxOutputKTokens":8,"supportsImage":true}，为空按注册表推断'
    AFTER `api_key`;
```

SQLite 增量：`agentforge-service/sql/sqllite/1.0.x/20261223000000_v1.0.x.sql`

```sql
-- 2026.12.23：ai_model_config 新增 model_param 列（SQLite 版，TEXT 承载 JSON 字符串）
ALTER TABLE ai_model_config
    ADD COLUMN model_param TEXT DEFAULT NULL;
```

> MySQL 侧使用 `VARCHAR(500)` 而非 `JSON` 类型：与参考提交一致（`af_model.model_param VARCHAR(500)`），且避免 MySQL 5.7 以下无 JSON 类型、SQLite 侧无对应类型的双库差异；合法性由服务层校验兜底。

### 4.2 领域对象改造点

| 文件 | 改造 |
| --- | --- |
| `domain/ModelConfigPojo.java` | 新增 `private String modelParam;` + getter/setter |
| `domain/req/ModelConfigUpsertReq.java` | 新增 `private String modelParam;`（注释说明 JSON 契约与为空语义） |
| `domain/vo/ModelConfigVo.java` | 新增 `private String modelParam;`（原样透传） |
| `domain/vo/ModelConfigDetailVo.java` | 继承 `ModelConfigVo`，自动获得，无需改动 |
| `domain/transfer/ModelConfigTransfer.java` | `toPojo` / `toVo` / `toDetailVo` 三处补 `modelParam` 拷贝 |
| `domain/ModelParam.java` | 新增类（§3.2） |
| `domain/ModelParamSupport.java` | 新增解析工具（§4.3） |

### 4.3 服务层校验与归一

`ModelConfigServiceImpl.upsert()` 中，在 `ModelConfigTransfer.toPojo(req)` 之后、落库之前插入归一：

```java
/** 共享 Jackson 实例：无业务状态。 */
private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

/**
 * 归一 model_param：
 * 1) 空串/空白 → null；
 * 2) 必须是合法 JSON 对象（数组/标量报 400）；
 * 3) 解析成 ModelParam 做字段级归一（非正数容量视为未配置）；
 * 4) 归一后为空对象 → null（不落空 JSON）。
 */
private static String normalizeModelParam(String raw) {
    if (raw == null || raw.trim().isEmpty()) {
        return null;
    }
    String trimmed = raw.trim();
    try {
        JsonNode node = JSON_MAPPER.readTree(trimmed);
        if (node == null || !node.isObject()) {
            throw new IllegalArgumentException("模型参数必须是 JSON 对象");
        }
        ModelParam param = JSON_MAPPER.readValue(trimmed, ModelParam.class);
        if (param == null) {
            return null;
        }
        param.normalize();
        return param.isEmpty() ? null : JSON_MAPPER.writeValueAsString(param);
    } catch (IllegalArgumentException e) {
        throw e;
    } catch (Exception e) {
        throw new IllegalArgumentException("模型参数不是合法的 JSON 对象");
    }
}
```

与 04cb8c63 平台侧 `normalizeModelParam` 的差异：参考实现只做「对象校验 + 原样透传」，本方案在服务端先转类归一再序列化回字符串——好处是落库数据一定是**归一后的规范形态**（脏值在入口被洗掉），且直接验证了「JSON → 类」链路本身可用。

`ModelParamSupport`（消费侧统一入口）：

```java
/** 解析 model_param JSON；为空/非法返回 null（运行期回退注册表，不阻断模型调用）。 */
public static ModelParam parse(String raw) {
    if (raw == null || raw.trim().isEmpty()) {
        return null;
    }
    try {
        ModelParam param = JSON_MAPPER.readValue(raw, ModelParam.class);
        if (param == null) {
            return null;
        }
        param.normalize();
        return param.isEmpty() ? null : param;
    } catch (Exception e) {
        return null;  // 历史脏数据降级为未配置，不影响模型可用性
    }
}
```

### 4.4 Mapper 改造

`resources/mapper/model/ModelConfigMapper.xml` 与 `resources/sqlliteMapper/model/ModelConfigMapper.xml`（两份同步改）：

- `ModelConfigResult` resultMap 增加 `<result property="modelParam" column="model_param"/>`；
- `selectModelConfigVo` 片段增加 `model_param` 列；
- `insert` / `update` 语句增加 `model_param`（update 侧直接覆盖写，与 04cb8c63 的 `ModelDao.xml` 做法一致：`model_param` 允许被清空，故不套 `<if>`）。

---

## 5. 前端设计

落地位置：`agentforge-service-ui/src/pages/models/ModelsPage.vue`（表单对话框）。

### 5.1 表单结构

在「API Key」之后追加两组表单项：

```text
最大上下文（K tokens）    [      ]  留空按框架注册表默认值，例如 128
最大输出（K tokens）      [      ]  留空按框架注册表默认值，例如 64
图片输入能力              (自动 | 支持图片 | 仅文本)   自动模式按模型注册表判断
```

- 容量两项：数字输入，`min=1`，placeholder 说明回退语义；
- 图片能力：三态单选（`supportsImageMode`: `auto`/`yes`/`no`），映射：
  - `auto` → 提交时 `supportsImage` 字段**不写**（JSON 里缺省，保持三态语义）；
  - `yes` → `true`；
  - `no` → `false`。

### 5.2 表单数据与序列化

```text
form.modelParam = { maxInputKTokens: null, maxOutputKTokens: null }   // 表单内是对象
form.supportsImageMode = 'auto'

提交（submitForm）：
  1. 容量归一：空/非数字/非正数 → null；
  2. supportsImage 按 mode 写入（auto 时不写该键）；
  3. 三字段全空 → payload.modelParam = null；
  4. 否则 payload.modelParam = JSON.stringify(clean)；

回填（openEdit / openCopy）：
  JSON.parse(detail.modelParam)，解析失败按全空处理（脏数据不阻塞编辑）；
  supportsImage 缺省 → 'auto'，true → 'yes'，false → 'no'。
```

### 5.3 列表卡片展示

模型卡片标签区增加两枚能力标签：

- `{{ formatKTokens(modelParam.maxInputKTokens) }}`：未配置显示「128K·自动」（回退值），已配置显示 `200K`；
- 图片能力：`图片`（`true`）/ `纯文本`（`false`）/ `自动`（null）。

标签数据来自列表 VO 携带的 `modelParam` 字符串，前端做一次 `JSON.parse` + 容错（建议收敛到 `src/utils/modelParam.js` 工具，与桌面端 `agentforge-desktop-ui/src/utils/modelParam.js` 同构：`kTokensValue` / `normalizeModelParam` / `formatKTokens`）。

---

## 6. 效果设计：按模型类别扩展

这是本方案的核心扩展点：`model_param` 是**跨类别共享的参数载体**，具体消费哪些字段、产生什么效果由 `model_type` 决定。

### 6.1 分派结构

```text
ModelParam（统一类结构，字段全集）
   │
   ├─ model_type = 0（chat，本期实现）
   │    ├─ maxInputKTokens  → 上下文预算、消息裁剪、输入超限预检
   │    ├─ maxOutputKTokens → 单次响应输出上限（max_tokens 注入）
   │    └─ supportsImage    → 附件上传开关、图片消息投递前校验
   │
   ├─ model_type = 1（embedding，后续）
   │    ├─ maxInputKTokens  → 文本切片长度上限
   │    └─ dims（新字段）    → 向量维度校验/建索引
   │
   └─ model_type = 2+（后续：rerank / image-gen / ...）
        └─ 各自定义字段子集
```

### 6.2 落地方式（首版）

首版不做接口抽象，直接以 `LlmModelTypeEnum` 分支落在消费点（`ModelConfigTransfer.toBasicConfig` / 运行时装配处）：

```java
// ModelConfigTransfer 增加 capacity 注入（仅 chat 类别生效）：
public static LlmBasicConfig toBasicConfig(ModelConfigPojo pojo) {
    LlmBasicConfig.Builder builder = LlmBasicConfig.builder()
            .provider(pojo.getProvider())
            .url(pojo.getUrl())
            .modelName(pojo.getModelname())
            .apiKey(pojo.getApiKey());
    if (LlmModelTypeEnum.CHAT.getCode().equals(pojo.getModelType())) {
        ModelParam param = ModelParamSupport.parse(pojo.getModelParam());
        if (param != null) {
            // 容量显式配置优先；supportsImage 由前端/网关消费，不进 LlmBasicConfig
            builder.maxInputKTokens(param.getMaxInputKTokens());
            builder.maxOutputKTokens(param.getMaxOutputKTokens());
        }
    }
    return builder.build();
}
```

> 若 `LlmBasicConfig` 暂无容量入参，则首版容量仅作为「能力元数据」随 VO 下发（前端展示与预检用），待框架侧 `LlmBasicConfig` 扩展后再接线——本方案把这一点列为**待确认项**（§9）。

### 6.3 后续升级路径（类别增多后）

当出现第 3 个类别或第 2 个消费场景时，把分支升级为策略接口，避免 if-else 膨胀：

```java
public interface ModelParamConsumer {
    /** 本消费者关心的模型类别。 */
    LlmModelTypeEnum modelType();

    /** 把 ModelParam 应用到运行时配置 / 请求参数上。 */
    void apply(ModelParam param, ModelRuntimeContext context);
}
```

Spring 收集 `List<ModelParamConsumer>` 按 `modelType()` 注册分派，新增类别 = 新增一个 Consumer 实现类，`ModelParam` 类与表结构不动。

### 6.4 模态能力范围扩展

`supportsImage` 之后，模态字段按同一模式平铺追加（不建嵌套 `modality` 对象，保持与首版三字段同构、序列化简单）：

| 字段（后续） | 语义 | 消费效果 |
| --- | --- | --- |
| `supportsTool` | 是否支持 Function Call | 工具装配开关、`toolChoice` 策略 |
| `supportsVideo` | 视频输入 | 视频附件上传开关 |
| `supportsAudio` | 音频输入 | 语音消息投递开关 |

命名统一 `supportsXxx` + Boolean 三态，回退规则与 `supportsImage` 一致（注册表 → provider 默认）。

---

## 7. 兼容性与回退策略

### 7.1 数据兼容

| 场景 | 行为 |
| --- | --- |
| 存量行无 `model_param` | 列为 `NULL`，全部按未配置处理，行为与升级前完全一致 |
| JSON 含未知字段 | 消费端 `ignoreUnknown` 忽略，不报错 |
| JSON 非法（手改库） | `ModelParamSupport.parse` 降级 null，回退注册表，不阻断调用 |
| 容量填 0 / 负数 | 入口归一为 null（未配置） |
| 空对象 `{}` | 入口归一为 `NULL` 列值 |

### 7.2 回退优先级（与桌面端 `DesktopModelCapabilities` 语义对齐）

```text
有效值 = modelParam 显式配置 ▶ LlmModelConfigRegistry（url+modelName 精确匹配 ▶ modelName 匹配）
        ▶ 兜底默认（输入 128K / 输出 64K；图片：Anthropic=true，其余=false）
```

框架 `LlmModelConfig` 已具备 `maxInputKTokens` / `maxOutputKTokens` / `supportsText` / `supportsImage` 全部所需字段，回退依据现成。

### 7.3 接口兼容

- `upsert` 请求不传 `modelParam` → 等价于「全部未配置」，旧行为不变；
- `page` / `getById` 响应新增字段对旧前端无感（多字段忽略）。

### 7.4 与桌面平台（AgentForge-Desktop）的链路对齐

桌面平台 `af_model.supports_image` 是独立列、`model_param` 是 JSON 列。后续若服务端作为模型源投影给桌面端，投影层做一次**列 → JSON 字段**的合并（`supports_image` 写进 `model_param.supportsImage` 后透传），桌面端 `AccountServiceImpl.parsePlatformModelParam` 无需改动——这正是 JSON 承载的收益：投影端控制合并，消费端结构不变。

---

## 8. 测试方案

### 8.1 单元测试（新增 `ModelParamTest`，对齐 04cb8c63 的测试面）

| 用例 | 断言 |
| --- | --- |
| JSON round-trip | 三字段序列化再反序列化，值保持 |
| `isEmpty()` 不被序列化 | JSON 中不含 `empty` 键 |
| `normalize` 容量归一 | 0 / 负数 → null；`supportsImage` 三态不受影响 |
| 未知字段忽略 | `{"maxInputKTokens":64,"future":1}` 解析成功 |
| 三态保持 | `"supportsImage":null`（或缺省）→ 字段为 null；`false` → 保持 false |

### 8.2 服务层测试

- `upsert` 传非对象 JSON（`[1]`、`"str"`）→ 400/IllegalArgumentException；
- `upsert` 传 `{"maxInputKTokens":0}` → 落库 `NULL`；
- `upsert` 传空对象 → 落库 `NULL`；
- `getById` 返回的 `modelParam` 与落库一致；
- 存量行（无 model_param）查询正常。

### 8.3 前端验证

- 新建模型：全留空 → 保存后详情 `modelParam` 为 null，卡片显示「自动」；
- 填容量 + 选「支持图片」→ 保存后重新打开编辑，三个值正确回填；
- 复制模型 → modelParam 随详情完整携带。

---

## 9. 待确认项

1. **`LlmBasicConfig` 容量入参**：框架侧 `LlmBasicConfig` 当前只含 provider/url/modelName/apiKey，容量注入需框架配合加 builder 字段；在此之前服务端先把 `modelParam` 作为元数据下发（§6.2 的降级路径）。
2. **`supportsImage` 消费时机**：首版仅前端展示与附件预检消费；网关/会话层投递图片前的强校验放二期。
3. **`model_param` 与 `ai_agent_config.agent_config` JSON 的边界**：模型级参数只放模型自身固有能力（容量/模态），会话级可调项（温度等）归 agent 配置——若后续要把温度下沉为模型默认值，在 `ModelParam` 加字段即可，边界不变。

---

## 10. 落地文件清单（实施索引）

| # | 仓库 | 文件 | 动作 |
| --- | --- | --- | --- |
| 1 | AgentForge | `agentforge-service/sql/increment/1.0.x/20261223000000_v1.0.x.sql` | 新增（MySQL DDL） |
| 2 | AgentForge | `agentforge-service/sql/sqllite/1.0.x/20261223000000_v1.0.x.sql` | 新增（SQLite DDL） |
| 3 | AgentForge | `.../modules/model/domain/ModelParam.java` | 新增（JSON 类结构） |
| 4 | AgentForge | `.../modules/model/domain/ModelParamSupport.java` | 新增（解析工具） |
| 5 | AgentForge | `.../modules/model/domain/ModelConfigPojo.java` | 加 `modelParam` |
| 6 | AgentForge | `.../modules/model/domain/req/ModelConfigUpsertReq.java` | 加 `modelParam` |
| 7 | AgentForge | `.../modules/model/domain/vo/ModelConfigVo.java` | 加 `modelParam` |
| 8 | AgentForge | `.../modules/model/domain/transfer/ModelConfigTransfer.java` | 三处拷贝 + chat 容量注入 |
| 9 | AgentForge | `.../modules/model/service/impl/ModelConfigServiceImpl.java` | `normalizeModelParam` 归一 |
| 10 | AgentForge | `resources/mapper/model/ModelConfigMapper.xml` | resultMap/SQL 补列 |
| 11 | AgentForge | `resources/sqlliteMapper/model/ModelConfigMapper.xml` | 同上（SQLite） |
| 12 | AgentForge | `agentforge-service-ui/src/utils/modelParam.js` | 新增（前端归一/格式化工具） |
| 13 | AgentForge | `agentforge-service-ui/src/pages/models/ModelsPage.vue` | 表单项 + 序列化/回填 + 卡片标签 |
| 14 | AgentForge | `src/test/.../modules/model/domain/ModelParamTest.java` | 新增（§8.1） |

参考对照（AgentForge-Desktop，提交 `04cb8c63`）：

- `agentforge-desktop-server/.../modules/model/domain/ModelParam.java` —— 类结构原型；
- `agentforge-desktop-server/.../modules/account/service/impl/AccountServiceImpl.java` —— JSON 字符串 → 类的降级解析模式；
- `agentforge-desktop-manage/.../sql/increment/1.0/20261223000000_model_param.sql` —— DDL 原型；
- `agentforge-desktop-manage/.../modules/model/service/impl/ModelServiceImpl.java` —— 服务端 JSON 对象校验模式；
- `agentforge-desktop-ui/src/utils/modelParam.js` —— 前端工具原型。

---

## 11. 实施顺序建议

1. DDL（#1、#2）→ 2. 领域对象与类结构（#3–#7）→ 3. Mapper（#10、#11）→ 4. 服务层归一（#9）→ 5. 单测（#14）→ 6. 前端（#12、#13）→ 7. `toBasicConfig` 容量注入（#8，视框架 `LlmBasicConfig` 扩展情况）。

每一步可独立提交、独立回滚；DDL 为纯新增列，回滚仅需 `DROP COLUMN`。
