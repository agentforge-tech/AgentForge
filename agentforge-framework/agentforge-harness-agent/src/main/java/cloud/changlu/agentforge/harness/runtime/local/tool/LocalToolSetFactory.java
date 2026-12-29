package cloud.changlu.agentforge.harness.runtime.local.tool;

import cloud.changlu.agentforge.harness.runtime.local.command.CommandExecutor;
import cloud.changlu.agentforge.harness.runtime.local.config.LocalRuntimeOptions;
import cloud.changlu.agentforge.harness.runtime.local.platform.LocalPlatformAdapter;
import cloud.changlu.agentforge.harness.runtime.local.platform.LocalPlatformAdapters;
import cloud.changlu.agentforge.harness.runtime.local.platform.WindowsPlatformAdapter;
import cloud.changlu.agentforge.harness.runtime.local.tool.common.LocalWorkspaceFiles;
import cloud.changlu.agentforge.harness.runtime.local.tool.unix.UnixPlatformTools;
import cloud.changlu.agentforge.harness.runtime.local.tool.windows.WindowsPlatformTools;
import cloud.changlu.agentforge.harness.runtime.local.workspace.Workspace;

/**
 * 本地工具集合工厂：根据当前主机平台组装最终暴露给模型的工具。
 *
 * <p>工具加载分为两组：
 *
 * <ol>
 *   <li><b>通用工具组</b>（{@link LocalWorkspaceFiles}）：{@code read}/{@code write}/{@code edit}/{@code
 *       grep}， 只依赖 JDK NIO，所有平台共享同一份实现；
 *   <li><b>平台特定工具组</b>（Unix: {@link UnixPlatformTools}；Windows: {@link WindowsPlatformTools}）：
 *       包含依赖宿主 shell、外部 CLI 或平台路径语义的工具，例如 {@code bash}/{@code rg}/{@code glob}。 具体哪些工具真正注册，由 {@link
 *       LocalPlatformAdapter#supports(LocalTool)} 按平台能力过滤。
 * </ol>
 *
 * <p>这样设计的目的是让平台差异集中在平台特定工具组内，通用工具不按平台复制； Windows 暂未验证的 {@code rg}/{@code glob} 会被过滤掉，不会进入模型 Tool
 * Schema。
 */
public final class LocalToolSetFactory {
    private LocalToolSetFactory() {}

    /**
     * 按指定平台组装工具集合。
     *
     * @param workspace 工作空间边界
     * @param options 本地运行时配置（超时、shell 等）
     * @param platform 当前平台适配器，决定平台特定工具组及能力开关
     * @return 已完成两组工具装配的本地工具集合
     */
    public static LocalRuntimeTools create(
            Workspace workspace, LocalRuntimeOptions options, LocalPlatformAdapter platform) {
        SandboxLimits limits = SandboxLimits.defaults();
        CommandExecutor commands = new CommandExecutor(workspace, options, platform);

        // 第一组：通用工具组。read/write/edit/grep 只走 JDK NIO，所有平台共用一份实现。
        LocalWorkspaceFiles files = new LocalWorkspaceFiles(workspace, limits);
        LocalRuntimeTools tools = new LocalRuntimeTools(workspace, limits, commands, files);

        // 第二组：平台特定工具组。只加载当前平台渠道的工具对象，
        // 其中每个 @Tool 是否注册还会被 platform.supports(...) 过滤，
        // 例如 Windows 第一阶段不会注册 rg/glob。
        if (platform instanceof WindowsPlatformAdapter) {
            tools.addPlatformTools(new WindowsPlatformTools(commands));
        } else {
            tools.addPlatformTools(new UnixPlatformTools(workspace, limits, commands, platform));
        }
        return tools;
    }

    /**
     * 自动检测当前主机平台后组装工具集合。
     *
     * @param workspace 工作空间边界
     * @param options 本地运行时配置
     * @return 本地工具集合
     */
    public static LocalRuntimeTools create(Workspace workspace, LocalRuntimeOptions options) {
        return create(workspace, options, LocalPlatformAdapters.detect(options.shell()));
    }
}
