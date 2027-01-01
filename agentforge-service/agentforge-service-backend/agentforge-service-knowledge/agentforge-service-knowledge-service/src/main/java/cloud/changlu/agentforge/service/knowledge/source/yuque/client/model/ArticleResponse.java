package cloud.changlu.agentforge.service.knowledge.source.yuque.client.model;

/**
 * 语雀文档详情响应。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class ArticleResponse {

    private ArticleData data;

    public ArticleData getData() {
        return data;
    }

    public void setData(ArticleData data) {
        this.data = data;
    }

    public static class ArticleData {
        private long id;
        private String type;
        private String title;
        private String slug;
        private String createdAt;
        private String contentUpdatedAt;
        private String publishedAt;
        private String firstPublishedAt;
        private String content;
        private String sourcecode;

        public long getId() {
            return id;
        }

        public void setId(long id) {
            this.id = id;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getSlug() {
            return slug;
        }

        public void setSlug(String slug) {
            this.slug = slug;
        }

        public String getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(String createdAt) {
            this.createdAt = createdAt;
        }

        public String getContentUpdatedAt() {
            return contentUpdatedAt;
        }

        public void setContentUpdatedAt(String contentUpdatedAt) {
            this.contentUpdatedAt = contentUpdatedAt;
        }

        public String getPublishedAt() {
            return publishedAt;
        }

        public void setPublishedAt(String publishedAt) {
            this.publishedAt = publishedAt;
        }

        public String getFirstPublishedAt() {
            return firstPublishedAt;
        }

        public void setFirstPublishedAt(String firstPublishedAt) {
            this.firstPublishedAt = firstPublishedAt;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }

        public String getSourcecode() {
            return sourcecode;
        }

        public void setSourcecode(String sourcecode) {
            this.sourcecode = sourcecode;
        }
    }
}
