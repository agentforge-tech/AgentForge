# AgentForge 内置工具跨平台适配与 Windows 策略化改造方案

## 1. 文档目的

本文针对 `HarnessAgent` 本地运行时中的内置工具，说明当前 macOS / Windows 适配现状，并提出一次位于 **AgentForge 核心实现层** 的平台策略化改造方案。

本次改造不建议继续由 `AgentForge-Desktop` 通过零散的 `process.platform` 判断进行补丁式适配。内置工具真正执行命令、解析路径和处理搜索模式的代码位于核心框架 `agentforge-harness-agent`，平台差异也应由核心框架统一抽象、统一测试、统一维护。

核心目标：

- 根据当前 JVM 所在操作系统加载对应的本地执行策略；
- macOS / Linux 与 Windows 的 shell、命令参数、路径匹配、命令转义分别维护；
- 上层 `HarnessAgent` 的工具协议保持稳定，`LocalRuntimeTools` 按平台组装真实可用的工具集合；
- 桌面端只负责传递必要配置，不再自行拼装平台执行细节；
- 后续增加 Linux、WSL 或其他本地运行环境时，可以新增策略实现而不是继续堆积条件分支。

本文以 JDK 8 为实现基线。

---

## 2. 当前实现与问题结论

### 2.1 当前核心模块结构

当前本地运行时的核心结构如下：

```text
HarnessAgent
    └── LocalRuntime
            ├── LocalRuntimeOptions
            ├── Workspace
            ├── LocalRuntimeTools
            └── CommandExecutor
```

核心工具由 `LocalRuntimeTools` 提供：

| 工具 | 当前实现 | Windows 状态 |
| --- | --- | --- |
| `read` | `Files.readAllLines` | 基本可用 |
| `write` | `Files.write` | 基本可用 |
| `edit` | Java 字符串替换 + `Files.write` | 基本可用 |
| `grep` | `Files.walk` + Java 正则 | 基本可用 |
| `glob` | `PathMatcher("glob:" + pattern)` | 存在路径分隔符兼容风险 |
| `rg` | 拼接命令后交给 `CommandExecutor` | 当前不可用 |
| `bash` | 原样交给 `CommandExecutor` | 当前不可用 |

### 2.2 `bash` 与 `rg` 当前不可用的根因

当前 `LocalRuntimeOptions` 的默认 shell 是：

```java
this.shell = isBlank(builder.shell) ? "/bin/sh" : builder.shell;
```

当前 `CommandExecutor` 固定使用：

```java
new ProcessBuilder(options.shell(), "-lc", command)
```

这套实现隐含了 Unix shell 语义：

- shell 可执行文件是 `/bin/sh`；
- 命令参数使用 `-l`、`-c`；
- 命令字符串使用 POSIX shell 语法；
- 单引号、管道、环境变量和命令分隔符都按 POSIX 规则解释。

Windows 默认不存在 `/bin/sh`。即使将 shell 简单替换成 `cmd.exe` 或 `powershell.exe`，`-lc` 也仍然不正确：

| Shell | 正确调用方式 |
| --- | --- |
| `/bin/sh`、`bash`、`zsh` | `shell -lc command` |
| `cmd.exe` | `cmd.exe /d /s /c command` |
| PowerShell | `powershell.exe -NoProfile -NonInteractive -Command command` |

因此，问题不只是“选择哪个 shell”，而是 **shell 可执行文件、参数前缀、命令转义、环境变量和输出编码必须作为一个整体进行适配**。

### 2.3 `glob` 的 Windows 兼容风险

当前 `glob` 实现的关键逻辑是：

```java
Path relative = workspace.root().relativize(file);
if (Files.isRegularFile(file) && matcher.matches(relative)) {
    matches.add(relative.toString());
}
```

Windows 默认文件系统返回的相对路径通常是：

```text
src\\main\\java\\Demo.java
```

而模型和工具描述通常传入：

```text
**/*.java
```

