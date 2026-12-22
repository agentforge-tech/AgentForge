package cloud.changlu.agentforge.service.schedule.tool.approval.formatter;

import cloud.changlu.agentforge.service.schedule.tool.exception.ScheduleToolException;
import cloud.changlu.agentforge.service.schedule.tool.spi.ScheduleToolPrincipal;
import cloud.changlu.agentforge.service.schedule.tool.ScheduleExpressionCompiler;
import cloud.changlu.agentforge.service.schedule.tool.domain.schedule.ScheduleSpec;
import cloud.changlu.agentforge.service.schedule.common.pager.PageResult;
import cloud.changlu.agentforge.service.schedule.domain.model.ScheduleConfModel;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleJobPageReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskPageReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobVo;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;
import cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobService;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 定时任务审批描述的只读查询、周期解析和安全 Markdown 公共能力（JDK8）。 */
@Component
public class ScheduleApprovalDescriptionSupport {
    private static final int PAGE_SIZE = 50;
    private static final int MAX_TEXT_LENGTH = 300;
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final IAiAgentTaskShadeService agentTaskService;
    private final IScheduleJobService jobService;
    private final ScheduleExpressionCompiler compiler;
    private final ObjectMapper objectMapper;
    private final ScheduleToolPrincipal principal;

    public ScheduleApprovalDescriptionSupport(
            IAiAgentTaskShadeService agentTaskService,
            IScheduleJobService jobService,
            ScheduleExpressionCompiler compiler,
            ObjectMapper objectMapper,
            ScheduleToolPrincipal principal) {
        this.agentTaskService = agentTaskService;
        this.jobService = jobService;
        this.compiler = compiler;
        this.objectMapper = objectMapper;
        this.principal = principal;
    }

    ScheduleTaskVo task(Long operatorUserId, String aid, Long id) {
        if (aid == null || id == null) {
            throw new ScheduleToolException("审批描述缺少任务上下文");
        }
        int current = 1;
        do {
            final ScheduleTaskPageReq req = new ScheduleTaskPageReq();
            req.setAid(aid);
            req.setCurrentPage(current);
            req.setPageSize(PAGE_SIZE);
            PageResult<List<ScheduleTaskVo>> page =
                    principal.call(operatorUserId, () -> agentTaskService.pageTasks(req));
            ScheduleTaskVo found = null;
            for (ScheduleTaskVo item : page.getData()) {
                if (Objects.equals(item.getId(), id)) {
                    found = item;
                    break;
                }
            }
            if (found != null) {
                return found;
            }
            if (current >= page.getTotalPage()) {
                break;
            }
            current++;
        } while (true);
        throw new ScheduleToolException("审批描述未找到当前Agent下的任务");
    }

    ScheduleJobVo run(Long operatorUserId, String aid, Long id) {
        if (aid == null || id == null) {
            throw new ScheduleToolException("审批描述缺少实例上下文");
        }
        int current = 1;
        do {
            final ScheduleJobPageReq req = new ScheduleJobPageReq();
            req.setAid(aid);
            req.setCurrentPage(current);
            req.setPageSize(PAGE_SIZE);
            PageResult<List<ScheduleJobVo>> page =
                    principal.call(operatorUserId, () -> jobService.pageJobs(req));
            ScheduleJobVo found = null;
            for (ScheduleJobVo item : page.getData()) {
                if (Objects.equals(item.getId(), id)) {
                    found = item;
                    break;
                }
            }
            if (found != null) {
                return found;
            }
            if (current >= page.getTotalPage()) {
                break;
            }
            current++;
        } while (true);
        throw new ScheduleToolException("审批描述未找到当前Agent下的实例");
    }

    ScheduleTaskVo taskByScheduleTaskId(Long operatorUserId, String aid, Long taskId) {
        if (aid == null || taskId == null) {
            return null;
        }
        int current = 1;
        do {
            final ScheduleTaskPageReq req = new ScheduleTaskPageReq();
            req.setAid(aid);
            req.setCurrentPage(current);
            req.setPageSize(PAGE_SIZE);
            PageResult<List<ScheduleTaskVo>> page =
                    principal.call(operatorUserId, () -> agentTaskService.pageTasks(req));
            ScheduleTaskVo found = null;
            for (ScheduleTaskVo item : page.getData()) {
                if (Objects.equals(item.getTaskId(), taskId)) {
                    found = item;
                    break;
                }
            }
            if (found != null) {
                return found;
            }
            if (current >= page.getTotalPage()) {
                break;
            }
            current++;
        } while (true);
        return null;
    }

