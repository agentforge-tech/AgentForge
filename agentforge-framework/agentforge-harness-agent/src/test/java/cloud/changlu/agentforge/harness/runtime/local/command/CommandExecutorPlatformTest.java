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
}
