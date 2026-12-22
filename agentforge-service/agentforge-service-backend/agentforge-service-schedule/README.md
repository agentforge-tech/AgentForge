# AgentForge Schedule 调度模块

`agentforge-service-schedule` 是一套可被 AgentForge 平台后端和桌面后端共同复用的 Agent 周期任务调度能力。模块统一维护任务配置、周期实例生成、实例分发、按 Agent 隔离的执行队列、运行状态流转、失败恢复和执行日志；宿主应用只需要选择数据库方言，并提供“任务具体如何执行”的 `ScheduleJobRunner`。

## 1. 功能范围与模块边界

### 1.1 核心能力

模块提供以下完整业务流程：

- Agent 调度任务的创建、修改、分页查询和删除。
- 调度任务提交、下线、冻结和恢复。
- Quartz Cron 表达式解析与下一次执行时间计算。
- 立即生成实例和 T+1 批量生成实例。
- 到期实例定时扫描、CAS 抢占和批量分发。
- 按 `aid` 隔离消费队列和任务运行线程池。
- 实例提交、运行中、成功、失败等状态流转。
- 服务启动后恢复排队中或运行中的实例。
- 实例执行日志、会话 ID、执行结果和时间记录。
- 已完成或失败实例重新运行。
- MySQL、SQLite 两套独立维护的 MyBatis Mapper XML。
- 公共 REST Controller 和 Spring Boot 自动装配。

核心执行链路如下：

```text
任务配置
  → 提交周期任务
  → 生成 schedule_job 实例
  → 定时扫描到期实例
  → CAS 抢占
  → 按 aid 进入 JobDealer 队列
  → ScheduleJobRunner 执行宿主任務
  → 轮询执行状态
  → 更新实例状态与运行日志
```

### 1.2 模块结构

```text
agentforge-service-schedule                         聚合父模块
├── agentforge-service-schedule-dao                 Mapper、POJO、Query、DTO 和多数据库 XML
│   └── mapper
│       ├── schedule                       默认 MySQL Mapper XML
│       └── ../sqlliteMapper/schedule      SQLite Mapper XML
├── agentforge-service-schedule-service             Service、核心执行链路和扩展接口
├── agentforge-service-schedule-web                 公共 REST Controller
├── agentforge-service-schedule-agent-tool          Agent Tool（`agent-tool` profile 管控）
└── agentforge-service-schedule-spring-boot-starter Starter 聚合父模块
    ├── agentforge-service-schedule-spring-boot-autoconfigure
    ├── agentforge-service-schedule-mysql-spring-boot-starter
    └── agentforge-service-schedule-sqlite-spring-boot-starter
```

业务应用通常只依赖 MySQL 或 SQLite starter，不需要逐个依赖 dao、service、web 和 autoconfigure。两个 starter 都复用同一个 DAO Jar；宿主应用通过数据库 profile 选择 `mapper/**/*.xml` 或 `sqlliteMapper/**/*.xml`，不会同时加载两套同 namespace Mapper。

### 1.3 公共数据表

调度模块使用六张表：

| 表名 | 作用 |
| --- | --- |
| `ai_agent_task_shade` | 用户编辑中的 Agent 调度任务（`task_conf` 保存任务执行配置 JSON） |
| `schedule_task_shade` | 已提交并参与实例生成的周期任务（`task_conf` 保存任务执行配置 JSON） |
| `schedule_job` | 每一次实际执行的调度实例 |
| `schedule_job_expand` | 实例运行日志与执行结果 |
| `schedule_job_build_trigger` | 批量生成实例的触发记录和幂等控制 |
| `schedule_job_queue` | 实例内存队列的落库影子（提交/重试/溢出） |

相关增量脚本（`agentforge-service/sql/`）：

- 建表：MySQL `increment/1.0.x/20261205000000_v1.0.x.sql`；SQLite `sqllite/1.0.x/20261205000000_v1.0.x.sql`。
- 队列表：`20261209000000` 起包含 `schedule_job_queue`（见建表脚本末尾）。
- 表结构变更（`ai_agent_task_shade` 移除 `point_desc`、新增 `task_conf`）：MySQL `increment/1.0.x/20261215000000_v1.0.x.sql`；SQLite `sqllite/1.0.x/20261215000000_v1.0.x.sql`（`local/` 与 `local/sqlite/` 下为对应镜像）。

