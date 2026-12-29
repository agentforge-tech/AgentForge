package cloud.changlu.agentforge.service.knowledge.domain.vo;

/**
 * 知识库向量化连通性测试结果。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeVectorTestVo {

    private boolean success;
    private String message;
    private Integer dimension;

    public KnowledgeVectorTestVo() {}

    public KnowledgeVectorTestVo(boolean success, String message, Integer dimension) {
        this.success = success;
        this.message = message;
        this.dimension = dimension;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Integer getDimension() {
        return dimension;
    }

    public void setDimension(Integer dimension) {
        this.dimension = dimension;
    }
}
