package cloud.changlu.agentforge.harness.runtime.local.tool;

import java.util.Locale;

/** 本地运行时可选工具的逻辑枚举，集中维护工具名与平台能力映射。 */
public enum LocalTool {
    READ("read"),
    WRITE("write"),
    EDIT("edit"),
    GREP("grep"),
    GLOB("glob"),
    RG("rg"),
    BASH("bash");

    private final String toolName;

    LocalTool(String toolName) {
        this.toolName = toolName;
    }

    /** 对外暴露给模型的工具名，与 @Tool(name = ...) 保持一致。 */
    public String toolName() {
        return toolName;
    }

    /** 根据 @Tool 名称解析工具枚举，未知工具返回 null。 */
    public static LocalTool fromName(String toolName) {
        if (toolName == null || toolName.trim().isEmpty()) return null;
        String normalized = toolName.trim().toLowerCase(Locale.ROOT);
        for (LocalTool tool : values()) {
            if (tool.toolName.equals(normalized)) return tool;
        }
        return null;
    }
}
