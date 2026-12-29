package cloud.changlu.agentforge.harness.runtime.local.tool.common;

import cloud.changlu.agentforge.harness.runtime.local.tool.SandboxLimits;
import cloud.changlu.agentforge.harness.runtime.local.workspace.Workspace;
import cloud.changlu.agentforge.model.tool.P;
import cloud.changlu.agentforge.model.tool.Tool;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 平台无关的本地文件工具集合，由 Unix 与 Windows 运行时共同复用。
 *
 * <p>本类只依赖 JDK NIO，不调用外部命令，也不包含任何操作系统分支，因此 mac/Linux/Windows 的行为完全一致。所有路径都必须经 {@link Workspace}
 * 解析并限制在工作空间内，越界路径会被拒绝。
 *
 * <p>工具清单：
 *
 * <ul>
 *   <li>{@code read}：按行读取 UTF-8 文本并带行号，同时记录已读文件
 *   <li>{@code write}：创建或覆盖文件；覆盖已存在文件前必须先 {@code read}
 *   <li>{@code edit}：在已读文件中替换唯一匹配的文本片段
 *   <li>{@code grep}：用 Java 正则搜索工作空间内的 UTF-8 文件
 * </ul>
 *
 * <p>为什么这些工具可以在 mac / Linux / Windows 之间共享：
 *
 * <ul>
 *   <li>全部基于 JDK 标准 NIO API（{@link Files}、{@link Path}、{@link java.nio.charset.StandardCharsets}），
 *       由 JDK 自身完成各平台文件系统、编码与换行差异的屏蔽，不需要调用外部命令或 shell；
 *   <li>不依赖 {@code os.name}、不拼接命令行、不假设路径分隔符，平台差异只存在于 {@link Workspace} 的路径解析与 {@code
 *       LocalPlatformAdapter#logicalPath} 的输出归一化；
 *   <li>对外返回的相对路径统一走 {@code /} 逻辑路径（{@link #logical(Path)}）， 因此 Windows 的 {@code \}
 *       不会泄漏给模型，跨平台结果一致；
 *   <li>行为只由 {@link SandboxLimits} 与 {@link Workspace} 约束决定， 例如先读后写、越界拦截、大小与结果数上限，与操作系统无关。
 * </ul>
 *
 * <p>因此只有真正依赖外部进程或平台差异的工具（{@code bash}/{@code rg}/{@code glob}） 才需要放到 {@code tool/unix} 与 {@code
 * tool/windows} 包中按平台拆分。
 *
 * <p>约束与输出约定：
 *
 * <ul>
 *   <li>所有返回的相对路径统一使用 {@code /} 作为分隔符，避免 Windows 反斜杠污染模型输入
 *   <li>读取行数、单行长度、文件大小、搜索结果数量都受 {@link SandboxLimits} 限制
 *   <li>读取失败、超限或路径越界时抛出带稳定错误码/可读信息的异常
 * </ul>
 */
public final class LocalWorkspaceFiles {
    /** 工作空间边界，所有路径解析与越界校验都委托给它。 */
    private final Workspace workspace;

    /** 单次读取、单文件大小和搜索结果数量的上限配置。 */
    private final SandboxLimits limits;

    /** 当前实例已读取过的文件集合，用于约束 {@code write}/{@code edit} 必须先读后改。使用并发集合以支持多线程工具调用。 */
    private final Set<Path> readFiles =
            Collections.newSetFromMap(new ConcurrentHashMap<Path, Boolean>());

    /**
     * 创建文件工具集合。
     *
     * @param workspace 工作空间边界，不能为 {@code null}
     * @param limits 资源限制配置，不能为 {@code null}
     */
    public LocalWorkspaceFiles(Workspace workspace, SandboxLimits limits) {
        if (workspace == null) {
            throw new IllegalArgumentException("workspace must not be null");
        }
        if (limits == null) {
            throw new IllegalArgumentException("limits must not be null");
        }
        this.workspace = workspace;
        this.limits = limits;
    }

    /**
     * 读取工作空间内的 UTF-8 文本文件，返回带行号的文本。
     *
     * <p>返回内容最多包含 {@link SandboxLimits#maxReadLines()} 行，单行超过 {@link SandboxLimits#maxLineChars()}
     * 会被截断并追加 {@code ...[line truncated]}， 整体被截断时末尾追加 {@code ...[file truncated]}。
     *
     * <p>读取成功后会把真实路径登记到 {@link #readFiles}，允许后续对同一文件执行 {@code write}/{@code edit}。
     *
     * @param path 相对工作空间的路径，也可以是工作空间内的绝对路径
     * @return 带行号的文件内容，格式为 {@code 1: 第一行\n2: 第二行\n}
     */
    @Tool(name = "read", value = "Read a UTF-8 text file inside the workspace with line numbers.")
    public String read(@P(name = "path", value = "Workspace-relative file path") String path) {
        Path file = requireRegularFile(path);
        ensureSize(file);
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            int count = Math.min(lines.size(), limits.maxReadLines());
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < count; i++) {
                String line = lines.get(i);
                if (line.length() > limits.maxLineChars()) {
                    line = line.substring(0, limits.maxLineChars()) + "...[line truncated]";
                }
                result.append(i + 1).append(": ").append(line).append('\n');
            }
            if (lines.size() > count) result.append("...[file truncated]");
            readFiles.add(file);
            return result.toString();
        } catch (IOException e) {
            throw failure("failed to read " + path, e);
        }
    }

    /**
     * 创建或覆盖工作空间内的 UTF-8 文件。
     *
     * <p>如果目标文件已存在但当前实例没有先调用过 {@code read}，会抛出 {@code FILE_NOT_READ} 异常，避免模型在未了解内容的情况下覆盖用户文件。 超过
     * {@link SandboxLimits#maxFileBytes()} 的内容会抛出 {@code FILE_TOO_LARGE}。
     *
     * @param path 相对工作空间的路径
     * @param content 完整文件内容，{@code null} 视为空字符串
     * @return 写入字节数和相对逻辑路径，格式为 {@code Wrote N bytes to a/b.txt}
     */
    @Tool(
            name = "write",
            value =
                    "Create or overwrite a UTF-8 file inside the workspace. Existing files must be read first.")
    public String write(
            @P(name = "path", value = "Workspace-relative file path") String path,
            @P(name = "content", value = "Complete UTF-8 file content") String content) {
        Path file = workspace.resolveForCreate(path);
        if (Files.exists(file) && !readFiles.contains(workspace.resolveExisting(path))) {
            throw new IllegalStateException(
                    "FILE_NOT_READ: read the existing file before writing it");
        }
        byte[] bytes = content == null ? new byte[0] : content.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > limits.maxFileBytes()) {
            throw new IllegalArgumentException("FILE_TOO_LARGE: content exceeds configured limit");
        }
        try {
            Path parent = file.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.write(
                    file,
                    bytes,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE);
            readFiles.add(file.toRealPath());
            return "Wrote "
                    + bytes.length
                    + " bytes to "
                    + logical(workspace.root().relativize(file));
        } catch (IOException e) {
            throw failure("failed to write " + path, e);
        }
    }

    /**
     * 在已读取的工作空间文件中替换唯一匹配的文本片段。
     *
     * <p>要求文件已被 {@code read} 过、{@code oldText} 非空且在整个文件中恰好匹配一次； 找不到或匹配多次都会抛出 {@link
     * IllegalArgumentException}，避免误改。 替换后的内容同样受 {@link SandboxLimits#maxFileBytes()} 限制。
     *
     * @param path 相对工作空间的路径
     * @param oldText 需要被替换的精确原文，不能为空
     * @param newText 替换后的文本，{@code null} 视为空字符串
     * @return 被编辑文件的相对逻辑路径，格式为 {@code Edited a/b.txt}
     */
    @Tool(
            name = "edit",
            value = "Replace one unique text occurrence in a previously read workspace file.")
    public String edit(
            @P(name = "path", value = "Workspace-relative file path") String path,
            @P(name = "oldText", value = "Exact text to replace") String oldText,
            @P(name = "newText", value = "Replacement text") String newText) {
        Path file = requireRegularFile(path);
        if (!readFiles.contains(file)) {
            throw new IllegalStateException("FILE_NOT_READ: read the file before editing it");
        }
        if (oldText == null || oldText.isEmpty()) {
            throw new IllegalArgumentException("oldText must not be empty");
        }
        try {
            String content = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            int first = content.indexOf(oldText);
            if (first < 0) throw new IllegalArgumentException("oldText was not found");
            if (content.indexOf(oldText, first + oldText.length()) >= 0) {
                throw new IllegalArgumentException("oldText must match exactly once");
            }
            String updated =
                    content.substring(0, first)
                            + (newText == null ? "" : newText)
                            + content.substring(first + oldText.length());
            byte[] bytes = updated.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > limits.maxFileBytes()) {
                throw new IllegalArgumentException(
                        "FILE_TOO_LARGE: edited content exceeds configured limit");
            }
            Files.write(file, bytes, StandardOpenOption.TRUNCATE_EXISTING);
            return "Edited " + logical(workspace.root().relativize(file));
        } catch (IOException e) {
            throw failure("failed to edit " + path, e);
        }
    }

    /**
     * 用 Java 正则表达式搜索工作空间内的 UTF-8 文本文件。
     *
     * <p>只搜索工作空间内普通文本文件，跳过超过 {@link SandboxLimits#maxFileBytes()} 的文件， 读取失败的单个文件会被跳过而不影响整体搜索。最多返回
     * {@link SandboxLimits#maxSearchResults()} 条结果。
     *
     * <p>每条结果格式为 {@code <逻辑相对路径>:<行号>:<该行内容>}，路径统一使用 {@code /}。
     *
     * @param regex Java 正则表达式
     * @param path 相对工作空间的搜索文件或目录；为空时搜索整个工作空间根目录
     * @return 匹配结果按行拼接；无匹配时返回 {@code No matches}
     */
    @Tool(name = "grep", value = "Search UTF-8 workspace files with a Java regular expression.")
    public String grep(
            @P(name = "regex", value = "Java regular expression") String regex,
            @P(name = "path", value = "File or directory relative to workspace") String path) {
        final Pattern compiled = Pattern.compile(regex);
        final Path target =
                workspace.resolveExisting(path == null || path.trim().isEmpty() ? "." : path);
        List<String> results = new ArrayList<String>();
        try (Stream<Path> paths =
                Files.isDirectory(target) ? Files.walk(target) : Stream.of(target)) {
            java.util.Iterator<Path> iterator = paths.iterator();
            while (iterator.hasNext() && results.size() < limits.maxSearchResults()) {
                Path file = iterator.next();
                if (!Files.isRegularFile(file) || Files.size(file) > limits.maxFileBytes())
                    continue;
                List<String> lines;
                try {
                    lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                } catch (IOException ignored) {
                    continue;
                }
                for (int i = 0;
                        i < lines.size() && results.size() < limits.maxSearchResults();
                        i++) {
                    Matcher matcher = compiled.matcher(lines.get(i));
                    if (matcher.find()) {
                        results.add(
                                logical(workspace.root().relativize(file))
                                        + ":"
                                        + (i + 1)
                                        + ":"
                                        + lines.get(i));
                    }
                }
            }
        } catch (IOException e) {
            throw failure("grep failed", e);
        }
        return join(results);
    }

    /**
     * 用逻辑相对路径匹配工作空间内的文件（纯 JDK 实现，跨平台一致）。
     *
     * <p>模式使用 {@code /} 分隔的相对路径，例如 {@code **}{@code /*.java}；结果按逻辑路径排序， 最多返回 {@link
     * SandboxLimits#maxSearchResults()} 条。实现只依赖 {@link Files#walk}， 不调用宿主 shell，因此在 Windows 上同样可用。
     *
     * @param pattern 相对工作空间的 glob 模式
     * @return 匹配到的逻辑路径列表；无匹配时返回 {@code No matches}
     */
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
                String relative = logical(workspace.root().relativize(file));
                if (Files.isRegularFile(file) && matcher.matches(relative)) {
                    matches.add(relative);
                }
            }
        } catch (IOException e) {
            throw failure("glob failed", e);
        }
        Collections.sort(matches);
        return join(matches);
    }

    /** 将物理相对路径转换成工具输出使用的逻辑路径（统一使用 {@code /}）。 */
    private static String logical(Path path) {
        return path.toString().replace('\\', '/');
    }

    /**
     * 解析工作空间内的相对/绝对路径，并校验它确实指向一个普通文件。
     *
     * @param path 待校验的路径
     * @return 解析后的真实绝对路径
     * @throws IllegalArgumentException 路径不存在、越界或不是普通文件时抛出
     */
    public Path requireRegularFile(String path) {
        Path file = workspace.resolveExisting(path);
        if (!Files.isRegularFile(file))
            throw new IllegalArgumentException("not a regular file: " + path);
        return file;
    }

    private void ensureSize(Path file) {
        try {
            if (Files.size(file) > limits.maxFileBytes()) {
                throw new IllegalArgumentException("FILE_TOO_LARGE: " + file);
            }
        } catch (IOException e) {
            throw failure("failed to inspect file", e);
        }
    }

    /**
     * 把多行结果拼成工具输出文本。
     *
     * @param values 结果行
     * @return 非空列表按换行拼接；空列表返回 {@code No matches}
     */
    public static String join(List<String> values) {
        if (values.isEmpty()) return "No matches";
        StringBuilder result = new StringBuilder();
        for (String value : values) result.append(value).append('\n');
        return result.toString();
    }

    /**
     * 统一包装工具执行期间的 I/O 异常。
     *
     * @param message 业务层可读的操作说明，例如 {@code failed to read foo.txt}
     * @param cause 原始异常
     * @return 带原始 cause 的 {@link IllegalStateException}
     */
    public static IllegalStateException failure(String message, Exception cause) {
        return new IllegalStateException(message + ": " + cause.getMessage(), cause);
    }
}
