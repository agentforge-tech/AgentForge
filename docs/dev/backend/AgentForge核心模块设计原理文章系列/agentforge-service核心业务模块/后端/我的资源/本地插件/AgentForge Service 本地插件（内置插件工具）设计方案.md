# AgentForge Service 本地插件（内置插件工具）设计方案

> 状态：已落地（v1.0.x，2026.12.25 增量 SQL + 业务代码 + 前端页面均已合入）
> 模块：agentforge-service / modules/plugins/local
> 关联：HTTP 插件（`ai_plugin_http*`）、MCP 插件（`ai_plugin_mcp*`）、框架层 `LocalToolFactory`
> 落地 SQL：`sql/increment/1.0.x/20261225000000_v1.0.x.sql`（MySQL）/ `sql/sqllite/1.0.x/20261225000000_v1.0.x.sql`（SQLite）
> 变更记录：
> - 2026.12.27 移除插件级工具开关（删除安装表 `tool_states` 字段，见增量 SQL `20261227000000_v1.0.x.sql`）——工具管控统一收敛到 Agent 绑定层（`toolNames` 勾选），插件页只展示工具组清单。
> - 2026.12.27 修复 OpenReach 定义 `impl` 旧类路径（缺 `provider.` 子包），见增量 SQL `20261227010000_v1.0.x.sql`；`LocalPluginInstanceFactory` 同时增加「原样 → 插入 provider 子包」回退，旧库不再报「impl 类不存在」。

## 1. 文档定位

本文描述 AgentForge Service 的**本地插件（服务器内置插件工具）**方案：插件由服务端内置 SQL 种子预置（`ai_plugin_local`），每个内置插件通过 `impl`（工具实现类全类路径）映射到一组 `@Tool` 方法（一个插件映射多个工具，工具组随定义一起预置）；用户在插件列表页**主动安装**，安装时使用提前预设计好的默认输入参数初始化 `plugin_config`（统一管理）；页面上展示插件对应的**工具组及每个工具的开关**。

阅读重点：

- 第 4 章：三张表（分类 / 定义 / 安装）与内置种子 SQL。
- 第 5 章：`modules/plugins/local` 业务层（安装、配置初始化、卸载）。
- 第 6 章：Agent 运行时装配（`PluginConfig` 扩展 + `LocalAgentToolLoader` + 实例化 SPI）。
- 第 7 章：**一个插件的核心实现过程**（以 OpenReach 为例，从 `@Tool` 方法到种子 SQL 的四件套与调用时序）。
- 第 8 章：**`@Tool` 方法 → `ToolExecutor` 的转换实现**（`ToolSpecifications` / `LocalToolFactory` / `LocalToolExecutor` / `__thought` 注入 / `ToolService` 注册）。
- 第 13 章：与 ai-chat `plugin/module` 插件模式的对照与取舍（参考 `/Users/edy/changlu_workspace/daishuyun/code/diy/ai-chat` 已落地实现）。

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
    │  展示工具组 + 安装 / 配置 / 卸载
    ▼
LocalPluginController ──> ILocalPluginService / LocalPluginServiceImpl
    │                          │
    │                          ├── LocalPluginMapper           （定义表：内置 SQL 种子，含工具组）
    │                          ├── LocalPluginInstallMapper    （用户安装表）
    │                          └── LocalPluginInstanceFactory  （实例化 + 配置注入 + 缓存）
    ▼
AgentConfig（PluginConfig.localPlugins: List<LocalToolConfig>，含 toolNames 勾选）
    │
    ▼
ReActAgentFactory ──> LocalAgentToolLoader.loadWithThought(configs, true)
    │                          │
    │                          ├── 查 install（安装 + 启用校验）
    │                          ├── LocalPluginInstanceFactory.create(impl, pluginConfig)
    │                          ├── LocalToolFactory.buildLocalToolsWithThought(instance, true)
    │                          └── Agent 勾选过滤：config.toolNames 非空 → 收窄到勾选子集（为空 = 全集）
    ▼
