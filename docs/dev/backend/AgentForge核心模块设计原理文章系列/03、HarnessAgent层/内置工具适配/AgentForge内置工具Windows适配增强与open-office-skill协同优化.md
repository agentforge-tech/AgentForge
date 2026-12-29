# AgentForge 内置工具 Windows 适配增强与 open-office-skill 协同优化

## 1. 文档定位

本文是《AgentForge 内置工具跨平台适配与 Windows 策略化改造方案》的**增量补充**，记录在提交
`6bef75c9`（第一阶段平台适配完成）之后，基于一次真实 Windows 办公会话的复盘所落地的第二轮优化。

第一批改造解决了「Windows 下工具能不能跑起来」的结构问题（平台适配器、`shellCommand`、
工具按平台过滤、`execute(executable, arguments)`）。本轮解决的是「跑起来之后体验和结果对不对」
的问题，覆盖两类：

| 归属 | 关键问题 | 对应章节 |
| --- | --- | --- |
| `agentforge-harness-agent` 本地运行时 | 控制台中文乱码、PowerShell 引号被二次解析、越界报错不回传根路径、`glob` 在 Windows 不可用、超时不可配且子进程残留 | 第 3 节 |
| `open-office-skill` | 启动器不在 PATH 导致 `office-python` 找不到、低版本 Python 被直接判死、`init.py` Windows 盘符绝对 glob 崩溃、脚本无法被 import 复用、Windows 引导文档缺失 | 第 4 节 |

---

## 2. 问题来源：一次 Windows 办公会话复盘

会话场景：Windows 10 + Python 3.8（Anaconda），用户要求生成两份各 100 行的 Excel 预算表。
最终产物正确，但过程存在明显的无效往返：共 38 条消息、19 次工具调用，其中 5 次工具结果失败。

观察到的关键事实（作为本轮改造依据）：

| 现象 | 会话证据 | 根因 |
| --- | --- | --- |
| `office-python` 命令不存在 | `CommandNotFoundException` | 启动器只写到 `%LOCALAPPDATA%\open-office-skill\bin`，从未进入 PATH |
| 连续多轮环境探测 | 依次 `Get-ChildItem` 目录、`scripts`、`py -0p`、`wheels`、`import openpyxl` | 本机 Python 3.8 与内置 `cp312` wheel 不匹配，Agent 只能逐条试 |
| PowerShell 引号被吞 | `python -c "import openpyxl, sys; print(...)"` 被解析成 `python -c import openpyxl` | `-Command` 对字符串二次解析，双引号在传递链路中丢失 |
| 中文输出全程乱码 | 多条结果 `exitCode=1 ... ` | Windows 控制台 cp936，`CommandExecutor` 固定按 UTF-8 解码且未给子进程设置 UTF-8 环境 |
| 写入路径越界返工 | `path escapes workspace: C:\Users\Administrator\Documents\...`，且此前一次 10KB 级写入被拒 | 系统提示未给出工作空间绝对路径，报错也未回传根路径 |
| 思考成本高 | 单轮 thinking 达 15154 字符（占总 thinking 57%） | 环境信息不足，在「走 Skill 还是裸写 openpyxl」之间反复权衡 |
| 质量门降级 | 放弃 `xlsx_inspect` / `xlsx_analyze`，改用自写 openpyxl 校验 | 低版本 Python 被 Skill 初始化器直接拒绝，工具链不可用 |

---

## 3. Runtime 层改造（agentforge-harness-agent）

### 3.1 命令输出编码统一与解码回退

**文件**：`.../runtime/local/command/CommandExecutor.java`

问题：`new String(output.toByteArray(), StandardCharsets.UTF_8)` 写死 UTF-8，而 Windows 控制台
默认 cp936，中文输出必然乱码；且子进程未设置任何 UTF-8 环境变量。

改造：

1. 启动子进程前注入环境变量：
   ```java
   Map<String, String> env = builder.environment();
   env.put("PYTHONUTF8", "1");
   env.put("PYTHONIOENCODING", "utf-8");
   ```
2. 新增 `static String decode(byte[] bytes)`：先用 `CodingErrorAction.REPORT` **严格**按 UTF-8 解码；
   遇 `CharacterCodingException` 时回退 GBK。既覆盖已设 UTF-8 的 Python 输出，也覆盖仍按代码页
   输出的 cmd 内建命令与系统工具。

### 3.2 PowerShell 命令传递改用 `-EncodedCommand`

**文件**：`.../runtime/local/platform/WindowsPlatformAdapter.java`