### 1.4 宿主扩展点

生产环境需要接入的扩展点只有 `ScheduleJobRunner`；未接入时模块使用可启动的默认空执行器：

```java
public interface ScheduleJobRunner {
    ScheduleJobRunResultVo run(JobClient jobClient) throws Exception;
}
```

可选扩展点：

| 接口 | 默认行为 | 适用场景 |
| --- | --- | --- |
| `ScheduleRuntimeProperties` | 默认队列、线程池、轮询和批量参数 | 宿主需要从配置中心读取参数 |
| `ScheduleExecutorProvider` | 使用 JDK 线程池 | 宿主已有统一线程池管理器 |
| `ScheduleAccessControl` | 本地单用户、管理员权限 | 平台多用户和协作者权限校验 |
| `ScheduleUserDirectory` | 不填充用户名 | 页面需要展示平台用户名 |

宿主提供同类型 Spring Bean 后，默认实现会通过 `@ConditionalOnMissingBean` 自动让位。

Agent Tool 子模块通过 `-Dagentforge.schedule.agent-tool=true` 加入当前 Maven reactor；默认后端构建不启用该 profile，避免未接入 Tool API 时影响主后端编译启动。

### 1.5 自定义运行参数（ScheduleRuntimeProperties）

宿主可以**继承 `DefaultScheduleRuntime`，只覆盖需要调整的参数**，再以同类型 Bean 提供；调度模块自动配置中的默认实现会通过 `@ConditionalOnMissingBean` 自动让位。例如桌面端（`AgentForge-Desktop` 的 `agentforge-desktop-server/.../config/DesktopScheduleRuntimeProperties.java`）仅把「立即生成实例的清理提前量」改为 0，其余参数沿用默认值：

```java
public class DesktopScheduleRuntimeProperties extends DefaultScheduleRuntime {

    @Override
    public int getCleanupLeadMinutes() {
        return 0;
    }
}
```

```java
@Configuration
public class DesktopScheduleRuntimeConfiguration {

    @Bean
    @ConditionalOnMissingBean(ScheduleRuntimeProperties.class)
    public ScheduleRuntimeProperties scheduleRuntimeProperties() {
        return new DesktopScheduleRuntimeProperties();
    }
}
```

- 继承关系：`DesktopScheduleRuntimeProperties extends DefaultScheduleRuntime implements ScheduleRuntimeProperties`。
- 只改个别参数时直接继承 `DefaultScheduleRuntime` 覆盖对应 getter，不要复制整套实现。
- 常用可覆盖参数：`getCleanupLeadMinutes()`（立即实例生成/下线清理提前量，默认 5 分钟）、`getDispatchBatchSize()`、`getQueueCapacity()`、`getRunPoolCoreSize()`、`getRunPoolMaxSize()`、`getStatusPollIntervalMs()`、`isDispatchEnabled()` 等，完整列表见 `ScheduleRuntimeProperties` 接口。
- 到期实例扫描间隔由配置项 `agent.schedule.dispatch-fixed-delay-ms`（默认 1000ms）控制，不属于 `ScheduleRuntimeProperties`。

## 2. 使用方式与运行约定

### 2.1 选择且仅选择一个 Starter

MySQL 应用：

```xml
<dependency>
    <groupId>cloud.changlu.agentforge</groupId>
    <artifactId>agentforge-service-schedule-mysql-spring-boot-starter</artifactId>
    <version>${revision}</version>
</dependency>
```

SQLite 应用：

```xml
<dependency>
    <groupId>cloud.changlu.agentforge</groupId>
    <artifactId>agentforge-service-schedule-sqlite-spring-boot-starter</artifactId>
    <version>${revision}</version>
</dependency>
```

禁止同时引入两个方言 starter。自动配置会检测 MySQL、SQLite 方言标记，同时存在时直接终止启动，避免相同 Mapper namespace 被重复加载。

### 2.2 实现任务执行器

