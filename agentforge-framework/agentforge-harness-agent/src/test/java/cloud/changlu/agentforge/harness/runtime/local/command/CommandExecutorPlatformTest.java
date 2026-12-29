package cloud.changlu.agentforge.harness.runtime.local.command;

import cloud.changlu.agentforge.harness.runtime.local.config.LocalRuntimeOptions;
import cloud.changlu.agentforge.harness.runtime.local.platform.UnixPlatformAdapter;
import cloud.changlu.agentforge.harness.runtime.local.workspace.Workspace;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CommandExecutorPlatformTest {

    @Rule public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void executesExplicitExecutableWithoutShell() throws Exception {
        Workspace workspace =
                Workspace.builder()
                        .root(temporaryFolder.newFolder("direct-command").toPath())
                        .build();
        CommandExecutor executor =
                new CommandExecutor(
                        workspace,
                        LocalRuntimeOptions.builder().commandTimeoutMillis(2000).build(),
                        new UnixPlatformAdapter("/bin/sh"));
        try {
            CommandResult result = executor.execute("/bin/echo", Arrays.asList("hello", "world"));
            assertEquals(0, result.exitCode());
            assertTrue(result.output().trim().equals("hello world"));
        } finally {
            executor.close();
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsBlankDirectExecutable() throws Exception {
        Workspace workspace =
                Workspace.builder()
                        .root(temporaryFolder.newFolder("blank-command").toPath())
                        .build();
        CommandExecutor executor =
                new CommandExecutor(
                        workspace,
                        LocalRuntimeOptions.builder().commandTimeoutMillis(1000).build(),
                        new UnixPlatformAdapter("/bin/sh"));
        try {
            executor.execute(" ", Arrays.asList("x"));
        } finally {
            executor.close();
        }
    }

    @Test
    public void decodesUtf8OutputAndFallsBackToGbkForLegacyOutput() {
        String chinese = "预算申请表 中文输出";
        assertEquals(
                chinese,
                CommandExecutor.decode(chinese.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        // 模拟 Windows 中文控制台输出的 GBK 字节，UTF-8 严格解码会失败并回退到 GBK
        byte[] gbk = chinese.getBytes(java.nio.charset.Charset.forName("GBK"));
        assertEquals(chinese, CommandExecutor.decode(gbk));
    }

    @Test
    public void timeoutKeepsPartialOutputAndReportsTimedOut() throws Exception {
        Workspace workspace =
                Workspace.builder()
                        .root(temporaryFolder.newFolder("timeout-command").toPath())
                        .build();
        CommandExecutor executor =
                new CommandExecutor(
                        workspace,
                        LocalRuntimeOptions.builder().commandTimeoutMillis(500).build(),
                        new UnixPlatformAdapter("/bin/sh"));
        try {
            CommandResult result = executor.execute("/bin/sh", Arrays.asList("-c", "sleep 5"));
            assertTrue(result.timedOut());
            assertTrue(result.output().contains("timed out"));
        } finally {
            executor.close();
        }
    }

    @Test
    public void explicitTimeoutOverridesDefault() throws Exception {
        Workspace workspace =
                Workspace.builder()
                        .root(temporaryFolder.newFolder("explicit-timeout").toPath())
                        .build();
        CommandExecutor executor =
                new CommandExecutor(
                        workspace,
                        LocalRuntimeOptions.builder().commandTimeoutMillis(60000).build(),
                        new UnixPlatformAdapter("/bin/sh"));
        try {
            CommandResult result =
                    executor.execute("/bin/sh", Arrays.asList("-c", "sleep 5"), 500L);
            assertTrue(result.timedOut());
        } finally {
            executor.close();
        }
    }
}
