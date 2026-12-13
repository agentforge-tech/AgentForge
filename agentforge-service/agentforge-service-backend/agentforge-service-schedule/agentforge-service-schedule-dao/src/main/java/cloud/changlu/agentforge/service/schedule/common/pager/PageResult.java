package cloud.changlu.agentforge.service.schedule.common.pager;

/** Pagination result compatible with the AgentForge schedule API contract. */
public class PageResult<T> {

    private int currentPage;
    private int pageSize;
    private int totalCount;
    private int totalPage;
    private T data;
    private Object attachment;
    private Boolean success = true;
    private String msg;

    private PageResult() {}

    public PageResult(T data, int totalCount, PageQuery<?> pageQuery) {
        this.data = data;
        this.totalCount = totalCount;
        this.currentPage = pageQuery.getPage();
        this.pageSize = pageQuery.getPageSize();
        this.totalPage = totalCount == 0 ? 0 : (totalCount + pageSize - 1) / pageSize;
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public int getPageSize() {
        return pageSize;
    }

    public int getTotalCount() {
        return totalCount;
    }

    public int getTotalPage() {
        return totalPage;
    }

    public T getData() {
        return data;
    }

    public Object getAttachment() {
        return attachment;
    }

    public Boolean getSuccess() {
        return success;
    }

    public String getMsg() {
        return msg;
    }
}
