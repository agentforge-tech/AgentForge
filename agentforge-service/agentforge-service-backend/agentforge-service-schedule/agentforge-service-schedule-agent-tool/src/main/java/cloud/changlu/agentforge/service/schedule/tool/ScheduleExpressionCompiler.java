package cloud.changlu.agentforge.service.schedule.tool;

import cloud.changlu.agentforge.service.schedule.tool.exception.ScheduleToolException;
import cloud.changlu.agentforge.service.schedule.tool.domain.schedule.ScheduleSpec;
import cloud.changlu.agentforge.service.schedule.domain.model.ScheduleConfModel;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * 将模型生成的受控周期 DTO 编译为现有调度模块使用的 ScheduleConf JSON。
 *
 * <p>接受 {@code ONCE/DAILY/WEEKLY/MONTHLY} 结构化周期，以及用户明确要求时提供的 受控 {@code CRON}。自定义表达式必须使用 Spring 六段
 * CronExpression 语法并满足最低执行间隔， 并沿用调度模块的 {@code scheduleType/cronType/displayType/conf} 存储结构。
 *
 * <p>所有格式和范围校验集中在服务端完成，非法或含糊的周期统一返回 {@code INVALID_SCHEDULE}，由 Agent 使用 {@code ask_user} 继续补充信息。
 * 本类保持 JDK8 语法。
 */
@Component
public class ScheduleExpressionCompiler {
    private static final Duration MIN_CRON_INTERVAL = Duration.ofMinutes(5);
    private static final int CRON_INTERVAL_CHECK_COUNT = 10;
    private static final DateTimeFormatter OUTPUT_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final ObjectMapper objectMapper;

    public ScheduleExpressionCompiler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 校验结构化周期并编译成现有调度服务可直接保存的 JSON。
     *
     * @param spec 模型生成的受控周期，不允许为空或携带未支持的周期类型
     * @return 包含 scheduleType、cronType、displayType 和六段 Cron 的 JSON
     * @throws ScheduleToolException 参数缺失、格式错误、数值越界或序列化失败时抛出
     */
    public String compile(ScheduleSpec spec) {
        if (spec == null || spec.getType() == null) {
            throw new ScheduleToolException("INVALID_SCHEDULE: schedule不能为空");
        }
        String type = spec.getType().trim().toUpperCase(Locale.ROOT);
        ScheduleConfModel model = new ScheduleConfModel();
        model.setScheduleType(1);
        model.setCronType(1);
        switch (type) {
            case "ONCE":
                requireOnly(spec, "dateTime");
                if (spec.getDateTime() == null) {
                    throw invalid("ONCE需要dateTime");
                }
                LocalDateTime value;
                try {
                    value = LocalDateTime.parse(spec.getDateTime());
                } catch (Exception e) {
                    throw invalid("dateTime格式必须为ISO-8601本地日期时间，例如2026-08-28T09:00:00");
                }
                model.setDisplayType("custom");
                // 现有调度器使用 Spring 六段 CronExpression（不含年份字段）。
                model.setConf(
                        String.format(
                                "%d %d %d %d %d ?",
                                value.getSecond(),
                                value.getMinute(),
                                value.getHour(),
                                value.getDayOfMonth(),
                                value.getMonthValue()));
                break;
            case "DAILY":
                requireOnly(spec, "time");
                model.setDisplayType("day");
                model.setConf(cronTime(spec.getTime()) + " * * ?");
                break;
            case "WEEKLY":
                requireOnly(spec, "time", "weekdays");
                List<Integer> days = spec.getWeekdays();
                if (days == null || days.isEmpty() || containsInvalidWeekday(days)) {
                    throw invalid("WEEKLY需要1到7的weekdays");
                }
                // Spring CronExpression 使用 0/7=周日、1=周一……6=周六，
                // 与 Tool 对外约定的 1=周一……7=周日只需把周日 7 转成 0。
                String quartzDays =
                        days.stream()
                                .distinct()
                                .sorted()
                                .map(d -> String.valueOf(d == 7 ? 0 : d))
                                .collect(Collectors.joining(","));
                model.setDisplayType("week");
                model.setConf(cronTime(spec.getTime()) + " ? * " + quartzDays);
                break;
            case "MONTHLY":
                requireOnly(spec, "time", "dayOfMonth");
                if (spec.getDayOfMonth() == null
                        || spec.getDayOfMonth() < 1
                        || spec.getDayOfMonth() > 31) {
                    throw invalid("MONTHLY需要1到31的dayOfMonth");
                }
                model.setDisplayType("month");
                model.setConf(cronTime(spec.getTime()) + " " + spec.getDayOfMonth() + " * ?");
                break;
            case "CRON":
                requireOnly(spec, "cronExpression");
                String expression = validateCustomCron(spec.getCronExpression());
                model.setDisplayType("custom");
                model.setConf(expression);
                break;
            default:
                throw invalid("仅支持ONCE/DAILY/WEEKLY/MONTHLY/CRON");
        }
        try {
            return objectMapper.writeValueAsString(model);
        } catch (JsonProcessingException e) {
            throw new ScheduleToolException("INVALID_SCHEDULE: 周期序列化失败");
        }
    }

