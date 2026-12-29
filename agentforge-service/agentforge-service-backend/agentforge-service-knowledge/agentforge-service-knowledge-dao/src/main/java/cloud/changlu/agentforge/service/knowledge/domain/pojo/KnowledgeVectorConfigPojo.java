package cloud.changlu.agentforge.service.knowledge.domain.pojo;

import java.util.Date;

/**
 * 知识库 Milvus/向量化持久化配置项，对应表 {@code ai_knowledge_vector_config}。
 *
 * <p>使用键值对持久化，支持运行期修改而无需重启：
 *
 * <ul>
 *   <li>{@code knowledge_vector_enabled}：向量化能力总开关（true/false）
 *   <li>{@code knowledge_milvus_config}：Milvus 连接与集合配置 JSON
 * </ul>
 *
 * @author changlu
 * @since 2026-12-27
 */
public class KnowledgeVectorConfigPojo {

    private Long id;
    private String configKey;
    private String configValue;
    private String remark;
    private Date createTime;
    private Date modifyTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getConfigKey() {
        return configKey;
    }

    public void setConfigKey(String configKey) {
        this.configKey = configKey;
    }

    public String getConfigValue() {
        return configValue;
    }

    public void setConfigValue(String configValue) {
        this.configValue = configValue;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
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
