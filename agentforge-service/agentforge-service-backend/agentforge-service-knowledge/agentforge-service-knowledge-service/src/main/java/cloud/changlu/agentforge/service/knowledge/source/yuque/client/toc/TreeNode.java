package cloud.changlu.agentforge.service.knowledge.source.yuque.client.toc;

import java.util.ArrayList;
import java.util.List;

/**
 * 语雀目录树节点。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class TreeNode {

    private String uuid;
    private String title;
    private String url;
    private String type;
    private String parent_uuid;
    private String child_uuid;
    private int originalIndex;
    private String uniqueKey;
    private String jumpUrl;
    private List<TreeNode> children = new ArrayList<TreeNode>();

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

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getParent_uuid() {
        return parent_uuid;
    }

    public void setParent_uuid(String parent_uuid) {
        this.parent_uuid = parent_uuid;
    }

    public String getChild_uuid() {
        return child_uuid;
    }

    public void setChild_uuid(String child_uuid) {
        this.child_uuid = child_uuid;
    }

    public int getOriginalIndex() {
        return originalIndex;
    }

    public void setOriginalIndex(int originalIndex) {
        this.originalIndex = originalIndex;
    }

    public String getUniqueKey() {
        return uniqueKey;
    }

    public void setUniqueKey(String uniqueKey) {
        this.uniqueKey = uniqueKey;
    }

    public String getJumpUrl() {
        return jumpUrl;
    }

    public void setJumpUrl(String jumpUrl) {
        this.jumpUrl = jumpUrl;
    }

    public List<TreeNode> getChildren() {
        return children;
    }

    public void setChildren(List<TreeNode> children) {
        this.children = children == null ? new ArrayList<TreeNode>() : children;
    }
}
