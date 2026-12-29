package cloud.changlu.agentforge.service.knowledge.domain.enums;

/**
 * 知识库领域枚举集合。
 *
 * <p>所有枚举 code 与表字段 {@code knowledge_base.type} / {@code ai_knowledge_document.type}
 * 等保持一致，方便前后端与历史数据直接互通。
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class KnowledgeEnums {

    private KnowledgeEnums() {}

    /** 知识库类型。 */
    public enum KnowledgeBaseType {
        CUSTOM("CUSTOM", "自定义知识库"),
        YUQUE("YUQUE", "语雀知识库");

        private final String code;
        private final String desc;

        KnowledgeBaseType(String code, String desc) {
            this.code = code;
            this.desc = desc;
        }

        public String getCode() {
            return code;
        }

        public String getDesc() {
            return desc;
        }

        public static KnowledgeBaseType getByCode(String code) {
            for (KnowledgeBaseType type : values()) {
                if (type.code.equalsIgnoreCase(code)) {
                    return type;
                }
            }
            return null;
        }
    }

    /** 知识库公开状态。 */
    public enum PublicStatus {
        PRIVATE(0, "非公开"),
        PUBLIC(1, "公开");

        private final Integer code;
        private final String desc;

        PublicStatus(Integer code, String desc) {
            this.code = code;
            this.desc = desc;
        }

        public Integer getCode() {
            return code;
        }

        public String getDesc() {
            return desc;
        }
    }

    /** 文档节点类型，语雀 TITLE 与自定义目录统一为 DIR。 */
    public enum DocumentType {
        DOC("DOC", "文档"),
        DIR("DIR", "目录"),
        TITLE("TITLE", "目录"),
        LINK("LINK", "链接");

        private final String code;
        private final String desc;

        DocumentType(String code, String desc) {
            this.code = code;
            this.desc = desc;
        }

        public String getCode() {
            return code;
        }

        public String getDesc() {
            return desc;
        }

        public static DocumentType getByCode(String code) {
            for (DocumentType type : values()) {
                if (type.code.equalsIgnoreCase(code)) {
                    return type;
                }
            }
            return null;
        }
    }

    /** 文档来源。 */
    public enum SourceType {
        CUSTOM("CUSTOM", "自定义"),
        YUQUE("YUQUE", "语雀");

        private final String code;
        private final String desc;

        SourceType(String code, String desc) {
            this.code = code;
            this.desc = desc;
        }

        public String getCode() {
            return code;
        }

        public String getDesc() {
            return desc;
        }

        public static SourceType getByCode(String code) {
            for (SourceType type : values()) {
                if (type.code.equalsIgnoreCase(code)) {
                    return type;
                }
            }
            return null;
        }
    }

    /** 向量同步状态，对应 is_sync_embedding。 */
    public enum EmbeddingSyncStatus {
        UNSYNCED(0, "未同步"),
        SYNCED(1, "已同步");

        private final Integer code;
        private final String desc;

        EmbeddingSyncStatus(Integer code, String desc) {
            this.code = code;
            this.desc = desc;
        }

        public Integer getCode() {
            return code;
        }

        public String getDesc() {
            return desc;
        }

        public static EmbeddingSyncStatus getByCode(Integer code) {
            for (EmbeddingSyncStatus status : values()) {
                if (status.code.equals(code)) {
                    return status;
                }
            }
            return null;
        }
    }

    /** 同步类型。 */
    public enum SyncType {
        FULL("FULL", "全量同步"),
        DIRECTORY("DIRECTORY", "目录同步"),
        DOCUMENT("DOCUMENT", "文档同步"),
        YUQUE_DIRECTORY_INCREMENTAL("YUQUE_DIRECTORY_INCREMENTAL", "语雀目录增量同步"),
        CUSTOM_ZIP_IMPORT("CUSTOM_ZIP_IMPORT", "自定义知识库ZIP导入"),
        CUSTOM_ZIP_EXPORT("CUSTOM_ZIP_EXPORT", "自定义知识库ZIP导出");

        private final String code;
        private final String description;

        SyncType(String code, String description) {
            this.code = code;
            this.description = description;
        }

        public String getCode() {
            return code;
        }

        public String getDescription() {
            return description;
        }

        public static SyncType getByCode(String code) {
            if (code == null) {
                return null;
            }
            for (SyncType type : values()) {
                if (type.code.equalsIgnoreCase(code)) {
                    return type;
                }
            }
            return null;
        }
    }

    /** 同步记录状态。 */
    public enum SyncStatus {
        RUNNING("RUNNING", "执行中"),
        SUCCESS("SUCCESS", "成功"),
        FAILED("FAILED", "失败");

        private final String code;
        private final String desc;

        SyncStatus(String code, String desc) {
            this.code = code;
            this.desc = desc;
        }

        public String getCode() {
            return code;
        }

        public String getDesc() {
            return desc;
        }
    }

    /** 监控状态。 */
    public enum MonitorStatus {
        DISABLED(0, "关闭"),
        ENABLED(1, "开启");

        private final Integer code;
        private final String desc;

        MonitorStatus(Integer code, String desc) {
            this.code = code;
            this.desc = desc;
        }

        public Integer getCode() {
            return code;
        }

        public String getDesc() {
            return desc;
        }
    }
}
