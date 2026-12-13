package cloud.changlu.agentforge.service.schedule.utils;

import cloud.changlu.agentforge.service.schedule.domain.pojo.ScheduleJobPojo;
import cloud.changlu.agentforge.service.schedule.exception.ScheduleValidationException;

import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 调度实例执行标识工具。
 *
 * <p>初步阶段 applicationId 由 memoryId 与 executionId 组合而成：{@code memoryId + "_" + executionId}。
 * 当前仅作为一个整体字符串使用（会话标识）；后续需要使用时可再按最后一个分隔符拆开， 分别取出 memoryId（会话/记忆维度）与
 * executionId（单次执行维度）做特定处理（如精确取消、审计关联）。
 */
public final class ScheduleJobUtils {

    private static final String MEMORY_ID_PREFIX = "schedule_";
    private static final String APPLICATION_ID_SEPARATOR = "_";
    private static final DateTimeFormatter EXECUTION_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private ScheduleJobUtils() {}

    /** memoryId（会话/记忆维度）：同一调度实例稳定。 */
    public static String buildMemoryId(ScheduleJobPojo job) {
        if (job == null) {
            throw new ScheduleValidationException("调度实例不能为空");
        }
        return buildMemoryId(job.getJobId());
    }

    public static String buildMemoryId(String jobId) {
        if (!StringUtils.hasText(jobId)) {
            throw new ScheduleValidationException("调度实例jobId不能为空");
        }
        return MEMORY_ID_PREFIX + jobId;
    }

    /** executionId（单次执行维度）：加入毫秒级时间戳，确保每次重跑/重试生成新的执行标识。 */
    public static String buildExecutionId() {
        return LocalDateTime.now().format(EXECUTION_TIME_FORMATTER);
    }

    /** applicationId = memoryId + "_" + executionId（初步阶段组合为一个整体使用）。 */
    public static String buildApplicationId(ScheduleJobPojo job) {
        return buildApplicationId(buildMemoryId(job), buildExecutionId());
    }

    public static String buildApplicationId(String jobId) {
        return buildApplicationId(buildMemoryId(jobId), buildExecutionId());
    }

    public static String buildApplicationId(String memoryId, String executionId) {
        if (!StringUtils.hasText(memoryId)) {
            throw new ScheduleValidationException("memoryId不能为空");
        }
        if (!StringUtils.hasText(executionId)) {
            throw new ScheduleValidationException("executionId不能为空");
        }
        return memoryId + APPLICATION_ID_SEPARATOR + executionId;
    }

    /** 后续拆分用：从 applicationId 取出 memoryId 部分（最后一个分隔符之前）。 */
    public static String parseMemoryId(String applicationId) {
        if (!StringUtils.hasText(applicationId)) {
            return applicationId;
        }
        int index = applicationId.lastIndexOf(APPLICATION_ID_SEPARATOR);
        return index < 0 ? applicationId : applicationId.substring(0, index);
    }

    /** 后续拆分用：从 applicationId 取出 executionId 部分（最后一个分隔符之后）。 */
    public static String parseExecutionId(String applicationId) {
        if (!StringUtils.hasText(applicationId)) {
            return applicationId;
        }
        int index = applicationId.lastIndexOf(APPLICATION_ID_SEPARATOR);
        return index < 0 || index == applicationId.length() - 1
                ? null
                : applicationId.substring(index + 1);
    }
}
