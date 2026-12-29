package cloud.changlu.agentforge.service.knowledge.support;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 知识库内部 ID 生成器（数字字符串），用于 slug / 文档 uuid / 向量集合名。
 *
 * <p>生成规则：当前毫秒时间戳 + 自增序列，保证单机唯一且为纯数字字符串。
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class KnowledgeIdGenerator {

    private static final AtomicLong SEQUENCE = new AtomicLong(0L);

    private KnowledgeIdGenerator() {}

    public static String nextId() {
        long timestamp = System.currentTimeMillis();
        long seq = SEQUENCE.incrementAndGet() % 100000L;
        return timestamp + String.format("%05d", seq);
    }

    /** 生成 32 位以内的短 uuid（用于文档节点 uuid）。 */
    public static String nextUuid() {
        return Long.toString(Long.parseLong(nextId()) % 1000000000L, 36);
    }
}