`JobClient` 是自包含的执行载荷（jobId / taskId / taskType / aid / userId / 原始 `taskConf` JSON / 受理后回填的 `applicationId`），不暴露 DB POJO；Runner 自行把 taskConf 解析为自己的配置模型。Runner 应返回统一状态、执行结果和会话 ID：

```java
@Component
public class ExampleScheduleJobRunner implements ScheduleJobRunner {

    @Override
    public ScheduleJobRunResultVo run(JobClient jobClient) throws Exception {
        // 按自身任务类型解析原始 taskConf（此处以 JSON 反序列化到自己的配置模型为例）。
        ExampleTaskConf conf = parseConf(jobClient.getTaskConf());

        // 调用云端 Agent、本地 Agent 或其他任务执行能力。
        String answer = execute(conf.getAid(), jobClient.getTaskId());

        return new ScheduleJobRunResultVo(
                answer,
                jobClient.getJobId(),
                ScheduleRunState.SUCCESS
        );
    }
}
```

Runner 抛出异常或返回非 `SUCCESS` 状态时，核心模块统一将实例置为运行失败并记录错误，不需要宿主重复编写状态流转代码。

### 2.3 调度配置格式

创建任务时，`scheduleConf` 是 JSON 字符串。当前支持 Quartz Cron：

```json
{
  "scheduleType": 1,
  "cronType": 1,
  "displayType": "cron",
  "conf": "0 0/10 * * * ?"
}
```

- `scheduleType=0`：T+1 生成实例。
- `scheduleType=1`：提交后立即生成实例。
- `cronType=1`：Quartz Cron。
- `scheduleType` 字段之外，任务本身的 `scheduleType=0/1` 表示正常或冻结状态，二者语义不要混淆。

### 2.4 任务执行配置格式（taskConf）

创建/修改任务时，`taskConf` 是 JSON 字符串，与已提交周期任务的 `schedule_task_shade.task_conf` 保持同一结构。当前 Agent 类型（`task_type=1`）为 `{aid, pointDesc}`：

```json
{
  "aid": "agt_default",
  "pointDesc": "每天 9 点汇总昨日代码提交并发送到邮箱"
}
```

- `ai_agent_task_shade` 不再保留 `point_desc` 列，统一存 `task_conf`；`/api/schedule/agent-task/upsert` 请求传 `taskConf`（`aid` 仍作为索引/权限过滤列保留）。
- 服务端校验 `taskConf` 可解析且 `aid`、`pointDesc` 非空；列表/编辑回显仍返回平铺的 `pointDesc`（由 `taskConf` 派生）以及原始 `taskConf`。
- 提交调度时，`taskConf` 同步写入 `schedule_task_shade.task_conf`，执行侧 `Runner` 通过 `ScheduleTaskSupport.parseTaskConf` 解析。
- 可选字段 `modelId`、`workspaceId`：任务级指定模型与工作空间（不传则使用 Agent 默认模型/默认工作空间）。它们随 `taskConf` 存储，`ScheduleTaskVo` 回显 `modelId/workspaceId`；桌面端 Runner 会将其透传给 `ChatStreamRequest.modelId/workspaceId`。

创建任务请求示例：

```json
{
  "aid": "agt_default",
  "taskName": "每日汇总",
  "taskConf": "{\"aid\":\"agt_default\",\"pointDesc\":\"每天 9 点汇总昨日代码提交\"}",
  "scheduleType": 0,
  "scheduleConf": "{\"scheduleType\":1,\"cronType\":1,\"displayType\":\"day\",\"conf\":\"0 0 9 * * ?\"}"
}
```

### 2.5 公共接口

自动配置会注册以下 Controller：

| 路径 | 能力 |
| --- | --- |
| `POST /api/schedule/agent-task/upsert` | 新建或修改 Agent 调度任务 |
| `POST /api/schedule/agent-task/page` | 查询编辑态任务 |
| `POST /api/schedule/agent-task/delete/{id}` | 删除任务 |
| `POST /api/schedule/task/submit/{taskId}` | 提交任务并生成近期实例 |
| `POST /api/schedule/task/page` | 查询已提交周期任务 |
| `POST /api/schedule/task/offline/{id}` | 下线周期任务 |
| `POST /api/schedule/task/schedule-type/{taskId}` | 冻结或恢复任务 |
| `POST /api/schedule/job/page` | 查询调度实例 |
| `POST /api/schedule/job/rerun` | 重跑实例 |
| `GET /api/schedule/job/log/{jobId}` | 查询实例日志 |
| `POST /api/schedule/job/build-immediate/{taskId}` | 立即生成实例 |
| `POST /api/schedule/job/build-day/{taskId}` | 为指定任务生成某日实例 |
| `POST /api/schedule/job/build-day` | 为全部任务生成某日实例 |