问题：`-Command <command>` 会把整串交给 PowerShell 解析，引号、分号、`$` 会被二次解释。

改造：

```java
String script = "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8;\n" + command;
String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
return Arrays.asList(shell, "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded);
```

`-EncodedCommand` 要求 UTF-16LE + Base64；前置 `[Console]::OutputEncoding` 保证 PowerShell 自身
输出也是 UTF-8。`cmd.exe` 分支保持 `/d /s /c` 不变。

### 3.3 超时可配置、超时保留部分输出、进程树清理

**文件**：`.../runtime/local/command/CommandExecutor.java`

- `CommandExecutor` 新增带超时的重载：`execute(command, timeoutMillis)`、
  `execute(executable, arguments, timeoutMillis)`；原方法委托到默认超时，保持向后兼容。
- 超时不再丢弃已读输出：在输出尾部追加
  `...[command timed out after <ms>ms; partial output above]`，便于定位卡在哪一步。
- 新增 `terminate(Process)`：Windows 下优先 `taskkill /F /T /PID <pid>` 杀死**整个进程树**
  （例如 powershell 派生的 python）；PID 通过反射调用 `Process.pid()` 获取，JDK 8 下自动回退
  `destroyForcibly()`；`cancelAll()` 与中断分支统一走该方法。

### 3.4 `bash` 工具增加可选超时参数

**文件**：`.../runtime/local/tool/windows/WindowsPlatformTools.java`、
`.../runtime/local/tool/unix/UnixPlatformTools.java`

```java
public String bash(
        @P(name = "command", value = "Shell command to execute") String command,
        @P(name = "timeout_seconds", value = "Optional timeout in seconds (default 30)",
           required = false) Integer timeoutSeconds)
```

默认 30s 对 `auto/bootstrap.cmd` 这类下载/安装命令明显不够。使用 `@P(required = false)` 让
模型按需传更长超时，未传时回退运行时默认值。

### 3.5 `glob` 下沉为跨平台通用工具

**文件**：`.../runtime/local/tool/common/LocalWorkspaceFiles.java`、
`.../runtime/local/tool/unix/UnixPlatformTools.java`、`.../runtime/local/tool/LocalRuntimeTools.java`

`glob` 的原有实现只依赖 `Files.walk` + `LogicalGlobMatcher`（纯 JDK NIO），并不依赖宿主 shell。
本轮将其从 `UnixPlatformTools` 下沉到 `LocalWorkspaceFiles`，并移除了 Unix 侧重复定义；
`WindowsPlatformAdapter.SUPPORTED_TOOLS` 加入 `LocalTool.GLOB`。`rg` 仍依赖宿主安装的 ripgrep，
Windows 第一阶段继续不注册。

> 说明：下沉后 `glob` 在 Windows 返回的逻辑路径仍是 `/` 分隔，与 `grep` 保持一致。

### 3.6 越界报错回传工作空间根路径

**文件**：`.../runtime/local/workspace/Workspace.java`

新增 `private String escapeMessage(Object path)`：

```text
path escapes workspace: <path>; workspace root is <root>
```

三处越界抛出点（`resolveForCreate` / `resolveExisting` / `resolveLexically`）统一使用。
模型无需再为「确认工作空间目录」额外发起一次 `Get-Location`。

### 3.7 系统提示补充工作空间绝对路径与宿主 shell

**文件**：`.../runtime/local/LocalRuntime.java`、`.../resources/.../local-runtime-system-prompt.txt`、
`.../runtime/local/platform/LocalPlatformAdapter.java`

- `LocalPlatformAdapter` 增加 `default String shellName()`，Unix / Windows 适配器显式返回各自 shell。
- `LocalRuntime` 调整初始化顺序（先识别平台再渲染提示），向模板注入新变量 `${shellName}`。
- 模板新增段落：明确要求使用 `${workspaceRoot}` 绝对路径、不要猜 `~/Documents` 或 `/workspace`，
  说明命令经由 `${shellName}` 执行、运行 Python 时设 `PYTHONUTF8=1`。

---

## 4. open-office-skill 侧协同优化

Runtime 侧解决「执行环境对不对」，Skill 侧解决「Agent 能不能一次找对路」。

### 4.1 修复 Windows 盘符绝对 glob 崩溃

**文件**：`auto/init.py`（`_candidate_interpreters`）

原代码：

```python
for hit in sorted(Path("/").glob(pattern.replace("\\", "/").lstrip("/")), reverse=True):
```

