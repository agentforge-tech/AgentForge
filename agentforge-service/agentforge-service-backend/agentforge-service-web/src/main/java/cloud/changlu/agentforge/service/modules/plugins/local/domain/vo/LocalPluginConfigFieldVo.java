package cloud.changlu.agentforge.service.modules.plugins.local.domain.vo;

/**
 * 本地插件安装参数声明（定义表 {@code config_schema} JSON 项，字段风格对齐 {@code ai_plugin_http_parameter}）。
 *
 * @author changlu
 * @since 2026-12-25
 */
public class LocalPluginConfigFieldVo {

    private String name;
    private String label;

    /** 类型：1String 2Integer 3Number 4Boolean */
    private Integer dataTypeValue;

    private Integer required;
    private String defaultValue;
    private String description;
    private Integer sortOrder;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public Integer getDataTypeValue() {
        return dataTypeValue;
    }

    public void setDataTypeValue(Integer dataTypeValue) {
        this.dataTypeValue = dataTypeValue;
    }

    public Integer getRequired() {
        return required;
    }

    public void setRequired(Integer required) {
        this.required = required;
    }

    public String getDefaultValue() {
        return defaultValue;
    }

    public void setDefaultValue(String defaultValue) {
        this.defaultValue = defaultValue;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