宿主应在全局异常处理中将 `ScheduleValidationException` 映射成自己的统一错误响应。

## 3. 快速对接一：平台后端 + MySQL

### 3.1 添加依赖和数据表

平台服务只依赖 MySQL starter，并执行 MySQL 增量建表脚本：

```xml
<dependency>
    <groupId>cloud.changlu.agentforge</groupId>
    <artifactId>agentforge-service-schedule-mysql-spring-boot-starter</artifactId>
    <version>${revision}</version>
</dependency>
```

不需要再直接依赖 core、公共 starter 或 MySQL Mapper 模块。

### 3.2 提供平台 Runner

平台实现 `DefaultScheduleJobRunner`，将公共任务转换为平台 Open Agent 请求：

```java
@Component
public class DefaultScheduleJobRunner implements ScheduleJobRunner {

    private final OpenAgentApiService openAgentApiService;

    public DefaultScheduleJobRunner(OpenAgentApiService openAgentApiService) {
        this.openAgentApiService = openAgentApiService;
    }

    @Override
    public ScheduleJobRunResultVo run(JobClient jobClient) {
        // 查询任务目标，调用平台 Agent，并映射为 ScheduleRunState。
        return runPlatformAgent(jobClient);
    }
}
```

平台无需实现实例生成、队列消费、恢复和状态更新。

### 3.3 可选接入平台能力

当前平台提供以下覆盖 Bean：

- `PlatformScheduleRuntimeAdapter`：复用平台 `EnvironmentContext` 和 `ThreadPoolManager`。
- `ScheduleAgentPermissionSupport`：复用平台登录用户、Agent 所有者及协作者权限。
- `PlatformScheduleUserDirectory`：复用平台用户服务填充用户名。

平台可以继续使用现有配置：

```yaml
agent:
  schedule:
    dispatch-fixed-delay-ms: 3000
    dispatch-batch-size: 50
    cleanup-lead-minutes: 5
    queue-capacity-per-aid: 100
    run-pool-core-size-per-aid: 50
    run-pool-max-size-per-aid: 50
    run-pool-queue-capacity-per-aid: 1
    status-poll-interval-ms: 1000
    dispatch:
      enabled: true
```

### 3.4 平台接入结果

AgentForge Web 只维护 Runner 和三个薄适配器。任务 CRUD、周期构建、分发、执行状态和恢复逻辑全部来自公共模块，不应在宿主 Web 模块再复制实现。

## 4. 快速对接二：桌面后端 + SQLite

### 4.1 添加依赖和初始化数据库

桌面服务依赖 SQLite starter 和 JDBC 驱动：

```xml
<dependency>
    <groupId>cloud.changlu.agentforge</groupId>
    <artifactId>agentforge-service-schedule-sqlite-spring-boot-starter</artifactId>
    <version>${revision}</version>
</dependency>
<dependency>
    <groupId>org.xerial</groupId>
    <artifactId>sqlite-jdbc</artifactId>
</dependency>
```

配置 SQLite `DataSource`、MyBatis，并初始化五张调度表。SQLite starter 已携带 SQLite 专用 Mapper XML，但当前不会擅自创建或删除业务表。

### 4.2 提供桌面 Runner

桌面端只需要把任务交给本地 Agent：

```java
@Component
public class DesktopScheduleJobRunner implements ScheduleJobRunner {

    private final DesktopAgentFactory desktopAgentFactory;

    public DesktopScheduleJobRunner(DesktopAgentFactory desktopAgentFactory) {
        this.desktopAgentFactory = desktopAgentFactory;
    }

    @Override
    public ScheduleJobRunResultVo run(JobClient jobClient) throws Exception {
        DesktopAgentResult result = desktopAgentFactory.runScheduledTask(
                jobClient.getAid(), jobClient.getTaskId(), jobClient.getApplicationId());

        return new ScheduleJobRunResultVo(
                result.getAnswer(),
                result.getSessionId(),
                result.isSuccess() ? ScheduleRunState.SUCCESS : ScheduleRunState.MODEL_CALL_ERROR
        );
    }
}
```

