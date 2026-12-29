package cloud.changlu.agentforge.harness.runtime.local.platform;

import cloud.changlu.agentforge.harness.runtime.local.tool.LocalTool;

import java.nio.file.Path;
import java.util.List;

/** Minimal host-platform behavior required by the local runtime. */
public interface LocalPlatformAdapter {
    List<String> shellCommand(String command);

    String logicalPath(Path path);

    /** 当前平台是否支持指定本地工具。 */
    boolean supports(LocalTool tool);

    /** 按工具名判断兼容入口，内部统一转换为枚举。 */
    default boolean supports(String toolName) {
        LocalTool tool = LocalTool.fromName(toolName);
        return tool != null && supports(tool);
    }
}