`pattern` 是 `C:\Users\...\Python3*\python.exe` 这类带盘符路径，`lstrip("/")` 后仍是绝对模式。
`pathlib.Path.glob` 对非相对模式会抛
`NotImplementedError: Non-relative patterns are unsupported`（已用 `PureWindowsPath` 的
`_flavour.parse_parts` 复现：`drv='C:'`、`root='\'`），即「PATH 里找不到 Python」的兜底分支在
Windows 上会直接中断初始化。

改为「基准目录 + 相对模式」：

```python
for base, relative in (
    (Path(local_app), "Programs/Python/Python3*/python.exe"),
    (Path(program_files), "Python3*/python.exe"),
    (Path("C:\\"), "Python3*/python.exe"),
):
    try:
        for hit in sorted(base.glob(relative), reverse=True):
            ...
    except OSError:
        continue
```

同时给 POSIX 侧那段 `Path("/").glob(...)` 加上 `if not is_windows():` 保护（Windows 上
`Path.home()` 带盘符，同样会触发绝对模式异常）。

### 4.2 启动器目录自动写入用户级 PATH

**文件**：`auto/init.py`（新增 `ensure_path_entry`，在 `install_launchers()` 之后调用）

这是「`office-python` 找不到」的直接修复：

- Windows：通过 `winreg` 读改写 `HKCU\Environment\Path`（用户级、无需管理员权限），已存在则跳过；
  写入后调用 `SendMessageTimeoutW(HWND_BROADCAST, WM_SETTINGCHANGE, ..., "Environment")` 广播变更；
- POSIX：向 `~/.profile` 追加 `export PATH="<bin>:$PATH"`（已存在则跳过）；
- 任何失败只返回状态字符串，**不阻断初始化**。

结果写入报告字段 `path_entry_status`（`added` / `already-present` / `failed: ...`），并在
`[QUICKSTART]` 输出中展示，同时仍保留「当前终端立即生效」的一行命令。

### 4.3 低版本 Python 能力降级分层

**文件**：`auto/init.py`、`scripts/cli/office_cli.py`

原行为：`MIN_PYTHON = (3, 10)`，`python_version_ok()` 不满足就 `return 3` 直接拒绝。
实测各 wheel 的 `Requires-Python` 与脚本语法后确认：`openpyxl / XlsxWriter / et_xmlfile / pypdf /
typing_extensions` 均支持 `>=3.8`，且全部 `scripts/**/*.py` 用 `ast.parse(feature_version=(3,8))`
校验 **0 处语法不兼容**；真正的阻塞只有 `pillow 12.3.0 (>=3.10)` 与 `lxml / python-docx /
reportlab (>=3.9)`。

改造：

- 新增常量 `DEGRADED_PURE_PYTHON = (openpyxl, XlsxWriter, et_xmlfile, pypdf, typing_extensions)`；
- 新增 `degraded_mode()` / `required_requirements()`：低版本只安装降级能力集；
- 新增 `DEGRADED_IMPORTS = ("openpyxl", "pypdf")` 与 `required_imports()`，缓存哨兵导入按能力等级选择；
- 低版本不再 `return 3`，改为打印 `[DEGRADED]` 提示后继续；因低版本 ABI 与内置 `cp312` 不匹配，
  自动置 `force_online=True` 走联网安装；
- 状态新增 `DEGRADED_CORE`（Excel/PDF 可用，Word/PPT 不可用），同样生成启动器、写 ready 缓存、
  返回退出码 0；报告新增 `degraded_python_mode` 与 `available_capabilities`；
- CLI 侧：`_quickstart()` 在 `sys.version_info[:2] < (3, 10)` 时返回
  `DEGRADED_PURE_PYTHON` / `NEED_DEGRADED_DEPS`，列出「可用 / 不可用能力」与升级提示；
  `_doctor()` 在低版本且 `openpyxl + pypdf` 可导入时状态置为 `DEGRADED_PURE_PYTHON`
  而不是 `PYTHON_RUNTIME_INCOMPLETE`。

### 4.4 启动器补充 `PYTHONIOENCODING`

**文件**：`auto/init.py`（`_windows_launcher`）

在 `set "PYTHONUTF8=1"` 之后补 `set "PYTHONIOENCODING=utf-8"`，与 Runtime 侧的编码统一形成闭环。

### 4.5 缺失平台 wheel 目录时给出显式提示

**文件**：`auto/init.py`

当 `wheels/<platform_dir>` 不存在（如 Windows ARM64 目前只有 `win-amd64`）时打印
`[WARN] 没有内置 wheels/<dir> 目录：该平台将走联网安装`，避免版本静默退化到联网安装。

