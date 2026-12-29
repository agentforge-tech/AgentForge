package cloud.changlu.agentforge.service.knowledge.support;

/**
 * 知识库分页结果（字段与宿主通用分页结构保持一致）。
 *
 * @param <T> 数据类型
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgePageResult<T> {

    private final int currentPage;
    private final int pageSize;
    private final long totalCount;
    private final int totalPage;
    private final T data;

    public KnowledgePageResult(int currentPage, int pageSize, long totalCount, T data) {
        this.currentPage = currentPage;
        this.pageSize = pageSize;
        this.totalCount = totalCount;
        this.totalPage = totalCount == 0 ? 0 : (int) ((totalCount + pageSize - 1) / pageSize);
        this.data = data;
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public int getPageSize() {
        return pageSize;
    }

    public long getTotalCount() {
        return totalCount;
    }

    public int getTotalPage() {
        return totalPage;
    }

    public T getData() {
        return data;
    }
}
