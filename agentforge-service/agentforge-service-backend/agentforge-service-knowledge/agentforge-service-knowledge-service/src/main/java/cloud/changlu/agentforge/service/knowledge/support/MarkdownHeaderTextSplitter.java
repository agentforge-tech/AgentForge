package cloud.changlu.agentforge.service.knowledge.support;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Markdown 标题切分器。
 *
 * <p>按 Markdown 标题层级（# ~ #####）切分文档，标题信息写入 metadata（h1/h2/...），与参考实现保持一致的切分策略：
 * 合并相邻同标题上下文分段，并对超长分段按最大字符数进一步切分。
 *
 * @author changlu
 * @since 2026-12-27
 */
public class MarkdownHeaderTextSplitter {

    private final List<Map.Entry<String, String>> headerPrefixToKey;
    private final int maxSegmentSize;

    public MarkdownHeaderTextSplitter() {
        this(createDefaultHeaderMapping(), 1024);
    }

    public MarkdownHeaderTextSplitter(Map<String, String> headerPrefixToKey, int maxSegmentSize) {
        this.headerPrefixToKey =
                headerPrefixToKey.entrySet().stream()
                        .sorted(
                                (e1, e2) ->
                                        Integer.compare(e2.getKey().length(), e1.getKey().length()))
                        .collect(Collectors.toList());
        this.maxSegmentSize = maxSegmentSize;
    }

    private static Map<String, String> createDefaultHeaderMapping() {
        Map<String, String> map = new HashMap<String, String>();
        map.put("#", "h1");
        map.put("##", "h2");
        map.put("###", "h3");
        map.put("####", "h4");
        map.put("#####", "h5");
        return map;
    }

    /** 切分结果分段。 */
    public static class Segment {
        private final String text;
        private final Map<String, Object> metadata;

        public Segment(String text, Map<String, Object> metadata) {
            this.text = text;
            this.metadata = metadata == null ? new LinkedHashMap<String, Object>() : metadata;
        }

        public String getText() {
            return text;
        }

        public Map<String, Object> getMetadata() {
            return metadata;
        }
    }

    /** 切分 Markdown 文本。 */
    public List<Segment> split(String text, Map<String, Object> baseMetadata) {
        if (text == null || text.trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<String> lines = Arrays.asList(text.split("\n"));
        List<Segment> chunks = new ArrayList<Segment>();
        List<String> buffer = new ArrayList<String>();
        Map<String, Object> currentMetadata =
                new LinkedHashMap<String, Object>(
                        baseMetadata == null
                                ? Collections.<String, Object>emptyMap()
                                : baseMetadata);
        Deque<HeaderInfo> headerStack = new ArrayDeque<HeaderInfo>();

        boolean inCodeBlock = false;
        String codeFence = "";

        for (String line : lines) {
            String trimmed = line.trim();
            if (!inCodeBlock && (trimmed.startsWith("```") || trimmed.startsWith("~~~"))) {
                inCodeBlock = true;
                codeFence = trimmed.substring(0, 3);
                buffer.add(line);
                continue;
            } else if (inCodeBlock && trimmed.startsWith(codeFence)) {
                inCodeBlock = false;
                codeFence = "";
                buffer.add(line);
                continue;
            }
            if (inCodeBlock) {
                buffer.add(line);
                continue;
            }
            boolean isHeader = false;
            for (Map.Entry<String, String> entry : headerPrefixToKey) {
                String prefix = entry.getKey();
                String metaKey = entry.getValue();
                if (trimmed.startsWith(prefix)
                        && (trimmed.length() == prefix.length()
                                || trimmed.charAt(prefix.length()) == ' ')) {
                    int currentLevel = prefix.length();
                    String title = trimmed.substring(prefix.length()).trim();
                    while (!headerStack.isEmpty() && headerStack.peekLast().level >= currentLevel) {
                        HeaderInfo removed = headerStack.removeLast();
                        currentMetadata.remove(removed.key);
                    }
                    headerStack.addLast(new HeaderInfo(currentLevel, metaKey, title));
                    currentMetadata.put(metaKey, title);
                    if (!buffer.isEmpty()) {
                        chunks.add(
                                new Segment(
                                        String.join("\n", buffer),
                                        new LinkedHashMap<String, Object>(currentMetadata)));
                        buffer.clear();
                    }
                    buffer.add(line);
                    isHeader = true;
                    break;
                }
            }
            if (!isHeader) {
                buffer.add(line);
            }
        }
        if (!buffer.isEmpty()) {
            chunks.add(
                    new Segment(
                            String.join("\n", buffer),
                            new LinkedHashMap<String, Object>(currentMetadata)));
        }
        List<Segment> merged = mergeChunks(chunks);
        if (maxSegmentSize > 0) {
            merged = splitLargeChunks(merged, maxSegmentSize);
        }
        return merged;
    }

    private List<Segment> mergeChunks(List<Segment> chunks) {
        List<Segment> merged = new ArrayList<Segment>();
        for (Segment chunk : chunks) {
            if (!merged.isEmpty()) {
                Segment last = merged.get(merged.size() - 1);
                if (last.metadata.equals(chunk.metadata)) {
                    Segment combined =
                            new Segment(
                                    last.text + "\n" + chunk.text,
                                    new LinkedHashMap<String, Object>(last.metadata));
                    merged.set(merged.size() - 1, combined);
                    continue;
                }
            }
            merged.add(chunk);
        }
        return merged;
    }

    private List<Segment> splitLargeChunks(List<Segment> chunks, int maxSize) {
        List<Segment> result = new ArrayList<Segment>();
        for (Segment chunk : chunks) {
            String content = chunk.text;
            if (content == null || content.length() <= maxSize) {
                result.add(chunk);
                continue;
            }
            int start = 0;
            int segmentIndex = 1;
            while (start < content.length()) {
                int end = Math.min(start + maxSize, content.length());
                while (end < content.length()
                        && end >= 0
                        && !Character.isWhitespace(content.charAt(end))) {
                    end--;
                }
                if (end <= start) {
                    end = Math.min(start + maxSize, content.length());
                }
                String segmentContent = content.substring(start, end).trim();
                if (!segmentContent.isEmpty()) {
                    Map<String, Object> meta = new LinkedHashMap<String, Object>(chunk.metadata);
                    meta.put("segment_index", segmentIndex++);
                    result.add(new Segment(segmentContent, meta));
                }
                start = end;
            }
        }
        return result;
    }

    private static class HeaderInfo {
        int level;
        String key;
        String title;

        HeaderInfo(int level, String key, String title) {
            this.level = level;
            this.key = key;
            this.title = title;
        }
    }
}
