package cloud.changlu.agentforge.service.knowledge.domain.vo;

/**
 * 知识库下拉选项。
 *
 * @param <T> 值类型
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeOptionVo<T> {

    private String label;
    private T value;

    public KnowledgeOptionVo() {}

    public KnowledgeOptionVo(String label, T value) {
        this.label = label;
        this.value = value;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public T getValue() {
        return value;
    }

    public void setValue(T value) {
        this.value = value;
    }
}
