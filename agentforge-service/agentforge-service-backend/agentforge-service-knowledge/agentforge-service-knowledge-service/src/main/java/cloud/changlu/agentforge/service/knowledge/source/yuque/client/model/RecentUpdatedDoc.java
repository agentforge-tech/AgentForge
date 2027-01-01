package cloud.changlu.agentforge.service.knowledge.source.yuque.client.model;

/**
 * 语雀最近更新文档。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class RecentUpdatedDoc {

    private Long id;
    private String title;
    private String slug;
    private String description;
    private String cover;
    private String contentUpdatedAt;
    private String updatedAt;
    private String publishedAt;
    private int wordCount;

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

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCover() {
        return cover;
    }

    public void setCover(String cover) {
        this.cover = cover;
    }

    public String getContentUpdatedAt() {
        return contentUpdatedAt;
    }

    public void setContentUpdatedAt(String contentUpdatedAt) {
        this.contentUpdatedAt = contentUpdatedAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(String publishedAt) {
        this.publishedAt = publishedAt;
    }

    public int getWordCount() {
        return wordCount;
    }

    public void setWordCount(int wordCount) {
        this.wordCount = wordCount;
    }
}
