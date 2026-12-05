package cloud.changlu.agentforge.agent.extend.middlewares.todoplan.tool;

import cloud.changlu.agentforge.agent.extend.middlewares.todoplan.model.TodoItem;
import cloud.changlu.agentforge.agent.extend.middlewares.todoplan.model.TodoStatus;
import cloud.changlu.agentforge.agent.extend.middlewares.todoplan.validation.TodoValidator;
import cloud.changlu.agentforge.model.internal.json.Json;
import cloud.changlu.agentforge.model.tool.P;
import cloud.changlu.agentforge.model.tool.Tool;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Todo 计划内置工具。 */
public final class TodoPlanTool {

    public static final String TOOL_NAME = "todoplan";

    public static final String DESCRIPTION =
            "Replace the current session's complete todo list and return status counts.\n"
                    + "Pass a todos array containing at most 30 items. Each item must contain:\n"
                    + "- seq: a positive integer that defines the task order, unique in the list;\n"
                    + "- content: a non-blank task description of at most 300 characters;\n"
                    + "- status: 1=pending, 2=in_progress, 3=completed, 4=cancelled;\n"
                    + "- priority: 1=high, 2=medium, 3=low.\n"
                    + "At most one item may have status in_progress. Every call is a full "
                    + "replacement: include all items that should remain in the list, because "
                    + "omitted items are removed. Pass an empty array to clear the list.";

    /** 追加到系统提示词中的任务计划使用说明。 */
    public static final String SYSTEM_PROMPT =
            "# 任务计划（todoplan）\n\n"
                    + "## 何时使用\n"
                    + "任务需要多个步骤、多个工具，或无法在一次回复内完成时，先调用 todoplan 制定完整计划；简单问答和单步查询无需调用。\n\n"
                    + "## 执行过程中同步计划\n"
                    + "- 开始执行某项时，将该项设为进行中（status=2）；同一时间最多一项进行中。\n"
                    + "- 每完成一项任务，立即再次调用 todoplan，将该项改为已完成（status=3），并提交包含全部任务的最新计划；不要只在文字回复中说明进度。\n"
                    + "- 任务取消、无法继续或计划发生变化时，也要主动调用 todoplan 更新完整计划；已完成和已取消的任务继续保留在列表中。\n"
                    + "- 每次调用都是全量替换，遗漏的任务会从计划中移除。\n\n"
                    + "## 参数格式\n"
                    + "- 每项 seq 从 1 开始递增且唯一；content 简短、可执行。\n"
                    + "- seq、status、priority 必须是 JSON 数字，不得写成字符串名称。\n"
                    + "- status：1=待处理，2=进行中，3=已完成，4=已取消；priority：1=高，2=中，3=低。\n"
                    + "- 正确示例：{\"todos\":[{\"seq\":1,\"content\":\"梳理需求\",\"status\":2,\"priority\":1}]}。\n"
                    + "- 错误示例：\"status\":\"in_progress\"、\"priority\":\"high\"。";

    @Tool(name = TOOL_NAME, value = DESCRIPTION)
    public String plan(
            @P(value = "Complete replacement list of todo objects") List<TodoItem> todos) {
        List<TodoItem> normalized = TodoValidator.normalize(todos);
        return "Plan updated: "
                + count(normalized, TodoStatus.COMPLETED.getCode())
                + " completed, "
                + count(normalized, TodoStatus.IN_PROGRESS.getCode())
                + " in progress, "
                + count(normalized, TodoStatus.PENDING.getCode())
                + " pending.";
    }

    /** 将任务计划说明拼接到已有系统提示词后面。 */
    public static String appendSystemPrompt(String basePrompt) {
        if (basePrompt == null || basePrompt.trim().isEmpty()) {
            return SYSTEM_PROMPT;
        }
        return basePrompt + "\n\n" + SYSTEM_PROMPT;
    }

    /** 解析并校验 todoplan 入参，供 Middleware 监控使用。 */
    public static List<TodoItem> parsePlan(String arguments) {
        if (arguments == null || arguments.trim().isEmpty()) {
            throw new IllegalArgumentException("todoplan arguments must not be blank");
        }
        Map<String, Object> root = Json.parseObject(arguments);
        List<Object> rawTodos = Json.array(root.get("todos"));
        if (rawTodos == null) {
            throw new IllegalArgumentException("todos must be an array");
        }

        List<TodoItem> todos = new ArrayList<TodoItem>(rawTodos.size());
        for (Object rawTodo : rawTodos) {
            Map<String, Object> item = Json.object(rawTodo);
            if (item == null) {
                throw new IllegalArgumentException("todo item must be an object");
            }
            todos.add(
                    new TodoItem(
                            seq(item.get("seq")),
                            Json.string(item.get("content")),
                            code(item.get("status")),
                            code(item.get("priority"))));
        }
        return TodoValidator.normalize(todos);
    }

    private static long count(List<TodoItem> todos, int statusCode) {
        long count = 0L;
        for (TodoItem item : todos) {
            if (item.getStatus() != null && item.getStatus() == statusCode) {
                count++;
            }
        }
        return count;
    }

    private static Integer seq(Object raw) {
        return code(raw);
    }

    private static Integer code(Object raw) {
        if (raw instanceof Number) {
            return ((Number) raw).intValue();
        }
        if (raw instanceof String) {
            try {
                return Integer.valueOf((String) raw);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
