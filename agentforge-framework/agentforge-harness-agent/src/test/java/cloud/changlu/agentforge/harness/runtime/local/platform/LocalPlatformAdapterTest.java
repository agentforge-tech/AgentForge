package cloud.changlu.agentforge.harness.runtime.local.platform;

import cloud.changlu.agentforge.harness.runtime.local.tool.LocalTool;

import org.junit.Test;

import java.nio.file.Paths;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LocalPlatformAdapterTest {

    @Test
    public void unixAdapterUsesConfiguredShellAndLogicalSlash() {
        UnixPlatformAdapter adapter = new UnixPlatformAdapter("/bin/zsh");
        assertEquals(Arrays.asList("/bin/zsh", "-lc", "echo ok"), adapter.shellCommand("echo ok"));
        assertEquals(
                "src/main/Demo.java", adapter.logicalPath(Paths.get("src", "main", "Demo.java")));
        assertTrue(adapter.supports("rg"));
        assertTrue(adapter.supports("glob"));
    }

    @Test
    public void windowAdapterUsesPowerShellByDefaultAndDisablesUnverifiedTools() {
        WindowsPlatformAdapter adapter = new WindowsPlatformAdapter();
        java.util.List<String> command = adapter.shellCommand("dir");
        assertEquals("powershell.exe", command.get(0));
        assertTrue(command.contains("-EncodedCommand"));
        assertFalse(command.contains("-Command"));
        int index = command.indexOf("-EncodedCommand");
        String decoded =
                new String(
                        java.util.Base64.getDecoder().decode(command.get(index + 1)),
                        java.nio.charset.StandardCharsets.UTF_16LE);
        assertTrue(decoded.contains("dir"));
        assertTrue(decoded.contains("[Console]::OutputEncoding"));
        assertEquals(
                "C:/work/src/Main.java",
                adapter.logicalPath(Paths.get("C:\\work\\src\\Main.java")));
        assertTrue(adapter.supports("read"));
        assertTrue(adapter.supports("write"));
        assertTrue(adapter.supports("edit"));
        assertTrue(adapter.supports("grep"));
        assertTrue(adapter.supports("bash"));
        assertTrue(adapter.supports("glob"));
        assertFalse(adapter.supports("rg"));
    }

    @Test
    public void windowAdapterSupportsCmdAndDoesNotUseUnixArgs() {
        WindowsPlatformAdapter adapter = new WindowsPlatformAdapter("cmd.exe");
        assertEquals(
                Arrays.asList("cmd.exe", "/d", "/s", "/c", "dir"), adapter.shellCommand("dir"));
    }

    @Test
    public void enumMapsToolNamesAndUnknownNamesAreUnsupported() {
        assertEquals(LocalTool.READ, LocalTool.fromName("read"));
        assertEquals(LocalTool.RG, LocalTool.fromName("RG"));
        assertEquals(LocalTool.GLOB, LocalTool.fromName("glob"));
        assertEquals(null, LocalTool.fromName("unknown"));
        assertEquals(null, LocalTool.fromName(" "));
        assertTrue(new UnixPlatformAdapter().supports(LocalTool.BASH));
        assertTrue(new WindowsPlatformAdapter().supports(LocalTool.BASH));
        assertFalse(new WindowsPlatformAdapter().supports(LocalTool.RG));
        assertFalse(new WindowsPlatformAdapter().supports((String) null));
        assertFalse(new WindowsPlatformAdapter().supports("unknown"));
    }

    @Test
    public void detectionTreatsLegacyUnixDefaultAsUnsetOnWindows() {
        String original = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Windows 10");
            LocalPlatformAdapter adapter = LocalPlatformAdapters.detect("/bin/sh");
            assertTrue(adapter instanceof WindowsPlatformAdapter);
            assertEquals("powershell.exe", adapter.shellCommand("dir").get(0));
        } finally {
            System.setProperty("os.name", original);
        }
    }
}