ToolService（与 HTTP / MCP 工具同表注册）
```

### 3.2 两层模型：定义 → 安装

| 层 | 表 | 数据来源 | 内容 |
| --- | --- | --- | --- |
| 插件定义 | `ai_plugin_local` | 内置 SQL 种子（`INSERT OR IGNORE` / `INSERT IGNORE` 幂等） | `name` / `impl` / `tools`（工具组）/ `config_schema` / `default_config` |
| 用户安装 | `ai_plugin_local_install` | 用户点击"安装"生成 | `instance_name`（实例名）/ `plugin_config`（安装时初始化）/ `status` |

核心思想：**定义与安装分离，两张表搞定；同一插件定义支持多实例**。

- 定义表是"说明书"：插件叫什么、映射哪个实现类、有哪些工具、需要什么参数、默认参数是什么，全部随种子 SQL 预置，全用户共享。
- 安装表是"用户数据"：每条记录是一个**插件实例**（同一插件可创建多个实例，靠 `instance_name` 区分，如同一个 MySQL 插件装两个不同库的连接）；记录里保存实际参数。
- 定义升级（追加工具、改默认参数）不会触碰用户安装数据。

## 4. 表结构设计（SQLite 版）

### 4.0 插件分类表 `ai_plugin_local_category`

```sql
-- 本地插件分类表：内置 SQL 种子插入；定义表 category_id 初始化时直接关联
CREATE TABLE IF NOT EXISTS ai_plugin_local_category (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    name            TEXT    NOT NULL,               -- 分类名（如 联网搜索 / 数据库 / 文件处理 / 系统工具）
    description     TEXT             DEFAULT NULL,
    icon            TEXT             DEFAULT NULL,
    sort_order      INTEGER NOT NULL DEFAULT 0,     -- 排序（数字越小越靠前）
    status          INTEGER NOT NULL DEFAULT 1,     -- 1=启用 0=停用
    is_deleted      INTEGER NOT NULL DEFAULT 0,
    create_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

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
    category_id     INTEGER          DEFAULT NULL,  -- 插件分类，关联 ai_plugin_local_category（种子 SQL 关联）
    tools           TEXT             DEFAULT NULL,  -- 工具组 JSON（页面展示；创建后全部工具开启）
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
| `tools` | 工具组声明 JSON（预置），页面直接渲染：`[{"name":"webSearch","description":"...","sortOrder":1}]`；`defaultEnabled` 仅作展示态标记，无实例级开关 |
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
-- 本地插件用户安装表：用户主动安装后生成；每个安装记录是一个插件实例；plugin_config 统一管理输入参数
CREATE TABLE IF NOT EXISTS ai_plugin_local_install (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    plugin_id       INTEGER NOT NULL,               -- 插件定义ID，关联 ai_plugin_local
    instance_name   TEXT    NOT NULL,               -- 实例名称（同一插件可创建多个实例）
    create_user_id  INTEGER NOT NULL DEFAULT 1,
    plugin_config   TEXT             DEFAULT NULL,  -- 实际生效配置 JSON（安装时 = default_config；无参插件为 NULL）
    status          INTEGER NOT NULL DEFAULT 1,     -- 1=启用 0=停用（实例级停用）
    is_deleted      INTEGER NOT NULL DEFAULT 0,     -- 卸载软删
    create_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_time     TEXT    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

字段说明：

| 字段 | 说明 |
| --- | --- |
| `instance_name` | 实例名称，同一插件下唯一；未传时按 `{插件名}-{序号}` 自动生成（如 `本地时间工具-1`） |
| `plugin_config` | **每个插件一个字段统一管理**全部输入参数，结构与 `config_schema` 一一对应；无参插件存 NULL |
| `status` | 实例级总开关，停用后 Agent 装配直接跳过该实例 |

> 2026.12.27 变更：原 `tool_states`（实例级工具开关 JSON）已随增量 SQL `20261227000000_v1.0.x.sql` 删除——与 Agent 绑定层 `toolNames` 勾选能力重叠且几乎不会被单独使用，管控统一收敛到 Agent 绑定层。

### 4.3 内置种子 SQL（即"内置插件"，增量 SQL 直接可用）

已内置 **OpenReach（联网搜索，有参）与 LocalTime（本地时间，无参）两个插件**，分别对应两类安装模型的完整示例；分类预置联网搜索 / 数据库 / 文件处理 / 系统工具四类，后续插件随版本迭代在新的增量 SQL 中追加。

增量 SQL：`sql/increment/1.0.x/20261225000000_v1.0.x.sql`（MySQL）/ `sql/sqllite/1.0.x/20261225000000_v1.0.x.sql`（SQLite），**建表 + 分类种子 + 定义种子**一次给全（SQLite 版节选）：

```sql
-- ========== 本地插件（内置插件工具）：建表 / 分类 / 定义 ==========

-- 1. 分类种子
INSERT OR IGNORE INTO ai_plugin_local_category
    (id, name, description, icon, sort_order, status)
VALUES
    (1, '联网搜索', '网页搜索、网页读取等联网能力', '🌐', 1, 1),
    (2, '数据库',   'SQL 执行、数据查询能力',       '🗄', 2, 1),
    (3, '文件处理', '本地文件读写与解析',           '📁', 3, 1),
    (4, '系统工具', '时间等本地系统工具',           '🕒', 4, 1);

-- 2. 内置插件定义种子（类型一：需要安装初始化参数）
--    category_id 初始化时直接关联分类；category_id 为 NULL 表示未分类（市场归入"全部"）
INSERT OR IGNORE INTO ai_plugin_local
    (id, code, name, description, icon, impl, version, category_id, tools, config_schema,
     default_config, status, sort_order)
VALUES
    (1, 'openreach', 'OpenReach 联网工具', '联网搜索、网页读取、图片搜索与安全 curl 四个本地工具',
     '🌐', 'cloud.changlu.agentforge.service.plugins.openreach.provider.OpenReachLocalPluginProvider', '1.0.0', 1,
     '[
        {"name":"webSearch","description":"公开网页搜索，返回候选结果(title/url/snippet)","defaultEnabled":1,"sortOrder":1},
        {"name":"webImageSearch","description":"公开网页图片搜索","defaultEnabled":1,"sortOrder":2},
        {"name":"webRead","description":"读取公开网页正文","defaultEnabled":1,"sortOrder":3},
        {"name":"webCurl","description":"安全只读 curl（GitHub API/公开 JSON/源码）","defaultEnabled":1,"sortOrder":4}
      ]',
     '[
        {"name":"baseUrl","label":"OpenReach 服务地址","data_type_value":1,
         "required":1,"default_value":"https://openreach.example.com",
         "description":"OpenReach 基础地址","sort_order":1},
        {"name":"timeout","label":"请求超时（秒）","data_type_value":2,
         "required":0,"default_value":"30","description":"HTTP 超时时间","sort_order":2}
      ]',
     '{"baseUrl":"https://openreach.example.com","timeout":"30"}',
     1, 1);

-- 3. 内置插件定义种子（类型二：无安装参数，安装即用）
INSERT OR IGNORE INTO ai_plugin_local
    (id, code, name, description, icon, impl, version, category_id, tools,
     config_schema, default_config, status, sort_order)
VALUES
    (2, 'localtime', '本地时间工具', '获取当前时间与今天日期的本地工具', '🕒',
     'cloud.changlu.agentforge.service.plugins.localtime.LocalTimeLocalPluginProvider', '1.0.0', 4,
     '[{"name":"now","description":"获取当前时间","defaultEnabled":1,"sortOrder":1},
       {"name":"today","description":"获取今天日期","defaultEnabled":1,"sortOrder":2}]',
     NULL, NULL,
     1, 2);
```

说明：

- **分类关联方式**：`ai_plugin_local_category` 先插、定义表 `category_id` 直接引用其 id——同一个增量 SQL 内按顺序执行即可，无需外键；后续新增分类 + 插件时，在新的增量文件里照此模式追加。
- 内置插件分两类，用 `config_schema` / `default_config` 是否为 NULL 自然区分（两个种子分别示范）：**需要安装初始化参数的插件**预置完整 schema + 默认参数，安装时初始化；**不需要安装参数的插件**两者均为 NULL，安装即用、详情页不渲染配置表单。
- 定义种子幂等（`INSERT OR IGNORE` 按 id），版本升级只追加新插件或修改 `version` + 定义字段，不触碰用户安装数据。
- `config_schema` 的字段命名（`name / label / data_type_value / default_value / required / sort_order`）与 `ai_plugin_http_parameter` 对齐，前端表单组件可复用。
- `openreach` 种子的 `impl` 指向 `cloud.changlu.agentforge.service.plugins.openreach.provider.OpenReachLocalPluginProvider`（Provider 子包版本），与 7.1 的包布局约定一致。
- 种子不预置任何安装记录：**插件实例只能由用户通过安装接口创建**（见 5.3），避免演示数据与真实用户数据混在一张表。

### 4.4 安装记录的来源

正式用户安装记录**不进种子 SQL**，只能由用户通过 `POST /plugin/local/{id}/install` 创建（见 5.3）。与设计阶段的差别：

- 种子里不预置"已创建"的演示安装记录，避免演示数据与真实用户数据混在一张表；页面初始态就是"插件市场卡片 + 创建安装按钮"。
- 删除已绑定 Agent 的实例会被拒绝（`uninstall` 检查 `agentBindCount`），需先在 Agent 配置页解除绑定。
- 用户可对同一插件定义创建多个实例（如两个不同地址的 OpenReach），实例间 `instance_name` 唯一。

安装记录的标准形态（安装接口行为，非种子）：

```sql
-- 用户安装 openreach 定义后产生的记录（示意）
-- plugin_config = default_config（或用户提交参数合并后）；status = 1
INSERT INTO ai_plugin_local_install
    (id, plugin_id, instance_name, create_user_id, plugin_config, status, is_deleted)
VALUES
    (自动生成, 1, 'OpenReach 联网工具-1', 1,
     '{"baseUrl":"https://openreach.example.com","timeout":"30"}',
     1, 0);
```

要点：

- 记录结构与接口创建的完全一致，不引入第二种数据形态。
- 种子通过 `INSERT OR IGNORE` 按 `id` 幂等写入，版本升级只追加新插件或修改 `version` + 定义字段，不触碰用户安装数据。
- 工具组、参数 Schema、默认参数**全部预置在种子里**（提前回设计好），页面展示与安装初始化都不依赖运行时反射。

## 5. 核心业务层设计

### 5.1 包结构（对齐 http / mcp 模块）

```text
modules/plugins/local
├── controller
│   └── LocalPluginController.java          # /api/plugin/local/**
├── service
│   ├── ILocalPluginService.java
│   └── impl/LocalPluginServiceImpl.java
├── dao
│   ├── LocalPluginMapper.java
│   ├── LocalPluginInstallMapper.java
│   ├── LocalPluginCategoryMapper.java
│   └── LocalPluginAgentRefMapper.java      # 只读扫描 ai_agent_config，统计实例被多少 Agent 绑定
├── domain
│   ├── pojo    # LocalPluginPojo / LocalPluginInstallPojo / LocalPluginCategoryPojo
│   ├── vo      # LocalPluginVo（市场卡片）/ LocalPluginInstanceVo（我的实例卡片）/ LocalPluginDetailVo / LocalPluginToolVo / LocalPluginConfigFieldVo / LocalPluginCategoryVo
│   ├── req     # LocalPluginQueryReq / LocalPluginInstallReq / LocalPluginConfigReq / LocalPluginToolSwitchReq / LocalPluginStatusReq
│   └── transfer/LocalPluginTransfer.java   # tools/config_schema/plugin_config JSON 读写
├── component/agent
│   └── LocalAgentToolLoader.java           # Agent 装配入口
└── support
    ├── LocalPluginInstanceFactory.java     # 实例化 + 配置注入 + 缓存
    ├── LocalPluginProvider.java            # 实例化 SPI 接口
    └── LocalPluginException.java           # 业务异常（消息会回给模型）
```

插件 Provider 落位（`impl` 全类路径指向这里）：

```text
cloud.changlu.agentforge.service.plugins.openreach.provider.OpenReachLocalPluginProvider   # 有参插件
cloud.changlu.agentforge.service.plugins.localtime.LocalTimeLocalPluginProvider            # 无参插件
```

Mapper XML 按现有惯例放置：

```text
resources/sqlliteMapper/plugins/local/
├── LocalPluginMapper.xml
├── LocalPluginCategoryMapper.xml
└── LocalPluginInstallMapper.xml
```

### 5.2 接口清单

| 接口 | 方法 | 说明 |
| --- | --- | --- |
| `/api/plugin/local/list` | GET | 插件市场：内置插件定义列表（分类 + 关键字 + 分页），卡片含 `hasParam` / `createdCount`（已创建实例数） |
| `/api/plugin/local/category/list` | GET | 插件市场分类（`ai_plugin_local_category` 种子） |
| `/api/plugin/local/instance/page` | GET | 我的本地插件：当前用户创建的插件实例列表（关键字 + 分页），卡片含 `toolCount` / `agentBindCount` |
| `/api/plugin/local/instance/options` | GET | 可供 Agent 绑定的插件实例（启用中的实例 + 当前开放工具），Agent 配置页选择器使用 |
| `/api/plugin/local/{id}/detail` | GET | 插件实例详情：定义 + 工具组（含当前开关态）+ `configSchema` + 当前 `pluginConfig` + `defaultConfig` + `agentBindCount` |
| `/api/plugin/local/{id}/install` | POST | 安装：校验定义可用 → `plugin_config` 按 `default_config`（或请求提交参数）初始化 → 新增 install 记录 |
| `/api/plugin/local/{id}/uninstall` | DELETE | 卸载：install 软删 + 失效实例缓存（定义保留，可重新创建）；**已被 Agent 绑定的实例拒绝删除**（400 提示先解绑） |
| `/api/plugin/local/{id}/config` | PUT | 保存实例名称与 `plugin_config`（按 `config_schema` 校验），失效实例缓存 |
| `/api/plugin/local/{id}/status` | PUT | 插件实例级启用/停用 |

> `{id}` 均为**插件实例ID**（`ai_plugin_local_install.id`）；插件市场操作面向定义（install 的 `{id}` 是定义ID）。

### 5.2.1 列表查询：搜索与分页

两个列表（插件市场、我的本地插件实例）都是「搜索 + 分页 + 卡片网格」的同构列表，查询语义统一如下：

| 列表 | 搜索匹配字段 | 其他筛选 | 分页 |
| --- | --- | --- | --- |
| 插件市场（`ai_plugin_local` 内置插件） | 标题 `name`、描述 `description`（模糊，不区分大小写，SQL 下推） | 分类 `category_id`（`null` = 全部） | `pageNum` / `pageSize`（前端默认 6/页，可选 6/9/12） |
| 我的本地插件（`ai_plugin_local_install` 实例） | 实例名 `instance_name`、所属插件定义的 `name` 与 `description`（内存过滤） | 无（实例数按用户维度天然收敛） | `pageNum` / `pageSize`（前端默认 6/页，可选 6/12/24） |

约定：

- **模糊查询只覆盖标题与描述**，不匹配工具名、`impl` 类名、`config_schema` 等内部字段——这些是"实现细节"，对用户搜索没有意义，暴露出去只会带来"为什么搜 webSearch 搜不到"的误解。
- **分类与关键字是交集**：先按 `category_id` 收窄，再按 `keyword` 过滤，两者同时生效。
- **关键字为空 = 不加条件**（不是匹配空串），保证清空搜索后回到全量。
- **搜索/分类/每页条数变化时页码重置为 1**；删除或筛选导致当前页为空时，页码回落到最后一个有效页（避免"第 3 页空列表"）。
- 前端仍保留本地过滤 + 分页组件接管展示；后端市场列表已将关键字过滤下推到 SQL（`WHERE (lower(name) LIKE ? OR lower(description) LIKE ?)`），实例列表因需要聚合绑定数等统计采用内存过滤 + 内存分页，接口分页字段语义一致。

### 5.3 安装流程（配置参数初始化）

```text
POST /plugin/local/{pluginId}/install     LocalPluginInstallReq: { instanceName?, pluginConfig? }
    │
    ├── 1. selectById(ai_plugin_local)：定义存在、status=1、未删除（下架直接拒绝）
    │
    ├── 2. 处理实例名 instanceName：
    │       ├── 未传 → 自动生成 {插件名}-{已有实例数+1}（重名继续递增）
    │       └── 同插件下重名 → 直接拒绝（"已存在同名插件实例"）
    │
    ├── 3. 处理安装参数：
    │       ├── 有参插件（config_schema 非 NULL）：
    │       │     pluginConfig 未传 → 用 default_config
    │       │     pluginConfig 已传 → 与 default_config 合并 + 按 schema 校验
    │       └── 无参插件（config_schema 为 NULL）→ plugin_config = NULL
    │
    ├── 4. 写入 install（新增记录，一个安装 = 一个插件实例）：
    │       instance_name  = 上一步确定的实例名
    │       plugin_config  = 校验合并后的参数 JSON（无参插件为 NULL）
    │       status         = 1
    │
    └── 5. 返回 LocalPluginDetailVo（含工具组开关初始态；有 schema 时含配置表单）
```

安装即"真正完成用户插件安装"：**有参插件**安装后即带默认参数可用，个性化时再通过 `/config` 修改 `plugin_config`；**无参插件**安装即用，无配置表单。卸载是记录软删（`is_deleted=1`），定义保留，可再次安装创建新实例。

### 5.4 页面工具组展示与开关

插件实例详情页的返回结构（`LocalPluginDetailVo` 节选）：

```json
{
  "id": 101,
  "pluginId": 1,
  "code": "openreach",
  "name": "OpenReach 联网工具",
  "description": "联网搜索、网页读取、图片搜索与安全 curl 四个本地工具",
  "instanceName": "OpenReach 联网工具-1",
  "installed": true,
  "hasParam": true,
  "status": 1,
  "agentBindCount": 2,
  "pluginConfig": {"baseUrl": "https://openreach.example.com", "timeout": "30"},
  "defaultConfig": {"baseUrl": "https://openreach.example.com", "timeout": "30"},
  "configSchema": [ ... ],
  "tools": [
    {"name": "webSearch",      "description": "公开网页搜索，返回候选结果(title/url/snippet)", "defaultEnabled": 1, "enabled": 1, "sortOrder": 1},
    {"name": "webImageSearch", "description": "公开网页图片搜索", "defaultEnabled": 1, "enabled": 1, "sortOrder": 2},
    {"name": "webRead",        "description": "读取公开网页正文", "defaultEnabled": 1, "enabled": 1, "sortOrder": 3},
    {"name": "webCurl",        "description": "安全只读 curl（GitHub API/公开 JSON/源码）", "defaultEnabled": 0, "enabled": 0, "sortOrder": 4}
  ]
}
```

> `enabled` 只是 `defaultEnabled` 的展示镜像（无实例级开关），页面用它渲染"工具是否声明启用"；真正的使用管控在 Agent 绑定层勾选（6.1）。

### 5.5 配置保存

- 请求体为 `{ instanceName?, pluginConfig }`，可同时修改实例名与安装参数（实例名修改同样做同插件下唯一性校验）；
- **定义表 `config_schema` 为 NULL 的插件直接拒绝**（无参插件不提供配置能力，前端也不渲染表单）；
- 服务端按 `config_schema` 校验：必填缺失、类型不符直接拒绝；
- 未提交的可选项回落 `default_config` 合并存储（保证 `plugin_config` 自包含，装配时无需再读定义默认值）；
- 保存成功后调用 `LocalPluginInstanceFactory.evict(instanceId)` 失效实例缓存（缓存 key 即实例ID，见 6.5）。

## 6. Agent 运行时装配

### 6.1 PluginConfig 扩展

```java
/** Agent 技能配置，统一管理 HTTP 插件、MCP 插件与本地内置插件。 */
public class PluginConfig {

    private List<HttpToolConfig> httpPlugins;
    private List<McpToolConfig> mcpPlugins;
    private List<LocalToolConfig> localPlugins;   // 本地内置插件（实例ID + 勾选工具）
}

/** Agent 中绑定的本地插件实例及勾选的工具（细粒度到具体插件工具）。 */
public class LocalToolConfig {

    /** 本地插件实例ID（ai_plugin_local_install.id） */
    private Long pluginId;

    /** Agent 勾选的工具名集合；为空表示使用该实例当前可用工具全集 */
    private String[] toolNames;
}
```

工具管控单层收敛在 **Agent 绑定层**（2026.12.27 起移除插件安装层实例级开关）：

| 载体 | 语义 |
| --- | --- |
| `LocalToolConfig.toolNames` | 该 Agent 从插件工具组中勾选哪些；为空 = 使用工具组全集 |
| 定义表 `tools[].defaultEnabled` | 仅作工具组的展示态标记，不参与装配过滤 |

前端 Agent 配置页渲染工具勾选列表时，按"插件工具组"（`/instance/options` 返回的 `tools`）展示，勾选子集随 Agent 配置保存。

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

OpenReach 适配示例（即已落地的 `OpenReachLocalPluginProvider`）：

```java
public class OpenReachLocalPluginProvider implements LocalPluginProvider {

    private static final String USER_AGENT = "agentforge-service/1.0.0";

    @Override
    public Object createTools(Map<String, Object> pluginConfig) {
        String baseUrl = String.valueOf(pluginConfig.getOrDefault("baseUrl", "")).trim();
        if (baseUrl.isEmpty()) {
            throw new LocalPluginException("openreach.baseUrl 不能为空");
        }
        // timeout 暂由 HttpTransport 扩展承载，这里先做格式校验避免脏数据流入
        Object rawTimeout = pluginConfig.getOrDefault("timeout", "");
        String timeoutText = rawTimeout == null ? "" : String.valueOf(rawTimeout).trim();
        if (!timeoutText.isEmpty()) {
            try {
                int timeout = Integer.parseInt(timeoutText);
                if (timeout <= 0) {
                    throw new LocalPluginException("openreach.timeout 必须为正整数");
                }
            } catch (NumberFormatException e) {
                throw new LocalPluginException("openreach.timeout 必须为整数：" + timeoutText, e);
            }
        }
        OpenReachClient client = new OpenReachClient(baseUrl, new JdkHttpTransport(USER_AGENT));
        return new OpenReachTools(client);
    }
}
```

实例化策略（`LocalPluginInstanceFactory`，按序尝试）：

```text
0. 兼容回退：impl 类按「原样类名」加载失败时，尝试把末级包名后插入 provider 子包（...plugins.<code>.<Class> → ...plugins.<code>.provider.<Class>），
   兼容早期种子 SQL 写入的旧类路径（已建库不会因 INSERT IGNORE 刷新），命中时打 WARN 提示执行数据修正 SQL
1. Spring 容器：applicationContext.getBean(implClass)（支持依赖注入的 Provider）
2. 反射：Class.forName(impl).newInstance()（Provider 无外部依赖时）
3. 失败 → 抛 LocalPluginException（消息含「本地插件 impl 类不存在: <类名>」），Agent 装配侧降级跳过该插件
```

安全约束（工厂内实现）：`impl` 必须以 `cloud.changlu.agentforge.service.plugins.` 为前缀（白名单包路径），且必须实现 `LocalPluginProvider`，否则直接拒绝实例化。

> 注：缓存 key 是实例ID，因此**工具实例按"实例"隔离**——同一插件定义的两个实例（不同 `plugin_config`）各自持有独立的工具实例，互不影响。

注入契约（`createTools(Map)` 就是"安装初始化的参数"进到工具实例的唯一入口，补充约定）：

- **入参非 null**：`config_schema` 为 NULL 的无参插件传空 Map，Provider 不必判空。
- **value 是 `Json.parse` 的原始类型**，不做隐式强转：种子里 `"timeout":"30"` 拿到就是 `String`，`parseInt`/校验由 Provider 负责。
- **只装数据不装依赖**：Map 只承载用户可配置的安装参数；Provider 自身的 Bean 依赖走 Spring 容器 `getBean(implClass)`。
- **向前兼容**：旧安装记录缺新加 key 时用 `getOrDefault` 回落默认值。
- **不可回写**：Map 由 Loader 构造，Provider 不得修改（实例会被缓存，见 6.5）。

### 6.3 LocalAgentToolLoader

职责与 `HttpAgentToolLoader` / `McpAgentToolLoader` 完全对齐：

```java
@Component
public class LocalAgentToolLoader {

    public Map<ToolSpecification, ToolExecutor> loadWithThought(
            List<LocalToolConfig> configs, boolean withThought) {
        // 0. 入参去重：同一实例ID重复绑定只装配一次（WARN 跳过重复项）
        // 1. 逐 config：查 install（pluginId = 实例ID；存在 + status=1 + 未软删）
        //    → 再查定义表：插件 status=1（定义下架则整体跳过）
        // 2. install.plugin_config JSON → Map（无参插件为空 Map，见 6.2）
        //    LocalPluginInstanceFactory.getOrCreate(实例ID, impl, configMap) → 工具实例
        // 3. LocalToolFactory.buildLocalToolsWithThought(instance, withThought)
        //    → 得到 impl 类声明的全部 @Tool 工具
        // 4. Agent 绑定层过滤：config.toolNames 非空时 → 只保留勾选的工具；为空 → 不过滤（工具组全集）
        //    （tools JSON 声明但实例上缺失的工具记 WARN）
        // 5. 工具名去重（全局 Set，与 HTTP/MCP Loader 一致）
        // 单个插件失败：WARN + 跳过，不阻断 Agent 构建
    }
}
```

过滤逻辑说明：`LocalToolFactory` 会构建 `impl` 实例上的**全部** `@Tool` 工具，Loader 再按 `LocalToolConfig.toolNames` 收窄到 Agent 勾选的子集（`toolNames` 为空表示不过滤，使用工具组全集）。定义表 `tools` JSON 与代码 `@Tool` 注解的名称保持一致是双方约定（种子随代码版本一起维护，天然同步）。

### 6.4 ReActAgentFactory 接入

替换原硬编码注释块（已落地代码节选）：

```java
PluginConfig pluginConfig = standardAgentConfig.getPluginConfig();
// 本地内置插件工具（插件化，替代原 openReachTools 硬编码）
Map<ToolSpecification, ToolExecutor> localTools =
        localAgentToolLoader.loadWithThought(
                pluginConfig == null ? null : pluginConfig.getLocalPlugins(), true);
if (!localTools.isEmpty()) {
    toolService.tools(localTools);
}
// HTTP 插件工具加载
Map<ToolSpecification, ToolExecutor> httpTools = ...
// MCP 工具按 Server 粒度降级，单个 Server 失败不阻断 Agent 构建
```

### 6.5 实例缓存

参考现有 `HttpPluginAgentCacheService` 的模式，但 key 简化为**插件实例ID**（同一插件多实例各自独立缓存）：

- 缓存 key：`ai_plugin_local_install.id`（实例ID）；
- 缓存 value：工具实例（每次 Agent 构建时复用，避免反复反射实例化）；
- 失效时机：`/config` 保存、实例启停、卸载（单实例 `evict`）；定义种子升级可全量 `evictAll`；
- 缓存仅存**实例**，工具表（`ToolSpecification/ToolExecutor`）仍每次由 `LocalToolFactory` 构建（与 HTTP 插件缓存策略一致，保证思考参数注入等开关实时生效）。

## 7. 一个插件的核心实现过程（以 OpenReach 联网插件为例）

本节把"新增一个内置插件"从代码到数据的完整实现拆开讲，复用的既有类都在仓库中真实存在（`cloud.changlu.agentforge.service.plugins.openreach`），可以直接照着写下一个插件。

### 7.1 四件套：一个内置插件要写什么

```text
cloud.changlu.agentforge.service.plugins.<code>/
├── tools/XxxTools.java                  # ① 工具类：@Tool 方法，暴露给模型的工具本体
├── client/XxxClient.java                # ② 支撑客户端：真正的 IO 实现（可选，纯本地逻辑则不需要）
├── provider/XxxLocalPluginProvider.java # ③ Provider：实现 LocalPluginProvider SPI，把 plugin_config 变成工具实例
├── exception/XxxException.java          # 业务异常（可选）：客户端抛出、消息会回给模型
└── （SQL）ai_plugin_local 种子           # ④ 定义：tools / config_schema / default_config / impl 指向 ③
```

实际布局参考（已落地的两个内置插件）：

```text
plugins/openreach/    # 有参插件，代码量较大故分子包
├── provider/OpenReachLocalPluginProvider.java
├── tools/OpenReachTools.java
├── client/OpenReachClient.java
└── exception/OpenReachException.java
plugins/localtime/    # 无参插件，代码量小，单文件平铺（LocalTimeTools + LocalTimeLocalPluginProvider）
```

四者的分工是：**② 做业务，① 做"面向模型的门面"，③ 做"配置 → 实例"的装配，④ 做"插件身份"的声明**。①② 与"插件化"无关（OpenReach 在插件化之前就存在，被直接 `new OpenReachTools(client)` 塞进 `ToolService`），插件化只新增了 ③ 和 ④。

### 7.2 步骤 1：写工具类（`@Tool` 方法）

`OpenReachTools` 把 OpenReach 的四个 Web 原语封装成四个 `@Tool` 方法：

```java
public class OpenReachTools {

    private final OpenReachClient client;

    public OpenReachTools(OpenReachClient client) {   // 构造注入，参数全部来自 plugin_config
        this.client = client;
    }

    @Tool(
            name = "webSearch",
            value =
                    "Search the public web for up-to-date information, external facts, official docs, "
                            + "news or articles. Returns JSON candidate results (title/url/snippet). "
                            + "Use this first to discover sources, then call webRead on the promising URL.")
    public String webSearch(
            @P(name = "query", description = "The search query") String query,
            @P(name = "limit", description = "Max number of results, default 5") Integer limit,
            @P(name = "region", description = "Region route hint: auto/CN/US/JP/SG/GLOBAL, default auto")
                    String region,
            @P(name = "provider", description = "Search provider, default auto (auto-routed)")
                    String provider,
            @P(name = "timeRange", description = "Freshness filter: any/day/week/month/year, default any")
                    String timeRange) {
        return client.search(query, limit, region, provider, timeRange);
    }

    // webImageSearch / webRead / webCurl 同理：参数只留"调用级参数"，连接级参数（baseUrl）不出现
}
```

写法要点（每一条都直接影响模型能不能调对）：

| 要点 | 原因 |
| --- | --- |
| `@Tool(name = "webSearch")` 必须与种子 `tools` JSON 里的 `name` **逐字一致** | Agent 绑定勾选（`toolNames`）按名字匹配；不一致就是"勾选了却没装配" |
| `value` 写"什么时候该用 + 返回什么" | 这是模型选工具的唯一依据，`ToolSpecifications` 会把它原样作为 function description 下发 |
| 每个入参都写 `@P(name=..., description=...)` | 参数名不写就退化成 `arg0/arg1`（除非编译开 `-parameters`）；描述是模型填参的依据 |
| 方法入参**只放调用级参数** | 连接级参数（baseUrl / 超时）已经在 Provider 阶段进了构造方法，见 7.3 |
| 返回 `String`（JSON 文本） | `String` 原样回给模型；返回别的类型会被 `Json.stringify` |

### 7.3 步骤 2：写支撑客户端（真正干活的地方）

`OpenReachClient` 只依赖 AgentForge 自己的 `HttpTransport` SPI，不引第三方 HTTP 客户端，四个方法各封一个 OpenReach JSON API：

```java
public class OpenReachClient {

    private final String baseUrl;          // 来自 plugin_config.baseUrl
    private final HttpTransport transport; // 默认 JdkHttpTransport，测试可注入桩

    public OpenReachClient(String baseUrl) { this(baseUrl, new JdkHttpTransport()); }

    public String search(String query, Integer limit, String region, String provider, String timeRange) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("query", query);
        payload.put("limit", limit == null ? 5 : limit);   // 模型没传时的兜底默认值
        payload.put("region", defaultValue(region, "auto"));
        payload.put("provider", defaultValue(provider, "auto"));
        payload.put("timeRange", defaultValue(timeRange, "any"));
        return post("/api/web/search", payload);
    }

    private String post(String path, Map<String, Object> payload) {
        if (baseUrl.isEmpty()) {   // 配置缺失 → 明确业务异常，消息会回给模型
            throw new OpenReachException("OpenReach base url is not configured. ...");
        }
        HttpRequest request =
                HttpRequest.builder()
                        .url(trimTrailingSlash(baseUrl) + path)
                        .method("POST")
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json")
                        .header("User-Agent", USER_AGENT)
                        .body(Json.stringify(payload))
                        .build();
        HttpResponse response;
        try {
            response = transport.execute(request);
        } catch (IOException e) {
            throw new OpenReachException("Cannot reach OpenReach at " + baseUrl + ": " + e.getMessage(), e);
        }
        if (!response.isSuccessful()) {
            throw new OpenReachException("OpenReach " + path + " failed: HTTP " + response.statusCode() + " ...");
        }
        return response.body();   // 原始 JSON 文本，直接交给模型消费
    }
}
```

两个值得抄的约定：

- **默认值写在客户端里**（`limit == null ? 5 : limit`）：模型漏传参数时不会直接炸，"default 5"在工具描述里也告知了模型，形成双重兜底。
- **配置缺失在第一次调用时抛业务异常**（`baseUrl` 为空 → `OpenReachException`）：异常消息会被 `LocalToolExecutor` 转成字符串回给模型（见 8.4），模型能看到"配置没填"并据此向用户求助，而不是 Agent 整体崩掉。

> 注：历史版本中 openreach 包顶层的冗余 `OpenReachLocalPluginProvider` 已清理，Provider 只在 `provider/` 子包；若旧库 `ai_plugin_local.impl` 仍残留旧路径，由增量 SQL `20261227010000_v1.0.x.sql` 修正，工厂也有按 `provider` 子包的回退兜底。

### 7.4 步骤 3：写 Provider（`plugin_config` → 工具实例）

注入契约（Map 的来源、key/value 约定、非空语义）见 6.2，这里只看 Provider 侧怎么写：

```java
public class OpenReachLocalPluginProvider implements LocalPluginProvider {

    @Override
    public Object createTools(Map<String, Object> pluginConfig) {
        // 入参由 Loader 保证非 null（无参插件传空 Map，见 6.2）
        String baseUrl = String.valueOf(pluginConfig.getOrDefault("baseUrl", "")).trim();
        if (baseUrl.isEmpty()) {
            throw new LocalPluginException("openreach.baseUrl 不能为空");
        }
        // OpenReachClient 构造签名： (String baseUrl) / (String baseUrl, HttpTransport transport)
        // timeout 若需生效，由 HttpTransport 实现承载（JdkHttpTransport 目前仅支持 userAgent 构造，需按需扩展）
        OpenReachClient client = new OpenReachClient(baseUrl, new JdkHttpTransport("agentforge-service/1.0.0"));
        return new OpenReachTools(client);   // 返回"带 @Tool 方法的对象"，扫描由 LocalToolFactory 负责
    }
}
```

要点：

- 入参 `pluginConfig` 就是 `ai_plugin_local_install.plugin_config` 解析后的 Map，**key 与种子 `config_schema[].name` 对齐**（`baseUrl` / `timeout`）。
- 值一律按**字符串**取（`config_schema` 的 `default_config` 里 `"timeout": "30"` 是字符串），要数字就自己 `parseInt`——Provider 是唯一做这层转换的地方。
- Provider 只做装配，**不要在 Provider 里做 IO 预热**：实例会被 `LocalPluginInstanceFactory` 缓存（6.5），安装态但没被 Agent 用到的插件不应该产生副作用。
- 无参插件（`config_schema` 为 NULL）也走同一个 SPI，只是 Loader 传进来的是**空 Map**；Provider 忽略入参直接 `new LocalTimeTools()` 即可。

### 7.5 步骤 4：写种子 SQL（插件身份 + 工具组 + 参数声明）

```sql
INSERT OR IGNORE INTO ai_plugin_local
    (id, code, name, description, icon, impl, version, tools, config_schema, default_config, status, sort_order)
VALUES
    (1, 'openreach', 'OpenReach 联网工具', '联网搜索、网页读取、图片搜索与安全 curl 四个本地工具',
     '🌐', 'cloud.changlu.agentforge.service.plugins.openreach.provider.OpenReachLocalPluginProvider', '1.0.0',
     '[{"name":"webSearch","description":"公开网页搜索","defaultEnabled":1,"sortOrder":1}, ...]',   -- 与 @Tool(name) 对齐
     '[{"name":"baseUrl","label":"OpenReach 服务地址","data_type_value":1,"required":1,
        "default_value":"https://openreach.example.com","sort_order":1},
       {"name":"timeout","label":"请求超时（秒）","data_type_value":2,"required":0,
        "default_value":"30","sort_order":2}]',
     '{"baseUrl":"https://openreach.example.com","timeout":"30"}',
     1, 1);
```

7.5 的 openreach 种子示例同样应取自 `sql/increment/1.0.x/20261225000000_v1.0.x.sql` 的真实值（`impl` 指向 `...openreach.provider.OpenReachLocalPluginProvider`，`tools` JSON 每项含 `defaultEnabled` 展示态标记）。

`impl` 指向 **Provider**（不是 `OpenReachTools`），因为工具类构造签名带参数、无法无参反射，且它是"工具实例的唯一构造入口"。

### 7.6 一次工具调用的完整时序

```text
用户提问
  │
  ▼ ReActAgentFactory.buildToolService()                     （6.4）
LocalAgentToolLoader.loadWithThought(configs, true)          （6.3）
  ├─ 查 install（实例ID）：存在 + status=1 + 未软删 → 再校验定义 status=1
  ├─ LocalPluginInstanceFactory.getOrCreate(实例ID, impl, plugin_config)
  │     → OpenReachLocalPluginProvider.createTools(...)
  │     → new OpenReachTools(new OpenReachClient(baseUrl))
  ├─ LocalToolFactory.buildLocalToolsWithThought(instance, true)        ← 第 8 章讲的就是这一步
  │     └─ 得到 4 个 (ToolSpecification, ToolExecutor)：webSearch / webImageSearch / webRead / webCurl
  ├─ Agent 勾选过滤：toolNames 非空 → 只保留勾选的子集；为空 → 工具组全集
  └─ 全局工具名去重
  ▼
ToolService.tools(localTools)  ← 与 HTTP / MCP 工具同表注册
  │
  ▼ 模型决定调用 webSearch
ToolService → LocalToolExecutor.execute(request, memoryId)
  ├─ arguments JSON → Map → 按 @P name 绑定到 5 个入参（类型纠正）
  ├─ 反射 methodToInvoke.invoke(toolsInstance, args)
  │     └─ OpenReachTools.webSearch(...) → OpenReachClient.search(...) → POST /api/web/search
  └─ 返回值：String 原样返回；非 String 则 Json.stringify
  ▼
工具结果文本回填给模型 → 模型继续推理
```

### 7.7 再举一个无参插件（安装即用，无配置表单）

`config_schema` / `default_config` 都为 NULL 的插件，差别只在 Provider 与种子：

```java
// ① 工具类
public class LocalTimeTools {

    @Tool(name = "now", value = "Get the current date-time in ISO-8601 format.")
    public String now() {
        return LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    @Tool(name = "today", value = "Get today's date (yyyy-MM-dd).")
    public String today() {
        return LocalDate.now().toString();
    }
}

// ③ Provider：忽略配置，直接 new
public class LocalTimeLocalPluginProvider implements LocalPluginProvider {

    @Override
    public Object createTools(Map<String, Object> pluginConfig) {
        return new LocalTimeTools();   // 无参插件 pluginConfig 为 null/空
    }
}
```

```sql
-- 真实种子（sql/increment 20261225000000，节选）：impl / tools JSON / icon 均为实际值
INSERT OR IGNORE INTO ai_plugin_local
    (id, code, name, description, icon, impl, version, category_id, tools,
     config_schema, default_config, status, sort_order, create_user_id, is_deleted)
VALUES
    (2, 'localtime', '本地时间工具', '获取当前时间与今天日期的本地工具', '🕒',
     'cloud.changlu.agentforge.service.plugins.localtime.LocalTimeLocalPluginProvider', '1.0.0', 4,
     '[{"name":"now","description":"获取当前时间","defaultEnabled":1,"sortOrder":1},
       {"name":"today","description":"获取今天日期","defaultEnabled":1,"sortOrder":2}]',
     NULL, NULL,
     1, 2, 1, 0);
```

对应到页面：`config_schema` 为 NULL → 不渲染配置表单、不提供 `/config` 接口（5.5 会直接拒绝）；`tools` 有 2 项 → 详情页展示两个工具的名称与描述（工具组清单，无开关）。

### 7.8 新增一个内置插件的检查清单

1. 工具类：`@Tool(name)` 与种子 `tools[].name` 一致；每个入参有 `@P(name/description)`；只留调用级参数；返回 `String`。
2. 客户端：只依赖 `HttpTransport` SPI 或本地库；默认值兜底；异常用明确消息（会回给模型）。
3. Provider：`implements LocalPluginProvider`；从 `plugin_config` 按 `config_schema[].name` 取值并做类型转换；不在里面做 IO。
4. 种子 SQL：`INSERT OR IGNORE`；`impl` 指向 Provider 全类路径；有参插件给 `config_schema` + `default_config`，无参插件都留 NULL。
5. 验收：`/plugin/local/{id}/install` → 详情页工具组数量与 `@Tool` 方法数对得上 → 关掉一个工具后 Agent 装配里确实少一个（6.3 过滤）→ 在 Agent 对话里成功调用一次。

## 8. `@Tool` 方法 → `ToolExecutor` 的转换实现

第 6、7 章说"`LocalToolFactory` 把实例变成工具"，本章把这个转换拆到底：**一份 `@Tool` 方法，怎么变成模型能读的 JSON Schema（`ToolSpecification`），又怎么变成能被调用的 `ToolExecutor`。**

### 8.1 转换的总产出

```java
Map<ToolSpecification, ToolExecutor> LocalToolFactory.buildLocalToolsWithThought(objects, withThought)
```

一个 `@Tool` 方法 → 一个 `ToolSpecification`（给模型看）+ 一个 `ToolExecutor`（真正执行），两者用 `Map` 绑在一起：

| 产物 | 生成者 | 内容 |
| --- | --- | --- |
| `ToolSpecification` | `ToolSpecifications.toolSpecificationFrom(method)` | `name` / `description` / `parameters`（JSON Schema） |
| `ToolExecutor` | `new LocalToolExecutor(object, method)`（可选套 `LoggingToolExecutor`） | 持有实例与方法引用，负责"参数绑定 + 反射调用 + 结果转文本" |

`Map` 的 key 是 `ToolSpecification`（值对象，`equals/hashCode` 覆盖 name/description/parameters/strict/metadata），因此**同名同定义的工具重复定义会在构建期就被 `IllegalArgumentException` 拦下**（见 8.3）。

### 8.2 生成 `ToolSpecification`：`ToolSpecifications.toolSpecificationFrom`

```java
public static ToolSpecification toolSpecificationFrom(Method method) {
    Tool tool = method.getAnnotation(Tool.class);
    if (tool == null) { throw new IllegalArgumentException("Method '" + method + "' is not annotated with @Tool"); }
    return ToolSpecification.builder()
            .name(toolNameFrom(method))                            // @Tool.name 为空 → 方法名
            .description(joinAndNullIfBlank(tool.value()))          // 多段用 '\n' 拼接，全空 → null
            .parameters(parametersFrom(method))                     // 无参方法 → null
            .build();
}
```

参数表 `parametersFrom(method)` 把每个形参变成一个 JSON Schema property：

```java
for (Parameter parameter : parameters) {
    P p = parameter.getAnnotation(P.class);
    String name = (p != null && !isNullOrBlank(p.name())) ? p.name() : parameter.getName();
    String description = p == null ? null
            : (!isNullOrBlank(p.description()) ? p.description()
                                               : (!isNullOrBlank(p.value()) ? p.value() : null));
    Map<String, Object> definition = schemaFor(parameter.getParameterizedType(), new HashSet<Class<?>>());
    if (description != null) { definition.put("description", description); }
    boolean required = p == null || p.required();        // ← @P 默认 required=true
    builder.addProperty(name, definition, required);
}
```

类型 → JSON Schema 的映射规则（`schemaFor`，递归处理泛型与 POJO）：

| Java 类型 | Schema `type` | 附加 |
| --- | --- | --- |
| `String` / `char` / `Character` / `UUID` | `string` | — |
| `int` / `long` / `short` / `byte` 及包装类、`BigInteger` | `integer` | — |
| `double` / `float` / `BigDecimal` / 其它 `Number` | `number` | — |
| `boolean` / `Boolean` | `boolean` | — |
| 枚举 | `string` | `enum: [...]`（值取**小写**常量名） |
| 数组 / `Collection` | `array` | `items`（按元素泛型递归） |
| `Map` | `object` | `additionalProperties: true` |
| 其它 POJO | `object` | 遍历非 static/transient/final/synthetic 字段生成 `properties`，并收集 `required` |

`webSearch` 生成出来的 `parameters` 就是：

```json
{
  "type": "object",
  "properties": {
    "query":     {"type": "string",  "description": "The search query"},
    "limit":     {"type": "integer", "description": "Max number of results, default 5"},
    "region":    {"type": "string",  "description": "Region route hint: auto/CN/US/JP/SG/GLOBAL, default auto"},
    "provider":  {"type": "string",  "description": "Search provider, default auto (auto-routed)"},
    "timeRange": {"type": "string",  "description": "Freshness filter: any/day/week/month/year, default any"}
  },
  "required": ["query", "limit", "region", "provider", "timeRange"]
}
```

> ⚠️ **注意 `required` 的语义**：`@P` 的 `required` 默认是 `true`，所以 `webSearch` 的 5 个参数全在 `required` 里（哪怕描述里写着 "default 5"）。想表达"可选"必须显式写 `@P(name = "limit", required = false, description = "…")`。这是老代码已有的行为，新增插件时要按需标注，否则模型被迫为每个参数都编一个值。

### 8.3 生成 `ToolExecutor`：`LocalToolFactory`

```java
private static Map<ToolSpecification, ToolExecutor> buildLocalTools(
        Collection<Object> objectsWithTools, boolean hasLogging, boolean withThought) {
    Map<ToolSpecification, ToolExecutor> result = new HashMap<ToolSpecification, ToolExecutor>();
    if (objectsWithTools == null || objectsWithTools.isEmpty()) { return result; }

    for (Object objectWithTool : objectsWithTools) {
        if (objectWithTool instanceof Class) {                       // ① 防呆：只接受对象实例
            throw new IllegalArgumentException("Tool '" + objectWithTool + "' must be an object, not a class");
        }
        Method[] methods = objectWithTool.getClass().getDeclaredMethods();
        for (Method method : methods) {
            if (!method.isAnnotationPresent(Tool.class)) { continue; }
            ToolSpecification spec = ToolSpecifications.toolSpecificationFrom(method);
            if (withThought) { spec = ToolSpecificationThoughts.withThought(spec); }   // ② 注入 __thought
            if (result.containsKey(spec)) {                          // ③ 同名同定义重复 → 构建期直接报错
                throw new IllegalArgumentException("Duplicated definition for tool: " + spec.name());
            }
            ToolExecutor executor = hasLogging
                    ? new LoggingToolExecutor(new LocalToolExecutor(objectWithTool, method))  // ④ 可选日志装饰
                    : new LocalToolExecutor(objectWithTool, method);
            result.put(spec, executor);
        }
    }
    return result;
}
```

四个对外入口只是三种开关的组合：

| 入口 | `hasLogging` | `withThought` | 用途 |
| --- | --- | --- | --- |
| `buildLocalTools(objects)` | false | false | 最朴素，测试/脚本用 |
| `buildLocalToolsWithLogging(objects)` | true | false | 排查工具调用 |
| `buildLocalToolsWithThought(objects, withThought)` | false | 由参数决定 | **Agent 装配主入口**（6.3 / 6.4 用的就是这个） |

一个容易踩的实现细节：这里用的是 `getDeclaredMethods()`，**只扫当前类、不扫父类**；而 `ToolSpecifications.toolSpecificationsFrom(Class)` 会沿父类链收集。所以继承来的 `@Tool` 方法不会被 `LocalToolFactory` 扫到——工具方法请直接写在 Provider 返回的那个类里。

### 8.4 执行期：`LocalToolExecutor` 的参数绑定与类型转换

模型发来的是 `ToolExecutionRequest`（工具名 + 一段 JSON 字符串），执行器要做的事就是"JSON → 方法入参 → 反射调用 → 文本结果"：

```text
execute(request, memoryId)
  ├─ LocalToolExecutionRequestUtil.argumentsAsMap(request.arguments())
  │     ① Json.parse；失败则"去尾部逗号 + 去包裹引号/反转义"后再 parse（模型经常多包一层引号）
  ├─ prepareArguments(originalMethod, argumentsMap, memoryId)
  │     for each 形参：name = @P.name 或 parameter.getName()
  │        value == null → getDefaultValue(基本类型默认值；对象类型 null)
  │        value != null → coerceArgument(value, name, parameterClass, parameterType)
  ├─ methodToInvoke.invoke(object, args)
  │      不可访问 → setAccessible(true) 重试
  └─ 返回值转文本：void → "Success"；String → 原样；其它 → Json.stringify(result)
```

`coerceArgument` 的转换能力（比框架的 `DefaultToolExecutor` 丰富得多，这是本方案坚持走 `LocalToolFactory` 而不是 `ToolService.tools(objects)` 的原因）：

| 目标类型 | 转换方式 |
| --- | --- |
| `String` | `argument.toString()` |
| 枚举 | `Enum.valueOf` 精确匹配，失败再试**全大写**，还不成抛 `IllegalArgumentException` |
| `boolean/Boolean` | 必须是 `Boolean` 实例，否则报错（不做 `"true"` 字符串猜测） |
| `double/float` | 数字或可解析字符串；float 额外做边界检查 |
| `int/long/short/byte` | `getBoundedLongValue`：先校验"无小数部分"，再做范围检查 |
| `BigDecimal` / `BigInteger` | 由 double 构造；`BigInteger` 要求无小数部分 |
| `Collection` / `Map` | `LocalToolArgumentConverter.convert(argument, parameterType)`：**兼容模型把整个 JSON 再编码成字符串**（二次 parse）、按泛型元素类型逐个纠正、`Map` 还能绑成 POJO（无参构造 + 反射 set 字段） |
| `UUID` | `UUID.fromString(...)` |
| 其它对象 | 若参数是 `String` 则尝试 `Json.parse`，失败就原样传 |

返回值规则（对齐 `@Tool` 的 javadoc）：

| 方法返回类型 | 回给模型的文本 |
| --- | --- |
| `void` | 字面量 `"Success"` |
| `String` | 原样返回（插件一般直接返回 JSON 文本，如 OpenReach） |
| 其它任何类型 | `Json.stringify(result)` |

异常处理策略（两个开关，默认都关）：

| 场景 | `propagateToolExecutionExceptions=false`（默认，Agent 装配用） | `=true` |
| --- | --- | --- |
| 方法内部抛异常（`InvocationTargetException`） | **把 `cause.getMessage()` 当作工具结果文本回给模型**，模型据此自我修正或向用户求助，Agent 不中断 | 包装成 `ToolExecutionException` 抛出 |

异常抛出后如何收敛，由 `ToolService.executeWithErrorHandling` 的两个 handler 决定（见 `ToolService` 默认值）：

| 异常 | 触发条件 | 默认 handler 行为 |
| --- | --- | --- |
| `ToolArgumentsException` | 参数准备失败（JSON 不合法、类型转不过去）；需 `wrapToolArgumentsExceptions=true` 才会被包装，否则原样是 `RuntimeException` | `RETHROW_ARGUMENTS_ERROR` 重新抛出（即让 Agent 构建侧感知"工具参数声明与模型传参不匹配"这种硬伤），可按需替换为返回文本 |
| 其它 `RuntimeException` | 参数错误未被包装、或 `propagateToolExecutionExceptions=true` | `DEFAULT_TOOL_EXECUTION_ERROR_HANDLER` = 返回 `ToolErrorHandlerResult.text(error.getMessage())`，即把消息文本作为工具结果回给模型 |

因此实际效果是：**普通业务异常 → 消息文本回给模型（Agent 不崩）；参数/定义不一致这类硬伤 → 直接抛出，尽早暴露。** 这个分层是"工具错误要能自我纠正、但 Schema 不一致不能静默"这一意图的落地。

### 8.5 思考参数注入：`ToolSpecificationThoughts`

`withThought=true` 时，给每个工具的 Schema 追加一个必填的 `__thought` 字符串参数：

```java
// ToolConstants
public static final String THOUGHT_PARAMETER_NAME = "__thought";
public static final String THOUGHT_PARAMETER_DESCRIPTION =
        "Explain why this tool is needed for the current task, what information it should obtain, "
                + "and how the result supports the next step.";
```

```java
schema.put("properties", properties);                        // 追加 __thought 属性
required.add(ToolConstants.THOUGHT_PARAMETER_NAME);          // 并追加进 required
return original.toBuilder().parameters(ToolParameters.from(schema)).build();   // 不可变对象换新实例
```

关键设计：**`__thought` 只出现在 Schema 里，不出现在 Java 方法签名里**。执行期 `LocalToolExecutor.prepareArguments` 是"按方法形参名去 Map 里取值"，多余 key 被自然忽略，所以同一个 `@Tool` 方法开不开思考参数都能正常调用——这就是"注入 Schema 而不改方法"的可行性来源。已存在 `__thought` 时原样返回（幂等）。

### 8.6 注册进 `ToolService`：为什么不走 `ToolService.tools(objects)`

`ToolService` 有两种注册姿势，产出的执行器不同：

```java
public void tools(Map<ToolSpecification, ToolExecutor> tools)   // ← 我们走这条：执行器由调用方提供（LocalToolExecutor）
public void tools(Object objectWithTools)                        // ← 扫描 @Tool，但用 DefaultToolExecutor（转换能力弱）
```

注册时以 `specification.name()` 建索引，**同名重复注册直接抛**：

```java
if (toolExecutors.containsKey(specification.name())) {
    throw new IllegalArgumentException("Tool name '" + specification.name() + "' is already registered");
}
```

`ToolService` 没有"同名覆盖"，也不会 `WARN` 跳过——所以 `LocalAgentToolLoader` 负责在装配前做全局工具名去重（6.3），否则一个插件的 `webSearch` 与另一个来源的同名工具会把 Agent 构建整个打崩。

### 8.7 日志装饰：`LoggingToolExecutor`

```java
public String execute(ToolExecutionRequest request, Object memoryId) {
    log.fine("工具名称: " + request.name() + " / 参数: " + request.arguments() + " / 记忆ID: " + memoryId);
    long start = System.currentTimeMillis();
    String result = delegate.execute(request, memoryId);
    log.fine("结果: " + result + " / 耗时: " + (System.currentTimeMillis() - start) + " 毫秒");
    return result;
}
```

标准的装饰器：只观察不改写，`FINE` 级别（默认不打，需要排查时打开日志级别即可）。后续要做"按插件维度的工具调用审计"（12.2），就在这一层落库——它已经是所有本地工具调用的唯一收口。

### 8.8 转换链路小结

```text
@Tool 方法（OpenReachTools.webSearch）
   │ 反射：注解 → name / description / parameters Schema      （ToolSpecifications）
   │       + withThought → 追加 __thought 属性与 required      （ToolSpecificationThoughts）
   ▼
ToolSpecification ────────→ 下发给模型（模型据 description + parameters 决定调用与填参）
   │
   │ 同一方法 + 实例 → new LocalToolExecutor（可选 LoggingToolExecutor 装饰）
   ▼
ToolExecutor ─────────────→ 模型调用时：JSON → Map → 按 @P 名绑定 + 类型纠正 → 反射 invoke
                            → void/"Success" | String 原样 | 其它 Json.stringify
   ▼
ToolService.tools(map) ───→ 以 name 建索引（重复即抛，装配前由 Loader 去重）
```

## 9. 安全与边界

| 风险 | 约束 |
| --- | --- |
| 任意类实例化 | `impl` 仅允许 SQL 种子写入；运行时校验类名前缀白名单（`cloud.changlu.agentforge.service.plugins.`）且必须实现 `LocalPluginProvider`，不满足直接拒绝实例化 |
| 定义表被篡改 | 安装/装配不提供任何修改 `ai_plugin_local` 定义字段的接口，定义只能随版本 SQL 升级 |
| 工具名漂移 | 定义表 `tools` JSON 与 `@Tool(name)` 由同一次代码变更维护（种子随版本发布）；Loader 装配时对 JSON 中不存在于实例的工具、以及声明开启但实例上缺失的工具都记 WARN |
| 工具名冲突 | Loader 全局工具名去重，重复时 WARN + 跳过（对齐 HTTP Loader 行为） |
| 单插件故障 | 实例化/装配失败降级跳过，不阻断 Agent 构建（对齐 MCP Loader 行为） |
| 卸载带绑定 | 卸载（软删实例）**拦截已绑定 Agent 的实例**：`agentBindCount > 0` 时直接拒绝并提示「该插件实例已被 N 个 Agent 绑定，请先解除绑定后再删除」（2026.12.27 起）；已绑定实例不能再被静默删除（防 Agent 引用悬空） |
| 配置注入安全 | 注入的 Map 来自 `plugin_config`（安装时由 `default_config` 初始化，只存用户参数、不承载服务依赖，见 6.2）；Provider 内部自行做地址/超时合法性校验（如 OpenReach 的 baseUrl 非空校验），失败抛 `LocalPluginException` 由装配侧降级 |

## 10. 设计取舍说明

| 决策 | 取舍 |
| --- | --- |
| **两张表而非三张** | 工具组不独立建表，预置在定义表 `tools` JSON 里：工具展示与开关是"说明书"的一部分，与插件定义同生命周期，拆表只会引入对账同步成本 |
| **工具组静态预置而非反射探测** | 内置插件的工具在编译期就确定了，`@Tool` 注解改了种子跟着改即可；省掉 Scanner 组件与启动/安装时的反射对账逻辑 |
| **`default_config` 与 `plugin_config` 分离** | 前者是定义级"预设计默认输入参数"，后者是用户实际生效值。安装时复制初始化，语义清晰，回退有据 |
| **`config_schema` 驱动表单** | 安装页/详情页的参数表单复用 HTTP 插件参数表字段风格，后端按同一份 schema 校验，前后端不各写一份 |
| **Provider SPI 而非直接反射工具类** | 工具类构造签名各异（`OpenReachTools(OpenReachClient)`），Provider 把"配置 → 实例"的映射收口到一处，Loader 保持与 HTTP/MCP 同构 |
| **工具管控收敛到 Agent 绑定层** | 原插件安装层 `tool_states` 实例级开关与 Agent 绑定勾选能力重叠、几乎不会被单独使用（2026.12.27 移除字段）；`LocalToolConfig.toolNames` 单层勾选即可表达"这个 Agent 用该插件哪些工具"，为空 = 工具组全集 |
| **一次安装 = 一个实例** | 安装直接新增记录（不幂等复活旧记录），同一插件可多实例并存，实例名唯一；卸载软删后可重新创建 |
| **种子不预置安装记录** | 实例只能由安装接口产生，避免演示数据与真实用户数据混表 |
| **种子幂等（INSERT OR IGNORE）** | 内置插件随版本 SQL 升级可重复执行，不产生重复定义 |

## 11. 与 HTTP / MCP 插件的对比

| 维度 | HTTP 插件 | MCP 插件 | 本地插件 |
| --- | --- | --- | --- |
| 定义来源 | 用户创建 | 用户创建/一键导入 | **SQL 种子内置** |
| 工具发现 | 手工录入 method/parameter | 运行时 `tools/list` | **定义表 `tools` JSON 预置（对应 `@Tool` 方法）** |
| 用户动作 | 创建即用 | 创建即用 | **主动安装（初始化 plugin_config）** |
| 配置模型 | 三表结构化参数 | server.headers JSON | **单 `plugin_config` JSON 字段统一管理** |
| 工具粒度控制 | Agent 级勾选 methodIds | Agent 级勾选 serverIds | **Agent 级勾选 toolNames（为空 = 工具组全集）** |
| Agent 绑定 | `HttpToolConfig` | `McpToolConfig` | `LocalToolConfig` |
| 装配 Loader | `HttpAgentToolLoader` | `McpAgentToolLoader` | `LocalAgentToolLoader` |

## 12. 落地步骤与演进方向

### 12.1 落地状态（v1.0.x 已全部合入）

1. ✅ 新增 SQL：三张表（分类 / 定义 / 安装）+ 双插件种子（`sql/increment/1.0.x/20261225000000_v1.0.x.sql`，SQLite 同步）。
2. ✅ 移除插件级工具开关：增量 SQL `20261227000000_v1.0.x.sql` 删除安装表 `tool_states` 字段，后端接口 / 前端 UI 同步下线。
3. ✅ 修复 OpenReach 定义 `impl` 旧类路径：增量 SQL `20261227010000_v1.0.x.sql` + 工厂 provider 子包回退兜底 + `LocalPluginInstanceFactoryTest` 单测。
4. ✅ `modules/plugins/local`：POJO / Mapper / XML / Transfer / Service / Controller。
5. ✅ `LocalPluginProvider` SPI + `OpenReachLocalPluginProvider`（有参）/ `LocalTimeLocalPluginProvider`（无参）。
6. ✅ `LocalPluginInstanceFactory`（含实例缓存与失效、impl 白名单校验与旧路径回退）。
7. ✅ `LocalAgentToolLoader` + `PluginConfig.localPlugins` + `ReActAgentFactory` 替换硬编码块。
8. ✅ 前端插件列表页：插件市场（分类 + 搜索 + 分页 + 创建安装弹窗）与"我的本地插件"实例列表，工具组清单与配置管理弹窗。
9. ✅ Agent 配置页本地插件选择器：绑定实例 + 勾选工具子集（`localPlugins`）。

### 12.2 后续演进

- **配置变更热更新**：实例缓存失效后通知运行中的 Agent 重建。
- **第三方 jar 插件**：后续如需扩展，可在定义表追加 `plugin_type` 字段区分（当前全部为内置本地插件，字段暂不引入）。
- **工具调用审计**：结合 `LocalToolFactory` 的 LoggingToolExecutor 装饰，按插件维度记录调用日志。

## 13. 与 ai-chat `plugin/module` 模式的对照

参考实现：`/Users/edy/changlu_workspace/daishuyun/code/diy/ai-chat/dt-ai-plugin-web/.../server/plugin/module`（llm / file / alert / shell / storage / curl / selfmedia / mysql 八个内置插件模块）。

### 13.1 ai-chat 的做法

- **每个插件一个业务包**：`module/mysql/{controller, service, domain}`，Controller 暴露普通 REST 接口（`/api/business/plugin/mysql/executeSql`），Service 内嵌默认连接参数（`DEFAULT_JDBC_URL` / `DEFAULT_USERNAME` 常量）+ 请求参数覆盖。
- **参数分两处**：连接级参数（url / username / password）与调用级参数（sql / maxRows / queryOnly）混在同一个 `MysqlExecuteReq` 里，靠方法内 `resolveJdbcUrl` 之类的兜底逻辑区分。
- **无统一安装/配置模型**：插件没有"安装"与"配置初始化"动作，默认参数硬编码在 Service 常量里，改参数要改代码。
- **插件身份隐式**：哪些插件可用由部署哪些模块决定，页面无法感知插件清单与工具组。

### 13.2 AgentForge 本方案的取舍

| 维度 | ai-chat 模式 | 本方案 |
| --- | --- | --- |
| 插件身份 | 代码包即插件，无元数据 | `ai_plugin_local` 定义表（SQL 种子），页面可展示插件清单 |
| 安装动作 | 无（部署即全量可用） | 用户主动安装，装完才对 Agent 可见 |
| 参数模型 | Service 常量 + 请求参数覆盖，混在一起 | **`plugin_config` 统一管理（安装时初始化）**，与调用参数彻底分离 |
| 有参/无参区分 | 无区分，全靠代码兜底 | `config_schema` NULL = 无参插件（安装即用、无表单）；非 NULL = 有参插件（安装初始化） |
| 工具开关 | 无 | Agent 绑定层勾选 `toolNames`（原实例级 `tool_states` 已移除） |
| 工具实现 | Controller/Service REST 接口 | `LocalPluginProvider` SPI 返回 `@Tool` 方法实例，走 `LocalToolFactory` 装配 |

### 13.3 吸收的经验

- **有参/无参两类插件并存是常态**：ai-chat 的 mysql（连接参数）/ shell（执行参数）与 alert / file（无安装参数）印证了"部分模型需要安装初始化参数、另外一部分不需要"。本方案用可空 `config_schema` / `default_config` 表达，不引入额外表。
- **连接级参数与调用级参数必须分离**：ai-chat 把两者混在请求对象里导致每次调用都要传或依赖硬编码默认值。本方案把连接级参数收进 `plugin_config`（安装时初始化），`@Tool` 方法入参只保留调用级参数（如 `sql`、`command`），职责清晰。
- **默认值兜底思路可借鉴**：ai-chat Service 里的 `DEFAULT_*` 常量对应本方案的 `default_config`，区别是本方案将其外置到数据库种子，可随版本升级调整且用户可见可改。
- **Provider 内部做参数校验**：ai-chat `MysqlService` 对 sql 非空、queryOnly 只读校验的做法，对应本方案 Provider/工具实现内部对 `plugin_config` 的合法性校验（如 baseUrl 非空）。
