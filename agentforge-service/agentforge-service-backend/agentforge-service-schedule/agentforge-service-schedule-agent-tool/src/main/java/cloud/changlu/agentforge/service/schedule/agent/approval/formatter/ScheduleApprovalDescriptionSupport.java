package cloud.changlu.agentforge.service.schedule.agent.approval.formatter;

import cloud.changlu.agentforge.service.schedule.agent.context.ScheduleToolException;
import cloud.changlu.agentforge.service.schedule.agent.context.ScheduleToolPrincipal;
import cloud.changlu.agentforge.service.schedule.agent.tool.ScheduleExpressionCompiler;
import cloud.changlu.agentforge.service.schedule.agent.tool.dto.ScheduleSpec;
import cloud.changlu.agentforge.service.schedule.domain.model.ScheduleConfModel;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleJobPageReq;
import cloud.changlu.agentforge.service.schedule.domain.req.ScheduleTaskPageReq;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobVo;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleTaskVo;
import cloud.changlu.agentforge.service.schedule.service.IAiAgentTaskShadeService;
import cloud.changlu.agentforge.service.schedule.service.IScheduleJobService;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 定时任务审批描述的只读查询、周期解析和安全 Markdown 公共能力。 */
@Component
@RequiredArgsConstructor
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

    ScheduleTaskVo task(Long operatorUserId, String aid, Long id) {
        if (aid == null || id == null) throw new ScheduleToolException("审批描述缺少任务上下文");
        int current = 1;
        do {
            ScheduleTaskPageReq req = new ScheduleTaskPageReq();
            req.setAid(aid);
            req.setCurrentPage(current);
            req.setPageSize(PAGE_SIZE);
            var page = principal.call(operatorUserId, () -> agentTaskService.pageTasks(req));
            ScheduleTaskVo found =
                    page.getData().stream()
                            .filter(item -> Objects.equals(item.getId(), id))
                            .findFirst()
                            .orElse(null);
            if (found != null) return found;
            if (current >= page.getTotalPage()) break;
            current++;
        } while (true);
        throw new ScheduleToolException("审批描述未找到当前Agent下的任务");
    }

    ScheduleJobVo run(Long operatorUserId, String aid, Long id) {
        if (aid == null || id == null) throw new ScheduleToolException("审批描述缺少实例上下文");
        int current = 1;
        do {
            ScheduleJobPageReq req = new ScheduleJobPageReq();
            req.setAid(aid);
            req.setCurrentPage(current);
            req.setPageSize(PAGE_SIZE);
            var page = principal.call(operatorUserId, () -> jobService.pageJobs(req));
            ScheduleJobVo found =
                    page.getData().stream()
                            .filter(item -> Objects.equals(item.getId(), id))
                            .findFirst()
                            .orElse(null);
            if (found != null) return found;
            if (current >= page.getTotalPage()) break;
            current++;
        } while (true);
        throw new ScheduleToolException("审批描述未找到当前Agent下的实例");
    }

    ScheduleTaskVo taskByScheduleTaskId(Long operatorUserId, String aid, Long taskId) {
        if (aid == null || taskId == null) return null;
        int current = 1;
        do {
            ScheduleTaskPageReq req = new ScheduleTaskPageReq();
            req.setAid(aid);
            req.setCurrentPage(current);
            req.setPageSize(PAGE_SIZE);
            var page = principal.call(operatorUserId, () -> agentTaskService.pageTasks(req));
            ScheduleTaskVo found =
                    page.getData().stream()
                            .filter(item -> Objects.equals(item.getTaskId(), taskId))
                            .findFirst()
                            .orElse(null);
            if (found != null) return found;
            if (current >= page.getTotalPage()) break;
            current++;
        } while (true);
        return null;
    }

    ScheduleSpec schedule(Map<String, Object> arguments) {
        Object value = arguments == null ? null : arguments.get("schedule");
        return value == null ? null : objectMapper.convertValue(value, ScheduleSpec.class);
    }

    String describe(ScheduleSpec spec) {
        if (spec == null || spec.getType() == null) return null;
        return switch (spec.getType().trim().toUpperCase()) {
            case "ONCE" -> "单次执行：" + spec.getDateTime();
            case "DAILY" -> "每天 " + spec.getTime();
            case "WEEKLY" -> "每周 " + weekdays(spec.getWeekdays()) + " " + spec.getTime();
            case "MONTHLY" -> "每月 " + spec.getDayOfMonth() + " 日 " + spec.getTime();
            case "CRON" -> "自定义 Cron：`" + escape(spec.getCronExpression()) + "`";
            default -> escape(spec.getType());
        };
    }

    String describe(ScheduleTaskVo task) {
        if (task == null) return null;
        ScheduleConfModel conf = task.getScheduleConfObj();
        if (conf == null && task.getScheduleConf() != null) {
            try {
                conf = objectMapper.readValue(task.getScheduleConf(), ScheduleConfModel.class);
            } catch (Exception ignored) {
                return escape(task.getScheduleConf());
            }
        }
        if (conf == null) return null;
        return switch (String.valueOf(conf.getDisplayType())) {
            case "day" -> "每天（`" + escape(conf.getConf()) + "`）";
            case "week" -> "每周（`" + escape(conf.getConf()) + "`）";
            case "month" -> "每月（`" + escape(conf.getConf()) + "`）";
            default -> "自定义（`" + escape(conf.getConf()) + "`）";
        };
    }

    List<String> nextExecutions(ScheduleSpec spec) {
        if (spec == null) return List.of();
        try {
            return compiler.nextExecutions(spec, "Asia/Shanghai", 3);
        } catch (Exception ignored) {
            return List.of();
        }
    }

    String text(Map<String, Object> arguments, String key) {
        Object value = arguments == null ? null : arguments.get(key);
        if (value == null) return null;
        String text = String.valueOf(value);
        return text.length() > MAX_TEXT_LENGTH ? text.substring(0, MAX_TEXT_LENGTH) + "…" : text;
    }

    Long longValue(Map<String, Object> arguments, String key) {
        Object value = arguments == null ? null : arguments.get(key);
        if (value instanceof Number number) return number.longValue();
        try {
            return value == null ? null : Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    String escape(String value) {
        if (value == null) return null;
        return value.replace("\\", "\\\\")
                .replace("*", "\\*")
                .replace("_", "\\_")
                .replace("`", "\\`")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String weekdays(List<Integer> values) {
        if (values == null) return "";
        String[] names = {"", "周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        return values.stream()
                .distinct()
                .sorted()
                .filter(value -> value != null && value >= 1 && value <= 7)
                .map(value -> names[value])
                .toList()
                .toString()
                .replace("[", "")
                .replace("]", "");
    }
}
