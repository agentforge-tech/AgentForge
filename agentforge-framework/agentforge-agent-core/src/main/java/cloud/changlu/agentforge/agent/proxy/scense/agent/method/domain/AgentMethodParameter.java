package cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain;

/** Runtime input/output field definition for an agent method. */
public class AgentMethodParameter {
    private String paramName;
    private String displayName;
    private String description;
    private AgentMethodDataType dataType;
    private boolean required;
    private String defaultValue;
    private String exampleValue;
    private Integer sort;

    public AgentMethodParameter() {}

    public AgentMethodParameter(
            String paramName,
            String displayName,
            String description,
            AgentMethodDataType dataType,
            boolean required,
            String defaultValue,
            String exampleValue,
            Integer sort) {
        this.paramName = paramName;
        this.displayName = displayName;
        this.description = description;
        this.dataType = dataType;
        this.required = required;
        this.defaultValue = defaultValue;
        this.exampleValue = exampleValue;
        this.sort = sort;
    }

    public String getParamName() {
        return paramName;
    }

    public void setParamName(String value) {
        paramName = value;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String value) {
        displayName = value;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String value) {
        description = value;
    }

    public AgentMethodDataType getDataType() {
        return dataType;
    }

    public void setDataType(AgentMethodDataType value) {
        dataType = value;
    }

    public boolean isRequired() {
        return required;
    }

    public void setRequired(boolean value) {
        required = value;
    }

    public String getDefaultValue() {
        return defaultValue;
    }

    public void setDefaultValue(String value) {
        defaultValue = value;
    }

    public String getExampleValue() {
        return exampleValue;
    }

    public void setExampleValue(String value) {
        exampleValue = value;
    }

    public Integer getSort() {
        return sort;
    }

    public void setSort(Integer value) {
        sort = value;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final AgentMethodParameter value = new AgentMethodParameter();

        public Builder paramName(String v) {
            value.setParamName(v);
            return this;
        }

        public Builder displayName(String v) {
            value.setDisplayName(v);
            return this;
        }

        public Builder description(String v) {
            value.setDescription(v);
            return this;
        }

        public Builder dataType(AgentMethodDataType v) {
            value.setDataType(v);
            return this;
        }

        public Builder required(boolean v) {
            value.setRequired(v);
            return this;
        }

        public Builder defaultValue(String v) {
            value.setDefaultValue(v);
            return this;
        }

        public Builder exampleValue(String v) {
            value.setExampleValue(v);
            return this;
        }

        public Builder sort(Integer v) {
            value.setSort(v);
            return this;
        }

        public AgentMethodParameter build() {
            return value;
        }
    }
}
