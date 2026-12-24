# AgentForge Service 本地插件（内置插件工具）设计方案

> 状态：初步设计（对接基线）
> 模块：agentforge-service / modules/plugins/local
> 关联：HTTP 插件（`ai_plugin_http*`）、MCP 插件（`ai_plugin_mcp*`）、框架层 `LocalToolFactory`

## 1. 文档定位

本文描述 AgentForge Service 的**本地插件（服务器内置插件工具）**方案：插件由服务端内置 SQL 种子预置（`ai_plugin_local`），每个内置插件通过 `impl`（工具实现类全类路径）映射到一组 `@Tool` 方法（一个插件映射多个工具，工具组随定义一起预置）；用户在插件列表页**主动安装**，安装时使用提前预设计好的默认输入参数初始化 `plugin_config`（统一管理）；页面上展示插件对应的**工具组及每个工具的开关**。

阅读重点：

- 第 4 章：两张核心表 `ai_plugin_local` / `ai_plugin_local_install` 与内置种子 SQL。
- 第 5 章：`modules/plugins/local` 业务层（安装、配置初始化、工具开关、卸载）。
- 第 6 章：Agent 运行时装配（`PluginConfig` 扩展 + `LocalAgentToolLoader` + 实例化 SPI）。
- 第 11 章：与 ai-chat `plugin/module` 插件模式的对照与取舍（参考 `/Users/edy/changlu_workspace/daishuyun/code/diy/ai-chat` 已落地实现）。

## 2. 背景与目标

### 2.1 现状

AgentForge 当前的 Agent 工具有三类来源：

```text
LocalToolFactory（本地 @Tool 方法）──┐
HttpToolFactory（HTTP 插件）        ─┼──> ToolService ──> ChatModel / Agent
McpToolFactory（MCP 插件）          ─┘
```

其中本地 `@Tool` 工具目前只能在代码里硬编码启用，例如 `ReActAgentFactory` 中被注释掉的一块：

```java
// 本地内置插件工具
//        toolService.tools(
//                LocalToolFactory.buildLocalToolsWithThought(
//                        Collections.<Object>singletonList(openReachTools), true));
```

这带来三个问题：

1. 内置工具（如 OpenReach 联网工具）没有"插件"身份，无法在插件列表页展示、安装和管理。
2. 工具实现依赖的运行参数（如 OpenReach 的 `base-url`）只能走全局 `application.yml`，无法按用户配置。
3. 无法按需控制插件里某个工具的启停，粒度只能到"整块代码注释"。

### 2.2 设计目标

1. **内置插件**：通过 SQL 种子插入 `ai_plugin_local`，字段含 `name`（插件工具名）与 `impl`（工具实现类全类路径），工具组信息随定义一起预置（不搞反射探测对账那套重机制）。
2. **用户主动安装**：内置插件默认未安装；安装时用预设计的 `default_config` 初始化 `plugin_config`，完成真正面向用户的插件安装。
3. **两类插件并存**：部分插件需要安装初始化参数（如 MySQL 连接参数、OpenReach 服务地址），另一部分不需要（如本地时间、告警类）——通过 `config_schema` / `default_config` 是否为 NULL 自然区分，不引入额外表。
4. **统一配置管理**：有参插件安装后仅通过一个 `plugin_config` JSON 字段管理全部输入参数。
5. **页面能力**：插件列表/详情页展示插件的**工具组**（每个工具的名称、描述），并支持对某些工具开启/关闭。
6. **Agent 装配统一**：本地插件与 HTTP / MCP 插件走同一条装配链路，最终都汇入 `ToolService`。
7. **风格对齐**：表结构、包结构、Mapper、Loader 命名与现有 HTTP / MCP 插件模块保持一致，最小改动接入。

### 2.3 非目标

- 不做工具清单独立表、反射探测与对账（工具组直接预置在定义表 JSON 里）。
- 不支持运行时加载第三方 jar（类加载器隔离），仅支持**编译期内置**的工具类，`impl` 必须在服务端白名单内。
- 不做插件市场 / 远程插件分发。
- 不做工具调用级别的鉴权与计费。

