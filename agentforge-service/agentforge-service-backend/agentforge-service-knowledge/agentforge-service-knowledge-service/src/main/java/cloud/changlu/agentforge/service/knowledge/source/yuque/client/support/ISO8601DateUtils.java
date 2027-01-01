package cloud.changlu.agentforge.service.knowledge.source.yuque.client.support;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;

/**
 * ISO 8601 时间格式工具类（UTC）。
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class ISO8601DateUtils {

    private static final String ISO_8601_PATTERN = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'";

    private static final ThreadLocal<SimpleDateFormat> THREAD_LOCAL =
            ThreadLocal.withInitial(
                    () -> {
                        SimpleDateFormat sdf = new SimpleDateFormat(ISO_8601_PATTERN);
                        sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
                        return sdf;
                    });

    private ISO8601DateUtils() {}

    public static Date parse(String iso8601String) throws ParseException {
        if (iso8601String == null || iso8601String.trim().isEmpty()) {
            return new Date();
        }
        String value = iso8601String.trim();
        if (value.length() == 20 && value.endsWith("Z")) {
            return THREAD_LOCAL.get().parse(value);
        }
        // Fallback: try pattern without millis
        try {
            SimpleDateFormat fallback = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
            fallback.setTimeZone(TimeZone.getTimeZone("UTC"));
            return fallback.parse(value);
        } catch (ParseException ignored) {
            return THREAD_LOCAL.get().parse(value);
        }
    }

    public static String format(Date date) {
        return THREAD_LOCAL.get().format(date);
    }
}
