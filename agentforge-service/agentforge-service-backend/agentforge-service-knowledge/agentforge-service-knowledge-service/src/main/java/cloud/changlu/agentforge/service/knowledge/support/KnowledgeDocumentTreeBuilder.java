package cloud.changlu.agentforge.service.knowledge.support;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 知识库文档列表 -> 树节点构建工具。
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class KnowledgeDocumentTreeBuilder {

    private KnowledgeDocumentTreeBuilder() {}

    /** 根据文档列表构建树，返回根节点集合。 */
    public static List<DocumentTreeNodeVo> buildTree(
            List<KnowledgeDocumentPojo> documents, Set<String> monitorUuids) {
        if (documents == null || documents.isEmpty()) {
            return new ArrayList<DocumentTreeNodeVo>();
        }
        Map<String, DocumentTreeNodeVo> nodeMap = new HashMap<String, DocumentTreeNodeVo>();
        List<DocumentTreeNodeVo> allNodes = new ArrayList<DocumentTreeNodeVo>();
        for (KnowledgeDocumentPojo doc : documents) {
            DocumentTreeNodeVo node =
                    new DocumentTreeNodeVo(
                            doc.getId(),
                            doc.getUuid(),
                            doc.getName(),
                            doc.getType(),
                            doc.getParentUuid());
            node.setJumpUrl(doc.getVisitUrl());
            node.setSynced(
                    "DOC".equalsIgnoreCase(doc.getType())
                            && doc.getIsSyncEmbedding() != null
                            && doc.getIsSyncEmbedding() == 1);
            node.setSortOrder(doc.getSortOrder());
            node.setContentUpdatedAt(doc.getContentUpdatedAt());
            nodeMap.put(doc.getUuid(), node);
            allNodes.add(node);
            if (monitorUuids != null && monitorUuids.contains(doc.getUuid())) {
                node.setMonitor(true);
            }
        }
        for (DocumentTreeNodeVo node : allNodes) {
            String parentUuid = node.getParentUuid();
            if (parentUuid != null && nodeMap.containsKey(parentUuid)) {
                nodeMap.get(parentUuid).getChildren().add(node);
            }
        }
        List<DocumentTreeNodeVo> roots = new ArrayList<DocumentTreeNodeVo>();
        for (DocumentTreeNodeVo node : allNodes) {
            String parentUuid = node.getParentUuid();
            if (parentUuid == null || parentUuid.isEmpty() || !nodeMap.containsKey(parentUuid)) {
                roots.add(node);
            }
        }
        sortNodes(roots);
        return roots;
    }

    /** 递归排序：sortOrder 升序，其后按 documentId 倒序。 */
    public static void sortNodes(List<DocumentTreeNodeVo> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return;
        }
        nodes.sort(
                Comparator.comparing(
                                DocumentTreeNodeVo::getSortOrder,
                                Comparator.nullsLast(Integer::compareTo))
                        .thenComparing(
                                DocumentTreeNodeVo::getDocumentId,
                                Comparator.nullsLast(Comparator.reverseOrder())));
        for (DocumentTreeNodeVo node : nodes) {
            sortNodes(node.getChildren());
        }
    }

    /** 遍历树收集节点UUID。 */
    public static void collectUuids(List<DocumentTreeNodeVo> nodes, Set<String> result) {
        if (nodes == null) {
            return;
        }
        for (DocumentTreeNodeVo node : nodes) {
            if (node.getUuid() != null) {
                result.add(node.getUuid());
            }
            collectUuids(node.getChildren(), result);
        }
    }

    /** 在树中按 uuid 查找节点。 */
    public static DocumentTreeNodeVo findNode(List<DocumentTreeNodeVo> nodes, String uuid) {
        if (nodes == null || uuid == null) {
            return null;
        }
        for (DocumentTreeNodeVo node : nodes) {
            if (uuid.equals(node.getUuid())) {
                return node;
            }
            DocumentTreeNodeVo found = findNode(node.getChildren(), uuid);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** 收集某节点自身及所有子孙节点的 (documentId, uuid)。 */
    public static void collectSubtree(
            DocumentTreeNodeVo node, Set<String> uuids, Set<Long> documentIds) {
        if (node == null) {
            return;
        }
        if (node.getUuid() != null) {
            uuids.add(node.getUuid());
        }
        if (node.getDocumentId() != null) {
            documentIds.add(node.getDocumentId());
        }
        for (DocumentTreeNodeVo child : node.getChildren()) {
            collectSubtree(child, uuids, documentIds);
        }
    }

    /** 简单的文档类型/同步状态判断。 */
    public static final class KnowledgeEnumsHelper {
        private KnowledgeEnumsHelper() {}

        public static boolean isDoc(String type) {
            return "DOC".equalsIgnoreCase(type);
        }

        public static boolean isSynced(Integer flag) {
            return flag != null && flag.intValue() == 1;
        }
    }
}