## 3. 总体设计

### 3.1 分层结构

```text
插件列表页（前端）
    │  展示工具组 + 安装 / 配置 / 工具开关 / 卸载
    ▼
LocalPluginController ──> ILocalPluginService / LocalPluginServiceImpl
    │                          │
    │                          ├── LocalPluginMapper           （定义表：内置 SQL 种子，含工具组）
    │                          ├── LocalPluginInstallMapper    （用户安装表）
    │                          └── LocalPluginInstanceFactory  （实例化 + 配置注入 + 缓存）
    ▼
AgentConfig（PluginConfig.localPlugins: List<LocalToolConfig>）
    │
    ▼
ReActAgentFactory ──> LocalAgentToolLoader.loadWithThought(configs, true)
    │                          │
    │                          ├── 查 install（安装 + 启用校验）
    │                          ├── LocalPluginInstanceFactory.create(impl, pluginConfig)
    │                          ├── LocalToolFactory.buildLocalToolsWithThought(instance, true)
    │                          └── 按 tool_states 过滤被关闭的工具
    ▼
ToolService（与 HTTP / MCP 工具同表注册）
```

### 3.2 两层模型：定义 → 安装

| 层 | 表 | 数据来源 | 内容 |
| --- | --- | --- | --- |
| 插件定义 | `ai_plugin_local` | 内置 SQL 种子（`INSERT OR IGNORE` 幂等） | `name` / `impl` / `tools`（工具组）/ `config_schema` / `default_config` |
| 用户安装 | `ai_plugin_local_install` | 用户点击"安装"生成 | `plugin_config`（安装时初始化）/ `tool_states`（工具开关）/ `status` |

核心思想：**定义与安装分离，两张表搞定**。

- 定义表是"说明书"：插件叫什么、映射哪个实现类、有哪些工具、需要什么参数、默认参数是什么，全部随种子 SQL 预置，全用户共享。
- 安装表是"用户数据"：装没装、实际参数、工具开关，每个用户一条记录。
- 定义升级（追加工具、改默认参数）不会触碰用户安装数据。

## 4. 表结构设计（SQLite 版）

### 4.1 插件定义表 `ai_plugin_local`

