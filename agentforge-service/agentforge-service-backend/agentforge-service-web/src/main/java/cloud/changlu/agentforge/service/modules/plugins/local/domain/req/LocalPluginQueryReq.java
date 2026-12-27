package cloud.changlu.agentforge.service.modules.plugins.local.domain.req;

/** 本地插件列表查询请求（插件市场 / 我的本地插件 共用）。 */
public class LocalPluginQueryReq {

    /** 分类ID（仅插件市场使用），null = 全部 */
    private Long categoryId;

    /** 关键字：插件市场匹配 name / description；我的插件匹配 实例名 / 插件名 / 插件描述 */
    private String keyword;

    private Integer pageNum = 1;
    private Integer pageSize = 6;

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long categoryId) {
        this.categoryId = categoryId;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public Integer getPageNum() {
        return pageNum;
    }

    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    /** 归一到安全页码（>=1）。 */
    public int safePageNum() {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    /** 归一到安全每页条数（1~50）。 */
    public int safePageSize() {
        if (pageSize == null || pageSize < 1) {
            return 6;
        }
        return Math.min(pageSize, 50);
    }
}
