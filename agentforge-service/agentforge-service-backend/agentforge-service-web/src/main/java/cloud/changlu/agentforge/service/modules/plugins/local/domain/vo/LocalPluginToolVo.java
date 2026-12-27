package cloud.changlu.agentforge.service.modules.plugins.local.domain.vo;

/**
 * 本地插件工具（定义表 {@code tools} JSON 项 + 当前启用态）。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalPluginToolVo {

    private String name;
    private String description;

    /** 定义表默认开关：1开启 0关闭（无实例级开关，展示直接取该值） */
    private Integer defaultEnabled;

    /** 当前展示态（= defaultEnabled）：1可用 0不可用 */
    private Integer enabled;

    private Integer sortOrder;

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

    public Integer getDefaultEnabled() {
        return defaultEnabled;
    }

    public void setDefaultEnabled(Integer defaultEnabled) {
        this.defaultEnabled = defaultEnabled;
    }

    public Integer getEnabled() {
        return enabled;
    }

    public void setEnabled(Integer enabled) {
        this.enabled = enabled;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
