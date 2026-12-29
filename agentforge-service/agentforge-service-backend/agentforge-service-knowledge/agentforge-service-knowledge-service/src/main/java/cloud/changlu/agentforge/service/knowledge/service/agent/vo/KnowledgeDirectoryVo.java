package cloud.changlu.agentforge.service.knowledge.service.agent.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 知识库目录浏览工具返回结果。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeDirectoryVo {

    private Long knowledgeId;
    private String parentUuid;
    private int depth;
    private int pageSize;
    private int page;
    private int totalCount;
    private List<DirectoryNode> nodes = new ArrayList<DirectoryNode>();

    public Long getKnowledgeId() {
        return knowledgeId;
    }

    public void setKnowledgeId(Long knowledgeId) {
        this.knowledgeId = knowledgeId;
    }

    public String getParentUuid() {
        return parentUuid;
    }

    public void setParentUuid(String parentUuid) {
        this.parentUuid = parentUuid;
    }

    public int getDepth() {
        return depth;
    }

    public void setDepth(int depth) {
        this.depth = depth;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(int totalCount) {
        this.totalCount = totalCount;
    }

    public List<DirectoryNode> getNodes() {
        return nodes;
    }

    public void setNodes(List<DirectoryNode> nodes) {
        this.nodes = nodes;
    }

    /** 目录节点。 */
    public static class DirectoryNode {
        private Long documentId;
        private String uuid;
        private String title;
        private String type;
        private String parentUuid;
        private String visitUrl;
        private List<DirectoryNode> children = new ArrayList<DirectoryNode>();

        public Long getDocumentId() {
            return documentId;
        }

        public void setDocumentId(Long documentId) {
            this.documentId = documentId;
        }

        public String getUuid() {
            return uuid;
        }

        public void setUuid(String uuid) {
            this.uuid = uuid;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getParentUuid() {
            return parentUuid;
        }

        public void setParentUuid(String parentUuid) {
            this.parentUuid = parentUuid;
        }

        public String getVisitUrl() {
            return visitUrl;
        }

        public void setVisitUrl(String visitUrl) {
            this.visitUrl = visitUrl;
        }

        public List<DirectoryNode> getChildren() {
            return children;
        }

        public void setChildren(List<DirectoryNode> children) {
            this.children = children;
        }
    }
}
