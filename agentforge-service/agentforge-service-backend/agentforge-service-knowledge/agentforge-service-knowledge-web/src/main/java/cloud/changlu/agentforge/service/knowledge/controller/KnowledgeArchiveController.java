package cloud.changlu.agentforge.service.knowledge.controller;

import cloud.changlu.agentforge.service.knowledge.domain.req.*;
import cloud.changlu.agentforge.service.knowledge.domain.vo.CustomKnowledgeDocumentDetailVo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;
import cloud.changlu.agentforge.service.knowledge.service.KnowledgeBaseService;
import cloud.changlu.agentforge.service.knowledge.source.custom.service.CustomKnowledgeDocumentService;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.util.zip.*;

@RestController
@RequestMapping("/api/knowledge/custom/document")
public class KnowledgeArchiveController implements DisposableBean {
    private static final String MANIFEST = ".knowledge-manifest.json";
    private static final String BODY = "/.document.md";
    private static final Pattern LINK =
            Pattern.compile("(?i)(?:!?\\[[^\\]\\n]*\\]\\(|(?:src|href)=[\"'])([^\"')\\s]+)");
    private final CustomKnowledgeDocumentService docs;
    private final KnowledgeBaseService bases;
    private final KnowledgeAssets assets;
    private final ObjectMapper mapper;

    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService worker =
            new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(4));

    public KnowledgeArchiveController(
            CustomKnowledgeDocumentService docs,
            KnowledgeBaseService bases,
            KnowledgeAssets assets,
            ObjectMapper mapper) {
        this.docs = docs;
        this.bases = bases;
        this.assets = assets;
        this.mapper = mapper;

        timer.scheduleWithFixedDelay(
                () -> jobs.values().removeIf(Job::expired), 1, 1, TimeUnit.MINUTES);
    }

    @Override
    public void destroy() {
        timer.shutdownNow();
        worker.shutdownNow();
        jobs.values().forEach(Job::cleanup);
    }

    static class Job {
        public final String taskId = UUID.randomUUID().toString();
        public final String syncRecordId = taskId;
        public Long knowledgeBaseId;
        public volatile int totalItems,
                totalDocuments,
                completedItems,
                completedDocuments,
                directoryCount;
        public volatile String status = "RUNNING", errorMessage;
        private final long start = System.currentTimeMillis();
        private volatile long end;
        private Path output;
        private long assetBytes;

        public long getElapsedMillis() {
            return (end == 0 ? System.currentTimeMillis() : end) - start;
        }

        public int getDocumentCount() {
            return totalDocuments;
        }

        boolean expired() {
            if (end == 0 || System.currentTimeMillis() - end < 3600000) return false;
            cleanup();
            return true;
        }

        void cleanup() {
            if (output != null)
                try {
                    Files.deleteIfExists(output);
                } catch (IOException e) {
                    output.toFile().deleteOnExit();
                }
        }
    }

    private interface Work {
        void run() throws Exception;
    }

    private Job submit(Job j, Work work) {
        jobs.put(j.taskId, j);
        try {
            worker.execute(
                    () -> {
                        try {
                            work.run();
                            j.status = "SUCCESS";
                        } catch (Exception e) {
                            j.errorMessage = e.getMessage();
                            j.status = "FAILED";
                            j.cleanup();
                        } finally {
                            j.end = System.currentTimeMillis();
                        }
                    });
        } catch (RejectedExecutionException e) {
            jobs.remove(j.taskId);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        }
        return j;
    }

    @GetMapping({"/export/progress/{id}", "/import/progress/{id}"})
    public Job progress(@PathVariable("id") String id) {
        Job j = jobs.get(id);
        if (j == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return j;
    }

    @PostMapping("/export/download-ticket/{id}")
    public String ticket(@PathVariable("id") String id) {
        Job j = progress(id);
        if (!"SUCCESS".equals(j.status) || j.output == null)
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        return assets.ticket(id);
    }

    @GetMapping("/export/download/{id}")
    public ResponseEntity<org.springframework.core.io.Resource> download(
            @PathVariable("id") String id, @RequestParam("ticket") String ticket) {
        if (!id.equals(assets.redeem(ticket)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return zip(progress(id));
    }

    private ResponseEntity<org.springframework.core.io.Resource> zip(Job j) {
        String name = bases.getKnowledgeInfo(j.knowledgeBaseId).getName() + ".zip";
        return ResponseEntity.ok()
                .header(
                        "Content-Disposition",
                        ContentDisposition.attachment()
                                .filename(name, StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new org.springframework.core.io.FileSystemResource(j.output.toFile()));
    }

    @PostMapping("/export/{id}/task")
    public Job exportTask(
            @PathVariable("id") Long id,
            @RequestParam(value = "downloadRemoteResources", defaultValue = "true")
                    boolean remote) {
        Job j = new Job();
        j.knowledgeBaseId = id;
        List<DocumentTreeNodeVo> nodes = docs.getDocumentTree(id);
        count(nodes, j);
        return submit(j, () -> write(j, nodes, remote));
    }

    @GetMapping("/export/{id}")
    public ResponseEntity<org.springframework.core.io.Resource> export(
            @PathVariable("id") Long id,
            @RequestParam(value = "downloadRemoteResources", defaultValue = "true") boolean remote)
            throws IOException {
        Job j = new Job();
        j.knowledgeBaseId = id;
        try {
            write(j, docs.getDocumentTree(id), remote);
            j.status = "SUCCESS";
            j.end = System.currentTimeMillis();
            jobs.put(j.taskId, j);
            return zip(j);
        } catch (Exception e) {
            j.cleanup();
            throw e;
        }
    }

    private void count(List<DocumentTreeNodeVo> nodes, Job j) {
        for (DocumentTreeNodeVo n : nodes) {
            j.totalItems++;
            if ("DOC".equals(n.getType())) j.totalDocuments++;
            else j.directoryCount++;
            count(n.getChildren(), j);
        }
    }

    private void write(Job j, List<DocumentTreeNodeVo> nodes, boolean remote) throws IOException {
        j.output = Files.createTempFile("knowledge-", ".zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(j.output))) {
            List<Map<String, Object>> items = new ArrayList<>();
            writeNodes(j, zip, nodes, "", items, new HashMap<>(), remote);
            Map<String, Object> manifest = new LinkedHashMap<>();
            manifest.put("version", 3);
            manifest.put("nodes", items);
            entry(zip, MANIFEST, mapper.writeValueAsBytes(manifest));
        }
    }

    private void entry(ZipOutputStream zip, String path, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(data);
        zip.closeEntry();
    }

    private void writeNodes(
            Job j,
            ZipOutputStream zip,
            List<DocumentTreeNodeVo> nodes,
            String parent,
            List<Map<String, Object>> items,
            Map<String, String> links,
            boolean remote)
            throws IOException {
        Set<String> used = new HashSet<>(Arrays.asList("assets", MANIFEST, ".document.md"));
        int index = 0;
        for (DocumentTreeNodeVo n : nodes) {
            boolean doc = "DOC".equals(n.getType()), folder = !doc || !n.getChildren().isEmpty();
            String title = n.getTitle().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
            if (title.isEmpty() || title.equals(".") || title.equals("..")) title = "_";
            String ext = folder ? "" : ".md", name = title + ext;
            for (int suffix = 2; !used.add(name); suffix++)
                name = title + " (" + suffix + ")" + ext;
            String path = parent.isEmpty() ? name : parent + "/" + name;
            Map<String, Object> item = new LinkedHashMap<>();
            items.add(item);
            item.put("path", path);
            item.put("title", n.getTitle());
            item.put("type", doc ? "document" : "directory");
            item.put("parentPath", parent);
            item.put("sortOrder", index++);
            item.put("uuid", n.getUuid());
            if (folder) entry(zip, path + "/", new byte[0]);
            if (doc) {
                String body = folder ? path + BODY : path;
                if (folder) item.put("contentPath", body);
                String md =
                        docs.getDocumentDetail(j.knowledgeBaseId, n.getDocumentId()).getContent();
                String content = rewrite(md == null ? "" : md, body, zip, links, remote);
                entry(zip, body, content.getBytes(StandardCharsets.UTF_8));
                j.completedDocuments++;
            }
            j.completedItems++;
            writeNodes(j, zip, n.getChildren(), path, items, links, remote);
        }
    }

    private String rewrite(
            String md, String path, ZipOutputStream zip, Map<String, String> links, boolean remote)
            throws IOException {
        Matcher m = LINK.matcher(md);
        StringBuilder result = new StringBuilder();
        int last = 0;
        while (m.find()) {
            String url = m.group(1), replacement = null;
            if (zip != null) {
                boolean local = url.startsWith(KnowledgeAssets.PREFIX);
                if (!local
                        && (!remote
                                || !url.matches("https?://.+")
                                || m.group().startsWith("[")
                                || m.group().startsWith("href"))) continue;
                String asset = links.get(url);
                if (asset == null) {
                    byte[] bytes;
                    try {
                        bytes = local ? Files.readAllBytes(assets.file(url)) : assets.remote(url);
                    } catch (IOException | IllegalArgumentException ex) {
                        continue;
                    }
                    String filename = url.split("[?#]", 2)[0];
                    filename =
                            filename.substring(filename.lastIndexOf('/') + 1)
                                    .replaceAll("[^a-zA-Z0-9._-]", "_");
                    asset = "assets/" + links.size() + "-" + filename;
                    entry(zip, asset, bytes);
                    links.put(url, asset);
                }
                replacement =
                        String.join(
                                        "",
                                        Collections.nCopies(
                                                Paths.get(path).getNameCount() - 1, "../"))
                                + asset;
            } else {
                replacement = links.get(archiveKey(path, url));
            }
            if (replacement != null) {
                result.append(md, last, m.start(1)).append(replacement);
                last = m.end(1);
            }
        }
        return result.append(md.substring(last)).toString();
    }

    private Map<String, byte[]> unpack(MultipartFile file) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        long size = 0;
        int count = 0;
        try (ZipInputStream in = new ZipInputStream(file.getInputStream())) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                String path = e.getName().replace('\\', '/').replaceAll("/$", "");
                if (++count > 5000
                        || path.startsWith("/")
                        || path.matches("^[A-Za-z]:.*")
                        || Arrays.asList(path.split("/")).contains("..")
                        || path.split("/").length > 64) throw new IOException("ZIP 路径或条目数量不合法");
                byte[] bytes = KnowledgeAssets.readLimited(in);
                size += bytes.length;
                if (size > 200L * 1024 * 1024) throw new IOException("ZIP 解压后超过 200 MB");
                if (!path.startsWith("__MACOSX/") && !path.endsWith(".DS_Store"))
                    entries.put(path, e.isDirectory() ? null : bytes);
            }
        }
        return entries;
    }

    @PostMapping("/import")
    public Job upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "knowledgeBaseId", required = false) Long id,
            @RequestParam(value = "knowledgeBaseName", required = false) String title,
            @RequestParam(value = "description", required = false) String desc)
            throws IOException {
        Map<String, byte[]> entries = unpack(file);
        Map<String, String> titles = new HashMap<>();
        byte[] manifest = entries.remove(MANIFEST);
        if (manifest != null)
            for (JsonNode node : mapper.readTree(manifest).path("nodes"))
                titles.put(node.path("path").asText(), node.path("title").asText());
        Job j = new Job();
        j.knowledgeBaseId = id;
        for (String path : entries.keySet()) if (isDoc(path, entries)) j.totalDocuments++;
        if (j.totalDocuments == 0 && entries.values().stream().noneMatch(Objects::isNull))
            throw new IllegalArgumentException("ZIP 中未找到 Markdown 文档或目录");
        if (id != null) docs.getDocumentTree(id);
        else if (title == null || title.trim().isEmpty() || bases.isKnowledgeBaseExist(title))
            throw new IllegalArgumentException("知识库名称为空或已存在");
        return submit(
                j,
                () -> {
                    Map<String, DocumentTreeNodeVo> existing = new HashMap<>();
                    if (id == null) {
                        KnowledgeBaseReq req = new KnowledgeBaseReq();
                        req.setTitle(title);
                        req.setDescription(desc);
                        req.setType("CUSTOM");
                        req.setIsPublic(0);
                        j.knowledgeBaseId = bases.upsertKnowledgeBase(req, 1L);
                    } else {
                        index(docs.getDocumentTree(id), existing);
                    }
                    // 每个文档由文档服务独立提交，重试时按父节点、类型与标题匹配。
                    Map<String, String> created = new HashMap<>();
                    for (String path : entries.keySet()) {
                        if (path.startsWith("assets/") || path.equals("assets")) continue;
                        if (entries.get(path) == null || isDoc(path, entries)) {
                            create(
                                    j,
                                    path.endsWith(BODY)
                                            ? path.substring(0, path.length() - BODY.length())
                                            : path,
                                    entries,
                                    created,
                                    titles,
                                    existing);
                        }
                    }
                });
    }

    private void index(List<DocumentTreeNodeVo> nodes, Map<String, DocumentTreeNodeVo> existing) {
        for (DocumentTreeNodeVo node : nodes) {
            existing.put(node.getParentUuid() + ":" + node.getType() + ":" + node.getTitle(), node);
            index(node.getChildren(), existing);
        }
    }

    private boolean isDoc(String path, Map<String, byte[]> entries) {
        return entries.get(path) != null
                && path.toLowerCase(Locale.ROOT).endsWith(".md")
                && !path.startsWith("assets/");
    }

    private String importAssets(
            Job job, Long documentId, String path, String markdown, Map<String, byte[]> entries)
            throws IOException {
        Map<String, String> links = new HashMap<>();
        Matcher matcher = LINK.matcher(markdown);
        while (matcher.find()) {
            String key = archiveKey(path, matcher.group(1));
            byte[] data = entries.get(key);
            if (data == null || isDoc(key, entries) || links.containsKey(key)) continue;
            // 多个文档可引用同一条目，按实际写入量限制导入规模。
            job.assetBytes += data.length;
            if (job.assetBytes > 200L * 1024 * 1024) throw new IOException("导入资源超过 200 MB");
            links.put(
                    key,
                    assets.store(
                            job.knowledgeBaseId,
                            documentId,
                            Paths.get(key).getFileName().toString(),
                            data));
        }
        return links.isEmpty() ? markdown : rewrite(markdown, path, null, links, false);
    }

    private String archiveKey(String path, String url) {
        return Paths.get(path).resolveSibling(url).normalize().toString().replace('\\', '/');
    }

    private String create(
            Job j,
            String path,
            Map<String, byte[]> entries,
            Map<String, String> created,
            Map<String, String> titles,
            Map<String, DocumentTreeNodeVo> existing)
            throws IOException {
        if (path.isEmpty()) return null;
        if (created.containsKey(path)) return created.get(path);
        int slash = path.lastIndexOf('/');
        String parent =
                slash < 0
                        ? null
                        : create(j, path.substring(0, slash), entries, created, titles, existing);
        String name = path.substring(slash + 1);
        String body = entries.containsKey(path + BODY) ? path + BODY : path;
        String uuid;
        if (isDoc(body, entries)) {
            CustomKnowledgeDocumentAddDocReq req = new CustomKnowledgeDocumentAddDocReq();
            req.setKnowledgeBaseId(j.knowledgeBaseId);
            req.setParentUuid(parent);
            req.setTitle(titles.getOrDefault(path, name.replaceFirst("(?i)\\.md$", "")));
            String markdown = new String(entries.get(body), StandardCharsets.UTF_8);
            DocumentTreeNodeVo prior = existing.remove(parent + ":DOC:" + req.getTitle());
            Long documentId;
            if (prior == null) {
                req.setContent(markdown);
                CustomKnowledgeDocumentDetailVo added = docs.addDocument(req);
                documentId = added.getDocumentId();
                uuid = added.getUuid();
            } else {
                documentId = prior.getDocumentId();
                uuid = prior.getUuid();
            }
            String content = importAssets(j, documentId, body, markdown, entries);
            if (prior == null && content.equals(markdown)) {
                docs.syncCustomDocumentEmbedding(documentId);
            } else {
                CustomKnowledgeDocumentUpdateReq update = new CustomKnowledgeDocumentUpdateReq();
                update.setKnowledgeBaseId(j.knowledgeBaseId);
                update.setDocumentId(documentId);
                update.setTitle(req.getTitle());
                update.setContent(content);
                update.setOriginContent("");
                uuid = docs.updateDocument(update).getUuid();
            }
            j.completedDocuments++;
        } else {
            CustomKnowledgeDocumentAddDirReq req = new CustomKnowledgeDocumentAddDirReq();
            req.setKnowledgeBaseId(j.knowledgeBaseId);
            req.setParentUuid(parent);
            req.setTitle(titles.getOrDefault(path, name));
            DocumentTreeNodeVo prior = existing.remove(parent + ":DIR:" + req.getTitle());
            uuid = prior == null ? docs.addDirectory(req).getUuid() : prior.getUuid();
            j.directoryCount++;
        }
        created.put(path, uuid);
        j.completedItems++;
        return uuid;
    }
}
