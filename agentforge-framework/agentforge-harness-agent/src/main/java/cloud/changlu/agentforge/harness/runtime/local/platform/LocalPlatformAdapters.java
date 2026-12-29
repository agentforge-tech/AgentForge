package cloud.changlu.agentforge.harness.runtime.local.platform;

import java.util.Locale;

/** Detects the current host platform in one place. */
public final class LocalPlatformAdapters {
    private LocalPlatformAdapters() {}

    public static LocalPlatformAdapter detect() {
        return detect(null);
    }

    public static LocalPlatformAdapter detect(String configuredShell) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            String shell = configuredShell;
            // LocalRuntimeOptions keeps /bin/sh as its legacy default; it is not a Windows shell.
            if (shell == null || shell.trim().isEmpty() || "/bin/sh".equals(shell.trim())) {
                shell = null;
            }
            return new WindowsPlatformAdapter(shell);
        }
        return new UnixPlatformAdapter(configuredShell);
    }
}
