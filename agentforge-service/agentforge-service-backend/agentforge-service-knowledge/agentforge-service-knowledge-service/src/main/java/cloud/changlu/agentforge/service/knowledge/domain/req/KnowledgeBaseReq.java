package cloud.changlu.agentforge.service.knowledge.domain.req;

import java.util.Map;

/**
 * 知识库新增/更新请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeBaseReq {

    private Long id;
    private String title;
    private String description;

    /** 知识库类型：CUSTOM / YUQUE */
    private String type;

    /** 来源配置，语雀为 url + token */
    private Map<String, String> config;

    private Integer isPublic;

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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public Map<String, String> getConfig() {
        return config;
    }

    public void setConfig(Map<String, String> config) {
        this.config = config;
    }

    public Integer getIsPublic() {
        return isPublic;
    }

    public void setIsPublic(Integer isPublic) {
        this.isPublic = isPublic;
    }
}
