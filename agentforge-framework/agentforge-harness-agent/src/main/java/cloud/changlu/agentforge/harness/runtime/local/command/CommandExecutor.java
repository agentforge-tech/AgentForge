package cloud.changlu.agentforge.harness.runtime.local.command;

import cloud.changlu.agentforge.harness.runtime.local.config.LocalRuntimeOptions;
import cloud.changlu.agentforge.harness.runtime.local.platform.LocalPlatformAdapter;
import cloud.changlu.agentforge.harness.runtime.local.platform.LocalPlatformAdapters;
import cloud.changlu.agentforge.harness.runtime.local.workspace.Workspace;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Executes foreground shell commands inside one workspace. */
public final class CommandExecutor implements AutoCloseable {

    /** Windows 中文环境控制台默认代码页对应的字符集，仅作为 UTF-8 解码失败时的回退。 */
    private static final Charset GBK = Charset.forName("GBK");

    private static final boolean WINDOWS =
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

    private final Workspace workspace;
    private final LocalRuntimeOptions options;
    private final LocalPlatformAdapter platform;
    private final Set<Process> active =
            java.util.Collections.newSetFromMap(new ConcurrentHashMap<Process, Boolean>());
    private volatile boolean closed;

    public CommandExecutor(Workspace workspace, LocalRuntimeOptions options) {
        this(workspace, options, LocalPlatformAdapters.detect(options.shell()));
    }

    public CommandExecutor(
            Workspace workspace, LocalRuntimeOptions options, LocalPlatformAdapter platform) {
        this.workspace = workspace;
        this.options = options;
        this.platform = platform;
    }

    public LocalPlatformAdapter platformAdapter() {
        return platform;
    }

    public CommandResult execute(String command) {
        return execute(command, options.commandTimeoutMillis());
    }

    /** Executes a shell command with an explicit timeout (used by tools that accept one). */
    public CommandResult execute(String command, long timeoutMillis) {
        if (closed) throw new IllegalStateException("command executor is closed");
        if (command == null || command.trim().isEmpty()) {
            throw new IllegalArgumentException("command must not be blank");
        }
        return executeCommandLine(platform.shellCommand(command), timeoutMillis);
    }

    /** Executes an executable directly with arguments, without an intermediate shell. */
    public CommandResult execute(String executable, List<String> arguments) {
        return execute(executable, arguments, options.commandTimeoutMillis());
    }

    /** Executes an executable directly with arguments and an explicit timeout. */
    public CommandResult execute(String executable, List<String> arguments, long timeoutMillis) {
        if (closed) throw new IllegalStateException("command executor is closed");
        if (executable == null || executable.trim().isEmpty()) {
            throw new IllegalArgumentException("executable must not be blank");
        }
        List<String> commandLine = new ArrayList<String>();
        commandLine.add(executable);
        if (arguments != null) commandLine.addAll(arguments);
        return executeCommandLine(commandLine, timeoutMillis);
    }

    private CommandResult executeCommandLine(List<String> commandLine, long timeoutMillis) {
        long effectiveTimeout = timeoutMillis > 0 ? timeoutMillis : options.commandTimeoutMillis();
        Process process = null;
        try {
            ProcessBuilder builder =
                    new ProcessBuilder(commandLine)
                            .directory(workspace.workingDirectory().toFile())
                            .redirectErrorStream(true);
            // 强制子进程输出 UTF-8：PowerShell/cmd 默认使用系统代码页（中文 Windows 为 GBK），
            // 不统一编码时工具输出会变成乱码，模型无法据此判断执行结果。
            Map<String, String> env = builder.environment();
            env.put("PYTHONUTF8", "1");
            env.put("PYTHONIOENCODING", "utf-8");
            process = builder.start();
            active.add(process);
            final Process running = process;
            final ByteArrayOutputStream output = new ByteArrayOutputStream();
            Thread reader =
                    new Thread(
                            new Runnable() {
                                @Override
                                public void run() {
                                    copy(running.getInputStream(), output);
                                }
                            },
                            "agentforge-command-output");
            reader.setDaemon(true);
            reader.start();
            boolean finished = process.waitFor(effectiveTimeout, TimeUnit.MILLISECONDS);
            if (!finished) terminate(process);
            reader.join(1000L);
            String text = decode(output.toByteArray());
            if (!finished) {
                text =
                        (text.isEmpty() ? "" : text + "\n")
                                + "...[command timed out after "
                                + effectiveTimeout
                                + "ms; partial output above]";
            }
            if (text.length() > options.maxCommandOutputChars()) {
                text =
                        text.substring(0, options.maxCommandOutputChars())
                                + "\n...[output truncated]";
            }
            return new CommandResult(finished ? process.exitValue() : -1, !finished, text);
        } catch (IOException e) {
            throw new IllegalStateException("failed to start command: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (process != null) terminate(process);
            throw new IllegalStateException("command interrupted", e);
        } finally {
            if (process != null) active.remove(process);
        }
    }

    /**
     * 解码命令输出：优先严格按 UTF-8 解析，失败时回退到 GBK（Windows 中文代码页）。
     *
     * <p>Windows 下并非所有子进程都会遵循 UTF-8 环境变量（cmd 内建命令、部分系统工具仍按 代码页输出），因此不能假设输出一定是 UTF-8；严格解码 +
     * 回退可以同时覆盖两种情况。
     */
    static String decode(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, GBK);
        }
    }

    /** 终止进程；Windows 下连同子进程树一起结束（例如 powershell 派生的 python）。 */
    private static void terminate(Process process) {
        if (process == null) return;
        if (WINDOWS) {
            long pid = pidOf(process);
            if (pid > 0) {
                try {
                    Process killer =
                            new ProcessBuilder("taskkill", "/F", "/T", "/PID", String.valueOf(pid))
                                    .redirectErrorStream(true)
                                    .start();
                    killer.waitFor(2000L, TimeUnit.MILLISECONDS);
                } catch (Exception ignored) {
                    // 回退到 destroyForcibly
                }
            }
        }
        process.destroyForcibly();
    }

    /** 读取进程 PID：JDK 9+ 直接有 pid() 方法，JDK 8 通过反射兼容。 */
    private static long pidOf(Process process) {
        try {
            Method pid = Process.class.getMethod("pid");
            Object value = pid.invoke(process);
            return value instanceof Number ? ((Number) value).longValue() : -1L;
        } catch (Exception ignored) {
            return -1L;
        }
    }

    private static void copy(InputStream input, ByteArrayOutputStream output) {
        byte[] buffer = new byte[4096];
        int read;
        try {
            while ((read = input.read(buffer)) >= 0) output.write(buffer, 0, read);
        } catch (IOException ignored) {
            // Process termination commonly closes the stream.
        }
    }

    public void cancelAll() {
        for (Process process : active) terminate(process);
    }

    @Override
    public void close() {
        closed = true;
        cancelAll();
    }
}
