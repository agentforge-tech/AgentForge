package cloud.changlu.agentforge.service.schedule.runtime;

/** 调度主流程需要的运行参数。宿主应用负责提供具体配置来源。 */
public interface ScheduleRuntimeProperties {

    /** 资源队列主内存队列容量（初步阶段全局单一 default 资源队列）。 */
    int getQueueCapacity();

    /** 运行线程池核心线程数（资源队列维度，default 单队列下即全局值）。 */
    int getRunPoolCoreSize();

    /** 运行线程池最大线程数。 */
    int getRunPoolMaxSize();

    /** 运行线程池等待队列容量。 */
    int getRunPoolQueueCapacity();

    /** ClientProxy 提交受理队列容量（提交管道水位，NORESOURCE 判定阈值）。 */
    int getSubmitQueueCapacity();

    /** 容量不足延迟重试：基础退避间隔（毫秒）。 */
    long getRetryBaseDelayMs();

    /** 容量不足延迟重试：最大退避间隔（毫秒）。 */
    long getRetryMaxDelayMs();

    /** 容量不足延迟重试：最大重试次数，超限落 SUBMIT_FAILED。 */
    int getRetryMaxTimes();

    /** 延迟重试队列容量上限：资源不足/入队失败时优先进内存延迟队列，队列不足时溢出落 DB(0)。 */
    int getRetryQueueCapacity();

    /** DB(0)/NORESOURCE 待入队记录的轮询间隔（毫秒）。 */
    long getDbRescanIntervalMs();

    /** 资源队列深度限流阈值（阶段二启用；阶段一仅统计观测）。 */
    int getQueueDepthLimitPerResource();

    long getStatusPollIntervalMs();

    int getCleanupLeadMinutes();

    int getDispatchBatchSize();

    boolean isDispatchEnabled();
}
