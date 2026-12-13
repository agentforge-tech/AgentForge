package cloud.changlu.agentforge.service.schedule.runtime;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;

/** 隔离宿主线程池实现，使调度核心不依赖平台 Server 的 ThreadPoolManager。 */
public interface ScheduleExecutorProvider {

    /** 资源队列消费线程（单线程 consumeLoop）。参数为资源队列名。 */
    ThreadPoolExecutor createConsumerExecutor(String queueResourceName, int queueCapacity);

    /** 运行线程池（执行侧）。 */
    ThreadPoolExecutor createRunnerExecutor(
            String queueResourceName, int coreSize, int maxSize, int queueCapacity);

    /** 状态轮询线程。 */
    ScheduledExecutorService createStatusMonitorExecutor(String queueResourceName);

    /** 容量不足延迟重试线程（单线程 retryLoop）。 */
    ThreadPoolExecutor createEnqueueRetryExecutor(String queueResourceName);

    /** ClientProxy 提交受理队列消费线程（单线程，负责受理→运行线程池的异步执行）。 */
    ThreadPoolExecutor createSubmitConsumerExecutor(String queueResourceName);

    /** schedule_job_queue DB(0) 待入队记录的轮询拉起线程。 */
    ScheduledExecutorService createQueueRescanExecutor(String name);

    /** schedule_job_queue NORESOURCE(3) 记录的专用单线程：直接重提交，不重新入队。 */
    ScheduledExecutorService createNoResourceRescanExecutor(String name);
}
