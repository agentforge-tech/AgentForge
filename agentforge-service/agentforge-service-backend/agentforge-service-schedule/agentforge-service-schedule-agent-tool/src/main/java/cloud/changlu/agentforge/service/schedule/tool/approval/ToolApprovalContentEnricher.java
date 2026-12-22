package cloud.changlu.agentforge.service.schedule.tool.approval;

import cloud.changlu.agentforge.service.schedule.tool.domain.approval.ToolApprovalDescription;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 中断事件内容的通用审批描述增强器（JDK8，host-neutral）。
 *
 * <p>框架层的中断对象不可变、且没有审批描述 SPI；因此把「中断内容 Map → 审批描述」的转换收口在这里：
 * 宿主只需在构建中断事件内容后调用 {@link #enrichContent} / {@link #enrichInterrupts}，无需感知具体 Formatter。
 *
 * <p>约定输入结构（与平台/桌面中断事件内容一致）：
 * <pre>
 * {
 *   "interrupts": [
 *     { "type": "PERMISSION_APPROVAL",
 *       "toolRequest": { "name": "create_schedule_task", "arguments": "{...}" } }
 *   ]
 * }
 * </pre>
 * 命中描述器时写入：{@code approval: { markdown, html }}。
 */
@Component
public class ToolApprovalContentEnricher {

    private static final String TYPE_PERMISSION_APPROVAL = "PERMISSION_APPROVAL";
    private static final String KEY_INTERRUPTS = "interrupts";
    private static final String KEY_TYPE = "type";
    private static final String KEY_TOOL_REQUEST = "toolRequest";
    private static final String KEY_NAME = "name";
    private static final String KEY_ARGUMENTS = "arguments";
    private static final String KEY_APPROVAL = "approval";

    private final ScheduleApprovalDescriptionResolver descriptionResolver;
    private final ObjectMapper objectMapper;

    public ToolApprovalContentEnricher(
            ScheduleApprovalDescriptionResolver descriptionResolver, ObjectMapper objectMapper) {
        this.descriptionResolver = descriptionResolver;
        this.objectMapper = objectMapper;
    }

    /** 对单个中断事件内容（含 interrupts 列表）做增强。 */
    public void enrichContent(Map<String, Object> content, Long userId, String aid) {
        if (content == null) {
            return;
        }
        Object interrupts = content.get(KEY_INTERRUPTS);
        if (interrupts instanceof List) {
            for (Object item : (List<?>) interrupts) {
                if (item instanceof Map) {
                    enrichItem(castMap(item), userId, aid);
                }
            }
        }
    }

    /** 对已构建好的中断列表逐项增强。 */
    public void enrichInterrupts(List<Map<String, Object>> interruptContents, Long userId, String aid) {
        if (interruptContents == null) {
            return;
        }
        for (Map<String, Object> item : interruptContents) {
            enrichItem(item, userId, aid);
        }
    }

    /** 对单个中断条目做增强；非权限审批或未命中描述器时保持原样。 */
    public void enrichItem(Map<String, Object> item, Long userId, String aid) {
        if (item == null || !TYPE_PERMISSION_APPROVAL.equals(String.valueOf(item.get(KEY_TYPE)))) {
            return;
        }
        Object toolRequest = item.get(KEY_TOOL_REQUEST);
        if (!(toolRequest instanceof Map)) {
            return;
        }
        Map<String, Object> toolMap = castMap(toolRequest);
        String toolName = toolMap.get(KEY_NAME) == null ? null : String.valueOf(toolMap.get(KEY_NAME));
        if (!descriptionResolver.supports(toolName)) {
            return;
        }
        ToolApprovalDescription description =
                descriptionResolver.resolve(
                        toolName, userId, aid, arguments(toolMap.get(KEY_ARGUMENTS)));
        if (description == null) {
            return;
        }
        Map<String, Object> approval = new LinkedHashMap<String, Object>();
        approval.put("markdown", description.getReasonMarkdown());
        approval.put("html", description.getReasonHtml());
        item.put(KEY_APPROVAL, approval);
    }

    private Map<String, Object> arguments(Object value) {
        if (value == null) {
            return Collections.emptyMap();
        }
        if (value instanceof Map) {
            return castMap(value);
        }
        String json = String.valueOf(value);
        if (json.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(
                    json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object value) {
        return (Map<String, Object>) value;
    }
}
