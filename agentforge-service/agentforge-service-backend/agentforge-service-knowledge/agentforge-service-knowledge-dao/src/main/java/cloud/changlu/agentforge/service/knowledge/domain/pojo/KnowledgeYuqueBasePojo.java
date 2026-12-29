package cloud.changlu.agentforge.service.knowledge.domain.pojo;

import java.util.Date;

/**
 * 语雀知识库基础信息持久化对象，对应表 {@code ai_knowledge_yuque_base}。
 *
 * <p>记录语雀侧书本级元数据（bookId、url、最新 toc），便于独立同步场景使用。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeYuqueBasePojo {

    private Long id;
    private String name;
    private String bookId;
    private String url;
    private String toc;
    private Date createTime;
    private Date modifyTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getBookId() {
        return bookId;
    }

    public void setBookId(String bookId) {
        this.bookId = bookId;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getToc() {
        return toc;
    }

    public void setToc(String toc) {
        this.toc = toc;
    }

    public Date getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Date createTime) {
        this.createTime = createTime;
    }

    public Date getModifyTime() {
        return modifyTime;
    }

    public void setModifyTime(Date modifyTime) {
        this.modifyTime = modifyTime;
    }
}
