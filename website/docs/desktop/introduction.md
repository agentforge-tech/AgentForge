---
title: AgentForge Desktop
sidebar_label: Desktop 介绍
description: 面向 macOS 与 Windows 的本地优先 AI Agent 工作台：安装即用、数据本地、真实执行，可搭配后台模型网关统一管理
sidebar_position: 1
displayed_sidebar: desktopSidebar
---

# AgentForge Desktop

AgentForge Desktop 是一款面向 macOS 与 Windows 的**本地优先 AI Agent 工作台**：安装一个应用，就能直接与 Agent 对话、执行真实任务，无需打开终端、无需配置 JDK，也不需要数据库。

它的背后还可以配套一套**后台模型网关**，为团队统一发放内置模型、管理账号与积分、控制成本。

> 开源地址：[https://github.com/agentforge-tech/AgentForge-Desktop](https://github.com/agentforge-tech/AgentForge-Desktop)

## 1. 为什么需要它

多数 Agent 框架默认你需要一台服务器、一个数据库和随时待命的开发者。AgentForge Desktop 反过来做：**整套运行时都跑在你自己的机器上**。

| 你可能遇到的困扰 | AgentForge-Desktop 的解法 |
| --- | --- |
| 想用 Agent，但不想搭服务器、装环境 | 安装即用：内置后端 JAR 与 JRE 运行时，Electron 自动拉起 |
| 数据放在云端不放心 | 本地优先：会话、记忆、配置全部留在本机 `~/.agentforge-desktop` |
| 聊天式 AI 只能「说」不能「做」 | 真正的 Agent 循环：流式推理、工具调用、读写本地文件、执行命令 |
| 团队每人各自配 API Key，成本失控 | 后台模型网关：统一发模型、按账号积分计量扣费、用量可查 |
| Agent 乱执行命令，心里没底 | 权限与审批：危险命令先审批、执行过程可随时停止 |

## 2. 两大组成部分

产品由两个可独立使用、又可协同配合的部分组成：

```text
┌─────────────────────────────────┐      ┌─────────────────────────────────┐
│  第一部分：本地工作台              │      │  第二部分：后台模型网关            │
│  （每个用户装在自己电脑上）          │      │  （部署在服务器，管理员使用）        │
│                                 │      │                                 │
│  · 与 Agent 对话、执行任务         │ ───► │  · 统一接入各 AI 模型渠道          │
│  · 会话 / 工作空间 / 技能 / 定时任务 │ 调用 │  · 账号、积分、用量管理            │
│  · 本地模型 或 平台内置模型         │      │  · OpenAI 兼容网关统一转发         │
└─────────────────────────────────┘      └─────────────────────────────────┘
```

**本地工作台实景**（用户日常操作的主界面：左侧任务与空间，右侧对话详情）：

![本地工作台主界面](/img/desktop/workbench-home.png)

**后台管理实景**（管理员看到的统一数据看板）：

![后台使用数据看板](/img/desktop/manage-dashboard.png)

## 3. 典型使用场景

| 场景 | 你会用到什么 |
| --- | --- |
| 个人开发者日常：让 Agent 读代码、改代码、跑测试 | 工作台 + 工作空间（绑定项目目录） |
| 反复出现的日常事务：每天早上的资讯简报、每周的数据汇总 | 定时任务 |
| 想让 Agent 按自己团队的操作规范干活 | Skill（技能） |
| 团队统一采购模型、控制每人用量 | 后台模型网关 + 积分管理 |
| 已经有 OpenAI 兼容的内部服务想接入平台模型 | 网关 OpenAI 兼容接口 |

## 4. 文档导读

| 文档 | 内容 |
| --- | --- |
| [安装与首次使用](./quick-start) | 环境要求、首次启动流程、本地数据目录说明 |
| [与 Agent 对话](./workbench/chat) | 基本对话、执行可视化、追加对话、计划栏与上下文、右侧预览 |
| [工作空间](./workspaces-tasks/workspace) | 绑定项目目录、文件夹导入、按空间分组管理会话 |
| [任务看板与定时任务](./workspaces-tasks/task-board) | 多任务并行管理、让 Agent 按周期自动干活 |
| [技能、资源与安全](./workbench/skills) | Skill 导入、本地多模态资源、权限审批 |
| [后台模型网关](./gateway/overview) | 团队统一模型发放、积分计量、OpenAI 兼容接入 |

---

> 📄 本文档改编自 AgentForge-Desktop 仓库的产品文档手册（用户版），原始版本见 [GitHub 仓库 `docs/` 目录](https://github.com/agentforge-tech/AgentForge-Desktop)。
