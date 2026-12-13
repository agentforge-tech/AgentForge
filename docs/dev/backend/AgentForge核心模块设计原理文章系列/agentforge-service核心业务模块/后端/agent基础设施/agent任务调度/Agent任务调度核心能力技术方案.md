# Agent 任务调度核心能力技术方案（V1）

> 本文为「Agent 任务调度」模块技术方案，基于**当前未提交代码**（分支 `feat_1.0.x_9`）与设计图 `绘图设计/AgentForge核心任务调度.drawio` 编写。
>
> 口径说明：本文以**代码实际实现**为准。`job_queue` 在代码中实际落表名为 `schedule_job_queue`；当前采用「入队成功即落 `INQUEUE`、stage 随管道推进」的实现（与 drawio 中 `markInQueue/markInDB/markSubmitted/markNoResource` 一致）。开发阶段无存量数据，表结构直接修改原始建表 SQL。

---

## 1. 背景

平台已具备 Agent 编排、调试、发布能力，但「按固定时间自动触发 Agent 执行」此前仍需额外开发独立服务程序，调整业务就要重新开发部署。本方案把「Agent 能力 + 定时调度能力」打通：用户创建一个专用 Agent、编写任务 Prompt、配置调度方式与 Quartz Cron、提交为周期任务即可，后续调整只需改 Prompt 或调度配置。

本方案同时解决调度模块在协作与运行层面的三类结构性问题：

1. **查询与权限割裂**：周期任务/实例页面原只按创建者视角查询与操作，`AGENT_MANAGE` 协作者无法管理协作 Agent 的调度任务。
2. **任务配置扩展性受限**：`schedule_task_shade` 以平铺列承载任务身份，与 Agent 强绑定；草稿表与发布表字段冗余，执行侧硬绑定 Agent，新增任务类型需频繁改表。
3. **调度状态与队列耦合**：实例状态机背负「入队成功」等队列中间态；内存队列无 DB 映射、不可观测；队满/资源不足靠全表重捞或无限阻塞；服务重启后执行态丢失只能复用 `RUN_FAILED`，无法区分业务失败与宕机失败。

本次代码已完成一次模块级重构：调度能力收敛为可复用的 `agentforge-service-schedule` 模块（`cloud.changlu.agentforge.service.schedule`），按 `queueResourceName` 组织资源队列，并新增 `schedule_job_queue` 队列表、`AgentRunScene` 无人值守场景、Agent Tool 定时任务能力。

---

## 2. 核心功能目标

| 序号 | 目标 | 说明 |
| --- | --- | --- |
| 1 | Agent 任务配置 | 草稿任务创建/修改/分页/删除，写入 `ai_agent_task_shade` |
| 2 | 提交为周期任务 | 草稿克隆为已发布 `schedule_task_shade`，收拢 `task_conf`、写入 `task_type` |
| 3 | 周期实例生成 | 立即生成、指定日期生成、次日 22:00 批量生成，构建结果落 `schedule_job_build_trigger` |
| 4 | 到期实例分发 | 定时扫描 `WAIT_SUBMIT` 实例，冻结校验后按资源队列入队 |
| 5 | 资源队列执行 | `queueResourceName` 维度内存队列 + 内存延迟重试 + DB 溢出 + DB 轮询，提交与执行分离 |
| 6 | 状态流转与观察 | `schedule_job.status` 生命周期 + `schedule_job_queue.stage` 队列阶段，两套状态机分离 |
| 7 | 服务重启恢复 | 按 `schedule_job_queue` 记录恢复 + 无记录实例全量兜底；宕机失败独立状态 |
| 8 | 调度查询与权限 | 周期任务/实例按「我的 Agent + `AGENT_MANAGE` 协作 Agent」范围查询与操作 |
| 9 | 重跑、冻结、下线、删除 | 终态实例重跑；冻结打标；下线/删除清理未来实例与队列记录 |
| 10 | 任务类型扩展 | `task_type` + `task_conf` + `ScheduleJobRunner#supports` 策略路由 |
| 11 | Agent 原生管理 | 通过 Agent Tool 创建/查询/修改/冻结/删除/重跑定时任务（`agent-tool` profile） |
| 12 | 无人值守执行 | 定时任务以 `SCHEDULED` 场景运行，不产生 HITL 审批中断 |

---

## 3. 核心设计方案

### 3.1 总体架构

调度模块按「配置层 → 发布层 → 实例层 → 执行层」拆分：

```
任务配置层  ai_agent_task_shade（开发台草稿：aid + point_desc 平铺）
      │ 提交：显式字段复制 + task_conf 收拢 + task_type=AGENT
      ▼
发布层      schedule_task_shade（已提交生效的周期任务）
      │ CronExpression 计算触发点
      ▼
实例层      schedule_job（周期实例）
            schedule_job_expand（运行日志/结果）
            schedule_job_build_trigger（批量构建触发记录）
      │ 1s 扫描到期 WAIT_SUBMIT 实例 → 冻结校验 → JobManager#dispatch
      ▼
执行层      schedule_job_queue（资源队列 stage 记录）
            JobManager → JobQueueDealer[queueResourceName]
                       → JobSubmitDealer → ClientProxy → JobStatusDealer
      │ 按 task_type 路由 ScheduleJobRunner
      ▼
执行结果    AgentScheduleJobRunner → Agent 运行时（chat/ask）→ 结果与状态落库
```

对应 drawio 的核心组件与维度：

- `JobManager`：按 `queueResourceName` 维护 `dealerMap`，负责分发、DB 轮询拉起、NORESOURCE 专用重提交、启动恢复路由。
- `JobQueueDealer[queueResourceName]`：主内存队列 + 内存延迟重试队列 + 消费线程 `consumeLoop` + 重试线程 `retryLoop` + 进程内去重 `inFlight`。
- `JobSubmitDealer[queueResourceName]`：提交状态机推进、Runner 路由、提交受理。
- `ClientProxy[queueResourceName]`：受理队列 `acceptQueue` + 受理消费线程 `acceptConsumeLoop` + 运行线程池 `runnerExecutor` + `executionMap`。
- `JobStatusDealer[queueResourceName]`：1s 轮询 `trackedJobMap`，推进 `RUNNING/终态/重启失败`。