`PathMatcher("glob:" + pattern)` 由默认文件系统解释，`/` 与 `\\` 的匹配语义可能不一致，导致文件实际存在但 `glob` 返回空结果。

这不是简单修改工具描述就能稳定解决的问题。工具内部应建立统一的逻辑路径表示：

- 文件系统内部继续使用 `Path`；
- 工具匹配和返回结果统一使用 `/` 作为逻辑分隔符；
- Windows 的 `Path` 在进入匹配器之前转换成逻辑路径字符串。

### 2.4 桌面端现有适配无法替代核心适配

`AgentForge-Desktop` 已经做了以下工作：

- Windows 使用 `java.exe`；
- Windows x64 安装包和 JRE 准备；
- 内置 `rg.exe` 资源；
- Windows 任务栏闪烁提醒；
- Windows 盘符路径的部分前端处理；
- Electron 子进程 `windowsHide`。

但桌面端当前对 shell 的处理存在关键限制：

- Windows 下不注入 Unix shell 包装脚本；
- 核心层仍然默认 `/bin/sh`；
- 核心层 `CommandExecutor` 仍然写死 `-lc`；
- `rg` 的命令字符串仍按 POSIX 单引号拼接；
- `glob` 的匹配逻辑在核心层没有做逻辑路径归一化。

因此，本问题必须落到 `agentforge-harness-agent` 核心模块解决，Desktop 只做运行时配置和能力探测。

---

## 3. 总体设计原则

### 3.1 核心层统一选择平台实现

这次改造不在每个工具里散落 `isWindows()` 判断，也不把所有平台差异都塞进一个复杂接口。核心层只保留一个很小的平台适配对象：

```text
LocalRuntime
    ├── LocalPlatformAdapter       // 当前系统的最小适配
    └── LocalToolSetFactory        // 根据平台和能力组装工具
```

macOS / Linux 使用 Unix 适配，Windows 使用 Windows 适配。通用文件工具继续复用，平台相关工具放在对应包中。

### 3.2 不修改 RuntimeType

`RuntimeType.LOCAL` 仍然只表示“本地运行时”，不增加 `LOCAL_WINDOWS`、`LOCAL_MAC` 等类型。操作系统属于 LocalRuntime 的内部实现细节，由平台适配对象负责。

### 3.3 Windows 不支持的工具不注册

工具是否进入模型 Tool Schema，以当前平台实际能力为准：

- `read/write/edit/grep`：通用工具，默认注册；
- `shell`：按平台注册，Unix 使用 `/bin/sh`，Windows 使用 PowerShell 或 cmd；
- `glob`：Windows 未完成验证前不注册；
- `rg`：Windows 未完成参数化执行和真实环境验证前不注册。

这是比“先注册、调用失败后再提示不支持”更稳妥的方案。模型只看到真实可用的工具，不会浪费 Agent step 反复调用必然失败的工具。

---

## 4. 精简的平台适配设计

### 4.1 `LocalPlatformAdapter`

不采用包含大量方法的“大平台策略接口”，只定义本地运行时真正需要的三个能力：

```java
public interface LocalPlatformAdapter {

    /** 当前平台的命令执行参数，例如 Unix 的 -lc、Windows 的 -Command。 */
    List<String> shellCommand(String command);

    /** 将 Path 转为工具和模型使用的逻辑路径，统一使用 /。 */
    String logicalPath(Path path);

    /** 当前平台默认注册哪些平台工具。 */
    boolean supports(String toolName);
}
```

可以进一步不做接口，而使用两个简单实现类：

```text
UnixPlatformAdapter
WindowsPlatformAdapter
```

平台检测只集中在一个工厂：

```java
public final class LocalPlatformAdapters {

    public static LocalPlatformAdapter detect() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return os.contains("win")
                ? new WindowsPlatformAdapter()
                : new UnixPlatformAdapter();
    }
}
```

不建议继续增加 `AbstractLocalPlatformStrategy`、复杂的能力枚举、多个层级的策略继承。当前只需要解决 Windows 与 Unix 的执行差异，保持最小抽象即可。

