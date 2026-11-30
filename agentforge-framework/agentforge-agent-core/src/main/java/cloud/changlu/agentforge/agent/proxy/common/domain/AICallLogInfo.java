package cloud.changlu.agentforge.agent.proxy.common.domain;

import java.util.Arrays;

/** AI调用日志信息 */
public class AICallLogInfo {
    private String className;
    private String methodName;
    private Object[] args;
    private String fullPrompt;
    private String aiResponse;
    private String jsonResponse;
    private Throwable exception;

    public AICallLogInfo() {}

    public AICallLogInfo(
            String className,
            String methodName,
            Object[] args,
            String fullPrompt,
            String aiResponse) {
        this.className = className;
        this.methodName = methodName;
        this.args = args;
        this.fullPrompt = fullPrompt;
        this.aiResponse = aiResponse;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public String getMethodName() {
        return methodName;
    }

    public void setMethodName(String methodName) {
        this.methodName = methodName;
    }

    public Object[] getArgs() {
        return args;
    }

    public void setArgs(Object[] args) {
        this.args = args;
    }

    public String getFullPrompt() {
        return fullPrompt;
    }

    public void setFullPrompt(String fullPrompt) {
        this.fullPrompt = fullPrompt;
    }

    public String getAiResponse() {
        return aiResponse;
    }

    public void setAiResponse(String aiResponse) {
        this.aiResponse = aiResponse;
    }

    public String getJsonResponse() {
        return jsonResponse;
    }

    public void setJsonResponse(String jsonResponse) {
        this.jsonResponse = jsonResponse;
    }

    public Throwable getException() {
        return exception;
    }

    public void setException(Throwable exception) {
        this.exception = exception;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append("========AI调用信息==========\n");
        sb.append("class: ").append(className).append("\n");
        sb.append("method: ").append(methodName).append("\n");
        sb.append("args: ").append(args != null ? Arrays.toString(args) : "null").append("\n");
        sb.append("fullPrompt: ").append(fullPrompt).append("\n");
        sb.append("aiResponse: ").append(aiResponse).append("\n");
        sb.append("jsonResponse: ")
                .append(jsonResponse != null ? jsonResponse : "未提取")
                .append("\n");
        if (exception != null) {
            sb.append("exception: ").append(exception.getMessage()).append("\n");
        }
        sb.append("===========================");
        return sb.toString();
    }
}
