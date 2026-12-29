package cloud.changlu.agentforge.harness.runtime.local.tool.unix;

import cloud.changlu.agentforge.harness.runtime.local.command.CommandExecutor;
import cloud.changlu.agentforge.harness.runtime.local.platform.LocalPlatformAdapter;
import cloud.changlu.agentforge.harness.runtime.local.tool.SandboxLimits;
import cloud.changlu.agentforge.harness.runtime.local.workspace.Workspace;
import cloud.changlu.agentforge.model.tool.P;
import cloud.changlu.agentforge.model.tool.Tool;

import java.nio.file.Path;

/** Unix-only tools that are not enabled on Windows yet. */
public final class UnixPlatformTools {
    private final Workspace workspace;
    private final SandboxLimits limits;
    private final CommandExecutor commands;
    private final LocalPlatformAdapter platform;

    public UnixPlatformTools(
            Workspace workspace,
            SandboxLimits limits,
            CommandExecutor commands,
            LocalPlatformAdapter platform) {
        this.workspace = workspace;
        this.limits = limits;
        this.commands = commands;
        this.platform = platform;
    }

    @Tool(name = "rg", value = "Run ripgrep inside the workspace and return matching lines.")
    public String rg(
            @P(name = "pattern", value = "ripgrep search pattern") String pattern,
            @P(name = "path", value = "Workspace-relative search path") String path) {
        Path target = workspace.resolveExisting(path == null || path.trim().isEmpty() ? "." : path);
        String relative = workspace.root().relativize(target).toString();
        if (relative.isEmpty()) relative = ".";
        return commands.execute(
                        "rg",
                        java.util.Arrays.asList(
                                "--line-number", "--no-heading", "--", pattern, relative))
                .toString();
    }

    @Tool(
            name = "bash",
            value =
                    "Run a foreground shell command in the workspace. Background jobs are not supported.")
    public String bash(
            @P(name = "command", value = "Shell command to execute") String command,
            @P(
                            name = "timeout_seconds",
                            value = "Optional timeout in seconds (default 30)",
                            required = false)
                    Integer timeoutSeconds) {
        return commands.execute(command, timeoutMillis(timeoutSeconds)).toString();
    }

    /** 将可选超时秒数转换为毫秒；未提供或非正数时回退到运行时默认超时。 */
    static long timeoutMillis(Integer timeoutSeconds) {
        if (timeoutSeconds == null || timeoutSeconds <= 0) return -1L;
        return timeoutSeconds * 1000L;
    }
}