### 4.2 平台包结构

```text
cloud.changlu.agentforge.harness.runtime.local
├── platform
│   ├── LocalPlatformAdapter.java
│   ├── LocalPlatformAdapters.java
│   ├── UnixPlatformAdapter.java
│   └── WindowsPlatformAdapter.java
└── tool
    ├── LocalToolSetFactory.java
    ├── common
    │   └── CommonLocalTools.java
    ├── unix
    │   └── UnixLocalTools.java
    └── windows
        └── WindowsLocalTools.java
```

`UnixLocalTools` 和 `WindowsLocalTools` 不需要复制 `read/write/edit/grep`，只负责装配平台工具。通用工具由 `CommonLocalTools` 提供。

## 5. 命令执行核心改造

### 5.1 `CommandExecutor` 使用平台适配结果

当前问题是 `CommandExecutor` 写死了：

```java
new ProcessBuilder(options.shell(), "-lc", command)
```

改造后只让平台适配对象负责生成 shell 参数：

```java
List<String> commandLine = platform.shellCommand(command);
ProcessBuilder builder = new ProcessBuilder(commandLine);
builder.directory(workspace.workingDirectory().toFile());
```

Unix 实现：

```text
[/bin/sh, -lc, command]
```

Windows 实现：

```text
[powershell.exe, -NoProfile, -NonInteractive, -Command, command]
```

如果 PowerShell 不可用，再由 Windows 适配回退到：

```text
[cmd.exe, /d, /s, /c, command]
```

Windows 不能回退到 `/bin/sh`。

### 5.2 `rg` 优先直接执行

`rg` 不应继续拼接整条 shell 字符串。建议给 `CommandExecutor` 增加简单的参数化入口：

```java
CommandResult execute(String executable, List<String> arguments);
```

`rg` 直接以 `rg.exe` + 参数启动，尽量绕过 PowerShell/cmd 的引号差异。只有 `bash` / `shell` 工具这种确实需要执行复合命令时才经过 shell。

### 5.3 失败处理

如果 shell 或外部工具不存在，应返回清晰的运行时错误：

```text
LOCAL_SHELL_UNAVAILABLE
LOCAL_TOOL_UNAVAILABLE: rg
```

不要让用户看到 `Cannot run program "/bin/sh"` 这类平台内部错误。

## 6. 内置工具改造方案

### 6.0 `LocalRuntimeTools` 按平台分包，但保持简单

`LocalRuntime` 不应永远固定持有一个包含所有 `@Tool` 方法的单体 `LocalRuntimeTools`。建议保留这个概念作为工具集合，但让它由工厂按平台组装：

```java
private final LocalRuntimeTools tools;

this.platform = LocalPlatformAdapters.detect();
this.tools = LocalToolSetFactory.create(workspace, options, platform);
```

工具集合只需要返回要注册给模型的对象：

```java
public interface LocalRuntimeTools {
    List<Object> toolObjects();
}
```

不额外引入复杂的 `RuntimeTools` 子层、能力继承体系或多个可选策略对象。

推荐包结构：

```text
runtime.local
├── platform
│   ├── LocalPlatformAdapter.java
│   ├── LocalPlatformAdapters.java
│   ├── UnixPlatformAdapter.java
│   └── WindowsPlatformAdapter.java
└── tool
    ├── LocalRuntimeTools.java
    ├── LocalToolSetFactory.java
    ├── common/CommonLocalTools.java
    ├── unix/UnixLocalTools.java
    └── windows/WindowsLocalTools.java
```

工具装配逻辑保持直观：

```java
public final class LocalToolSetFactory {

    public static LocalRuntimeTools create(
            Workspace workspace,
            LocalRuntimeOptions options,
            LocalPlatformAdapter platform) {
        CommonLocalTools common = new CommonLocalTools(workspace);
        if (platform instanceof WindowsPlatformAdapter) {
            return WindowsLocalTools.create(common, workspace, options, platform);
        }
        return UnixLocalTools.create(common, workspace, options, platform);
    }
}
```

