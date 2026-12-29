package cloud.changlu.agentforge.harness.runtime.local.platform;

import cloud.changlu.agentforge.harness.runtime.local.tool.LocalTool;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Native Windows command behavior. */
public final class WindowsPlatformAdapter implements LocalPlatformAdapter {
    /** Windows 可用工具：通用文件工具 + 宿主 shell 命令 + 纯 JDK 实现的 glob。 */
    private static final Set<LocalTool> SUPPORTED_TOOLS =
            EnumSet.of(
                    LocalTool.READ,
                    LocalTool.WRITE,
                    LocalTool.EDIT,
                    LocalTool.GREP,
                    LocalTool.GLOB,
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
        // 使用 -EncodedCommand（UTF-16LE + Base64）传递命令，避免 -Command 对引号、
        // 分号、$ 变量做二次解析，导致含引号的命令（如 python -c "..."）被破坏。
        String script = "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8;\n" + command;
        String encoded =
                Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        return new ArrayList<String>(
                Arrays.asList(shell, "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded));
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
        // rg 依赖宿主安装的 ripgrep，Windows 第一阶段仍不注册；glob 由 JDK NIO 实现，跨平台可用。
        return tool != null && SUPPORTED_TOOLS.contains(tool);
    }

    private boolean isCmd() {
        String name = shell.toLowerCase(Locale.ROOT);
        return name.endsWith("cmd.exe") || "cmd".equals(name);
    }
}
