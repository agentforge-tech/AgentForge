package cloud.changlu.agentforge.service.knowledge.controller;

import cloud.changlu.agentforge.service.knowledge.source.custom.service.CustomKnowledgeDocumentService;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

@RestController
@RequestMapping("/api")
public class KnowledgeAssets {
    static final String PREFIX = "/api/knowledge/custom/document/assets/";
    private final Path root;
    private final Path legacyRoot;
    private final CustomKnowledgeDocumentService docs;
    private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();
    private final OkHttpClient client =
            new OkHttpClient.Builder()
                    .proxy(Proxy.NO_PROXY)
                    .followRedirects(false)
                    .callTimeout(15, TimeUnit.SECONDS)
                    .dns(
                            host -> {
                                List<InetAddress> addresses =
                                        Arrays.asList(InetAddress.getAllByName(host));
                                for (InetAddress ip : addresses) {
                                    byte[] b = ip.getAddress();
                                    if (ip.isAnyLocalAddress()
                                            || ip.isLoopbackAddress()
                                            || ip.isSiteLocalAddress()
                                            || ip.isLinkLocalAddress()
                                            || ip.isMulticastAddress()
                                            || (b.length == 16 && (b[0] & 224) != 32)
                                            || (b.length == 4
                                                    && (b[0] == 0
                                                            || (b[0] == 100
                                                                    && (b[1] & 192) == 64))))
                                        throw new UnknownHostException("仅允许公网地址");
                                }
                                return addresses;
                            })
                    .build();

    @org.springframework.beans.factory.annotation.Autowired
    public KnowledgeAssets(CustomKnowledgeDocumentService docs) {
        this(
                docs,
                Paths.get(
                        System.getProperty(
                                "user.dir.upload.knowledge",
                                Paths.get(
                                                System.getProperty("user.dir.upload", "upload"),
                                                "knowledge")
                                        .toString())),
                Paths.get(System.getProperty("user.dir.data", "data"), "knowledge-assets"));
    }

    KnowledgeAssets(CustomKnowledgeDocumentService docs, Path root, Path legacyRoot) {
        this.docs = docs;
        this.root = root;
        this.legacyRoot = legacyRoot;
    }