Windows 第一阶段只注册：

```text
read、write、edit、grep、shell
```

Windows 暂不注册：

```text
glob、rg
```

等 Windows 的逻辑路径匹配和 `rg.exe` 参数化执行完成，并通过真实 Windows 测试后，再在 `WindowsLocalTools` 中加入对应工具。这样不需要修改 Agent 主循环，也不会让模型看到不可用工具。

不可用能力可以由 Desktop 的诊断接口单独展示，但不要进入模型 Tool Schema：

```json
{
  "platform": "WINDOWS",
  "registeredTools": ["read", "write", "edit", "grep", "shell"],
  "disabledTools": ["glob", "rg"]
}
```

### 6.1 `read` / `write` / `edit`

这三个工具主要使用 Java NIO，保留当前实现。需要补充的工作：

- 所有返回路径统一经过 `platform.toLogicalPath(...)`；
- 不在工具描述中默认使用 `/Users/...` 示例；
- 工具结果可使用当前真实路径，但搜索和模型提示中的相对路径统一使用 `/`。

### 6.2 `grep`

`grep` 使用 Java 正则和 `Files.walk`，不依赖 shell，原则上无需拆分 macOS / Windows 实现。

改造重点：

- 输出相对路径时使用逻辑路径 `/`；
- 明确大小写行为由 Java 正则决定，不跟随 Windows 文件系统自动改变；
- 读取 UTF-8 失败时返回结构化错误或跳过文件，并附带原因；
- 与 `rg` 保持一致的路径输出格式。

### 6.3 `glob`

不要直接使用 `PathMatcher` 对 Windows `Path` 做匹配。建议采用以下方案：

```java
String logicalPath = platform.toLogicalPath(relative);
String normalizedPattern = platform.normalizeGlobPattern(pattern);
PathMatcher matcher = FileSystems.getDefault()
        .getPathMatcher("glob:" + normalizedPattern);
```

更稳妥的长期方案是引入平台无关的逻辑 glob matcher：

```text
Path -> relative path -> normalize to `/` -> LogicalGlobMatcher
```

规则如下：

1. 相对路径统一转换为 `/`；
2. 用户输入的 `\\` 统一转换为 `/`；
3. glob 模式只在逻辑路径上匹配；
4. 返回值统一使用 `/`；
5. 真实文件访问仍然使用 `Path`，不把逻辑路径直接传给 NIO。

示例：

```text
实际 Path:      src\\main\\java\\Demo.java
逻辑路径:       src/main/java/Demo.java
模式:           **/*.java
匹配结果:       true
返回:           src/main/java/Demo.java
```

### 6.4 `rg`

`rg` 是外部 CLI 工具，但工具语义可以保持不变：

```java
return commands.execute(
        platform.commandLineForExecutable(
                "rg",
                Arrays.asList("--line-number", "--no-heading", pattern, relative)));
```

不建议继续把参数直接拼成一条字符串：

```java
"rg --line-number --no-heading -- '" + pattern + "' '" + relative + "'"
```

原因：

- Unix 单引号转义不能直接用于 Windows；
- pattern 可能包含引号、反斜杠、换行或正则特殊字符；
- Windows PowerShell 与 cmd 的参数解析不同；
- shell 字符串拼接会增加命令注入和参数错位风险。

建议新增参数化执行接口：

```java
CommandResult execute(String executable, List<String> arguments);
```

策略负责把可执行文件和参数转换为当前 shell 的安全调用形式。更理想的实现是：

- 能够直接执行 `rg.exe` 时，优先使用 `ProcessBuilder(executable, args...)`；
- 只有需要管道、重定向或复合命令时才经过 shell；
- `rg` 工具本身不应经过 shell。

这样可以让 `rg` 规避绝大部分 shell 差异。

### 6.5 `bash`

工具名称可以继续叫 `bash`，因为它是对模型暴露的“执行本地命令”能力，而不应该限定用户主机必须存在 Bash。

