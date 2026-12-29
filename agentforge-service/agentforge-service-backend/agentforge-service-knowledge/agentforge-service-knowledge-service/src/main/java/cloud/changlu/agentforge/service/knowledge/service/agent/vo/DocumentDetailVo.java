package cloud.changlu.agentforge.service.knowledge.service.agent.vo;

import java.util.ArrayList;
import java.util.List;

/**
 * 知识库文档详情工具返回结果。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class DocumentDetailVo {

    private String message;
    private List<DocumentContent> documents = new ArrayList<DocumentContent>();

    public DocumentDetailVo() {}

    public DocumentDetailVo(String message, List<DocumentContent> documents) {
        this.message = message;
        this.documents = documents == null ? new ArrayList<DocumentContent>() : documents;
    }

    public DocumentDetailVo(List<DocumentContent> documents) {
        this.documents = documents == null ? new ArrayList<DocumentContent>() : documents;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public List<DocumentContent> getDocuments() {
        return documents;
    }

    public void setDocuments(List<DocumentContent> documents) {
        this.documents = documents;
    }

    /** 文档内容。 */
    public static class DocumentContent {
        private Long id;
        private String title;
        private int start;
        private int end;
        private String content;
        private String visitUrl;

        public DocumentContent() {}

        public DocumentContent(
                Long id, String title, int start, int end, String content, String visitUrl) {
            this.id = id;
            this.title = title;
            this.start = start;
            this.end = end;
            this.content = content;
            this.visitUrl = visitUrl;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public int getStart() {
            return start;
        }

        public void setStart(int start) {
            this.start = start;
        }

        public int getEnd() {
            return end;
        }

        public void setEnd(int end) {
            this.end = end;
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
}
