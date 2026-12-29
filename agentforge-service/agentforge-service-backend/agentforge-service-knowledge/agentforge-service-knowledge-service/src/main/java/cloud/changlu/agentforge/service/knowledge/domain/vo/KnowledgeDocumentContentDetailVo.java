package cloud.changlu.agentforge.service.knowledge.domain.vo;

/**
 * 知识库文档内容详情。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeDocumentContentDetailVo {

    private String title;
    private String content;
    private String visitUrl;

    public KnowledgeDocumentContentDetailVo() {}

    public KnowledgeDocumentContentDetailVo(String title, String content, String visitUrl) {
        this.title = title;
        this.content = content;
        this.visitUrl = visitUrl;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getVisitUrl() {
        return visitUrl;
    }

    public void setVisitUrl(String visitUrl) {
        this.visitUrl = visitUrl;
    }
}