    /** 从扁平化的 Tool 参数组装周期，兼容 create/update 的审批展示。 */
    ScheduleSpec schedule(Map<String, Object> arguments) {
        if (arguments == null) {
            return null;
        }
        Object nested = arguments.get("schedule");
        if (nested != null) {
            return objectMapper.convertValue(nested, ScheduleSpec.class);
        }
        String type = text(arguments, "scheduleType");
        if (type == null) {
            return null;
        }
        ScheduleSpec spec = new ScheduleSpec();
        spec.setType(type);
        spec.setDateTime(text(arguments, "dateTime"));
        spec.setTime(text(arguments, "time"));
        spec.setCronExpression(text(arguments, "cronExpression"));
        spec.setDayOfMonth(integerValue(arguments, "dayOfMonth"));
        spec.setWeekdays(weekdays(text(arguments, "weekdays")));
        return spec;
    }

    String describe(ScheduleSpec spec) {
        if (spec == null || spec.getType() == null) {
            return null;
        }
        String type = spec.getType().trim().toUpperCase(Locale.ROOT);
        switch (type) {
            case "ONCE":
                return "单次执行：" + spec.getDateTime();
            case "DAILY":
                return "每天 " + spec.getTime();
            case "WEEKLY":
                return "每周 " + weekdaysText(spec.getWeekdays()) + " " + spec.getTime();
            case "MONTHLY":
                return "每月 " + spec.getDayOfMonth() + " 日 " + spec.getTime();
            case "CRON":
                return "自定义 Cron：`" + escape(spec.getCronExpression()) + "`";
            default:
                return escape(spec.getType());
        }
    }

    String describe(ScheduleTaskVo task) {
        if (task == null) {
            return null;
        }
        ScheduleConfModel conf = task.getScheduleConfObj();
        if (conf == null && task.getScheduleConf() != null) {
            try {
                conf = objectMapper.readValue(task.getScheduleConf(), ScheduleConfModel.class);
            } catch (Exception ignored) {
                return escape(task.getScheduleConf());
            }
        }
        if (conf == null) {
            return null;
        }
        switch (String.valueOf(conf.getDisplayType())) {
            case "day":
                return "每天（`" + escape(conf.getConf()) + "`）";
            case "week":
                return "每周（`" + escape(conf.getConf()) + "`）";
            case "month":
                return "每月（`" + escape(conf.getConf()) + "`）";
            default:
                return "自定义（`" + escape(conf.getConf()) + "`）";
        }
    }

    List<String> nextExecutions(ScheduleSpec spec) {
        if (spec == null) {
            return Collections.emptyList();
        }
        try {
            return compiler.nextExecutions(spec, "Asia/Shanghai", 3);
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
    }

    String text(Map<String, Object> arguments, String key) {
        Object value = arguments == null ? null : arguments.get(key);
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        return text.length() > MAX_TEXT_LENGTH ? text.substring(0, MAX_TEXT_LENGTH) + "…" : text;
    }

    Long longValue(Map<String, Object> arguments, String key) {
        Object value = arguments == null ? null : arguments.get(key);
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return value == null ? null : Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer integerValue(Map<String, Object> arguments, String key) {
        Long value = longValue(arguments, key);
        return value == null ? null : Integer.valueOf(value.intValue());
    }

    String escape(String value) {
        if (value == null) {
            return null;
        }
        return value.replace("\\", "\\\\")
                .replace("*", "\\*")
                .replace("_", "\\_")
                .replace("`", "\\`")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private List<Integer> weekdays(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        java.util.ArrayList<Integer> values = new java.util.ArrayList<Integer>();
        for (String part : text.split(",")) {
            String trimmed = part == null ? "" : part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                values.add(Integer.valueOf(trimmed));
            } catch (NumberFormatException ignored) {
                // 非法值交由编译器统一报错。
            }
        }
        return values.isEmpty() ? null : values;
    }

    private String weekdaysText(List<Integer> values) {
        if (values == null) {
            return "";
        }
        String[] names = {"", "周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        return values.stream()
                .distinct()
                .filter(value -> value != null && value >= 1 && value <= 7)
                .sorted()
                .map(value -> names[value])
                .collect(Collectors.joining("、"));
    }
}
