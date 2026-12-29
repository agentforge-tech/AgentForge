package cloud.changlu.agentforge.service.knowledge.domain.req;

/**
 * 知识库分页查询请求。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeBasePageQueryReq {

    private Integer currentPage;
    private Integer pageSize;
    private String name;
    private String type;
    private Integer isPublic;
    private Long createUserId;

    public Integer getCurrentPage() {
        return currentPage;
    }

    public void setCurrentPage(Integer currentPage) {
        this.currentPage = currentPage;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public Integer getIsPublic() {
        return isPublic;
    }

    public void setIsPublic(Integer isPublic) {
        this.isPublic = isPublic;
    }

    public Long getCreateUserId() {
        return createUserId;
    }

    public void setCreateUserId(Long createUserId) {
        this.createUserId = createUserId;
    }
}
