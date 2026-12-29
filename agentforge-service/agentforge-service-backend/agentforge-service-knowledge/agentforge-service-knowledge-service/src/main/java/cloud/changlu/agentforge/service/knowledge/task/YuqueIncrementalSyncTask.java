package cloud.changlu.agentforge.service.knowledge.task;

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
        try {
            KnowledgeYuqueMonitorSyncPojo query = new KnowledgeYuqueMonitorSyncPojo();
            query.setMonitorStatus(KnowledgeEnums.MonitorStatus.ENABLED.getCode());
            List<KnowledgeYuqueMonitorSyncPojo> monitorList = monitorSyncMapper.selectList(query);
            if (CollectionUtils.isEmpty(monitorList)) {
                return;
            }
            Map<Long, List<KnowledgeYuqueMonitorSyncPojo>> grouped =
                    new LinkedHashMap<Long, List<KnowledgeYuqueMonitorSyncPojo>>();
            for (KnowledgeYuqueMonitorSyncPojo monitor : monitorList) {
                if (monitor.getKnowledgeId() == null) {
                    continue;
                }
                grouped.computeIfAbsent(
                                monitor.getKnowledgeId(),
                                k -> new ArrayList<KnowledgeYuqueMonitorSyncPojo>())
                        .add(monitor);
            }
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
                    continue;
                }
                try {
                    knowledgeBaseService.monitorYuqueKnowledgeSync(
                            knowledgeId, new ArrayList<String>(uuids), monitors);
                } catch (Exception e) {
                    LOGGER.error("语雀知识库增量同步失败, knowledgeId={}", knowledgeId, e);
                }
            }
        } catch (Exception e) {
            LOGGER.error("语雀知识库增量同步任务异常", e);
        }
    }
}