### 4.6 脚本补 `__main__` 保护，使库复用真正可行

**文件**：`scripts/xlsx/create.py`、`scripts/xlsx/format.py`、`scripts/xlsx/inspect.py`、
`scripts/docx/create.py`、`scripts/docx/format.py`、`scripts/docx/replace.py`

这 6 个脚本原本在模块顶层直接 `parse_args()` 并执行，`import` 时即触发 `argparse` 退出；
而 `SKILL.md` 又鼓励「直接写 Python 复用 `scripts/` 下的库」。本轮将其执行体包进 `main()` 并加：

```python
if __name__ == "__main__":
    raise SystemExit(main())
```

命令行行为不变（CLI 仍以子进程调用脚本），但模块可被安全导入。

### 4.7 SKILL.md 引导与文档补充

**文件**：`SKILL.md`

- 新增「启动器（`office-python`）不在 PATH 时先做这一件事」：给出 `bootstrap.cmd` / 当前终端补
  PATH 的两种方式，并明确要求**不要**在命令不存在时逐个探测目录、`py -0p`、wheels 列表；
- 新增「一次把所有环境信息查清」：指向 `python scripts/common/runtime_probe.py`；
- quickstart 状态表补 `DEGRADED_PURE_PYTHON`；Python 版本表把 `< 3.10` 从「不支持」改为「降级可用」，
  并说明低版本直接使用 `xlsx_*` 工具而不是裸写 openpyxl；
- Windows 引号章节补充 `--params-file` 推荐用法；
- 新增「中文输出乱码（Windows 控制台）」小节，给出 cmd / PowerShell 的 UTF-8 环境设置。

---

## 5. 验证结果

### 5.1 Runtime（harness-agent）单测

执行模块内相关测试类（JDK 17 + Maven 离线，`-pl agentforge-framework/agentforge-harness-agent -am`）：

| 测试类 | 用例数 | 结果 |
| --- | --- | --- |
| `LocalPlatformAdapterTest` | 5 | 通过 |
| `LocalToolSetFactoryTest` | 3 | 通过 |
| `WorkspaceTest` | 3 | 通过 |
| `CommandExecutorPlatformTest` | 5 | 通过 |
| `LocalRuntimeTest` | 2 | 通过 |
| `LocalRuntimeToolsTest` | 2 | 通过 |
| 合计 | 20 | **全部通过** |

新增/调整的断言：

- `LocalPlatformAdapterTest`：校验 `shellCommand` 首元素为 `powershell.exe`、参数含 `-EncodedCommand`
  且不含 `-Command`，Base64 解码后包含 `dir` 与 `[Console]::OutputEncoding`；`supports("glob")` 为 true、
  `supports("rg")` 仍为 false。
- `CommandExecutorPlatformTest`：UTF-8 输出正确解码、GBK 字节回退解码、超时保留部分输出并标记
  `timedOut`、显式超时覆盖默认超时。
- `WorkspaceTest`：越界报错同时包含 `escapes workspace` 与工作空间根路径（覆盖
  `resolveExisting` 与 `resolveForCreate`）。
- `LocalToolSetFactoryTest`：Windows 工具集合含 `glob`、不含 `rg`；`glob` 在空目录返回 `No matches`。

### 5.2 Skill 测试

| 测试集 | 用例数 | 结果 |
| --- | --- | --- |
| `test.test_platform_support` | 71 | 通过 |
| `test.test_init_adaptive` | 22 | 通过 |

另做了以下运行时验证：

- 全部被修改的 Skill 脚本 `python3 -m py_compile` / `py_compile` 通过；
- `python3 scripts/cli/office_cli.py --tool quickstart --params '{}' --pretty` 在 Python 3.9 下返回
  `DEGRADED_PURE_PYTHON` 且给出可用/不可用能力清单；
- `--tool doctor` 在 Python 3.9 下返回 `CORE_READY`（本机已装 openpyxl）。

### 5.3 尚未在真实 Windows 上验证的项

以下改动基于代码与单元测试验证，**尚未在真实 Windows 主机上跑端到端**，建议在下一版 tag 发布前补一次

Windows 冒烟：

1. `-EncodedCommand` 在真实 PowerShell 5.1 下执行含双引号的 `python -c "..."`；
2. `taskkill /F /T /PID` 对 powershell 派生进程树的清理效果；
3. `ensure_path_entry` 写 `HKCU\Environment\Path` 后的新终端生效情况（以及 `winreg` 在受限账户下的失败回退）；
4. `DEGRADED_PURE_PYTHON` 在真实 Python 3.8 / 3.9 上联网安装 `openpyxl + pypdf` 并跑通 `xlsx_create`。

