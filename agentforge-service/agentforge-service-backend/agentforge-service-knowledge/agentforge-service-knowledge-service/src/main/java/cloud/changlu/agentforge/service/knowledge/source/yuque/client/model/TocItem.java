package cloud.changlu.agentforge.service.knowledge.source.yuque.client.model;

import java.util.Objects;

/**
 * 语雀目录项。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class TocItem {

    private String uuid;
    private String title;
    private String url;
    private String type;
    private String parent_uuid;
    private String child_uuid;
    private boolean synced;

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

    public boolean isSynced() {
        return synced;
    }

    public void setSynced(boolean synced) {
        this.synced = synced;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TocItem)) {
            return false;
        }
        TocItem that = (TocItem) o;
        return Objects.equals(uuid, that.uuid)
                && Objects.equals(title, that.title)
                && Objects.equals(url, that.url)
                && Objects.equals(type, that.type)
                && Objects.equals(parent_uuid, that.parent_uuid)
                && Objects.equals(child_uuid, that.child_uuid);
    }

    @Override
    public int hashCode() {
        return Objects.hash(uuid, title, url, type, parent_uuid, child_uuid);
    }
}
