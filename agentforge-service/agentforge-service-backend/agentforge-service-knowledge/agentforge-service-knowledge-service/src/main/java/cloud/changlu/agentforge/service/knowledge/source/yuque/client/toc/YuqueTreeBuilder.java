package cloud.changlu.agentforge.service.knowledge.source.yuque.client.toc;

import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.TocItem;

import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 语雀目录树构建工具。
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class YuqueTreeBuilder {

    private YuqueTreeBuilder() {}

    /** 构建知识库树形结构。 */
    public static List<TreeNode> buildKnowledgeTree(
            List<TocItem> tocList, String knowledgeBaseUrl) {
        List<TreeNode> empty = new ArrayList<TreeNode>();
        if (tocList == null || tocList.isEmpty()) {
            return empty;
        }
        String baseUrl = processBaseUrl(knowledgeBaseUrl);
        Map<String, TreeNode> nodeMap = new HashMap<String, TreeNode>();
        List<TreeNode> allNodes = new ArrayList<TreeNode>();
        for (int i = 0; i < tocList.size(); i++) {
            TocItem node = tocList.get(i);
            TreeNode treeNode = new TreeNode();
            treeNode.setUuid(node.getUuid());
            treeNode.setTitle(node.getTitle());
            treeNode.setUrl(node.getUrl());
            treeNode.setType(node.getType());
            treeNode.setParent_uuid(node.getParent_uuid());
            treeNode.setChild_uuid(node.getChild_uuid());
            treeNode.setOriginalIndex(i);
            treeNode.setUniqueKey(
                    node.getUuid() != null
                            ? node.getUuid()
                            : (node.getChild_uuid() != null ? node.getChild_uuid() : "node_" + i));
            treeNode.setJumpUrl(buildJumpUrl(node.getUrl(), baseUrl));
            nodeMap.put(treeNode.getUniqueKey(), treeNode);
            allNodes.add(treeNode);
        }
        for (TreeNode node : allNodes) {
            String parentId = node.getParent_uuid();
            if (parentId != null && !parentId.isEmpty() && nodeMap.containsKey(parentId)) {
                nodeMap.get(parentId).getChildren().add(node);
            }
        }
        List<TreeNode> rootNodes = new ArrayList<TreeNode>();
        for (TreeNode node : allNodes) {
            String parentId = node.getParent_uuid();
            if (parentId == null || parentId.isEmpty() || !nodeMap.containsKey(parentId)) {
                rootNodes.add(node);
            }
        }
        rootNodes.sort((a, b) -> Integer.compare(a.getOriginalIndex(), b.getOriginalIndex()));
        for (TreeNode root : rootNodes) {
            sortChildren(root);
        }
        return rootNodes;
    }

    private static String processBaseUrl(String url) {
        try {
            URL parsedUrl = new URL(url);
            String[] pathParts = parsedUrl.getPath().split("/");
            StringBuilder basePath = new StringBuilder();
            int count = 0;
            for (String part : pathParts) {
                if (!part.isEmpty()) {
                    basePath.append(part).append("/");
                    count++;
                    if (count >= 2) {
                        break;
                    }
                }
            }
            return parsedUrl.getProtocol() + "://" + parsedUrl.getHost() + "/" + basePath;
        } catch (Exception e) {
            throw new RuntimeException("URL解析失败: " + url, e);
        }
    }

    private static String buildJumpUrl(String nodeUrl, String baseUrl) {
        if (baseUrl == null || baseUrl.isEmpty() || nodeUrl == null || nodeUrl.isEmpty()) {
            return "";
        }
        String trimmedBase =
                baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        String trimmedNode = nodeUrl.startsWith("/") ? nodeUrl.substring(1) : nodeUrl;
        return trimmedBase + "/" + trimmedNode;
    }

    private static void sortChildren(TreeNode node) {
        List<TreeNode> children = node.getChildren();
        if (children != null && !children.isEmpty()) {
            children.sort((a, b) -> Integer.compare(a.getOriginalIndex(), b.getOriginalIndex()));
            for (TreeNode child : children) {
                sortChildren(child);
            }
        }
    }

    /** 根据 UUID 查找节点。 */
    public static TreeNode findNodeByUuid(List<TreeNode> nodes, String uuid) {
        if (nodes == null || uuid == null) {
            return null;
        }
        for (TreeNode node : nodes) {
            if (uuid.equals(node.getUuid())) {
                return node;
            }
            TreeNode found = findNodeByUuid(node.getChildren(), uuid);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /** 收集节点及其所有子节点。 */
    public static void collectDocumentNodes(TreeNode node, List<TreeNode> result) {
        if (node == null) {
            return;
        }
        result.add(node);
        for (TreeNode child : node.getChildren()) {
            collectDocumentNodes(child, result);
        }
    }
}