---

## 6. 收益估算

以复盘会话（38 条消息、19 次工具调用、5 次失败结果）为基线：

| 改造项 | 消除的往返 |
| --- | --- |
| 启动器自动写 PATH + SKILL「命令不存在直接 bootstrap」硬指令 | 环境探测链约 6-7 次工具调用 |
| `runtime_probe` 一条命令替代手工探测 | 3 轮目录/版本列举 |
| 系统提示注入工作空间绝对路径 + 越界报错回传根路径 | 1 次被拒写入（10KB 级）+ 1 次 `Get-Location` |
| 输出 UTF-8 统一 + 解码回退 | 2 次因乱码重跑的校验 |
| `--params-file` / `-EncodedCommand` | 1-2 次命令解析失败重试 |
| 低版本 Python 降级能力集 | 从「放弃 Skill、裸写 openpyxl」回到可用 `xlsx_*` 质量链路 |
| 进程树清理 + 可配超时 | 避免 bootstrap 被 30s 强杀后卡死/进程残留 |

预计工具调用可由 19 次压缩到 9-11 次（约 -45%），消息轮次 38 → 约 20-24；最大的一轮 15K 字符
thinking（在方案选择上反复权衡）因环境信息一次探明而基本消失；交付质量从「裸 openpyxl 自校验」
回到 `xlsx_inspect / xlsx_analyze / verify` 标准链路。

---

## 7. 后续待办（未在本轮实施）

按原方案的分阶段计划，以下仍属未完项：

1. **`rg` 参数化与 Windows 真机验证**：`UnixPlatformTools.rg` 已走 `execute(executable, arguments)`，
   但 Windows 侧仍不注册，需先确认内置 `rg.exe` 的可用性判定逻辑；
2. **权限策略平台化**（原方案第四阶段）：Windows 命令风险规则、shell wrapper 解析、fail-closed；
3. **Windows ARM64 wheel**：`init.py` 已有 `win-arm64` 目录映射但仓库尚无该目录，需补包或明确文档化；
4. **低版本 ABI 的离线 wheel**：目前 3.8/3.9 只能联网安装；若要完全离线，需要为 `cp38/cp39` 另打
   一组纯 Python wheel（体积很小）；
5. **Desktop 侧对接**：把核心层能力探测结果（`DEGRADED_CORE` / `path_entry_status`）暴露到设置页，
   替换桌面端零散的 `process.platform` 判断。

---

## 8. 本轮改动文件清单

### AgentForge（`agentforge-harness-agent`）

- `runtime/local/command/CommandExecutor.java`
- `runtime/local/platform/LocalPlatformAdapter.java`
- `runtime/local/platform/UnixPlatformAdapter.java`
- `runtime/local/platform/WindowsPlatformAdapter.java`
- `runtime/local/tool/common/LocalWorkspaceFiles.java`
- `runtime/local/tool/unix/UnixPlatformTools.java`
- `runtime/local/tool/windows/WindowsPlatformTools.java`
- `runtime/local/tool/LocalRuntimeTools.java`
- `runtime/local/workspace/Workspace.java`
- `runtime/local/LocalRuntime.java`
- `resources/.../runtime/local/local-runtime-system-prompt.txt`
- 测试：`CommandExecutorPlatformTest`、`LocalPlatformAdapterTest`、`LocalToolSetFactoryTest`、`WorkspaceTest`

### open-office-skill

- `auto/init.py`
- `scripts/cli/office_cli.py`
- `scripts/xlsx/{create,format,inspect}.py`
- `scripts/docx/{create,format,replace}.py`
- `SKILL.md`

---

## 9. 结论

第二轮改造与第一阶段（`6bef75c9`）形成互补：

- **Runtime 层**把 Windows 下的「执行语义」补齐——`-EncodedCommand` 解决引号、UTF-8 环境 + 严格解码
  回退解决乱码、`taskkill /T` 与可选超时解决长命令、`glob` 下沉让跨平台工具集合一致、越界报错回传根路径
  与系统提示注入 shell/路径信息把「猜」变成「给」。
- **Skill 层**把「引导语义」补齐——启动器自动进 PATH 并写进文档硬指令、低版本 Python 按能力分级降级、
  `init.py` 崩溃修复、脚本可 import 复用、Windows 编码与 `--params-file` 写入 SKILL.md。

两层的共同原则是：**能一次探测清楚的不要多轮试探，能由运行时统一兜底的不要让模型自己猜平台细节**。
