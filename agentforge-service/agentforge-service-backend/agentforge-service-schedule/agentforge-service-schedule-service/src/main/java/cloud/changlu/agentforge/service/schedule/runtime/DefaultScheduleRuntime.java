package cloud.changlu.agentforge.service.schedule.runtime;

/** 开箱即用的调度运行参数。宿主没有提供定制 Bean 时使用这些默认值。 */
public class DefaultScheduleRuntime implements ScheduleRuntimeProperties {

    @Override
    public int getQueueCapacity() {
        return 1000;
    }

    @Override
    public int getRunPoolCoreSize() {
        return 50;
    }

    @Override
    public int getRunPoolMaxSize() {
        return 50;
    }

    @Override
    public int getRunPoolQueueCapacity() {
        return 1;
    }

    @Override
    public int getSubmitQueueCapacity() {
        return 100;
    }

    @Override
    public long getRetryBaseDelayMs() {
        return 5000L;
    }

    @Override
    public long getRetryMaxDelayMs() {
        return 60000L;
    }

    @Override
    public int getRetryMaxTimes() {
        return 6;
    }

    @Override
    public int getRetryQueueCapacity() {
        return 500;
    }

    @Override
    public long getDbRescanIntervalMs() {
        return 2000L;
    }

    @Override
    public int getQueueDepthLimitPerResource() {
        return 0;
    }

    @Override
    public long getStatusPollIntervalMs() {
        return 1000L;
    }

    @Override
    public int getCleanupLeadMinutes() {
        return 5;
    }

    @Override
    public int getDispatchBatchSize() {
        return 100;
    }

    @Override
    public boolean isDispatchEnabled() {
        return true;
    }
}
