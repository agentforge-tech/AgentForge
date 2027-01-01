package cloud.changlu.agentforge.service.knowledge.dao;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.InputStream;
import java.lang.reflect.Method;

import static org.junit.Assert.assertTrue;

public class KnowledgeMapperBindingTest {

    @Test
    public void bothDatabaseProfilesBindKnowledgeMappers() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        for (String root : new String[] {"mapper", "sqlliteMapper"}) {
            Configuration configuration = new Configuration();
            for (Resource xml : resolver.getResources("classpath*:" + root + "/knowledge/*.xml")) {
                try (InputStream stream = xml.getInputStream()) {
                    new XMLMapperBuilder(
                                    stream,
                                    configuration,
                                    xml.toString(),
                                    configuration.getSqlFragments())
                            .parse();
                }
            }
            for (Class<?> mapper :
                    new Class<?>[] {
                        KnowledgeBaseMapper.class,
                        KnowledgeDocumentMapper.class,
                        KnowledgeVectorConfigMapper.class,
                        KnowledgeYuqueBaseMapper.class,
                        KnowledgeYuqueMonitorSyncMapper.class,
                        KnowledgeYuqueSyncRecordMapper.class
                    }) {
                for (Method method : mapper.getDeclaredMethods()) {
                    String statement = mapper.getName() + "." + method.getName();
                    assertTrue(
                            root + " missing " + statement, configuration.hasStatement(statement));
                }
            }
        }
    }
}
