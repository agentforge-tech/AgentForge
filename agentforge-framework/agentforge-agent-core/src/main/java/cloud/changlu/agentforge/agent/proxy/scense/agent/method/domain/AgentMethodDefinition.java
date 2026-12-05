package cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain;

import cloud.changlu.agentforge.agent.proxy.common.enums.TemplateRendererType;

import java.util.List;

/** Runtime equivalent of an annotated agent method. */
public class AgentMethodDefinition {
    private String methodCode;
    private String methodName;
    private String description;
    private String promptTemplate;
    private TemplateRendererType rendererType = TemplateRendererType.DEFAULT;
    private List<AgentMethodParameter> inputParameters;
    private List<AgentMethodParameter> outputParameters;

    public AgentMethodDefinition() {}

    public AgentMethodDefinition(
            String methodCode,
            String methodName,
            String description,
            String promptTemplate,
            TemplateRendererType rendererType,
            List<AgentMethodParameter> inputParameters,
            List<AgentMethodParameter> outputParameters) {
        this.methodCode = methodCode;
        this.methodName = methodName;
        this.description = description;
        this.promptTemplate = promptTemplate;
        this.rendererType = rendererType;
        this.inputParameters = inputParameters;
        this.outputParameters = outputParameters;
    }

    public String getMethodCode() {
        return methodCode;
    }

    public void setMethodCode(String v) {
        methodCode = v;
    }

    public String getMethodName() {
        return methodName;
    }

    public void setMethodName(String v) {
        methodName = v;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String v) {
        description = v;
    }

    public String getPromptTemplate() {
        return promptTemplate;
    }

    public void setPromptTemplate(String v) {
        promptTemplate = v;
    }

    public TemplateRendererType getRendererType() {
        return rendererType;
    }

    public void setRendererType(TemplateRendererType v) {
        rendererType = v;
    }

    public List<AgentMethodParameter> getInputParameters() {
        return inputParameters;
    }

    public void setInputParameters(List<AgentMethodParameter> v) {
        inputParameters = v;
    }

    public List<AgentMethodParameter> getOutputParameters() {
        return outputParameters;
    }

    public void setOutputParameters(List<AgentMethodParameter> v) {
        outputParameters = v;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final AgentMethodDefinition value = new AgentMethodDefinition();

        public Builder methodCode(String v) {
            value.setMethodCode(v);
            return this;
        }

        public Builder methodName(String v) {
            value.setMethodName(v);
            return this;
        }

        public Builder description(String v) {
            value.setDescription(v);
            return this;
        }

        public Builder promptTemplate(String v) {
            value.setPromptTemplate(v);
            return this;
        }

        public Builder rendererType(TemplateRendererType v) {
            value.setRendererType(v);
            return this;
        }

        public Builder inputParameters(List<AgentMethodParameter> v) {
            value.setInputParameters(v);
            return this;
        }

        public Builder outputParameters(List<AgentMethodParameter> v) {
            value.setOutputParameters(v);
            return this;
        }

        public AgentMethodDefinition build() {
            return value;
        }
    }
}
