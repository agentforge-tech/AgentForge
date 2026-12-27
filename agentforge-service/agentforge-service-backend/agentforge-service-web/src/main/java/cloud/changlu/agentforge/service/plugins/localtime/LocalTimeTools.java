package cloud.changlu.agentforge.service.plugins.localtime;

import cloud.changlu.agentforge.model.tool.Tool;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 本地时间工具：无参本地插件的示例（安装即用，无配置表单）。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalTimeTools {

    @Tool(name = "now", value = "Get the current date-time in ISO-8601 format.")
    public String now() {
        return LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    @Tool(name = "today", value = "Get today's date (yyyy-MM-dd).")
    public String today() {
        return LocalDate.now().toString();
    }
}
