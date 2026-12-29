package cloud.changlu.agentforge.harness.runtime.local.tool;

import cloud.changlu.agentforge.harness.runtime.RuntimeTools;
import cloud.changlu.agentforge.harness.runtime.RuntimeType;
import cloud.changlu.agentforge.harness.runtime.local.command.CommandExecutor;
import cloud.changlu.agentforge.harness.runtime.local.config.LocalRuntimeOptions;
import cloud.changlu.agentforge.harness.runtime.local.platform.LocalPlatformAdapter;
import cloud.changlu.agentforge.harness.runtime.local.platform.LocalPlatformAdapters;
import cloud.changlu.agentforge.harness.runtime.local.tool.common.LocalWorkspaceFiles;
import cloud.changlu.agentforge.harness.runtime.local.tool.unix.UnixPlatformTools;
import cloud.changlu.agentforge.harness.runtime.local.workspace.Workspace;
import cloud.changlu.agentforge.model.tool.Tool;

import java.util.ArrayList;
import java.util.List;

/**
 * Local tool aggregator.
 *
 * <p>Platform-independent tools are owned by {@link LocalWorkspaceFiles}; platform-specific tools
 * are registered only when the selected {@link LocalPlatformAdapter} supports them.
 */
public final class LocalRuntimeTools implements RuntimeTools {

    private final Workspace workspace;
    private final SandboxLimits limits;
    private final CommandExecutor commands;
    private final LocalPlatformAdapter platform;
    private final LocalWorkspaceFiles files;
    private final List<Object> platformToolObjects = new ArrayList<Object>();

    public LocalRuntimeTools(Workspace workspace, LocalRuntimeOptions options) {
        this(
                workspace,
                SandboxLimits.defaults(),
                new CommandExecutor(
                        workspace, options, LocalPlatformAdapters.detect(options.shell())),
                LocalPlatformAdapters.detect(options.shell()),
                new LocalWorkspaceFiles(workspace, SandboxLimits.defaults()));
    }

    /** Backward-compatible constructor used by existing tool tests and callers. */
    public LocalRuntimeTools(Workspace workspace, SandboxLimits limits, CommandExecutor commands) {
        this(
                workspace,
                limits,
                commands,
                commands.platformAdapter(),
                new LocalWorkspaceFiles(workspace, limits));
    }

    /** Package-level constructor used by the platform-aware tool set factory. */
    public LocalRuntimeTools(
            Workspace workspace,
            SandboxLimits limits,
            CommandExecutor commands,
            LocalWorkspaceFiles files) {
        this(workspace, limits, commands, commands.platformAdapter(), files);
    }

    private LocalRuntimeTools(
            Workspace workspace,
            SandboxLimits limits,
            CommandExecutor commands,
            LocalPlatformAdapter platform,
            LocalWorkspaceFiles files) {
        if (workspace == null
                || limits == null
                || commands == null
                || platform == null
                || files == null) {
            throw new IllegalArgumentException(
                    "workspace, limits, commands, platform and files must not be null");
        }
        this.workspace = workspace;
        this.limits = limits;
        this.commands = commands;
        this.platform = platform;
        this.files = files;
    }

    /** Adds platform tools whose names are supported by the selected platform adapter. */
    public void addPlatformTools(Object toolObject) {
        if (toolObject == null) return;
        List<String> supported = new ArrayList<String>();
        for (java.lang.reflect.Method method : toolObject.getClass().getDeclaredMethods()) {
            Tool tool = method.getAnnotation(Tool.class);
            if (tool != null && platform.supports(LocalTool.fromName(tool.name()))) {
                supported.add(tool.name());
            }
        }
        if (!supported.isEmpty()) platformToolObjects.add(toolObject);
    }

    @Override
    public RuntimeType type() {
        return RuntimeType.LOCAL;
    }

    @Override
    public List<Object> toolObjects() {
        List<Object> result = new ArrayList<Object>();
        result.add(files);
        result.addAll(platformToolObjects);
        return result;
    }

    @Override
    public void cancelAll() {
        commands.cancelAll();
    }

    @Override
    public void close() {
        commands.close();
    }

    // Compatibility delegates: the actual @Tool definitions live in LocalWorkspaceFiles so that
    // they are registered once, independent of platform.
    public String read(String path) {
        return files.read(path);
    }

    public String write(String path, String content) {
        return files.write(path, content);
    }

    public String edit(String path, String oldText, String newText) {
        return files.edit(path, oldText, newText);
    }

    public String grep(String regex, String path) {
        return files.grep(regex, path);
    }

    /** Explicit capability check used by callers and tests. */
    public boolean supports(String toolName) {
        return platform.supports(LocalTool.fromName(toolName));
    }

    // Compatibility delegates for direct callers. They are not registered as tools here;
    // the platform-specific @Tool declarations live in UnixPlatformTools / WindowsPlatformTools.
    public String glob(String pattern) {
        if (!platform.supports(LocalTool.GLOB)) {
            throw new IllegalStateException("LOCAL_TOOL_UNAVAILABLE: glob");
        }
        return new UnixPlatformTools(workspace, limits, commands, platform).glob(pattern);
    }

    public String rg(String pattern, String path) {
        if (!platform.supports(LocalTool.RG)) {
            throw new IllegalStateException("LOCAL_TOOL_UNAVAILABLE: rg");
        }
        return new UnixPlatformTools(workspace, limits, commands, platform).rg(pattern, path);
    }

    public String bash(String command) {
        return commands.execute(command).toString();
    }
}
