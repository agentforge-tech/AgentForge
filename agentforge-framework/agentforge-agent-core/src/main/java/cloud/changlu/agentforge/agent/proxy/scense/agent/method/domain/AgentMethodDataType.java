package cloud.changlu.agentforge.agent.proxy.scense.agent.method.domain;

/**
 * Agent 纯净方法参数/输出的基础数据类型。
 *
 * <p>与 HTTP 插件参数类型语义对齐，便于业务层表单、校验与存库映射复用。 仅覆盖方法定义所需的基础类型，不包含 HEADER/QUERY/PATH/FILE 等平台语义。
 *
 * @author changlu
 * @date 2026/7/21
 */
public enum AgentMethodDataType {
    /** 字符串 */
    STRING(1),
    /** 整数 */
    INTEGER(2),
    /** 浮点数字 */
    NUMBER(3),
    /** 布尔值 */
    BOOLEAN(4),
    /** 数组 */
    ARRAY(5),
    /** 对象 */
    OBJECT(6);

    private final int code;

    AgentMethodDataType(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