建议同时调整工具描述：

```text
Run a foreground command in the workspace using the host operating system shell.
The shell may be POSIX shell on macOS/Linux or PowerShell/cmd on Windows.
```

内部工具类仍可保持 `bash` 名称，以免影响已有工具协议和前端展示；但执行器不能再假定实际 shell 是 Bash。

如果未来希望语义更准确，可以新增别名：

```text
bash -> shell
```

但不建议在本次改造中直接删除 `bash`，避免破坏已有模型工具调用和历史记录。

---

## 7. Workspace 路径策略

### 7.1 物理路径与逻辑路径分离

建议明确区分：

| 概念 | 示例 | 用途 |
| --- | --- | --- |
| 物理路径 | `C:\\project\\src\\Main.java` | NIO、文件访问、ProcessBuilder 工作目录 |
| 逻辑路径 | `src/main/Main.java` | glob、grep、rg 参数、模型输出、工具结果 |
| 绝对资源路径 | `C:\\project\\README.md` | `read_resource`、preview、附件加载 |

工具不应把逻辑路径和物理路径混用。

### 7.2 Workspace 边界校验

现有 `Workspace` 基于 `Path.normalize()`、`toRealPath()` 和 `startsWith(root)`，总体方向正确。需要补充测试：

- Windows 盘符大小写；
- UNC 路径；
- 反斜杠和正斜杠混用；
- Junction / symbolic link 逃逸；
- `C:\\workspace2` 不能被误判为 `C:\\workspace` 的子目录；
- 路径带空格、中文和括号。

路径边界判断应继续使用 `Path`，不要通过字符串 `startsWith` 判断物理路径。

### 7.3 `file://` 路径

Windows `file://` URL 可能解析为：

```text
/C:/project/file.md
```

或：

```text
file:///C:/project/file.md
```

所有资源入口（WorkspacePicker、DesktopResourceService、DesktopLocalReadFetcher、preview protocol）应统一调用一个跨平台路径解析器，避免每个模块自行处理盘符前导 `/`。

建议抽象：

```java
LocalPathParser.parse(String raw)
```

统一完成：

- `file://` URL 解码；
- Windows `/C:/...` 转为 `C:/...`；
- `~` 解析；
- 引号清理；
- 绝对路径和相对路径判定；
- 非法路径拒绝。

---

## 8. 权限规则也需要平台策略化

当前 `ShellCommandPermissionRule` 主要按 Unix 命令解析：

- `rm`、`sudo`、`shutdown` 等命令名；
- `;`、`&&`、`||`、`|` 等分隔符；
- `sh/bash/zsh -c`；
- `chmod/chown -R`。

Windows 适配后不能只修改执行器而忽略权限系统，否则可能出现“命令能执行，但高风险命令未触发审批”。

建议拆分：

```text
ShellCommandPermissionRule
    └── PlatformCommandRiskPolicy
            ├── UnixCommandRiskPolicy
            └── WindowsCommandRiskPolicy
```

Windows 策略至少覆盖：

- `del /f /s /q`；
- `erase`；
- `rd /s /q`、`rmdir /s /q`；
- `Remove-Item -Recurse -Force`；
- `Stop-Computer`、`Restart-Computer`；
- `diskpart`、`format`；
- `reg delete`；
- `taskkill /f`；
- PowerShell 中的 `Invoke-Expression`、下载并执行脚本等高风险组合；
- `cmd /c`、`powershell -Command` 的嵌套命令。

权限规则不能依赖简单的字符串替换，至少要按平台策略做基础 tokenizer 和 wrapper 展开。无法可靠解析时应采用 fail-closed：进入审批，而不是直接放行。

---

## 9. 配置与兼容策略

### 9.1 `LocalRuntimeOptions` 增加平台配置

建议保留现有 API，并增加可选字段：

