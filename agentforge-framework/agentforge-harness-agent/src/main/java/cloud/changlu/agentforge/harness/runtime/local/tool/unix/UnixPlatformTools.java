package cloud.changlu.agentforge.harness.runtime.local.tool.unix;

import cloud.changlu.agentforge.harness.runtime.local.command.CommandExecutor;
import cloud.changlu.agentforge.harness.runtime.local.platform.LocalPlatformAdapter;
import cloud.changlu.agentforge.harness.runtime.local.tool.SandboxLimits;
import cloud.changlu.agentforge.harness.runtime.local.tool.common.LocalWorkspaceFiles;
import cloud.changlu.agentforge.harness.runtime.local.tool.common.LogicalGlobMatcher;
import cloud.changlu.agentforge.harness.runtime.local.workspace.Workspace;
import cloud.changlu.agentforge.model.tool.P;
import cloud.changlu.agentforge.model.tool.Tool;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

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

    @Tool(name = "glob", value = "Find workspace files using a glob pattern such as **/*.java.")
    public String glob(
            @P(name = "pattern", value = "Glob pattern relative to the workspace") String pattern) {
        if (pattern == null || pattern.trim().isEmpty()) {
            throw new IllegalArgumentException("pattern must not be blank");
        }
        final LogicalGlobMatcher matcher = new LogicalGlobMatcher(pattern);
        List<String> matches = new ArrayList<String>();
        try (Stream<Path> paths = Files.walk(workspace.root())) {
            java.util.Iterator<Path> iterator = paths.iterator();
            while (iterator.hasNext() && matches.size() < limits.maxSearchResults()) {
                Path file = iterator.next();
                String logical = platform.logicalPath(workspace.root().relativize(file));
                if (Files.isRegularFile(file) && matcher.matches(logical)) {
                    matches.add(logical);
                }
            }
        } catch (IOException e) {
            throw LocalWorkspaceFiles.failure("glob failed", e);
        }
        Collections.sort(matches);
        return LocalWorkspaceFiles.join(matches);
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
    public String bash(@P(name = "command", value = "Shell command to execute") String command) {
        return commands.execute(command).toString();
    }
}