资源维度：初步阶段平台无租户/集群概念，`JobManager#resolveQueueResourceName` 恒返回常量 `default`，全局仅一个 `JobQueueDealer`。后续引入集群/租户/组件时只需改资源名映射，`dealerMap` 自然按新资源名分裂，表结构与状态机不变。

> 已知取舍：按 `default` 统一后，同一 Agent 的多个到期实例可能并发执行（不再按 `aid` 天然串行）；待资源名映射落地后可按维度拆分恢复隔离。

### 3.2 核心表结构设计

#### 3.2.1 表职责总览

| 表名 | 职责 |
| --- | --- |
| `ai_agent_task_shade` | Agent 任务开发台草稿配置（任务源头） |
| `schedule_task_shade` | 已提交生效的周期任务（发布层） |
| `schedule_job` | 每一次实际待执行/执行中的周期实例 |
| `schedule_job_expand` | 实例运行日志/结果快照（重跑追加） |
| `schedule_job_build_trigger` | 某天实例批量构建的触发记录与幂等控制 |
| `schedule_job_queue` | 资源队列的 `stage` 记录（队列阶段、重试进度、资源归属） |

建表脚本：`agentforge-service/sql/increment/1.0.x/20261205000000_v1.0.x.sql`（MySQL）与 `agentforge-service/sql/sqllite/1.0.x/20261205000000_v1.0.x.sql`（SQLite）。

#### 3.2.2 `ai_agent_task_shade`（草稿表，保持平铺）

核心字段：`id`、`aid`、`task_name`、`user_id`、`point_desc`、`schedule_conf(JSON)`、`schedule_type(0正常/1冻结)`、`is_commit(0未提交/1已提交)`、`is_deleted`。

> 草稿表面向人：编辑体验、表单校验仍以 `aid + point_desc` 平铺最自然；`is_commit` 用于前端任务目录绿点回显。修改草稿会把 `is_commit` 重置为 0，需重新提交。

#### 3.2.3 `schedule_task_shade`（已提交周期任务）

删除 `point_desc` 物理列（移入 `task_conf.pointDesc`），新增 `task_type`、`task_conf`，保留 `aid` 物理冗余列。

**MySQL：**

```sql
CREATE TABLE IF NOT EXISTS `schedule_task_shade` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `task_id`       BIGINT       NOT NULL COMMENT '关联ai_agent_task_shade.id',
    `task_type`     TINYINT      NOT NULL DEFAULT 1 COMMENT '任务类型：1=Agent',
    `task_conf`     JSON         NOT NULL COMMENT '任务执行配置JSON，task_type=1时为{aid,pointDesc}',
    `aid`           VARCHAR(64)  NOT NULL COMMENT 'Agent唯一标识（task_conf.aid的可索引冗余列）',
    `task_name`     VARCHAR(100) NOT NULL COMMENT '任务名称',
    `user_id`       VARCHAR(64)  NOT NULL COMMENT '创建用户ID',
    `schedule_conf` JSON         NOT NULL COMMENT '调度配置JSON',
    `schedule_type` TINYINT      NOT NULL DEFAULT 0 COMMENT '调度状态：0正常，1冻结',
    `commit_time`   DATETIME              COMMENT '提交调度时间',
    `is_deleted`    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否，1是',
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `modify_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_schedule_task_task_id` (`task_id`, `is_deleted`),
    KEY `idx_schedule_task_aid` (`aid`, `is_deleted`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '已提交Agent周期任务';
```

`aid` 采用「一列两存」：`task_conf.aid` 是权威执行配置，`aid` 物理列是可索引投影，承担 `deleteByAid` 级联清理、`WHERE aid = ?` 权限过滤；二者由 `ScheduleTaskSupport#toScheduleTask` 同源写入。

`task_conf`（`task_type=1`）：

```json
{
  "aid": "agent_xxxx",
  "pointDesc": "请分析近45天的禅道问题并推送到钉钉群"
}
```

#### 3.2.4 `schedule_job` / `schedule_job_expand` / `schedule_job_build_trigger`

- `schedule_job`：`id`、`aid`（**保留独立列**，队列分片/查询索引依赖）、`task_id`、`user_id`、`job_id`（实例唯一 ID）、`application_id`（本次运行会话标识）、`job_name`、`cyc_time(yyyyMMddHHmmss)`、`exec_start_time`、`exec_end_time`、`status`、`is_deleted`。
- `schedule_job_expand`：`job_id`、`user_id`、`log_info`、`exec_start_time`、`exec_end_time`、`status`。运行结束时写入结果 JSON；重跑时新增一条，查询取最新。
- `schedule_job_build_trigger`：`trigger_time`、`build_status(1构建中/2成功/3失败)`、`error_msg`（截断 500）。

#### 3.2.5 `schedule_job_queue`（新增队列表）

**MySQL：**

