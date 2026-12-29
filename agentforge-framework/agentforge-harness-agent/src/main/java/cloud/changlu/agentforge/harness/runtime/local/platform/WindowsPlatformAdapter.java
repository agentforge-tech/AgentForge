package cloud.changlu.agentforge.harness.runtime.local.platform;

import cloud.changlu.agentforge.harness.runtime.local.tool.LocalTool;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Native Windows command behavior. */
public final class WindowsPlatformAdapter implements LocalPlatformAdapter {
    /** 第一阶段 Windows 可用工具：通用文件工具 + 宿主 shell 命令。 */
    private static final Set<LocalTool> SUPPORTED_TOOLS =
            EnumSet.of(
                    LocalTool.READ,
                    LocalTool.WRITE,
                    LocalTool.EDIT,
                    LocalTool.GREP,
                    LocalTool.BASH);

    private final String shell;

    public WindowsPlatformAdapter() {
        this("powershell.exe");
    }

    public WindowsPlatformAdapter(String shell) {
        this.shell = shell == null || shell.trim().isEmpty() ? "powershell.exe" : shell;
    }

    @Override
    public List<String> shellCommand(String command) {
        if (isCmd()) {
            return Arrays.asList(shell, "/d", "/s", "/c", command);
        }
        return Arrays.asList(shell, "-NoProfile", "-NonInteractive", "-Command", command);
    }

    @Override
    public String logicalPath(Path path) {
        return path.toString().replace('\\', '/');
    }

    @Override
    public boolean supports(LocalTool tool) {
        // rg/glob 暂未在 Windows 验证，待参数化执行与逻辑路径匹配完成后加入集合。
        return tool != null && SUPPORTED_TOOLS.contains(tool);
    }

    private boolean isCmd() {
        String name = shell.toLowerCase(Locale.ROOT);
        return name.endsWith("cmd.exe") || "cmd".equals(name);
    }
}