    /** 按会话时区计算未来执行时间，供 Tool Result 和审批描述共用。 */
    public List<String> nextExecutions(ScheduleSpec spec, String timezone, int count) {
        if (count <= 0) {
            return Collections.emptyList();
        }
        ZoneId zoneId;
        try {
            zoneId =
                    ZoneId.of(
                            timezone == null || timezone.trim().isEmpty()
                                    ? "Asia/Shanghai"
                                    : timezone);
        } catch (Exception e) {
            throw invalid("不支持的时区: " + timezone);
        }
        if (spec == null || spec.getType() == null) {
            throw invalid("schedule不能为空");
        }
        if ("ONCE".equalsIgnoreCase(spec.getType())) {
            try {
                LocalDateTime once = LocalDateTime.parse(spec.getDateTime());
                if (!once.isAfter(LocalDateTime.now(zoneId))) {
                    throw invalid("ONCE执行时间必须晚于当前时间");
                }
                List<String> values = new ArrayList<String>(1);
                values.add(once.format(OUTPUT_FORMATTER));
                return values;
            } catch (ScheduleToolException e) {
                throw e;
            } catch (Exception e) {
                throw invalid("dateTime格式必须为ISO-8601本地日期时间");
            }
        }
        try {
            ScheduleConfModel model =
                    objectMapper.readValue(compile(spec), ScheduleConfModel.class);
            CronExpression cron = CronExpression.parse(model.getConf());
            List<String> values = new ArrayList<String>(count);
            LocalDateTime next = LocalDateTime.now(zoneId);
            for (int i = 0; i < count; i++) {
                next = cron.next(next);
                if (next == null) {
                    break;
                }
                values.add(next.format(OUTPUT_FORMATTER));
            }
            return Collections.unmodifiableList(values);
        } catch (ScheduleToolException e) {
            throw e;
        } catch (Exception e) {
            throw invalid("无法计算下一次执行时间");
        }
    }

    private boolean containsInvalidWeekday(List<Integer> days) {
        for (Integer day : days) {
            if (day == null || day < 1 || day > 7) {
                return true;
            }
        }
        return false;
    }

    private String cronTime(String text) {
        if (text == null) {
            throw invalid("需要time，格式HH:mm");
        }
        LocalTime time;
        try {
            time = LocalTime.parse(text, DateTimeFormatter.ofPattern("HH:mm"));
        } catch (Exception e) {
            throw invalid("time格式必须为HH:mm");
        }
        return "0 " + time.getMinute() + " " + time.getHour();
    }

    private String validateCustomCron(String text) {
        if (text == null || text.trim().isEmpty()) {
            throw invalid("CRON需要cronExpression");
        }
        String expression = text.trim();
        if (expression.split("\\s+").length != 6) {
            throw invalid("cronExpression必须为Spring六段格式，不支持Unix五段Cron");
        }
        CronExpression cron;
        try {
            cron = CronExpression.parse(expression);
        } catch (IllegalArgumentException e) {
            throw invalid("cronExpression不是有效的Spring六段Cron");
        }

        LocalDateTime previous = cron.next(LocalDateTime.now());
        if (previous == null) {
            throw invalid("cronExpression无法产生下一次执行时间");
        }
        for (int i = 1; i < CRON_INTERVAL_CHECK_COUNT; i++) {
            LocalDateTime next = cron.next(previous);
            if (next == null) {
                break;
            }
            if (Duration.between(previous, next).compareTo(MIN_CRON_INTERVAL) < 0) {
                throw invalid("自定义Cron执行间隔不能短于5分钟");
            }
            previous = next;
        }
        return expression;
    }

    private void requireOnly(ScheduleSpec spec, String... allowedFields) {
        List<String> allowed = Arrays.asList(allowedFields);
        // 结构化 Tool 参数在某些模型/渠道下会为未使用字段填充 schema 默认值：
        // 空字符串、0 和空数组在语义上等于“未提供”，不应导致合法 CRON 被误判为字段混用。
        // 非空的其他类型字段仍然严格拒绝。
        boolean illegal =
                (hasText(spec.getDateTime()) && !allowed.contains("dateTime"))
                        || (hasText(spec.getTime()) && !allowed.contains("time"))
                        || (hasValues(spec.getWeekdays()) && !allowed.contains("weekdays"))
                        || (hasNonDefaultValue(spec.getDayOfMonth())
                                && !allowed.contains("dayOfMonth"))
                        || (hasText(spec.getCronExpression())
                                && !allowed.contains("cronExpression"));
        if (illegal) {
            throw invalid("不能混用不同schedule type的字段");
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private boolean hasValues(List<?> values) {
        return values != null && !values.isEmpty();
    }

    private boolean hasNonDefaultValue(Integer value) {
        return value != null && value != 0;
    }

    private ScheduleToolException invalid(String message) {
        return new ScheduleToolException("INVALID_SCHEDULE: " + message);
    }
}
