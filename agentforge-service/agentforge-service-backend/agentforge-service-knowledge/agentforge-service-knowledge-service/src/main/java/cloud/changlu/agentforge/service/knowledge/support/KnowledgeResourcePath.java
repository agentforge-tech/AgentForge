package cloud.changlu.agentforge.service.knowledge.support;

/**
 * 自定义知识库文档资源统一相对路径规则。
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class KnowledgeResourcePath {

    public static final String ROOT_DIRECTORY = "documents/custom";

    public static final String ASSETS_DIRECTORY = "assets";

    private KnowledgeResourcePath() {}

    public static String documentDirectory(String knowledgeBaseSlug, String documentUuid) {
        return String.format("%s/%s/%s", ROOT_DIRECTORY, knowledgeBaseSlug, documentUuid);
    }

    public static String documentDirectoryPrefix(String knowledgeBaseSlug, String documentUuid) {
        return documentDirectory(knowledgeBaseSlug, documentUuid) + "/";
    }

    public static String knowledgeBaseAssetsDirectory(String knowledgeBaseSlug) {
        return String.format("%s/%s/%s", ROOT_DIRECTORY, knowledgeBaseSlug, ASSETS_DIRECTORY);
    }
}
