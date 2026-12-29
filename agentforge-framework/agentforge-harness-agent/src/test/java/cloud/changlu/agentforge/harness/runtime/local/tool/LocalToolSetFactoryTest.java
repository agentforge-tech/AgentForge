package cloud.changlu.agentforge.harness.runtime.local.tool;

import cloud.changlu.agentforge.harness.runtime.local.config.LocalRuntimeOptions;
import cloud.changlu.agentforge.harness.runtime.local.platform.UnixPlatformAdapter;
import cloud.changlu.agentforge.harness.runtime.local.platform.WindowsPlatformAdapter;
import cloud.changlu.agentforge.harness.runtime.local.workspace.Workspace;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LocalToolSetFactoryTest {
    @Rule public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void windowsRegistersCommonAndShellButNotGlobOrRg() throws Exception {
        Workspace workspace =
                Workspace.builder()
                        .root(temporaryFolder.newFolder("windows-tools").toPath())
                        .build();
        LocalRuntimeTools tools =
                LocalToolSetFactory.create(
                        workspace, LocalRuntimeOptions.defaults(), new WindowsPlatformAdapter());
        try {
            Set<String> names = registeredToolNames(tools);
            assertTrue(names.contains("read"));
            assertTrue(names.contains("write"));
            assertTrue(names.contains("edit"));
            assertTrue(names.contains("grep"));
            assertTrue(names.contains("bash"));
            assertFalse(names.contains("glob"));
            assertFalse(names.contains("rg"));
        } finally {
            tools.close();
        }
    }

    @Test
    public void unixRegistersGlobAndRg() throws Exception {
        Workspace workspace =
                Workspace.builder().root(temporaryFolder.newFolder("unix-tools").toPath()).build();
        LocalRuntimeTools tools =
                LocalToolSetFactory.create(
                        workspace, LocalRuntimeOptions.defaults(), new UnixPlatformAdapter());
        try {
            Set<String> names = registeredToolNames(tools);
            assertTrue(names.contains("glob"));
            assertTrue(names.contains("rg"));
            assertTrue(names.contains("bash"));
        } finally {
            tools.close();
        }
    }

    @Test
    public void windowsLegacyDelegatesFailWithStableError() throws Exception {
        Workspace workspace =
                Workspace.builder()
                        .root(temporaryFolder.newFolder("windows-legacy").toPath())
                        .build();
        LocalRuntimeTools tools =
                LocalToolSetFactory.create(
                        workspace, LocalRuntimeOptions.defaults(), new WindowsPlatformAdapter());
        try {
            try {
                tools.glob("**/*.txt");
                throw new AssertionError("glob must be unavailable");
            } catch (IllegalStateException expected) {
                assertTrue(expected.getMessage().contains("LOCAL_TOOL_UNAVAILABLE: glob"));
            }
            try {
                tools.rg("x", ".");
                throw new AssertionError("rg must be unavailable");
            } catch (IllegalStateException expected) {
                assertTrue(expected.getMessage().contains("LOCAL_TOOL_UNAVAILABLE: rg"));
            }
        } finally {
            tools.close();
        }
    }

    private static Set<String> registeredToolNames(LocalRuntimeTools tools) {
        Set<String> names = new HashSet<String>();
        for (Object object : tools.toolObjects()) {
            for (Method method : object.getClass().getDeclaredMethods()) {
                cloud.changlu.agentforge.model.tool.Tool annotation =
                        method.getAnnotation(cloud.changlu.agentforge.model.tool.Tool.class);
                if (annotation != null) names.add(annotation.name());
            }
        }
        return names;
    }
}
