package cloud.changlu.agentforge.harness.runtime.local.platform;

import cloud.changlu.agentforge.harness.runtime.local.tool.LocalTool;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** POSIX shell behavior shared by macOS and Linux. */
public final class UnixPlatformAdapter implements LocalPlatformAdapter {
    private static final Set<LocalTool> SUPPORTED_TOOLS = EnumSet.allOf(LocalTool.class);

    private final String shell;

    public UnixPlatformAdapter() {
        this(null);
    }

    public UnixPlatformAdapter(String shell) {
        this.shell = shell == null || shell.trim().isEmpty() ? "/bin/sh" : shell.trim();
    }

    @Override
    public List<String> shellCommand(String command) {
        return Arrays.asList(shell, "-lc", command);
    }

    @Override
    public String logicalPath(Path path) {
        return path.toString().replace('\\', '/');
    }

    @Override
    public String shellName() {
        return shell;
    }

    @Override
    public boolean supports(LocalTool tool) {
        return tool != null && SUPPORTED_TOOLS.contains(tool);
    }
}
