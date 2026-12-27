package cloud.changlu.agentforge.service.modules.plugins.local.domain.vo;

/**
 * 本地插件分类。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalPluginCategoryVo {

    private Long id;
    private String name;
    private String description;
    private String icon;
    private Integer sortOrder;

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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
