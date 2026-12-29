package cloud.changlu.agentforge.harness.runtime.local.tool.common;

import java.util.regex.Pattern;

/**
 * Matches workspace-relative paths using a platform-independent glob pattern.
 *
 * <p>Both the candidate path and the pattern use '/' as separator. Supports '*', '?', '**',
 * character classes ('[abc]'), braces ('{a,b}') and escaping with backslash.
 */
public final class LogicalGlobMatcher {
    private final Pattern pattern;

    public LogicalGlobMatcher(String glob) {
        if (glob == null || glob.trim().isEmpty()) {
            throw new IllegalArgumentException("glob pattern must not be blank");
        }
        String normalized = glob.trim().replace('\\', '/');
        this.pattern = Pattern.compile(toRegex(normalized), Pattern.DOTALL);
    }

    public boolean matches(String logicalPath) {
        if (logicalPath == null) return false;
        return pattern.matcher(logicalPath.replace('\\', '/')).matches();
    }

    private static String toRegex(String glob) {
        StringBuilder regex = new StringBuilder("^");
        int i = 0;
        while (i < glob.length()) {
            char ch = glob.charAt(i);
            if (ch == '*') {
                if (i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
                    // '**/' matches zero or more path segments; '**' matches anything.
                    if (i + 2 < glob.length() && glob.charAt(i + 2) == '/') {
                        regex.append("(?:.*/)?");
                        i += 3;
                    } else {
                        regex.append(".*");
                        i += 2;
                    }
                } else {
                    regex.append("[^/]*");
                    i++;
                }
                continue;
            }
            if (ch == '?') {
                regex.append("[^/]");
                i++;
                continue;
            }
            if (ch == '[') {
                int j = glob.indexOf(']', i + 1);
                if (j > 0) {
                    regex.append(glob, i, j + 1);
                    i = j + 1;
                } else {
                    regex.append("\\[");
                    i++;
                }
                continue;
            }
            if (ch == '{') {
                int j = glob.indexOf('}', i + 1);
                if (j > 0) {
                    String[] options = glob.substring(i + 1, j).split(",", -1);
                    regex.append("(?:");
                    for (int k = 0; k < options.length; k++) {
                        if (k > 0) regex.append('|');
                        regex.append(Pattern.quote(options[k]));
                    }
                    regex.append(')');
                    i = j + 1;
                } else {
                    regex.append("\\{");
                    i++;
                }
                continue;
            }
            if ("\\.[]{}()+-^$|".indexOf(ch) >= 0) regex.append('\\');
            regex.append(ch);
            i++;
        }
        return regex.append('$').toString();
    }
}
