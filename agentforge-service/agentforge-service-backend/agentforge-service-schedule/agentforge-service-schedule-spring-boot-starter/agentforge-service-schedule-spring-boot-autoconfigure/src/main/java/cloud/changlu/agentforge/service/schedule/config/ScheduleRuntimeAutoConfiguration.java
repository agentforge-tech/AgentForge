package cloud.changlu.agentforge.service.schedule.config;

import cloud.changlu.agentforge.service.schedule.core.JobManager;
import cloud.changlu.agentforge.service.schedule.domain.vo.JobClient;
import cloud.changlu.agentforge.service.schedule.domain.vo.ScheduleJobRunResultVo;
import cloud.changlu.agentforge.service.schedule.enums.ScheduleRunState;
import cloud.changlu.agentforge.service.schedule.runtime.DefaultScheduleExecutorProvider;
import cloud.changlu.agentforge.service.schedule.runtime.DefaultScheduleRuntime;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleExecutorProvider;
import cloud.changlu.agentforge.service.schedule.runtime.ScheduleRuntimeProperties;
import cloud.changlu.agentforge.service.schedule.service.ScheduleAccessControl;
import cloud.changlu.agentforge.service.schedule.service.ScheduleJobRunner;
import cloud.changlu.agentforge.service.schedule.service.ScheduleUserDirectory;
import cloud.changlu.agentforge.service.schedule.service.impl.AiAgentTaskShadeServiceImpl;
import cloud.changlu.agentforge.service.schedule.service.impl.JobBuildServiceImpl;
import cloud.changlu.agentforge.service.schedule.service.impl.ScheduleJobServiceImpl;
import cloud.changlu.agentforge.service.schedule.service.impl.ScheduleTaskShadeServiceImpl;
import cloud.changlu.agentforge.service.schedule.service.impl.ScheduleTaskSupport;
import cloud.changlu.agentforge.service.schedule.service.support.JobQueueSupport;
import cloud.changlu.agentforge.service.schedule.service.support.ScheduleJobLogSupport;
import cloud.changlu.agentforge.service.schedule.task.ScheduleJobBuildTask;
import cloud.changlu.agentforge.service.schedule.task.ScheduleJobDispatchTask;
import cloud.changlu.agentforge.service.schedule.task.ScheduleJobRecoverTask;
import cloud.changlu.agentforge.service.schedule.web.ScheduleAgentTaskController;
import cloud.changlu.agentforge.service.schedule.web.ScheduleJobController;
import cloud.changlu.agentforge.service.schedule.web.ScheduleTaskController;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.ClassUtils;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@AutoConfiguration
@EnableScheduling
@MapperScan("cloud.changlu.agentforge.service.schedule.dao")
@Import({
    JobManager.class,
    JobBuildServiceImpl.class,
    ScheduleJobServiceImpl.class,
    AiAgentTaskShadeServiceImpl.class,
    ScheduleTaskShadeServiceImpl.class,
    ScheduleTaskSupport.class,
    ScheduleJobLogSupport.class,
    JobQueueSupport.class,
    ScheduleAgentTaskController.class,
    ScheduleJobController.class,
    ScheduleTaskController.class,
    ScheduleJobBuildTask.class,
    ScheduleJobDispatchTask.class,
    ScheduleJobRecoverTask.class
})
public class ScheduleRuntimeAutoConfiguration {

    private static final String MYSQL_DIALECT =
            "cloud.changlu.agentforge.service.schedule.dialect.mysql.MySqlScheduleDialect";
    private static final String SQLITE_DIALECT =
            "cloud.changlu.agentforge.service.schedule.dialect.sqlite.SqliteScheduleDialect";

    @Bean
    public ScheduleDialectGuard scheduleDialectGuard() {
        ClassLoader classLoader = ScheduleRuntimeAutoConfiguration.class.getClassLoader();
        boolean mysql = ClassUtils.isPresent(MYSQL_DIALECT, classLoader);
        boolean sqlite = ClassUtils.isPresent(SQLITE_DIALECT, classLoader);
        if (mysql && sqlite) {
            throw new IllegalStateException(
                    "agentforge-service-schedule MySQL 与 SQLite 方言不能同时引入，请仅保留一个 Mapper 模块");
        }
        return new ScheduleDialectGuard();
    }

    public static final class ScheduleDialectGuard {
        private ScheduleDialectGuard() {}
    }

    @Bean
    @ConditionalOnMissingBean
    public ScheduleRuntimeProperties scheduleRuntimeProperties() {
        return new DefaultScheduleRuntime();
    }

    @Bean
    @ConditionalOnMissingBean
    public ScheduleExecutorProvider scheduleExecutorProvider() {
        return new DefaultScheduleExecutorProvider();
    }

    /**
     * 默认空执行器，保证宿主应用在尚未接入 Agent 运行时适配器时也可以正常启动。
     *
     * <p>AgentForge 接入具体 Agent 执行链路后，声明同类型的 {@link ScheduleJobRunner} Bean 即可覆盖该实现。
     */
    @Bean
    @ConditionalOnMissingBean
    public ScheduleJobRunner scheduleJobRunner() {
        return new ScheduleJobRunner() {
            @Override
            public boolean supports(Integer taskType) {
                // 默认空执行器对所有类型声明支持，避免路由阶段先行报错；run 阶段统一返回未配置提示。
                return true;
            }

            @Override
            public ScheduleJobRunResultVo run(JobClient jobClient) {
                ScheduleJobRunResultVo result = new ScheduleJobRunResultVo();
                result.setSessionId(jobClient == null ? null : jobClient.getApplicationId());
                result.setState(ScheduleRunState.MODEL_CALL_ERROR);
                result.setRes("AgentForge 尚未配置 Agent 调度执行器");
                return result;
            }
        };
    }

    /** 单用户桌面场景默认实现；平台可通过声明自己的 Bean 覆盖。 */
    @Bean
    @ConditionalOnMissingBean
    public ScheduleAccessControl scheduleAccessControl() {
        return new ScheduleAccessControl() {
            @Override
            public boolean isAdminUser() {
                return true;
            }

            @Override
            public String getCurrentUserId() {
                return "1";
            }

            @Override
            public List<String> listManageableAgentAids() {
                return Collections.emptyList();
            }

            @Override
            public void validateCanManageAgent(String aid, String noPermissionMessage) {
                // 本地单用户模式默认拥有本机 Agent 的管理权限。
            }

            @Override
            public void validateCanManageScheduleJobByJobId(
                    String jobId, String noPermissionMessage) {
                // 本地单用户模式默认拥有本机实例的查看权限。
            }
        };
    }

    @Bean
    @ConditionalOnMissingBean
    public ScheduleUserDirectory scheduleUserDirectory() {
        return new ScheduleUserDirectory() {
            @Override
            public Map<String, String> findUsernames(Collection<String> userIds) {
                return Collections.emptyMap();
            }
        };
    }
}
