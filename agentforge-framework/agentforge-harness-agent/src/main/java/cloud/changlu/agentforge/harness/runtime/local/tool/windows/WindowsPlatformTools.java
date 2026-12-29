package cloud.changlu.agentforge.harness.runtime.local.tool.windows;

import cloud.changlu.agentforge.harness.runtime.local.command.CommandExecutor;
import cloud.changlu.agentforge.model.tool.P;
import cloud.changlu.agentforge.model.tool.Tool;

/** Windows tools enabled in the first platform-adapted phase. */
public final class WindowsPlatformTools {
    private final CommandExecutor commands;

    public WindowsPlatformTools(CommandExecutor commands) {
        this.commands = commands;
    }

    // Keep the established tool name "bash" for protocol compatibility, but execute with the
    // host shell selected by WindowsPlatformAdapter (PowerShell by default, cmd as fallback).
    @Tool(
            name = "bash",
            value =
                    "Run a foreground shell command in the workspace using the host operating system shell. "
                            + "Background jobs are not supported.")
    public String bash(
            @P(name = "command", value = "Shell command to execute") String command,
            @P(
                            name = "timeout_seconds",
                            value = "Optional timeout in seconds (default 30)",
                            required = false)
                    Integer timeoutSeconds) {
        long millis = timeoutSeconds == null || timeoutSeconds <= 0 ? -1L : timeoutSeconds * 1000L;
        return commands.execute(command, millis).toString();
    }
}