```sql
CREATE TABLE IF NOT EXISTS `schedule_job_queue` (
    `id`                  BIGINT       NOT NULL AUTO_INCREMENT,
    `job_id`              VARCHAR(128) NOT NULL COMMENT '关联schedule_job.job_id（唯一）',
    `queue_resource_name` VARCHAR(64)  NOT NULL COMMENT '资源队列名：初步阶段统一default',
    `task_id`             BIGINT       NOT NULL COMMENT '关联schedule_task_shade.id（冗余）',
    `aid`                 VARCHAR(64)  NOT NULL COMMENT 'Agent唯一标识（级联删除/权限过滤）',
    `stage`               TINYINT      NOT NULL DEFAULT 0 COMMENT '0=DB待入队，1=INQUEUE内存队列，2=SUBMITTED已提交，3=NORESOURCE资源不足待重试',
    `retry_count`         INT          NOT NULL DEFAULT 0,
    `next_retry_time`     DATETIME              COMMENT '下次允许拉起时间（DB轮询用）',
    `is_deleted`          TINYINT      NOT NULL DEFAULT 0,
    `create_time`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `modify_time`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_schedule_job_queue_job_id` (`job_id`),
    KEY `idx_schedule_job_queue_resource_stage` (`queue_resource_name`, `stage`, `is_deleted`),
    KEY `idx_schedule_job_queue_next_retry` (`stage`, `is_deleted`, `next_retry_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '任务实例队列（资源队列stage记录）';
```

> 同一 `job_id` 只保留一条记录（唯一键 + `JobQueueSupport#markStage` UPSERT）：入队成功推进 `INQUEUE`，阶段随管道推进；出口物理删除，级联清理逻辑删除。

#### 3.2.6 配置 JSON 与枚举

`schedule_conf`（何时触发，`ScheduleConfModel`）：

```json
{
  "scheduleType": 1,
  "cronType": 1,
  "displayType": "day",
  "conf": "0 0 0 * * ?"
}
```

- `scheduleType`：`0=T+1生成`，`1=立即生成`
- `cronType`：当前仅 `1=QUARTZ`
- `displayType`：前端回显辅助字段，不参与 Cron 计算
- `conf`：最终 Quartz/Spring 六段 Cron

**`ScheduleTaskTypeEnum`**：`1=AGENT`（当前唯一实现），`2=MCP`、`3=HTTP` 编号预留未实现。

**`JobStatusEnum`（`schedule_job.status`）**：

| code | 名称 | 说明 |
| --- | --- | --- |
| 0 | WAIT_SUBMIT | 等待提交 |
| ~~1~~ | ~~ENQUEUE_SUCCESS~~ | **已移除**，code=1 不复用 |
| 2 | SUBMITTING | 提交中 |
| 3 | SUBMIT_SUCCESS | 提交成功 |
| 4 | RUNNING | 运行中 |
| 5 | RUN_SUCCESS | 运行完成（终态） |
| 6 | SUBMIT_FAILED | 提交失败（终态） |
| 7 | RUN_FAILED | 运行失败（终态） |
| 8 | FROZEN | 已冻结 |
| 9 | RUN_FAILED_SERVER_DOWN | 运行失败-服务重启（终态） |

**`JobQueueStageEnum`（`schedule_job_queue.stage`）**：

| code | 名称 | 语义 |
| --- | --- | --- |
| 0 | DB | 已落库待入队（主队列满且延迟队列满时溢出） |
| 1 | INQUEUE | 已进入内存消费队列 |
| 2 | SUBMITTED | 提交受理成功（已注册 `executionMap`） |
| 3 | NORESOURCE | 提交资源不足待重试（旁路，非失败终态） |

---

### 3.3 核心功能设计流程

#### 流程一：Agent 任务配置（创建 / 修改 / 查询 / 删除）

**创建/修改** `AiAgentTaskShadeServiceImpl#upsertTask`：

1. 校验请求（`aid`、`task_name`、`point_desc`、`schedule_conf` 必填且 Cron 合法）；
2. `ScheduleAccessControl#validateCanManageAgent` 校验可管理权限；
3. 新建：`userId=当前用户`、`schedule_type` 默认正常、`is_commit=0`，插入草稿表；
4. 修改：保留原 `userId`，`is_commit=0`（需重新提交），更新草稿。

**分页** `#pageTasks`：管理员按当前用户过滤（桌面单用户语义）；普通用户按 `listManageableAgentAids()` 过滤，空集合直接返回空页。

**删除** `#deleteTask`：逻辑删除草稿，并调用 `IScheduleTaskShadeService#deleteByAgentTaskId` 联动下线周期任务（见流程九）。

#### 流程二：提交为周期任务

```
POST /api/schedule/task/submit/{taskId}
  → ScheduleTaskController 取草稿构建提交参数
      aiAgentTaskShadeService.buildSubmitReq(taskId)   // 校验可管理权限 + buildTaskConf
  → ScheduleTaskShadeServiceImpl#submitTask(req)
      ├─ validateSubmitReq
      ├─ toScheduleTask：显式字段复制
      │     taskType=AGENT、taskConf={aid,pointDesc}、aid 同源冗余、scheduleConf、scheduleType...
      ├─ commitTime=now
      ├─ selectByTaskId：存在则 update，否则 insert
      ├─ ai_agent_task_shade.is_commit = 1
      └─ jobBuildService.buildImmediateInstances(task.id)
            仅 scheduleType=IMMEDIATE 时生成 [now+5分钟, 当日23:59:59] 实例
```

> 「提交」本质是发布调度定义，不直接执行 Agent；是否立刻生成实例由 `schedule_conf.scheduleType` 决定。

#### 流程三：周期实例构建

统一使用 `CronExpression.parse(conf)` 计算触发点，`job_id` 为无横线 UUID，`cyc_time` 为 `yyyyMMddHHmmss`。

| 场景 | 入口 | 行为 |
| --- | --- | --- |
| 立即生成 | `buildImmediateInstances(taskId)` | 仅 `IMMEDIATE`；删除并重建 `[now+cleanupLeadMinutes, 当天 23:59:59]` 实例 |
| 指定日期（单任务） | `buildTaskInstances(taskId, date, rebuild=true)` | 删除并重建目标日 `00:00:00~23:59:59` |
| 次日批量 | `ScheduleJobBuildTask`（每天 22:00）→ `buildNextDayInstances` | 目标日为次日 |
| 全局指定日期 | `buildTargetDayInstances(date)` | 删除全目标日实例后遍历所有周期任务重建 |

全局构建流程：

```
ScheduleJobBuildTask @Scheduled(cron="0 0 22 * * ?")
  → buildNextDayInstances → buildTargetDayInstances(明天)
  → schedule_job_build_trigger：复用当天失败记录或新建 BUILDING
  → deleteTargetDayInstances：以 taskId=0 调用 deleteByTaskIdAndCycTimeRange
  → 遍历 schedule_task_shade：buildTaskInstances(taskId, date, true)
        └─ rebuildJobsByRange 内按真实 taskId 精确删除目标日区间后重建
  → 成功 BUILD_SUCCESS；异常 BUILD_FAILED + error_msg(≤500)
```

#### 流程四：到期实例分发（drawio 上半部分）

```
ScheduleJobDispatchTask @Scheduled(fixedDelay=agent.schedule.dispatch-fixed-delay-ms:1000)
  → ScheduleJobServiceImpl#dispatchDueJobs
      循环分批 selectDueJobs：
        status = WAIT_SUBMIT(0)，cyc_time ∈ [now-3天, now]，batchSize=100
      → isPutQueue(job)
          查 schedule_task_shade；schedule_type=冻结 → CAS status WAIT_SUBMIT → FROZEN(8)，不入队
      → JobManager#dispatch(job)
          queueResourceName = resolveQueueResourceName(job) = "default"
          dealerMap.computeIfAbsent → JobQueueDealer
```

> 分发只捞 `WAIT_SUBMIT`。`SUBMIT_FAILED` 不再自动重捞，改由人工 `rerunJob` 重跑；入队/资源不足由进程内延迟重试与 DB 轮询兜底。

#### 流程五：资源队列入队与内存优先重试（drawio 中间部分）

```
JobQueueDealer#addQueue(job)
  ├─ inFlight.add(jobId) 失败 → 已在管道，跳过
  ├─ queue.offer(job) 成功
  │     → JobQueueSupport#markInQueue：UPSERT stage=INQUEUE(1)
  │     → 结束（status 仍 WAIT_SUBMIT）
  └─ offer 失败（主队列满）
        → retryOrPark(job, DB, "入队")
```

`retryOrPark` 统一策略：

1. `retryCount+1 > retryMaxTimes(6)` → `terminateRetry`：删队列记录 + `SUBMIT_FAILED` + expand 日志；
2. 计算 `nextRetryTime = now + backoff`，退避 `min(base * 2^(retryCount-1), max)`（默认 5s~60s）；
3. **优先内存**：`retryDelayQueue.size() < retryQueueCapacity(500)` → 放入 `DelayQueue`（不落库）；
4. **内存延迟队列也满才溢出**：
   - 入队失败 → `markDb`：`stage=DB(0)` + `retry_count/next_retry_time`；
   - 提交资源不足 → `markNoResource`：`stage=NORESOURCE(3)` + 重试信息。

`retryLoop` 到期取出 → 重新 `queue.offer`，成功 `markInQueue`，失败继续 `retryOrPark`。

#### 流程六：提交与异步执行（drawio 下半部分）

```
JobQueueDealer#consumeLoop（单消费线程）
  → queue.take()
  → JobSubmitDealer#submitJob(job)
      ├─ JobManager#buildJobClient：查 schedule_task_shade，组装 JobClient
      │     {jobId, taskId, taskType, aid, userId, cycTime, taskConf}
      ├─ resolveRunner(taskType)：找不到 → 删队列记录 + SUBMIT_FAILED + expand「暂不支持的任务类型」
      ├─ CAS status (WAIT_SUBMIT/SUBMITTING) → SUBMITTING
      ├─ ClientProxy#submit(jobClient)   // 异步受理，不等执行
      │     ├─ 创建 ClientJobExecution(SUBMITTED) + applicationId
      │     │     applicationId = "schedule_{jobId}_{yyyyMMddHHmmssSSS}"
      │     ├─ executionMap.putIfAbsent(jobId, execution)（幂等）
      │     ├─ acceptQueue.offer(jobClient)
      │     │     ├─ 成功 → 立即返回 SUBMITTED
      │     │     └─ 受理队列满 → 移除 execution，返回 NO_RESOURCE
      │     └─ 返回 ClientSubmitResult(state=SUBMITTED / NO_RESOURCE)
      ├─ NO_RESOURCE → 返回给 consumeLoop → handleNoResource → retryOrPark(NORESOURCE)
      ├─ 受理成功：
      │     ├─ 先 markSubmitted → stage=SUBMITTED(2)     // 先 stage
      │     ├─ 回写 schedule_job.application_id
      │     ├─ CAS status → SUBMIT_SUCCESS(3)            // 再 status
      │     └─ JobStatusDealer#registerSubmittedJob
      └─ 异常 → 删队列记录 + SUBMIT_FAILED + expand
  → resetRetryState（释放 inFlight / retryCounts）
```

`ClientProxy` 执行侧（与提交分离）：

```
acceptConsumeLoop（单线程）
  → acceptQueue.take()
  → submitBlocking：executionMap.get(jobId) 命中后包装 FutureTask
      → runnerExecutor.execute(task)；池满则 runnerExecutor.getQueue().put(task) 背压
  → executeJob：state=RUNNING → 按 taskType 路由 Runner → runner.run(jobClient)
      → 映射 ClientJobState（SUCCESS/FAILED）→ 记录 startTime/endTime/errorMsg/runResult
```

`JobClient` 是执行载荷契约，不暴露 DB POJO：调度框架只携带原始 `taskConf` 字符串，Runner 自行解析为自身配置模型（当前 `AgentScheduleJobRunner` 解析为 `AgentTaskConfModel`）。

#### 流程七：状态轮询与结果落库

```
JobStatusDealer（每 statusPollIntervalMs=1000ms 轮询 trackedJobMap）
  ├─ execution == null（服务重启）
  │     → CAS (SUBMITTING/SUBMIT_SUCCESS/RUNNING) → RUN_FAILED_SERVER_DOWN(9)
  │     → expand 日志："当前任务状态异常，判定为服务异常重启导致（applicationId=...）"
  │     → 删 schedule_job_queue 记录 + removeTracked
  ├─ execution running → CAS SUBMIT_SUCCESS → RUNNING(4) + exec_start_time
  ├─ SUCCESS 终态 → CAS RUNNING → RUN_SUCCESS(5)
  │     → expand.log_info = JSON(runResult)（含 res / sessionId）
  ├─ FAILED 终态 → CAS RUNNING → RUN_FAILED(7) + errorMsg
  └─ 终态统一：删除 schedule_job_queue 记录 + 从 trackedJobMap/executionMap 移除
```

运行结果查看：实例开始/结束时间均非空时，`GET /api/schedule/job/log/{jobId}` 从 `schedule_job_expand` 取最新 `log_info`，前端解析 `res` 以 Markdown 渲染，`sessionId` 以卡片展示。

#### 流程八：容量不足重试与 DB 轮询拉起

`JobManager` 启动两个单线程轮询（`@PostConstruct`，`dbRescanIntervalMs=2000`）：

1. **DB 轮询** `rescanPendingQueue`：
   - 捞 `stage=DB(0)` 且 `next_retry_time <= now`，按到期时间升序、`dispatchBatchSize` 批量；
   - 查 `schedule_job`（不存在则删记录）；
   - `dealer.recoverToQueue(job)`：已在内存管道则删 DB 记录；否则重新入队，成功推进 `INQUEUE`，失败继续延迟/溢出。
2. **NORESOURCE 专用轮询** `rescanNoResourceQueue`：
   - 捞 `stage=NORESOURCE(3)` 且到期记录；
   - `dealer.resubmitNoResource(job, retryCount)` **直接重提交，不重新入队**；
   - 仍无资源 → `retryCount+1`，超限终止（删记录 + `SUBMIT_FAILED`），否则更新 `NORESOURCE + next_retry_time`。

`stage` 流转规则（`JobQueueSupport#markStage`）：

- 通用推进来源 `DB / INQUEUE / NORESOURCE`，可推进到 `DB / NORESOURCE / SUBMITTED`；
- `INQUEUE` 只允许从 `DB / NORESOURCE` 推进，避免把已 `SUBMITTED` 记录回退；
- 记录已存在但未命中来源集合时，不覆盖阶段，仅刷新 `retry_count/next_retry_time`。

#### 流程九：下线 / 冻结 / 重跑 / 删除

- **冻结/恢复**：`updateScheduleTypeByAgentTaskId` 同步更新 `ai_agent_task_shade` 与 `schedule_task_shade` 的 `schedule_type`；冻结只在实例被分发捞起时检查并置 `FROZEN`，不会回刷已入队实例。
- **下线周期任务** `offlineTask`：逻辑删除 `schedule_task_shade`，删除当天未来实例 `[now+cleanupLeadMinutes, 23:59:59]`，删除该任务队列记录，草稿 `is_commit=0`。
- **重跑** `rerunJob`：仅 `runSuccess/runFailed/runFailedServerDown/frozen` 可重跑；新增一条 `schedule_job_expand`，主实例 `resetForRerun` 为 `WAIT_SUBMIT` 并清空开始/结束时间，等待下一轮分发。
- **删除 Agent 任务** `deleteTask`：删除草稿 + 联动下线周期任务。
- **删除 Agent 真删** `deleteByAid`：逻辑删除周期任务、周期实例、队列记录，再删除草稿。

#### 流程十：调度查询范围与权限

调度三页（Agent 任务配置、周期任务、周期实例）统一为「调度管理视角」：

| 页面 | 查询范围 |
| --- | --- |
| Agent 任务配置 | 我的 Agent + 我具备 `AGENT_MANAGE` 的协作 Agent |
| 周期任务 | 同上 |
| 周期实例 | 同上 |

实现方式：

- 通过宿主适配接口 `ScheduleAccessControl` 获取当前用户、是否桌面单用户/管理员、可管理 Agent aid 集合，并在操作前 `validateCanManageAgent`；
- 非管理员：`listManageableAgentAids()` 为空直接返回空页，否则 `query.setAids(...)`；
- 管理员：按当前用户过滤（桌面单用户默认 `userId=1`；平台可覆盖适配器实现）；
- 调度看板 `job-queue`：非管理员按可管理 aid 集合过滤，管理员全量；
- `AGENT_READ`、`AGENT_EDIT` 默认不纳入周期任务管理范围（调度属运行管理能力）。

#### 流程十一：Agent 原生定时任务能力（agent-tool 子模块）

`agentforge-service-schedule-agent-tool` 在 `-Dagentforge.schedule.agent-tool=true` profile 下参与构建，向 Agent 暴露 8 个 Tool：

| Tool | 能力 |
| --- | --- |
| `list_schedule_tasks` | 查询当前 Agent 任务（先查询再解析唯一 taskId） |
| `create_schedule_task` | 创建并提交生效 |
| `update_schedule_task` | PATCH 更新并重新提交（`expectedModifyTime` 乐观锁） |
| `set_schedule_task_state` | 冻结/恢复 |
| `delete_schedule_task` | 删除 |
| `list_schedule_runs` | 查询实例（状态/周期时间/分页） |
| `rerun_schedule_run` | 异步重跑 |
| `get_schedule_run_result` | 查询运行结果（长度受限） |

设计要点：

- `ScheduleManagementTool` 只声明 Tool 名称、参数 Schema 与语义，业务委托 `ScheduleToolFacade`，**不绕过现有 Service**（权限、事务、校验保持一致）；
- 用户/Agent 身份来自服务端可信 `ScheduleAgentToolContext`，不接受模型参数传入 `aid/userId`；
- 写操作统一声明 `PermissionBehavior.ASK`，进入平台审批链路；Facade 在审批后再次校验归属与版本（`SCHEDULE_CONFLICT`）；
- `ScheduleExpressionCompiler` 将受控周期（ONCE/DAILY/WEEKLY/MONTHLY/CRON）编译为现有 `schedule_conf`，自定义 Cron 限 Spring 六段且最小间隔 5 分钟；
- `ScheduleToolTransactionService` 收口写操作事务边界（Tool/Facade 为非 Spring 代理对象）。

#### 流程十二：无人值守执行场景

`AgentRunScene` 区分交互式与无人值守：

- `INTERACTIVE(1)`：可产生 HITL 审批中断；
- `SCHEDULED(2)`：定时任务无人值守，`ReActAgentFactory` 使用 `PermissionMode.BYPASS`，仅显式 ALLOW 放行、其余拒绝，不产生等待人工的审批中断；
- `AbstractAgentManager#buildAgentKey` 对无人值守实例追加 `::unattended`，避免与交互式实例复用缓存。

`AgentScheduleJobRunner` 以 `scene=SCHEDULED` 初始化 Agent，并从 `applicationId` 拆出 `memoryId`（会话维度 `schedule_{jobId}`）与 `executionId`（单次执行维度）分别作为 `sessionId/executionId`，保证 trace 与调度记录可关联。

---

### 3.4 状态机与记录生命周期

**`schedule_job.status`（实例生命周期）**

```
                   ┌──────────── FROZEN(8) ────────────┐
                   │ (分发时任务冻结)                  │ (rerun)
WAIT_SUBMIT(0) ──→ SUBMITTING(2) ──→ SUBMIT_SUCCESS(3) ──→ RUNNING(4) ──→ RUN_SUCCESS(5)
   ▲    ▲              │                                      │
   │    │              └──→ SUBMIT_FAILED(6)                  ├──→ RUN_FAILED(7)
   │    │                                                     └──→ RUN_FAILED_SERVER_DOWN(9)
   │    └──────────── retryOrPark 超限 / NO_RESOURCE 超限 ──────────────┘
   └──────────────────────── rerunJob（终态/冻结）──────────────────────┘
```

**`schedule_job_queue.stage`（队列阶段）**

```
offer成功         提交受理成功            运行终态 / 宕机 / 提交真正失败
  → INQUEUE(1) ──→ SUBMITTED(2) ──→ 物理删除（回到“无记录”）

主队列满
  → 内存 retryDelayQueue（满）
      ├─ 入队失败 → DB(0) ── DB轮询 ──→ INQUEUE
      └─ 资源不足 → NORESOURCE(3) ── 专用轮询直接重提交 → SUBMITTED
```

**`schedule_job_queue` 记录时机（当前实现）**

| 时机 | stage | 说明 |
| --- | --- | --- |
| 入队成功 | `INQUEUE(1)` | UPSERT 记录 |
| 入队失败且延迟队列满 | `DB(0)` | 写 `next_retry_time`，等 DB 轮询 |
| 提交资源不足且延迟队列满 | `NORESOURCE(3)` | 写重试进度，等专用轮询直接重提交 |
| 提交受理成功 | `SUBMITTED(2)` | 先 stage 后 status，用于宕机判定/观测 |
| 运行终态 / 宕机 / 提交真正失败 | 物理删除 | 历史由 `schedule_job + schedule_job_expand` 承载 |
| Agent/任务级联清理 | 逻辑删除 | `deleteByAid / deleteByTaskId` |

**一致性约束**：提交受理成功时**先 `markSubmitted` 再 CAS `SUBMIT_SUCCESS`**。若反序，宕机窗口内会出现 `status=SUBMIT_SUCCESS` 但 `stage` 仍为 `INQUEUE`，恢复时按未提交重新入队，而 `submitJob` 的 CAS 来源不含 `SUBMIT_SUCCESS`，实例会卡死。

---

### 3.5 服务重启恢复

入口 `ScheduleJobRecoverTask`（`ApplicationRunner`，启动执行一次），两步均以 `jobId` 为口径，`inFlight` 去重：

**第一步：按 `schedule_job_queue` 记录恢复**

| 记录 stage | 重启时 status | 恢复动作 | 结果 |
| --- | --- | --- | --- |
| `DB(0)` / `INQUEUE(1)` | WAIT_SUBMIT / SUBMITTING | `recoverToQueue` 重新入内存队列 | 正常重新提交 |
| `NORESOURCE(3)` | SUBMITTING | `resubmitNoResource` 直接重提交 | 重启后资源充足，通常立即成功 |
| `SUBMITTED(2)` | SUBMITTING / SUBMIT_SUCCESS / RUNNING | `registerRecoveredJob` 注册轮询 | `execution==null` → `RUN_FAILED_SERVER_DOWN(9)` + 删记录 |

**第二步：全量兜底**

捞取 `status IN (WAIT_SUBMIT, SUBMITTING)` 且 `cyc_time <= now` 的实例，已有队列记录者跳过，其余重新入队。原因是内存主队列与延迟重试队列重启即丢，这些实例没有 DB 记录可依；不能只依赖 `dispatchDueJobs`（其受近 3 天窗口限制）。

---

### 3.6 运行时参数（`DefaultScheduleRuntime`）

| 参数 | 默认 | 说明 |
| --- | --- | --- |
| `queueCapacity` | 1000 | 资源队列主内存队列（drawio `submitQueue`） |
| `retryQueueCapacity` | 500 | 内存延迟重试队列（drawio `retrySubmitQueue`），超出溢出落库 |
| `submitQueueCapacity` | 100 | `ClientProxy` 受理队列容量（NORESOURCE 判定阈值） |
| `runPoolCoreSize` / `runPoolMaxSize` | 50 / 50 | 运行线程池核心/最大线程数 |
| `runPoolQueueCapacity` | 1 | 运行线程池等待队列 |
| `retryBaseDelayMs` / `retryMaxDelayMs` | 5000 / 60000 | 指数退避基础/上限 |
| `retryMaxTimes` | 6 | 超过则终止重试（删记录 + SUBMIT_FAILED） |
| `dbRescanIntervalMs` | 2000 | DB/NORESOURCE 轮询间隔 |
| `statusPollIntervalMs` | 1000 | 状态轮询间隔 |
| `cleanupLeadMinutes` | 5 | 立即生成/清理未来实例的提前量（分钟） |
| `dispatchBatchSize` | 100 | 分发/轮询批量 |
| `dispatchEnabled` | true | 分发开关 |
| `queueDepthLimitPerResource` | 0 | 队列深度限流（预留，当前仅统计观测） |

---

### 3.7 实施状态与取舍

- 已完成：`task_conf/task_type` 改造、`schedule_job_queue` 表、双状态机拆分、资源队列 + 内存延迟重试 + DB 溢出 + DB/NORESOURCE 轮询、启动恢复、`JobClient` 载荷统一、`ClientProxy` 异步受理、`applicationId` 组合、`RUN_FAILED_SERVER_DOWN`、调度看板、Agent Tool 能力、无人值守场景。
- 已知取舍：
  - 资源队列初步统一 `default`，同一 Agent 可能并发执行；后续按资源名映射拆分恢复隔离；
  - `NORESOURCE` 直接重提交不重新入队，避免重复走消费队列；
  - 内存延迟队列重启即丢，由启动恢复（队列记录 + 状态兜底）重建；
  - 提交前冻结复查未纳入阶段一（冻结仅在分发捞起时判断）；
  - `buildTargetDayInstances` 的全局预删除以 `taskId=0` 调用 `deleteByTaskIdAndCycTimeRange`，而 Mapper 始终按 `task_id` 精确匹配，该预删除实际不命中业务任务；目标日实例由后续 `buildTaskInstances(taskId, date, true)` 按真实任务 ID 删除重建，功能结果不受影响，但全局预删除语句可视为冗余，后续可清理或补充“全部任务”分支。

---

## 4. 核心代码实现入口

### 4.1 后端 Controller（`agentforge-service-schedule-web`）

- Agent 任务：`.../schedule/web/ScheduleAgentTaskController.java`
- 周期任务：`.../schedule/web/ScheduleTaskController.java`
- 周期实例：`.../schedule/web/ScheduleJobController.java`
- 调度看板：`.../schedule/web/ScheduleJobQueueController.java`

### 4.2 后端 Service（`agentforge-service-schedule-service`）

- 草稿任务：`IScheduleAgentTaskShadeService` / `AiAgentTaskShadeServiceImpl`（`upsertTask`、`pageTasks`、`deleteTask`、`buildSubmitReq`）
- 周期任务：`IScheduleTaskShadeService` / `ScheduleTaskShadeServiceImpl`（`submitTask`、`offlineTask`、`updateScheduleTypeByAgentTaskId`、`deleteByAgentTaskId`、`deleteByAid`）
- 周期实例：`IScheduleJobService` / `ScheduleJobServiceImpl`（`dispatchDueJobs`、`pageJobs`、`getJobDetail`、`rerunJob`、`getJobLogInfo`）
- 实例构建：`IJobBuildService` / `JobBuildServiceImpl`（`buildImmediateInstances`、`buildTaskInstances`、`buildNextDayInstances`、`buildTargetDayInstances`）
- 队列查询：`IScheduleJobQueueService` / `ScheduleJobQueueServiceImpl`（`pageJobQueues`、`summarizeJobQueues`）
- 公共支撑：`ScheduleTaskSupport`（`buildTaskConf`、`parseTaskConf`、`toScheduleTask`、`toTaskVo`）

### 4.3 调度执行核心（`.../schedule/core/`）

- `JobManager`：资源队列路由、`buildJobClient`、`resolveRunner`、`resolveQueueResourceName`、DB 轮询 `rescanPendingQueue`、NORESOURCE 轮询 `rescanNoResourceQueue`、恢复路由
- `JobQueueDealer`：`addQueue`、`recoverToQueue`、`resubmitNoResource`、`retryOrPark`、`consumeLoop`、`retryLoop`
- `JobSubmitDealer`：`submitJob`（Runner 路由、状态 CAS、受理、`markSubmitted`、注册轮询）
- `ClientProxy`：`submit`（异步受理）、`acceptConsumeLoop`、`submitBlocking`、`executeJob`、`executionMap`
- `JobStatusDealer`：`registerSubmittedJob`、`monitorTrackedJob`、`handleServerDown`
- `ScheduleJobLogSupport`：`updateJobStatus`、`updateJobStatusAndExpandLog`、`updateApplicationId`
- `JobQueueSupport`：`markInQueue`、`markDb`、`markNoResource`、`markSubmitted`、`listDueDbForRescan`、`listDueNoResourceForRescan`

### 4.4 执行器与载荷

- 接口：`.../schedule/service/ScheduleJobRunner.java`（`supports(taskType)` + `run(JobClient)`）
- 载荷：`.../schedule/domain/vo/JobClient.java`
- Agent 实现：`agentforge-service-web/src/main/java/.../modules/schedule/AgentScheduleJobRunner.java`
- 标识工具：`.../schedule/utils/ScheduleJobUtils.java`（`buildApplicationId`、`parseMemoryId`、`parseExecutionId`）

### 4.5 定时任务

- `ScheduleJobBuildTask`：每天 22:00 次日实例批量构建
- `ScheduleJobDispatchTask`：秒级分发（`agent.schedule.dispatch-fixed-delay-ms`，默认 1s）
- `ScheduleJobRecoverTask`：启动恢复（队列记录 + 全量兜底）

### 4.6 枚举 / 模型 / 查询

- 枚举：`JobStatusEnum`、`JobQueueStageEnum`、`ScheduleTaskTypeEnum`、`ScheduleTaskStatusEnum`、`ScheduleTypeEnum`、`ScheduleCronTypeEnum`、`ScheduleBuildStatusEnum`、`ScheduleRunState`
- 模型：`ScheduleConfModel`、`AgentTaskConfModel`、`JobClient`、`ClientJobExecution`（内部）
- 请求/VO：`ScheduleTaskUpsertReq`、`ScheduleTaskSubmitReq`、`ScheduleTaskPageReq`、`ScheduleJobPageReq`、`ScheduleJobQueuePageReq`、`ScheduleJobQueueSummaryDto`

### 4.7 DAO / Mapper

- Mapper：`.../schedule/dao/`（`AiAgentTaskShadeMapper`、`ScheduleTaskShadeMapper`、`ScheduleJobMapper`、`ScheduleJobExpandMapper`、`ScheduleJobBuildTriggerMapper`、`ScheduleJobQueueMapper`）
- XML：`.../resources/mapper/schedule/`（MySQL）与 `.../resources/sqlliteMapper/schedule/`（SQLite）
- 建表 SQL：`agentforge-service/sql/increment/1.0.x/20261205000000_v1.0.x.sql`、`agentforge-service/sql/sqllite/1.0.x/20261205000000_v1.0.x.sql`

### 4.8 自动配置与扩展点

- `ScheduleRuntimeAutoConfiguration`（`agentforge-service-schedule-spring-boot-autoconfigure`）：注册 JobManager、Service、Controller、三个定时任务，并提供默认 `ScheduleJobRunner`、`ScheduleAccessControl`、`ScheduleUserDirectory`、`ScheduleRuntimeProperties`、`ScheduleExecutorProvider`（均 `@ConditionalOnMissingBean`）。
- 宿主扩展点：`ScheduleJobRunner`（必需）、`ScheduleAccessControl`、`ScheduleUserDirectory`、`ScheduleRuntimeProperties`、`ScheduleExecutorProvider`。

### 4.9 Agent Tool（`agentforge-service-schedule-agent-tool`）

- `ScheduleManagementTool`、`ScheduleToolFacade`、`ScheduleExpressionCompiler`、`ScheduleToolTransactionService`、`ScheduleAgentCapabilityFactory`
- 上下文：`ScheduleAgentToolContext`、`ScheduleToolPrincipal`
- 审批：`agent/approval/`（创建、更新、删除、重跑、状态变更 Formatter）
- 启用：Maven profile `-Dagentforge.schedule.agent-tool=true`

### 4.10 Agent 运行时场景接入

- `AgentRunScene`（`SCHEDULED` 无人值守）
- `ReActAgentFactory`（无人值守使用 `PermissionMode.BYPASS`）
- `AbstractAgentManager`（无人值守缓存键 `::unattended`）
- `AgentInitContext`（新增 `scene` 字段）

### 4.11 前端

- 页面：`agentforge-service-ui/src/pages/schedule/`（`AgentTaskPage.vue`、`CycleTaskPage.vue`、`CycleInstancePage.vue`、`JobQueuePage.vue`、`QuartzCronBuilder.vue`、`SchedulePageFrame.vue`、`scheduleSupport.js`）
- API：`agentforge-service-ui/src/api/schedule.js`
- 路由：`agentforge-service-ui/src/router/index.js`（`/schedule/agent-task`、`/schedule/cycle-task`、`/schedule/cycle-instance`、`/schedule/job-queue`）

### 4.12 核心接口清单

| 接口 | 路径 | 说明 |
| --- | --- | --- |
| 新建/修改 Agent 任务 | `POST /api/schedule/agent-task/upsert` | 返回草稿 id |
| 分页查询 Agent 任务 | `POST /api/schedule/agent-task/page` | 调度管理视角 |
| 删除 Agent 任务 | `POST /api/schedule/agent-task/delete/{id}` | 联动下线周期任务 |
| 提交任务并生效 | `POST /api/schedule/task/submit/{taskId}` | 返回立即生成实例数 |
| 分页查询周期任务 | `POST /api/schedule/task/page` | |
| 下线周期任务 | `POST /api/schedule/task/offline/{id}` | |
| 冻结/恢复 | `POST /api/schedule/task/schedule-type/{taskId}?scheduleType=` | 0 正常 / 1 冻结 |
| 分页查询周期实例 | `POST /api/schedule/job/page` | aid/taskId/状态/时间 |
| 实例详情 | `GET /api/schedule/job/detail/{id}` | |
| 重跑实例 | `POST /api/schedule/job/rerun` | 仅终态/冻结 |
| 实例运行日志 | `GET /api/schedule/job/log/{jobId}` | 返回 `res`/`sessionId` |
| 立即生成实例 | `POST /api/schedule/job/build-immediate/{taskId}` | |
| 单任务生成指定日实例 | `POST /api/schedule/job/build-day/{taskId}?date=yyyy-MM-dd` | |
| 全局生成指定日实例 | `POST /api/schedule/job/build-day?date=yyyy-MM-dd` | |
| 调度看板分页 | `POST /api/schedule/job-queue/page` | 按 stage/资源名/任务查询 |
| 调度看板汇总 | `POST /api/schedule/job-queue/summary` | 按资源队列统计各 stage 数量 |

---

## 5. 排查建议

出现「提交了没执行 / 实例没生成 / 状态卡住」时按序排查：

1. `ai_agent_task_shade.schedule_conf` 是否正确，`is_commit` 是否置 1；
2. `schedule_task_shade` 是否克隆成功，`task_id/task_type/task_conf/aid` 是否一致；
3. `schedule_job` 是否已生成目标实例（`status=0`、`cyc_time` 是否在分发窗口）；
4. `ScheduleJobBuildTask` / `ScheduleJobDispatchTask` 是否正常触发（构建触发表状态、分发开关）；
5. `schedule_job_queue` 是否有记录，`stage` 处于 `DB/NORESOURCE/INQUEUE/SUBMITTED` 哪一阶段；
6. `JobQueueDealer` 主队列/延迟队列是否拥塞，`retry_count/next_retry_time` 是否持续增长；
7. `ClientProxy.acceptQueue` 是否满（`NORESOURCE` 判定），运行线程池是否打满；
8. `JobStatusDealer` 是否轮询到状态；`execution==null` 会置 `RUN_FAILED_SERVER_DOWN`；
9. `schedule_job_expand.log_info` 是否记录了失败原因或运行结果。
