package cloud.changlu.agentforge.service.knowledge.controller;

import cloud.changlu.agentforge.service.knowledge.domain.req.CustomKnowledgeDocumentUpdateReq;
import cloud.changlu.agentforge.service.knowledge.domain.vo.CustomKnowledgeDocumentDetailVo;
import cloud.changlu.agentforge.service.knowledge.source.custom.service.CustomKnowledgeDocumentService;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class KnowledgeAssetsTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void shouldStoreByKnowledgeAndDocumentAndDownload() throws Exception {
        Path root = temp.getRoot().toPath().resolve("upload/knowledge");
        KnowledgeAssets assets = new KnowledgeAssets(null, root, temp.newFolder().toPath());
        byte[] data = {1, 2, 3};
        String url = assets.store(2, 8, "图片.png", data);
        Path file = assets.file(url);
        assertEquals(root.resolve("2/8"), file.getParent());
        assertArrayEquals(
                data, assets.viewDocumentAsset(2, 8, file.getFileName().toString()).getBody());
        assertArrayEquals(data, assets.download(assets.attachmentTicket(url)).getBody());
        assertThrows(
                ResponseStatusException.class, () -> assets.file(url.replace("/2/8/", "/2/9/")));
        assertThrows(
                IllegalArgumentException.class, () -> assets.file(url.replace("/2/8/", "/../8/")));
        assertThrows(IllegalArgumentException.class, () -> assets.store(2, 0, "x", data));
    }

    @Test
    public void shouldReadLegacyFlatLinksWithoutMovingFiles() throws Exception {
        Path legacy = temp.newFolder().toPath();
        KnowledgeAssets assets = new KnowledgeAssets(null, temp.newFolder().toPath(), legacy);
        String key = UUID.randomUUID() + "-old.png";
        byte[] data = {4, 5};
        Files.write(legacy.resolve(key), data);
        assertArrayEquals(data, assets.view(key).getBody());
        assertEquals(legacy.resolve(key), assets.file(KnowledgeAssets.PREFIX + key));
    }

    @Test(timeout = 5000)
    public void shouldImportSharedImageOncePerDocument() throws Exception {
        Path root = temp.newFolder().toPath();
        Map<Long, String> bodies = new HashMap<>();
        AtomicLong nextId = new AtomicLong(7);
        CustomKnowledgeDocumentService docs =
                (CustomKnowledgeDocumentService)
                        Proxy.newProxyInstance(
                                getClass().getClassLoader(),
                                new Class<?>[] {CustomKnowledgeDocumentService.class},
                                (proxy, method, args) -> {
                                    if (method.getName().equals("getDocumentTree"))
                                        return Collections.emptyList();
                                    CustomKnowledgeDocumentDetailVo doc =
                                            new CustomKnowledgeDocumentDetailVo();
                                    if (method.getName().equals("addDocument")) {
                                        doc.setDocumentId(nextId.incrementAndGet());
                                    } else if (method.getName().equals("updateDocument")) {
                                        CustomKnowledgeDocumentUpdateReq req =
                                                (CustomKnowledgeDocumentUpdateReq) args[0];
                                        bodies.put(req.getDocumentId(), req.getContent());
                                        doc.setDocumentId(req.getDocumentId());
                                    } else throw new IllegalStateException(method.getName());
                                    doc.setUuid("doc-" + doc.getDocumentId());
                                    return doc;
                                });
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (String name : new String[] {"one.md", "two.md"}) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write("![](assets/a.png) ![](assets/a.png)".getBytes(StandardCharsets.UTF_8));
            }
            zip.putNextEntry(new ZipEntry("assets/a.png"));
            zip.write(new byte[] {42});
        }
        MultipartFile file =
                (MultipartFile)
                        Proxy.newProxyInstance(
                                getClass().getClassLoader(),
                                new Class<?>[] {MultipartFile.class},
                                (proxy, method, args) ->
                                        new ByteArrayInputStream(bytes.toByteArray()));
        KnowledgeAssets assets = new KnowledgeAssets(docs, root, temp.newFolder().toPath());
        KnowledgeArchiveController archive =
                new KnowledgeArchiveController(docs, null, assets, null);
        try {
            KnowledgeArchiveController.Job job = archive.upload(file, 2L, null, null);
            while ("RUNNING".equals(job.status)) Thread.sleep(10);
            assertEquals(job.errorMessage, "SUCCESS", job.status);
            for (long id : new long[] {8, 9}) {
                Path dir = root.resolve("2/" + id);
                String[] names = dir.toFile().list();
                assertEquals(1, names.length);
                String url = KnowledgeAssets.PREFIX + "2/" + id + "/" + names[0];
                assertEquals("![](" + url + ") ![](" + url + ")", bodies.get(id));
                assertArrayEquals(new byte[] {42}, Files.readAllBytes(assets.file(url)));
            }
        } finally {
            archive.destroy();
        }
    }
}
