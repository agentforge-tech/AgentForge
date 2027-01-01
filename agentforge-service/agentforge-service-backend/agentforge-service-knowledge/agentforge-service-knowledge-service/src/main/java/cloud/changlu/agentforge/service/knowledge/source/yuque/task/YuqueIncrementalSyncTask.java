package cloud.changlu.agentforge.service.knowledge.source.yuque.task;

import cloud.changlu.agentforge.service.knowledge.dao.KnowledgeYuqueMonitorSyncMapper;
import cloud.changlu.agentforge.service.knowledge.domain.enums.KnowledgeEnums;
import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeYuqueMonitorSyncPojo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeBaseService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 语雀知识库目录增量同步定时任务。
 *
 * <p>通过 {@code agentforge.knowledge.yuque-sync.enabled} 控制开关，默认关闭。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Component
@ConditionalOnProperty(
        prefix = "agentforge.knowledge.yuque-sync",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = false)
public class YuqueIncrementalSyncTask {

    private static final Logger LOGGER = LoggerFactory.getLogger(YuqueIncrementalSyncTask.class);

    private final KnowledgeYuqueMonitorSyncMapper monitorSyncMapper;
    private final KnowledgeBaseService knowledgeBaseService;

    public YuqueIncrementalSyncTask(
            KnowledgeYuqueMonitorSyncMapper monitorSyncMapper,
            KnowledgeBaseService knowledgeBaseService) {
        this.monitorSyncMapper = monitorSyncMapper;
        this.knowledgeBaseService = knowledgeBaseService;
    }

    @Scheduled(
            fixedDelayString = "${agentforge.knowledge.yuque-sync.interval-ms:300000}",
            initialDelayString = "${agentforge.knowledge.yuque-sync.initial-delay-ms:30000}")
    public void executeIncrementalSync() {
        long start = System.nanoTime();
        int completed = 0;
        int skipped = 0;
        int failed = 0;
        int invalid = 0;
        LOGGER.info("[yuque-auto] 轮询开始：查询已启用的语雀目录监控");
        try {
            KnowledgeYuqueMonitorSyncPojo query = new KnowledgeYuqueMonitorSyncPojo();
            query.setMonitorStatus(KnowledgeEnums.MonitorStatus.ENABLED.getCode());
            List<KnowledgeYuqueMonitorSyncPojo> monitorList = monitorSyncMapper.selectList(query);
            if (CollectionUtils.isEmpty(monitorList)) {
                LOGGER.info("[yuque-auto] 无已启用的监控，本轮跳过");
                return;
            }
            Map<Long, List<KnowledgeYuqueMonitorSyncPojo>> grouped =
                    new LinkedHashMap<Long, List<KnowledgeYuqueMonitorSyncPojo>>();
            for (KnowledgeYuqueMonitorSyncPojo monitor : monitorList) {
                if (monitor.getKnowledgeId() == null) {
                    invalid++;
                    LOGGER.warn("[yuque-auto] 跳过无知识库ID的监控：监控ID={}", monitor.getId());
                    continue;
                }
                grouped.computeIfAbsent(
                                monitor.getKnowledgeId(),
                                k -> new ArrayList<KnowledgeYuqueMonitorSyncPojo>())
                        .add(monitor);
            }
            LOGGER.info(
                    "[yuque-auto] 监控分组：启用记录={}，知识库={}，缺少知识库ID={}",
                    monitorList.size(),
                    grouped.size(),
                    invalid);
            for (Map.Entry<Long, List<KnowledgeYuqueMonitorSyncPojo>> entry : grouped.entrySet()) {
                Long knowledgeId = entry.getKey();
                List<KnowledgeYuqueMonitorSyncPojo> monitors = entry.getValue();
                Set<String> uuids = new TreeSet<String>();
                for (KnowledgeYuqueMonitorSyncPojo monitor : monitors) {
                    if (monitor.getMonitorUuid() != null
                            && !monitor.getMonitorUuid().trim().isEmpty()) {
                        uuids.add(monitor.getMonitorUuid());
                    }
                }
                if (uuids.isEmpty()) {
                    skipped++;
                    LOGGER.warn(
                            "[yuque-{}][增量监控] 跳过：{} 条监控均缺少目录 UUID", knowledgeId, monitors.size());
                    continue;
                }
                long baseStart = System.nanoTime();
                LOGGER.info(
                        "[yuque-{}][增量监控] 本库开始：监控记录={}，去重后目录={}",
                        knowledgeId,
                        monitors.size(),
                        uuids.size());
                try {
                    knowledgeBaseService.monitorYuqueKnowledgeSync(
                            knowledgeId, new ArrayList<String>(uuids), monitors);
                    completed++;
                    LOGGER.info(
                            "[yuque-{}][增量监控] 本库结束：耗时={}ms",
                            knowledgeId,
                            (System.nanoTime() - baseStart) / 1_000_000L);
                } catch (Exception e) {
                    failed++;
                    LOGGER.error(
                            "[yuque-{}][增量监控] 本库执行失败：耗时={}ms，继续处理其他库",
                            knowledgeId,
                            (System.nanoTime() - baseStart) / 1_000_000L,
                            e);
                }
            }
        } catch (Exception e) {
            LOGGER.error("[yuque-auto] 轮询中断", e);
        } finally {
            LOGGER.info(
                    "[yuque-auto] 轮询结束：完成检查={}库，跳过={}库，异常={}库，耗时={}ms",
                    completed,
                    skipped,
                    failed,
                    (System.nanoTime() - start) / 1_000_000L);
        }
    }
}
