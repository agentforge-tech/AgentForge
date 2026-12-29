package cloud.changlu.agentforge.service.knowledge.domain.pojo;

import java.util.Date;

/**
 * 知识库同步记录持久化对象，对应表 {@code ai_knowledge_sync_record}。
 *
 * <p>承载语雀全量/目录/文档/增量同步与自定义知识库 ZIP 导入导出任务的进度和结果。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeYuqueSyncRecordPojo {

    private Long id;

    /** 同步类型，取值见 KnowledgeEnums.SyncType */
    private String type;

    /** 目标知识库ID 或语雀原始 bookId */
    private String bookId;

    /** 目录同步时指定的目录 uuid / 文档同步时的文档 uuid 集合 */
    private String uuid;

    private Date startTime;
    private Date endTime;
    private Integer totalDocuments;
    private Integer syncedDocuments;
    private Long elapsedMillis;

    /** RUNNING / SUCCESS / FAILED */
    private String status;

    private String exception;
    private Date createTime;
    private Date modifyTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getBookId() {
        return bookId;
    }

    public void setBookId(String bookId) {
        this.bookId = bookId;
    }

    public String getUuid() {
        return uuid;
    }

    public void setUuid(String uuid) {
        this.uuid = uuid;
    }

    public Date getStartTime() {
        return startTime;
    }

    public void setStartTime(Date startTime) {
        this.startTime = startTime;
    }

    public Date getEndTime() {
        return endTime;
    }

    public void setEndTime(Date endTime) {
        this.endTime = endTime;
    }

    public Integer getTotalDocuments() {
        return totalDocuments;
    }

    public void setTotalDocuments(Integer totalDocuments) {
        this.totalDocuments = totalDocuments;
    }

    public Integer getSyncedDocuments() {
        return syncedDocuments;
    }

    public void setSyncedDocuments(Integer syncedDocuments) {
        this.syncedDocuments = syncedDocuments;
    }

    public Long getElapsedMillis() {
        return elapsedMillis;
    }

    public void setElapsedMillis(Long elapsedMillis) {
        this.elapsedMillis = elapsedMillis;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getException() {
        return exception;
    }

    public void setException(String exception) {
        this.exception = exception;
    }

    public Date getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Date createTime) {
        this.createTime = createTime;
    }

    public Date getModifyTime() {
        return modifyTime;
    }

    public void setModifyTime(Date modifyTime) {
        this.modifyTime = modifyTime;
    }
}