具体方法名以桌面 Agent 实际接口为准，关键是最终映射成统一的 `ScheduleJobRunResultVo`。

### 4.3 使用默认单用户模式

桌面后端不声明以下 Bean 时，starter 会自动使用：

- 用户 ID 固定为 `1` 的单用户 `ScheduleAccessControl`。
- 不额外填充用户名的 `ScheduleUserDirectory`。
- `DefaultScheduleRuntime` 默认运行参数。
- JDK `ThreadPoolExecutor` 和 `ScheduledExecutorService`。

因此单用户桌面场景无需复制平台权限和线程池代码。如果以后桌面端支持多用户，只需覆盖对应接口，不修改调度核心。

如需定制运行参数（例如把清理提前量设为 0），参考 §1.5 继承 `DefaultScheduleRuntime` 并在桌面后端声明 `ScheduleRuntimeProperties` Bean。

### 4.4 最小验收流程

1. 启动桌面后端，确认六张调度表存在。
2. 调用 `/api/schedule/agent-task/upsert` 创建任务（请求携带 `taskConf`，如 `{"aid":"agt_default","pointDesc":"..."}`）。
3. 调用 `/api/schedule/task/submit/{taskId}` 提交任务。
4. 在 `/api/schedule/job/page` 中确认实例生成。
5. 等待实例到期，确认 `DesktopScheduleJobRunner` 被调用。
6. 查询 `/api/schedule/job/log/{jobId}`，确认状态、会话 ID 和结果落库。
7. 重启桌面后端，确认未完成实例能够恢复处理。

桌面端接入后也不应重新实现任务 Service 或定时扫描任务；平台和桌面的差异应限制在 Runner、数据库方言和少量宿主适配器内。

## 5. 快速打包验证最佳实践

### 5.1 一键验证脚本

模块提供统一验收脚本：

```bash
./agentforge-service/agentforge-service-backend/agentforge-service-schedule/scripts/verify-package.sh
```

依赖已经下载完成、需要在无网络环境验证时使用：

```bash
./agentforge-service/agentforge-service-backend/agentforge-service-schedule/scripts/verify-package.sh --offline
```

脚本会依次完成：

1. clean package 调度模块和 AgentForge Web 应用。
2. 执行 schedule reactor 测试。
3. 校验 DAO Jar 中恰好包含 5 份 MySQL Mapper 和 5 份 SQLite Mapper。
4. 校验 MySQL、SQLite starter 都包含公共自动配置及各自的方言配置。
5. 校验 AgentForge Web 最终包包含调度自动配置。
6. 校验重打包后的 `AutoConfiguration.imports` 没有丢失公共配置。
7. 执行 `git diff --check` 检查补丁格式。

脚本需要本机具备 JDK 17、Maven、`jar`、`unzip`、`grep` 和 Git。

### 5.2 日常开发的分级验证

仅修改 Service 或普通 Java 逻辑时，可先执行快速编译：

```bash
mvn -o -q -f pom.xml \
  -pl agentforge-service/agentforge-service-backend/agentforge-service-web \
  -am -DskipTests compile
```

修改 Mapper XML、starter POM 或自动配置时，必须执行完整脚本。此类改动即使编译成功，也可能出现 XML 未进入 Jar、方言选错或 `AutoConfiguration.imports` 在最终重打包时被覆盖的问题。

### 5.3 CI 推荐命令

CI 环境建议直接运行在线模式：

```bash
bash agentforge-service/agentforge-service-backend/agentforge-service-schedule/scripts/verify-package.sh
```

不要只对 `agentforge-service-schedule-service` 执行单模块 package。starter 的可用性取决于 DAO、Service、Web、自动配置、方言选择器及最终应用重打包结果，应该从具体数据库 starter 和至少一个真实宿主应用进行联合验证。