```java
public final class LocalRuntimeOptions {
    private final String shell;
    private final WindowsShell windowsShell;
    private final LocalPlatformAdapter platform;
    private final long commandTimeoutMillis;
    private final int maxCommandOutputChars;
}
```

默认行为：

```text
platformStrategy 未指定 -> 自动检测
shell 未指定 -> 使用平台默认 shell
windowsShell 未指定 -> PowerShell，失败时 cmd.exe
```

### 9.2 不破坏已有 Unix 调用方

以下行为必须保持：

```java
LocalRuntimeOptions.defaults().shell() == "/bin/sh"
```

或者在新 API 中保持等价的 Unix 默认执行效果。

已有调用方显式传入 `/bin/bash`、`/bin/zsh` 时，仍按 Unix shell 的参数约定执行。

### 9.3 桌面端改造边界

Desktop 侧只需要：

- 启动时把内置工具目录注入 PATH；
- 传递用户显式 shell 配置；
- 展示核心层返回的平台和 shell 能力状态；
- 根据核心层的 `CommandAvailability` 展示 rg 是否真正可用；
- Windows 下不再生成 Unix shell wrapper；
- 不再自行判断“Windows 下 rg 是否 effective”。

核心层应提供健康信息：

```json
{
  "platform": "WINDOWS",
  "shell": "powershell.exe",
  "shellAvailable": true,
  "rgAvailable": true,
  "logicalPathSeparator": "/"
}
```

---

## 10. 推荐的核心实现目录结构

```text
agentforge-harness-agent
└── src/main/java/cloud/changlu/agentforge/harness/runtime/local
    ├── LocalRuntime.java
    ├── command
    │   ├── CommandExecutor.java
    │   ├── CommandResult.java
    │   └── CommandSpec.java
    ├── config
    │   └── LocalRuntimeOptions.java
    ├── platform
    │   ├── LocalPlatformAdapter.java
    │   ├── LocalPlatformAdapters.java
    │   ├── UnixPlatformAdapter.java
    │   └── WindowsPlatformAdapter.java
    ├── tool
    │   ├── LocalRuntimeTools.java
    │   ├── LocalToolSetFactory.java
    │   ├── common/CommonLocalTools.java
    │   ├── unix/UnixLocalTools.java
    │   └── windows/WindowsLocalTools.java
    └── workspace
        ├── Workspace.java
        └── LocalPathParser.java
```

包结构的关键点：

- `platform` 只放平台差异；
- `tool` 只放工具业务语义；
- `command` 只负责命令执行生命周期；
- `workspace` 只负责物理路径和安全边界；
- 权限风险策略不与命令执行器耦合。

---

## 11. 测试方案

### 11.1 策略单元测试

在任意操作系统上都可以通过显式注入策略测试：

```text
UnixPlatformAdapterTest
WindowsPlatformAdapterTest
```

至少覆盖：

- shell 可执行文件；
- shell 参数前缀；
- 普通命令参数引用；
- 空格路径；
- 中文路径；
- 引号和特殊字符；
- pattern 中的反斜杠；
- PowerShell 命令失败时的退出码。

### 11.2 `glob` 测试

使用统一逻辑路径断言：

```text
pattern: **/*.java
physical path: src\\main\\java\\Demo.java
expected: src/main/java/Demo.java
```

同时覆盖：

- `*.java`；
- `src/**/*.java`；
- 用户传入 `src\\**\\*.java`；
- 中文目录；
- 目录名带空格；
- 不匹配文件；
- 大量文件限制。

### 11.3 Windows 真实环境测试

必须在 Windows x64 CI 或构建机上做真实冒烟测试：

1. 启动内置 JRE 和桌面后端；
2. 健康检查成功；
3. 调用 `read/write/edit/grep`，确认 Windows 基础工具可用；
4. 确认未验证前 `glob` / `rg` 不出现在 Tool Schema；
5. 调用 `shell` 工具并确认实际执行的是 PowerShell 或 cmd 策略；
6. 验证任务取消可以结束子进程；
7. 验证高风险 Windows 命令进入审批；
8. 验证 Windows 盘符路径、`file://` 路径和 preview；
9. 验证应用退出和后端子进程清理。

