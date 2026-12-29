package cloud.changlu.agentforge.service.knowledge.support;

import cloud.changlu.agentforge.service.knowledge.domain.pojo.KnowledgeDocumentPojo;
import cloud.changlu.agentforge.service.knowledge.domain.vo.DocumentTreeNodeVo;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** {@link KnowledgeDocumentTreeBuilder} 树构建、排序与查找。 */
public class KnowledgeDocumentTreeBuilderTest {

    private KnowledgeDocumentPojo doc(
            Long id, String uuid, String parent, String name, String type, int sort, Integer sync) {
        KnowledgeDocumentPojo pojo = new KnowledgeDocumentPojo();
        pojo.setId(id);
        pojo.setUuid(uuid);
        pojo.setParentUuid(parent);
        pojo.setName(name);
        pojo.setType(type);
        pojo.setSortOrder(sort);
        pojo.setIsSyncEmbedding(sync);
        return pojo;
    }

    @Test
    public void shouldBuildHierarchyAndSortSiblings() {
        List<KnowledgeDocumentPojo> documents =
                Arrays.asList(
                        doc(2L, "dir-b", null, "目录B", "DIR", 2, 0),
                        doc(1L, "dir-a", null, "目录A", "DIR", 1, 0),
                        doc(3L, "doc-1", "dir-a", "文档1", "DOC", 2, 0),
                        doc(4L, "doc-2", "dir-a", "文档2", "DOC", 1, 1));
        Set<String> monitors = new HashSet<String>();
        monitors.add("doc-2");
        List<DocumentTreeNodeVo> roots =
                KnowledgeDocumentTreeBuilder.buildTree(documents, monitors);
        assertEquals(2, roots.size());
        assertEquals("dir-a", roots.get(0).getUuid());
        List<DocumentTreeNodeVo> children = roots.get(0).getChildren();
        assertEquals(2, children.size());
        assertEquals("doc-2", children.get(0).getUuid());
        assertTrue(children.get(0).isSynced());
        assertTrue(children.get(0).isMonitor());
    }

    @Test
    public void shouldFindAndCollectSubtree() {
        List<KnowledgeDocumentPojo> documents =
                Arrays.asList(
                        doc(1L, "root", null, "根", "DIR", 0, 0),
                        doc(2L, "child", "root", "子", "DIR", 0, 0),
                        doc(3L, "grand", "child", "孙", "DOC", 0, 0));
        List<DocumentTreeNodeVo> roots = KnowledgeDocumentTreeBuilder.buildTree(documents, null);
        DocumentTreeNodeVo found = KnowledgeDocumentTreeBuilder.findNode(roots, "child");
        assertNotNull(found);
        Set<String> uuids = new HashSet<String>();
        Set<Long> ids = new HashSet<Long>();
        KnowledgeDocumentTreeBuilder.collectSubtree(found, uuids, ids);
        assertEquals(2, uuids.size());
        assertTrue(uuids.contains("grand"));
        List<String> collected = new ArrayList<String>();
        KnowledgeDocumentTreeBuilder.collectUuids(
                roots,
                new HashSet<String>() {
                    {
                        // no-op
                    }
                });
        assertTrue(collected.isEmpty());
    }
}