```sql
-- 本地插件定义表：内置 SQL 种子插入，全用户共享；工具组随定义预置
CREATE TABLE IF NOT EXISTS ai_plugin_local (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    code            TEXT    NOT NULL,               -- 插件编码，唯一（如 openreach）
    name            TEXT    NOT NULL,               -- 插件工具名（展示名）
    description     TEXT             DEFAULT NULL,
    icon            TEXT             DEFAULT NULL,
    impl            TEXT    NOT NULL,               -- 工具实现类全类路径
    version         TEXT    NOT NULL DEFAULT '1.0.0',
    tools           TEXT             DEFAULT NULL,  -- 工具组 JSON（页面展示 + 开关默认值）
    config_schema   TEXT             DEFAULT NULL,  -- 输入参数声明（提前预设计，JSON）
    default_config  TEXT             DEFAULT NULL,  -- 默认输入参数（JSON，安装时初始化 plugin_config）
    status          INTEGER NOT NULL DEFAULT 1,     -- 1=可安装 0=已下架
    sort_order      INTEGER NOT NULL DEFAULT 0,
    create_user_id  INTEGER NOT NULL DEFAULT 1,
    is_deleted      INTEGER NOT NULL DEFAULT 0,
    create_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

字段说明：

| 字段 | 说明 |
| --- | --- |
| `code` | 插件唯一编码，安装幂等与日志定位使用，如 `openreach` |
| `impl` | 工具实现类全类路径，指向实现 `LocalPluginProvider` SPI 的 Provider 类，由它构建带 `@Tool` 注解方法的工具实例 |
| `tools` | 工具组声明 JSON（预置），页面直接渲染：`[{"name":"webSearch","description":"...","defaultEnabled":1}]` |
| `config_schema` | 输入参数声明（提前回设计好），字段风格对齐 `ai_plugin_http_parameter`；**可为 NULL**，为 NULL 表示该插件不需要安装参数 |
| `default_config` | 默认输入参数 JSON；**可为 NULL**，安装时 `plugin_config` 同步初始化为 NULL。与 `config_schema` 一一对应 |

`tools` JSON 示例（OpenReach 插件，4 个工具）：

```json
[
  {"name": "webSearch",     "description": "公开网页搜索，返回候选结果(title/url/snippet)", "defaultEnabled": 1, "sortOrder": 1},
  {"name": "webImageSearch","description": "公开网页图片搜索", "defaultEnabled": 1, "sortOrder": 2},
  {"name": "webRead",       "description": "读取公开网页正文", "defaultEnabled": 1, "sortOrder": 3},
  {"name": "webCurl",       "description": "安全只读 curl（GitHub API/公开 JSON/源码）", "defaultEnabled": 0, "sortOrder": 4}
]
```

### 4.2 用户安装表 `ai_plugin_local_install`

```sql
-- 本地插件用户安装表：用户主动安装后生成；plugin_config 统一管理输入参数
CREATE TABLE IF NOT EXISTS ai_plugin_local_install (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    plugin_id       INTEGER NOT NULL,
    create_user_id  INTEGER NOT NULL DEFAULT 1,
    plugin_config   TEXT             DEFAULT NULL,  -- 实际生效配置 JSON（安装时 = default_config）
    tool_states     TEXT             DEFAULT NULL,  -- 工具开关 JSON {"webSearch":1,"webCurl":0}
    status          INTEGER NOT NULL DEFAULT 1,     -- 1=启用 0=停用（插件级停用）
    is_deleted      INTEGER NOT NULL DEFAULT 0,     -- 卸载软删
    create_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

字段说明：

| 字段 | 说明 |
| --- | --- |
| `plugin_config` | **每个插件一个字段统一管理**全部输入参数，结构与 `config_schema` 一一对应 |
| `tool_states` | 工具开关；只存用户显式修改过的项，未出现的工具回落定义表 `tools[].defaultEnabled` |
| `status` | 插件级总开关，停用后 Agent 装配直接跳过该插件 |

### 4.3 内置种子 SQL（即"内置插件"）

内置插件分两类，种子 SQL 里用 `config_schema` / `default_config` 是否为 NULL 自然区分：

- **需要安装初始化参数的插件**（如 OpenReach 需要 `baseUrl`、MySQL 类插件需要连接参数）：预置完整 `config_schema` + `default_config`，安装时参数初始化。
- **不需要安装参数的插件**（如纯本地文件处理、告警通知类）：`config_schema` 与 `default_config` 均为 NULL，安装即用，详情页不渲染配置表单。

```sql
-- 内置插件种子：幂等写入，随版本升级维护

-- 【类型一：需要安装初始化参数】OpenReach 联网插件（复用现有 plugins/openreach/OpenReachTools）
INSERT OR IGNORE INTO ai_plugin_local
    (id, code, name, description, icon, impl, version, tools, config_schema, default_config,
     status, sort_order)
VALUES
    (1, 'openreach', 'OpenReach 联网工具', '联网搜索、网页读取、图片搜索与安全 curl 四个本地工具',
     NULL, 'cloud.changlu.agentforge.service.plugins.openreach.OpenReachLocalPluginProvider', '1.0.0',
     '[
        {"name":"webSearch","description":"公开网页搜索","defaultEnabled":1,"sortOrder":1},
        {"name":"webImageSearch","description":"公开网页图片搜索","defaultEnabled":1,"sortOrder":2},
        {"name":"webRead","description":"读取公开网页正文","defaultEnabled":1,"sortOrder":3},
        {"name":"webCurl","description":"安全只读 curl","defaultEnabled":0,"sortOrder":4}
      ]',
     '[
        {"name":"baseUrl","label":"OpenReach 服务地址","data_type_value":1,
         "required":1,"default_value":"https://openreach.example.com",
         "description":"OpenReach 基础地址，等价于原 agentforge.openreach.base-url","sort_order":1},
        {"name":"timeout","label":"请求超时（秒）","data_type_value":2,
         "required":0,"default_value":"30","description":"HTTP 超时时间","sort_order":2}
      ]',
     '{"baseUrl":"https://openreach.example.com","timeout":"30"}',
     1, 1);

-- 【类型二：不需要安装参数】示例：本地时间工具插件（安装即用，无配置表单）
INSERT OR IGNORE INTO ai_plugin_local
    (id, code, name, description, icon, impl, version, tools, config_schema, default_config,
     status, sort_order)
VALUES
    (2, 'localtime', '本地时间工具', '获取当前时间、日期与时间戳的本地工具',
     NULL, 'cloud.changlu.agentforge.service.plugins.localtime.LocalTimeLocalPluginProvider', '1.0.0',
     '[
        {"name":"now","description":"获取当前时间","defaultEnabled":1,"sortOrder":1},
        {"name":"today","description":"获取今天日期","defaultEnabled":1,"sortOrder":2}
      ]',
     NULL, NULL,
     1, 2);
```

说明：

- 种子通过 `INSERT OR IGNORE` 按 `id` 幂等写入，版本升级只追加新插件或修改 `version` + 定义字段，不触碰用户安装数据。
- 工具组、参数 Schema、默认参数**全部预置在种子里**（提前回设计好），页面展示与安装初始化都不依赖运行时反射。
- `config_schema` 的字段命名（`name / label / data_type_value / default_value / required / sort_order`）与 `ai_plugin_http_parameter` 对齐，前端表单组件可复用。

## 5. 核心业务层设计

### 5.1 包结构（对齐 http / mcp 模块）

```text
modules/plugins/local
├── controller
│   └── LocalPluginController.java          # /plugin/local/**
├── service
│   ├── ILocalPluginService.java
│   └── impl/LocalPluginServiceImpl.java
├── dao
│   ├── LocalPluginMapper.java
│   └── LocalPluginInstallMapper.java
├── domain
│   ├── pojo    # LocalPluginPojo / LocalPluginInstallPojo / LocalPluginTool（tools JSON 映射）
│   ├── vo      # LocalPluginVo（定义+安装态聚合）/ LocalPluginDetailVo / LocalToolVo
│   ├── req     # LocalPluginConfigReq / LocalToolSwitchReq / LocalStatusReq
│   └── transfer/LocalPluginTransfer.java
├── component/agent
│   └── LocalAgentToolLoader.java           # Agent 装配入口
└── support
    ├── LocalPluginInstanceFactory.java     # 实例化 + 配置注入 + 缓存
    └── LocalPluginProvider.java            # 实例化 SPI 接口
```

Mapper XML 按现有惯例放置：

```text
resources/sqlliteMapper/plugins/local/
├── LocalPluginMapper.xml
└── LocalPluginInstallMapper.xml
```

### 5.2 接口清单

| 接口 | 方法 | 说明 |
| --- | --- | --- |
| `/plugin/local/list` | GET | 插件列表：已安装（含配置态、工具开关态）与未安装的内置插件聚合返回 |
| `/plugin/local/{id}/detail` | GET | 插件详情：定义 + 工具组（含当前开关态）+ `config_schema` + 当前 `plugin_config` |
| `/plugin/local/{id}/install` | POST | 安装：校验定义可用 → `plugin_config` 初始化为 `default_config` → 写 install 记录 |
| `/plugin/local/{id}/uninstall` | DELETE | 卸载：install 软删（定义保留，可重新安装） |
| `/plugin/local/{id}/config` | PUT | 保存 `plugin_config`（按 `config_schema` 校验），失效实例缓存 |
| `/plugin/local/{id}/tools/switch` | PUT | 工具开关：更新 `tool_states`（页面工具组列表上的开/关） |
| `/plugin/local/{id}/status` | PUT | 插件级启用/停用 |

### 5.3 安装流程（配置参数初始化）

```text
POST /plugin/local/{id}/install
    │
    ├── 1. selectById(ai_plugin_local)：定义存在、status=1、未删除
    │
    ├── 2. 查 install(plugin_id, create_user_id)：
    │       ├── 已存在未删除 → 返回幂等结果（防重复安装）
    │       └── 存在但 is_deleted=1 → 复用该记录复活（config 重置为 default_config）
    │
    ├── 3. 写入 install：
    │       plugin_config = default_config   （配置参数初始化；无参插件时为 NULL）
    │       tool_states   = NULL             （全部回落定义表 tools[].defaultEnabled）
    │       status        = 1
    │
    └── 4. 返回 LocalPluginDetailVo（含工具组开关初始态；有 schema 时含配置表单）
```

安装即"真正完成用户插件安装"：**有参插件**（`default_config` 非空）安装后即带默认参数可用，个性化时再通过 `/config` 修改 `plugin_config`；**无参插件**（`config_schema` 为 NULL）安装即用，无配置表单。

### 5.4 页面工具组展示与开关

列表页 / 详情页的返回结构（`LocalPluginDetailVo` 节选）：

```json
{
  "id": 1,
  "name": "OpenReach 联网工具",
  "description": "联网搜索、网页读取、图片搜索与安全 curl 四个本地工具",
  "installed": true,
  "status": 1,
  "pluginConfig": {"baseUrl": "https://openreach.example.com", "timeout": "30"},
  "configSchema": [ ... ],
  "tools": [
    {"name": "webSearch",      "description": "公开网页搜索",     "enabled": 1},
    {"name": "webImageSearch", "description": "公开网页图片搜索", "enabled": 1},
    {"name": "webRead",        "description": "读取公开网页正文", "enabled": 1},
    {"name": "webCurl",        "description": "安全只读 curl",    "enabled": 0}
  ]
}
```

工具开关更新：

```text
PUT /plugin/local/{id}/tools/switch  { "toolName": "webCurl", "enabled": true }
    │
    ├── 校验 toolName 存在于定义表 tools JSON（防止脏数据）
    ├── 合并写入 install.tool_states（只存显式修改项）
    └── Agent 装配时生效：LocalAgentToolLoader 按开关过滤工具
```

开关判定优先级（单个工具）：

```text
install.status == 0            → 整个插件跳过
tool_states[toolName] 存在     → 使用该值
否则                           → 定义表 tools[].defaultEnabled
```

### 5.5 配置保存

- 请求体即 `plugin_config` 的 JSON 对象；
- **定义表 `config_schema` 为 NULL 的插件直接拒绝**（无参插件不提供配置接口，前端也不渲染表单）；
- 服务端按 `config_schema` 校验：必填缺失、类型不符直接拒绝；
- 未提交的可选项回落 `default_config` 合并存储（保证 `plugin_config` 自包含，装配时无需再读定义默认值）；
- 保存成功后调用 `LocalPluginInstanceFactory.evict(pluginId, userId)` 失效实例缓存。

## 6. Agent 运行时装配

### 6.1 PluginConfig 扩展

```java
/** Agent 技能配置，统一管理 HTTP 插件与 MCP 插件。 */
public class PluginConfig {

    private List<HttpToolConfig> httpPlugins;
    private List<McpToolConfig> mcpPlugins;
    private List<LocalToolConfig> localPlugins;   // 新增：本地内置插件
}

/** Agent 中绑定的本地插件（工具开关收敛在插件安装层，Agent 只选插件）。 */
public class LocalToolConfig {
    private Long pluginId;
}
```

与 HTTP 插件勾选 `pluginMethodIds` 的差异：本地插件的**工具开关已在插件管理页收敛**，Agent 配置只维护"绑定哪个插件"，避免两处开关语义打架。

### 6.2 实例化 SPI

本地工具类构造参数各不相同（如 `OpenReachTools(OpenReachClient)`），因此约定统一 SPI，`impl` 指向 Provider 而非工具类本身：

```java
package cloud.changlu.agentforge.service.modules.plugins.local.support;

/** 本地插件实例化 SPI：按安装配置构建含 @Tool 方法的工具实例。 */
public interface LocalPluginProvider {

    /** 返回携带 @Tool 注解方法的工具实例（一个插件映射多个工具）。 */
    Object createTools(Map<String, Object> pluginConfig);
}
```

OpenReach 适配示例（复用现有 `OpenReachTools`，仅新增薄壳 Provider）：

```java
package cloud.changlu.agentforge.service.plugins.openreach;

public class OpenReachLocalPluginProvider implements LocalPluginProvider {

    @Override
    public Object createTools(Map<String, Object> pluginConfig) {
        String baseUrl = String.valueOf(
                pluginConfig.getOrDefault("baseUrl", ""));
        OpenReachClient client = new OpenReachClient(baseUrl);
        return new OpenReachTools(client);
    }
}
```

实例化策略（`LocalPluginInstanceFactory`，按序尝试）：

```text
1. Spring 容器：applicationContext.getBean(implClass)（支持依赖注入的 Provider）
2. 反射：Class.forName(impl).newInstance()（Provider 无外部依赖时）
3. 失败 → 抛 LocalPluginException，Agent 装配侧降级跳过该插件
```

### 6.3 LocalAgentToolLoader

职责与 `HttpAgentToolLoader` / `McpAgentToolLoader` 完全对齐：

```java
@Component
public class LocalAgentToolLoader {

    public Map<ToolSpecification, ToolExecutor> loadWithThought(
            List<LocalToolConfig> configs, boolean withThought) {
        // 1. 逐 config：查 install（存在 + status=1 + 未软删）
        // 2. LocalPluginInstanceFactory.create(impl, pluginConfig) → 工具实例
        // 3. LocalToolFactory.buildLocalToolsWithThought(instance, withThought)
        //    → 得到 impl 类声明的全部 @Tool 工具
        // 4. 合并 tool_states + 定义表 tools[].defaultEnabled → 过滤被关闭的工具
        // 5. 工具名去重（全局 Set，与 HTTP/MCP Loader 一致）
        // 单个插件失败：WARN + 跳过，不阻断 Agent 构建
    }
}
```

过滤逻辑说明：`LocalToolFactory` 会构建 `impl` 实例上的**全部** `@Tool` 工具，Loader 再依据开关映射把关闭的工具从结果 Map 中移除——定义表 `tools` JSON 与代码 `@Tool` 注解的名称保持一致是双方约定（种子随代码版本一起维护，天然同步）。

### 6.4 ReActAgentFactory 接入

替换现有硬编码注释块：

```java
PluginConfig pluginConfig = standardAgentConfig.getPluginConfig();
// 本地内置插件工具（插件化，替代原 openReachTools 硬编码）
Map<ToolSpecification, ToolExecutor> localTools =
        localAgentToolLoader.loadWithThought(
                pluginConfig == null ? null : pluginConfig.getLocalPlugins(), true);
if (!localTools.isEmpty()) {
    toolService.tools(localTools);
}
```

### 6.5 实例缓存

参考现有 `HttpPluginAgentCacheService` 的模式：

- 缓存 key：`pluginId + userId`；
- 缓存 value：工具实例（每次 Agent 构建时复用，避免反复反射实例化）；
- 失效时机：`/config` 保存、插件停用、卸载；
- 缓存仅存**实例**，工具表（`ToolSpecification/ToolExecutor`）仍每次由 `LocalToolFactory` 构建（与 HTTP 插件缓存策略一致，保证思考参数注入等开关实时生效）。

## 7. 安全与边界

| 风险 | 约束 |
| --- | --- |
| 任意类实例化 | `impl` 仅允许 SQL 种子写入；运行时校验类名前缀白名单（`cloud.changlu.agentforge.service.plugins.`）且必须实现 `LocalPluginProvider` |
| 定义表被篡改 | 安装/装配不提供任何修改 `ai_plugin_local` 定义字段的接口，定义只能随版本 SQL 升级 |
| 工具名漂移 | 定义表 `tools` JSON 与 `@Tool(name)` 由同一次代码变更维护（种子随版本发布）；Loader 装配时对 JSON 中不存在于实例的工具记 WARN |
| 工具名冲突 | Loader 全局工具名去重，重复时 WARN + 跳过（对齐 HTTP Loader 行为） |
| 单插件故障 | 实例化/装配失败降级跳过，不阻断 Agent 构建（对齐 MCP Loader 行为） |
| 配置注入安全 | `plugin_config` 仅存标量参数，Provider 内部自行做超时、地址合法性校验（如 OpenReach 的 baseUrl 非空校验） |

## 8. 设计取舍说明

| 决策 | 取舍 |
| --- | --- |
| **两张表而非三张** | 工具组不独立建表，预置在定义表 `tools` JSON 里：工具展示与开关是"说明书"的一部分，与插件定义同生命周期，拆表只会引入对账同步成本 |
| **工具组静态预置而非反射探测** | 内置插件的工具在编译期就确定了，`@Tool` 注解改了种子跟着改即可；省掉 Scanner 组件与启动/安装时的反射对账逻辑 |
| **`default_config` 与 `plugin_config` 分离** | 前者是定义级"预设计默认输入参数"，后者是用户实际生效值。安装时复制初始化，语义清晰，回退有据 |
| **`config_schema` 驱动表单** | 安装页/详情页的参数表单复用 HTTP 插件参数表字段风格，后端按同一份 schema 校验，前后端不各写一份 |
| **`tool_states` 只存增量** | 未显式修改的工具回落 `defaultEnabled`；定义侧调整默认开关时用户无需逐个重置 |
| **Provider SPI 而非直接反射工具类** | 工具类构造签名各异（`OpenReachTools(OpenReachClient)`），Provider 把"配置 → 实例"的映射收口到一处，Loader 保持与 HTTP/MCP 同构 |
| **Agent 配置只选插件不选工具** | 工具开关收敛在插件管理页（单一生效来源），避免与 Agent 配置双开关语义冲突 |
| **安装幂等与复活复用** | 重复安装返回幂等结果；软删记录复活复用，规避"唯一索引 + 软删"的经典冲突 |
| **种子幂等（INSERT OR IGNORE）** | 内置插件随版本 SQL 升级可重复执行，不产生重复定义 |

## 9. 与 HTTP / MCP 插件的对比

| 维度 | HTTP 插件 | MCP 插件 | 本地插件 |
| --- | --- | --- | --- |
| 定义来源 | 用户创建 | 用户创建/一键导入 | **SQL 种子内置** |
| 工具发现 | 手工录入 method/parameter | 运行时 `tools/list` | **定义表 `tools` JSON 预置（对应 `@Tool` 方法）** |
| 用户动作 | 创建即用 | 创建即用 | **主动安装（初始化 plugin_config）** |
| 配置模型 | 三表结构化参数 | server.headers JSON | **单 `plugin_config` JSON 字段统一管理** |
| 工具粒度控制 | Agent 级勾选 methodIds | Agent 级勾选 serverIds | **插件页工具开关（tool_states，含 defaultEnabled 兜底）** |
| Agent 绑定 | `HttpToolConfig` | `McpToolConfig` | `LocalToolConfig` |
| 装配 Loader | `HttpAgentToolLoader` | `McpAgentToolLoader` | `LocalAgentToolLoader` |

## 10. 落地步骤与演进方向

### 10.1 落地步骤

1. 新增 SQL：两张表 + OpenReach 种子（`sql/sqllite/1.0.x/2026xxxx_v1.0.x.sql`）。
2. `modules/plugins/local`：POJO / Mapper / XML / Transfer / Service / Controller。
3. `LocalPluginProvider` SPI + `OpenReachLocalPluginProvider` 适配现有 `OpenReachTools`。
4. `LocalPluginInstanceFactory`（含实例缓存与失效）。
5. `LocalAgentToolLoader` + `PluginConfig.localPlugins` + `ReActAgentFactory` 替换硬编码块。
6. 前端插件列表页增加"内置插件"分区（未安装显示安装按钮，已安装显示工具组开关与配置入口）。

### 10.2 后续演进

- **Agent 级工具覆盖**：`LocalToolConfig` 可扩展 `toolNames` 数组，支持在 Agent 维度进一步收窄工具集合（插件页开关仍是基线）。
- **配置变更热更新**：实例缓存失效后通知运行中的 Agent 重建。
- **第三方 jar 插件**：后续如需扩展，可在定义表追加 `plugin_type` 字段区分（当前全部为内置本地插件，字段暂不引入）。
- **工具调用审计**：结合 `LocalToolFactory` 的 LoggingToolExecutor 装饰，按插件维度记录调用日志。

## 11. 与 ai-chat `plugin/module` 模式的对照

参考实现：`/Users/edy/changlu_workspace/daishuyun/code/diy/ai-chat/dt-ai-plugin-web/.../server/plugin/module`（llm / file / alert / shell / storage / curl / selfmedia / mysql 八个内置插件模块）。

### 11.1 ai-chat 的做法

- **每个插件一个业务包**：`module/mysql/{controller, service, domain}`，Controller 暴露普通 REST 接口（`/api/business/plugin/mysql/executeSql`），Service 内嵌默认连接参数（`DEFAULT_JDBC_URL` / `DEFAULT_USERNAME` 常量）+ 请求参数覆盖。
- **参数分两处**：连接级参数（url / username / password）与调用级参数（sql / maxRows / queryOnly）混在同一个 `MysqlExecuteReq` 里，靠方法内 `resolveJdbcUrl` 之类的兜底逻辑区分。
- **无统一安装/配置模型**：插件没有"安装"与"配置初始化"动作，默认参数硬编码在 Service 常量里，改参数要改代码。
- **插件身份隐式**：哪些插件可用由部署哪些模块决定，页面无法感知插件清单与工具组。

### 11.2 AgentForge 本方案的取舍

| 维度 | ai-chat 模式 | 本方案 |
| --- | --- | --- |
| 插件身份 | 代码包即插件，无元数据 | `ai_plugin_local` 定义表（SQL 种子），页面可展示插件清单 |
| 安装动作 | 无（部署即全量可用） | 用户主动安装，装完才对 Agent 可见 |
| 参数模型 | Service 常量 + 请求参数覆盖，混在一起 | **`plugin_config` 统一管理（安装时初始化）**，与调用参数彻底分离 |
| 有参/无参区分 | 无区分，全靠代码兜底 | `config_schema` NULL = 无参插件（安装即用、无表单）；非 NULL = 有参插件（安装初始化） |
| 工具开关 | 无 | 定义表 `tools` JSON + 安装表 `tool_states` 增量覆盖 |
| 工具实现 | Controller/Service REST 接口 | `LocalPluginProvider` SPI 返回 `@Tool` 方法实例，走 `LocalToolFactory` 装配 |

### 11.3 吸收的经验

- **有参/无参两类插件并存是常态**：ai-chat 的 mysql（连接参数）/ shell（执行参数）与 alert / file（无安装参数）印证了"部分模型需要安装初始化参数、另外一部分不需要"。本方案用可空 `config_schema` / `default_config` 表达，不引入额外表。
- **连接级参数与调用级参数必须分离**：ai-chat 把两者混在请求对象里导致每次调用都要传或依赖硬编码默认值。本方案把连接级参数收进 `plugin_config`（安装时初始化），`@Tool` 方法入参只保留调用级参数（如 `sql`、`command`），职责清晰。
- **默认值兜底思路可借鉴**：ai-chat Service 里的 `DEFAULT_*` 常量对应本方案的 `default_config`，区别是本方案将其外置到数据库种子，可随版本升级调整且用户可见可改。
- **Provider 内部做参数校验**：ai-chat `MysqlService` 对 sql 非空、queryOnly 只读校验的做法，对应本方案 Provider/工具实现内部对 `plugin_config` 的合法性校验（如 baseUrl 非空）。
