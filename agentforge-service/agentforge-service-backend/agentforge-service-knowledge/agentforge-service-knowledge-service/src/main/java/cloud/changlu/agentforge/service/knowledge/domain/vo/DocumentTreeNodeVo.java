package cloud.changlu.agentforge.service.knowledge.domain.vo;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 知识库文档树节点。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class DocumentTreeNodeVo {

    private Long documentId;
    private String uuid;
    private String title;
    private String type;
    private String parentUuid;
    private String jumpUrl;
    private boolean synced;
    private Integer sortOrder;
    private Date contentUpdatedAt;
    private boolean monitor;
    private List<DocumentTreeNodeVo> children = new ArrayList<DocumentTreeNodeVo>();

    public DocumentTreeNodeVo() {}

    public DocumentTreeNodeVo(
            Long documentId, String uuid, String title, String type, String parentUuid) {
        this.documentId = documentId;
        this.uuid = uuid;
        this.title = title;
        this.type = type;
        this.parentUuid = parentUuid;
    }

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

    public String getJumpUrl() {
        return jumpUrl;
    }

    public void setJumpUrl(String jumpUrl) {
        this.jumpUrl = jumpUrl;
    }

    public boolean isSynced() {
        return synced;
    }

    public void setSynced(boolean synced) {
        this.synced = synced;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Date getContentUpdatedAt() {
        return contentUpdatedAt;
    }

    public void setContentUpdatedAt(Date contentUpdatedAt) {
        this.contentUpdatedAt = contentUpdatedAt;
    }

    public boolean isMonitor() {
        return monitor;
    }

    public void setMonitor(boolean monitor) {
        this.monitor = monitor;
    }

    public List<DocumentTreeNodeVo> getChildren() {
        return children;
    }

    public void setChildren(List<DocumentTreeNodeVo> children) {
        this.children = children == null ? new ArrayList<DocumentTreeNodeVo>() : children;
    }
}
