package cloud.changlu.agentforge.service.knowledge.source.yuque.client;

import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.ArticleResponse;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.RecentUpdatedDoc;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.TocItem;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.model.YuQueKnowledgeBaseInfo;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.toc.TreeNode;
import cloud.changlu.agentforge.service.knowledge.source.yuque.client.toc.YuqueTreeBuilder;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 语雀客户端：抓取知识库目录信息、文档 Markdown 与最近更新列表。
 *
 * <p>语雀开放 API 通过 Cookie {@code _yuque_session} 认证；知识库目录通过 HTML 页面内嵌的 {@code
 * decodeURIComponent(...)} 数据解析。
 *
 * @author changlu
 * @since 2026-12-27
 */
@Component
public class YuqueClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(YuqueClient.class);

    private static final String DEFAULT_DOMAIN = "www.yuque.com";
    private static final String DEFAULT_COOKIE_KEY = "_yuque_session";
    private static final String DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/120.0.0.0 Safari/537.36";

    private final Gson gson = new Gson();

    /** 获取知识库基本信息（含 toc 列表）。 */
    public YuQueKnowledgeBaseInfo getKnowledgeBaseInfo(String url, String token) {
        try {
            Map<String, String> headers = buildHeaders(token);
            String html = httpGet(url, headers);
            Pattern pattern = Pattern.compile("decodeURIComponent\\(\"(.+?)\"\\)\\);");
            Matcher matcher = pattern.matcher(html);
            if (!matcher.find()) {
                throw new IllegalStateException("Knowledge base data not found in HTML");
            }
            String jsonData = URLDecoder.decode(matcher.group(1), StandardCharsets.UTF_8.name());
            return parseKnowledgeBaseJson(jsonData);
        } catch (Exception e) {
            LOGGER.error("获取语雀知识库信息失败: url={}", url, e);
            throw new IllegalStateException("获取语雀知识库信息失败: " + e.getMessage(), e);
        }
    }

    /** 获取文档 Markdown；表格型文档会转换为 Markdown 表格。 */
    public ArticleResponse getDocMarkdown(
            String articleUrl, String bookId, String host, String token) {
        try {
            ArticleResponse response = getArticleResponse(articleUrl, bookId, host, token, true);
            if (isExcelType(response)) {
                return getExcelDocMarkdown(articleUrl, bookId, host, token);
            }
            return response;
        } catch (Exception e) {
            LOGGER.error("获取语雀文档失败: articleUrl={}, bookId={}", articleUrl, bookId, e);
            return new ArticleResponse();
        }
    }

    /** 获取表格型文档并转换为 Markdown。 */
    public ArticleResponse getExcelDocMarkdown(
            String articleUrl, String bookId, String host, String token) {
        try {
            ArticleResponse response = getArticleResponse(articleUrl, bookId, host, token, false);
            if (response.getData() != null) {
                String markdown = YuqueSheetMarkdownParser.parse(response.getData().getContent());
                response.getData().setSourcecode(markdown);
            }
            return response;
        } catch (Exception e) {
            LOGGER.error("获取语雀表格文档失败: articleUrl={}, bookId={}", articleUrl, bookId, e);
            return new ArticleResponse();
        }
    }

    /** 构建目录树。 */
    public List<TreeNode> buildTocTreeNode(List<TocItem> tocItems, String url) {
        return YuqueTreeBuilder.buildKnowledgeTree(tocItems, url);
    }

    /** 获取最近更新的文档列表。 */
    public List<RecentUpdatedDoc> getRecentUpdatedDocs(String bookId, String host, String token) {
        try {
            String base = normalizeHost(host);
            String apiUrl = base + "/api/books/" + bookId + "/recent_updated_docs";
            String json = httpGet(apiUrl, buildHeaders(token));
            JsonObject root = gson.fromJson(json, JsonObject.class);
            JsonArray dataArray = root.getAsJsonArray("data");
            List<RecentUpdatedDoc> docs = new ArrayList<RecentUpdatedDoc>();
            if (dataArray != null) {
                for (JsonElement element : dataArray) {
                    JsonObject docObj = element.getAsJsonObject();
                    RecentUpdatedDoc doc = new RecentUpdatedDoc();
                    doc.setId(
                            docObj.has("id") && !docObj.get("id").isJsonNull()
                                    ? docObj.get("id").getAsLong()
                                    : null);
                    doc.setTitle(str(docObj, "title"));
                    doc.setSlug(str(docObj, "slug"));
                    doc.setDescription(str(docObj, "description"));
                    doc.setContentUpdatedAt(str(docObj, "content_updated_at"));
                    doc.setUpdatedAt(str(docObj, "updated_at"));
                    doc.setPublishedAt(str(docObj, "published_at"));
                    doc.setWordCount(
                            docObj.has("word_count") && !docObj.get("word_count").isJsonNull()
                                    ? docObj.get("word_count").getAsInt()
                                    : 0);
                    doc.setCover(str(docObj, "cover"));
                    docs.add(doc);
                }
            }
            return docs;
        } catch (Exception e) {
            LOGGER.error("获取语雀最近更新文档失败: bookId={}", bookId, e);
            return Collections.emptyList();
        }
    }

    private ArticleResponse getArticleResponse(
            String articleUrl, String bookId, String host, String token, boolean markdownMode)
            throws Exception {
        String apiUrl = buildDocApiUrl(articleUrl, bookId, host, markdownMode);
        String json = httpGet(apiUrl, buildHeaders(token));
        return gson.fromJson(json, ArticleResponse.class);
    }

    private String buildDocApiUrl(
            String articleUrl, String bookId, String host, boolean markdownMode) {
        String base = normalizeHost(host);
        StringBuilder sb = new StringBuilder();
        sb.append(base)
                .append("/api/docs/")
                .append(articleUrl == null ? "" : articleUrl)
                .append("?book_id=")
                .append(bookId)
                .append(
                        "&merge_dynamic_data=false&include_contributors=true&include_like=true&include_hits=true");
        if (markdownMode) {
            sb.append("&mode=markdown");
        }
        return sb.toString();
    }

    private String normalizeHost(String host) {
        if (host == null || host.trim().isEmpty()) {
            return "https://" + DEFAULT_DOMAIN;
        }
        String trimmed = host.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
        }
        return "https://"
                + (trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed);
    }

    private boolean isExcelType(ArticleResponse response) {
        if (response == null
                || response.getData() == null
                || response.getData().getType() == null) {
            return false;
        }
        String type = response.getData().getType().toLowerCase(Locale.ROOT);
        return "sheet".equals(type) || "excel".equals(type);
    }

    private Map<String, String> buildHeaders(String token) {
        Map<String, String> headers = new HashMap<String, String>();
        headers.put("User-Agent", DEFAULT_USER_AGENT);
        headers.put("Accept", "text/html,application/json,*/*");
        if (token != null && !token.trim().isEmpty()) {
            headers.put("Cookie", DEFAULT_COOKIE_KEY + "=" + token.trim());
        }
        return headers;
    }

    private YuQueKnowledgeBaseInfo parseKnowledgeBaseJson(String json) {
        JsonObject jsonObject = gson.fromJson(json, JsonObject.class);
        JsonObject book = jsonObject.getAsJsonObject("book");
        YuQueKnowledgeBaseInfo info = new YuQueKnowledgeBaseInfo();
        if (book == null) {
            return info;
        }
        info.setBookId(str(book, "id"));
        info.setBookSlug(str(book, "slug"));
        info.setBookName(str(book, "name"));
        info.setBookDesc(str(book, "description"));
        info.setNamespace(str(book, "namespace"));
        info.setHost(DEFAULT_DOMAIN);
        JsonArray tocArray = book.getAsJsonArray("toc");
        List<TocItem> tocList = new ArrayList<TocItem>();
        if (tocArray != null) {
            for (JsonElement element : tocArray) {
                JsonObject tocObj = element.getAsJsonObject();
                TocItem item = new TocItem();
                item.setUuid(str(tocObj, "uuid"));
                item.setTitle(str(tocObj, "title"));
                item.setUrl(str(tocObj, "url"));
                item.setType(str(tocObj, "type"));
                item.setParent_uuid(str(tocObj, "parent_uuid"));
                item.setChild_uuid(str(tocObj, "child_uuid"));
                tocList.add(item);
            }
        }
        info.setTocList(tocList);
        return info;
    }

    private static String str(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        return obj.get(key).getAsString();
    }

    /** 发送 GET 请求并返回响应体。 */
    protected String httpGet(String url, Map<String, String> headers) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(30_000);
        connection.setInstanceFollowRedirects(true);
        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                connection.setRequestProperty(entry.getKey(), entry.getValue());
            }
        }
        int status = connection.getResponseCode();
        if (status != 200) {
            throw new IllegalStateException("HTTP error: " + status);
        }
        StringBuilder body = new StringBuilder();
        InputStream stream = connection.getInputStream();
        try (BufferedReader reader =
                new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        } finally {
            connection.disconnect();
        }
        return body.toString();
    }
}