### 11.4 回归测试

macOS / Linux 需要保证：

- `bash` 继续使用 `/bin/sh -lc` 或显式 Unix shell；
- `rg` 输出不变；
- `glob` 返回结果统一为 `/` 后不破坏现有调用方；
- Workspace 越界保护不变；
- 权限规则不因抽象策略而放宽。

---

## 12. 分阶段实施计划

### 第一阶段：平台适配与工具集合抽象

1. 新增 `LocalPlatformAdapter`、Unix/Windows 两个实现；
2. 新增 `LocalToolSetFactory` 和 common/unix/windows 工具包；
3. Windows 第一阶段仅注册 read/write/edit/grep/shell；
4. 由 `LocalRuntime` 自动选择适配；
5. 修改 `CommandExecutor` 使用适配结果生成命令行；
4. 保持 Unix 默认行为；
5. 增加策略单元测试。

### 第二阶段：`rg` 参数化执行

1. 新增 `CommandSpec` 或 `execute(executable, arguments)`；
2. `rg` 不再拼接 shell 字符串；
3. 优先直接启动 `rg` / `rg.exe`；
4. 增加 Windows 真实执行测试；
5. 统一错误码和不可用提示。

### 第三阶段：逻辑路径与 `glob`

1. 新增逻辑路径转换方法；
2. 新增 `LogicalGlobMatcher`；
3. `glob` 统一使用 `/` 匹配和返回；
4. `grep`、`rg`、资源工具统一输出路径格式；
5. 增加 Windows 盘符和反斜杠测试。

### 第四阶段：权限策略拆分

1. 将权限规则按 Unix/Windows 分到对应包；
2. 保留现有 Unix 规则；
3. 新增 Windows 命令风险规则；
4. 解析 shell wrapper；
5. 对无法确定风险的命令 fail-closed。

### 第五阶段：Desktop 对接与发布验证

1. Desktop 删除对核心执行语义的重复判断；
2. 对接核心层能力探测结果；
3. 修正 Windows 设置页 rg 状态和“修复 PATH”逻辑；
4. CI 增加 Windows 工具真实冒烟；
5. 完成安装包启动、工具调用、权限和退出回归。

---

## 13. 最终设计结论

本次 Windows 优化应当修改 AgentForge 核心实现层，不能只在 AgentForge-Desktop 中做外围适配。

推荐的最终方案是：

```text
LocalRuntime
    ├── LocalPlatformAdapters.detect()
    │       ├── UnixPlatformAdapter
    │       └── WindowsPlatformAdapter
    └── LocalToolSetFactory
            ├── CommonLocalTools
            ├── UnixLocalTools
            └── WindowsLocalTools
                    ├── read/write/edit/grep/shell
                    └── rg/glob（验证通过后再注册）
```

macOS / Linux 共享 Unix 适配，Windows 独立维护 Windows 适配。工具业务语义不按平台无脑复制，通用工具放在 `common` 包，平台工具分别放在 `unix` 和 `windows` 包；`LocalToolSetFactory` 根据平台选择最终工具集合。Windows 暂不支持的 `rg` / `glob` 不进入 Tool Schema，待能力实现并验证后再启用。

这样可以同时解决：

- Windows 下 `/bin/sh` 不存在的问题；
- `CommandExecutor` 固定使用 `-lc` 的问题；
- `rg` / `bash` 工具不可用的问题；
- Windows 不支持的 `rg` / `glob` 被错误注册给模型的问题；
- `glob` 使用 Windows 反斜杠导致匹配失败的问题；
- Windows 命令参数和引号转义问题；
- Windows 高风险命令未纳入审批的问题；
- Desktop 与核心层重复维护平台逻辑的问题。

最终目标不是让 Windows “勉强跑起来”，而是让 `HarnessAgent` 的本地 Runtime 具备明确、可测试、可扩展的跨平台执行语义。