    static byte[] readLimited(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (out.size() + n > 20 * 1024 * 1024) throw new IOException("文件超过 20 MB");
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    byte[] remote(String url) throws IOException {
        Request request = new Request.Builder().url(url).build();
        if (request.url().port() != 443 && request.url().port() != 80)
            throw new IOException("不支持该端口");
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null)
                throw new IOException("远程资源下载失败");
            return readLimited(response.body().byteStream());
        }
    }

    private Path documentDirectory(long knowledgeId, long documentId) {
        if (knowledgeId <= 0 || documentId <= 0) throw new IllegalArgumentException("无效的资源归属");
        Path knowledge = root.resolve(Long.toString(knowledgeId));
        Path document = knowledge.resolve(Long.toString(documentId));
        if (Files.isSymbolicLink(knowledge) || Files.isSymbolicLink(document)) {
            throw new IllegalArgumentException("无效的附件目录");
        }
        return document;
    }

    String store(long knowledgeId, long documentId, String name, byte[] data) throws IOException {
        String safe = name.replaceAll("[^a-zA-Z0-9._一-龥-]", "_");
        if (safe.length() > 60) safe = safe.substring(safe.length() - 60);
        String key = UUID.randomUUID() + "-" + safe;
        Path directory = documentDirectory(knowledgeId, documentId);
        Files.createDirectories(directory);
        Files.write(directory.resolve(key), data, StandardOpenOption.CREATE_NEW);
        return PREFIX + knowledgeId + "/" + documentId + "/" + key;
    }

    Path file(String url) {
        if (url == null || !url.startsWith(PREFIX)) throw new IllegalArgumentException("无效的附件链接");
        String[] parts = url.substring(PREFIX.length()).split("/", -1);
        String key = parts[parts.length - 1];
        if (!key.matches("[a-f0-9-]{36}-[a-zA-Z0-9._一-龥-]*"))
            throw new IllegalArgumentException("无效的附件路径");
        Path directory;
        if (parts.length == 1) {
            // 兼容历史文档中的扁平资源链接，仅用于读取。
            directory = legacyRoot;
        } else if (parts.length == 3
                && parts[0].matches("[1-9][0-9]*")
                && parts[1].matches("[1-9][0-9]*")) {
            directory = documentDirectory(Long.parseLong(parts[0]), Long.parseLong(parts[1]));
        } else {
            throw new IllegalArgumentException("无效的附件路径");
        }
        Path path = directory.resolve(key);
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return path;
    }

    private Map<String, Object> upload(long knowledgeId, long documentId, String name, byte[] bytes)
            throws IOException {
        Map<String, Object> result = new HashMap<>();
        result.put("visitUrl", store(knowledgeId, documentId, name, bytes));
        result.put("originFileName", name);
        result.put("fileSize", bytes.length);
        return result;
    }

    @PostMapping("/knowledge/custom/document/uploadImage")
    public Map<String, Object> uploadImage(
            @RequestParam("file") MultipartFile file,
            @RequestParam("knowledgeBaseId") Long id,
            @RequestParam("documentUuid") String uuid)
            throws IOException {
        long documentId = docs.requireDocumentId(id, uuid);
        try (InputStream in = file.getInputStream()) {
            return upload(
                    id,
                    documentId,
                    Objects.toString(file.getOriginalFilename(), "file"),
                    readLimited(in));
        }
    }

    @PostMapping("/knowledge/custom/document/uploadRemoteImage")
    public Map<String, Object> uploadRemote(@RequestBody Map<String, String> body)
            throws IOException {
        long id = Long.parseLong(body.get("knowledgeBaseId"));
        long documentId = docs.requireDocumentId(id, body.get("documentUuid"));
        String url = body.get("sourceUrl");
        String path = URI.create(url).getPath();
        byte[] bytes = remote(url);
        if (!mime(bytes).startsWith("image/")) throw new IllegalArgumentException("不支持的图片格式");
        return upload(id, documentId, path.substring(path.lastIndexOf('/') + 1), bytes);
    }

    private String mime(byte[] bytes) throws IOException {
        String type = URLConnection.guessContentTypeFromStream(new ByteArrayInputStream(bytes));
        if (bytes.length >= 12 && new String(bytes, 8, 4, StandardCharsets.US_ASCII).equals("WEBP"))
            return "image/webp";
        return type != null && type.matches("image/(png|jpeg|gif)")
                ? type
                : "application/octet-stream";
    }

    @GetMapping("/knowledge/custom/document/assets/{knowledgeId}/{documentId}/{key:.+}")
    public ResponseEntity<byte[]> viewDocumentAsset(
            @PathVariable("knowledgeId") long knowledgeId,
            @PathVariable("documentId") long documentId,
            @PathVariable("key") String key)
            throws IOException {
        return view(knowledgeId + "/" + documentId + "/" + key);
    }

    @GetMapping("/knowledge/custom/document/assets/{key:.+}")
    public ResponseEntity<byte[]> view(@PathVariable("key") String key) throws IOException {
        byte[] data = Files.readAllBytes(file(PREFIX + key));
        return ResponseEntity.ok()
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox")
                .contentType(MediaType.parseMediaType(mime(data)))
                .body(data);
    }

    private static class Ticket {
        final String target;
        final long expires = System.currentTimeMillis() + 300000;

        Ticket(String target) {
            this.target = target;
        }
    }

    String ticket(String target) {
        tickets.values().removeIf(t -> t.expires < System.currentTimeMillis());
        String token = UUID.randomUUID().toString();
        tickets.put(token, new Ticket(target));
        return token;
    }

    String redeem(String token) {
        Ticket t = tickets.remove(token);
        if (t == null || t.expires < System.currentTimeMillis())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return t.target;
    }

    @PostMapping("/file/download-ticket")
    public String attachmentTicket(@RequestParam("visitUrl") String url) {
        file(url);
        return ticket(url);
    }

    @GetMapping("/file/download-by-ticket")
    public ResponseEntity<byte[]> download(@RequestParam("ticket") String token)
            throws IOException {
        Path path = file(redeem(token));
        return ResponseEntity.ok()
                .header(
                        "Content-Disposition",
                        ContentDisposition.attachment()
                                .filename(
                                        path.getFileName().toString().substring(37),
                                        StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(Files.readAllBytes(path));
    }
}
