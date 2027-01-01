package cloud.changlu.agentforge.service.knowledge.source.yuque.client.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 语雀知识库基础信息。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class YuQueKnowledgeBaseInfo {

    private String bookId;
    private String bookSlug;
    private String bookName;
    private String bookDesc;
    private String host;
    private String namespace;
    private List<TocItem> tocList = new ArrayList<TocItem>();

    public String getBookId() {
        return bookId;
    }

    public void setBookId(String bookId) {
        this.bookId = bookId;
    }

    public String getBookSlug() {
        return bookSlug;
    }

    public void setBookSlug(String bookSlug) {
        this.bookSlug = bookSlug;
    }

    public String getBookName() {
        return bookName;
    }

    public void setBookName(String bookName) {
        this.bookName = bookName;
    }

    public String getBookDesc() {
        return bookDesc;
    }

    public void setBookDesc(String bookDesc) {
        this.bookDesc = bookDesc;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public String getNamespace() {
        return namespace;
    }

    public void setNamespace(String namespace) {
        this.namespace = namespace;
    }

    public List<TocItem> getTocList() {
        return tocList;
    }

    public void setTocList(List<TocItem> tocList) {
        this.tocList = tocList == null ? new ArrayList<TocItem>() : tocList;
    }
}
