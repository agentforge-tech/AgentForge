package cloud.changlu.agentforge.service.schedule.runtime;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** 调度默认线程池提供者。 */
public class DefaultScheduleExecutorProvider implements ScheduleExecutorProvider {

    @Override
    public ThreadPoolExecutor createConsumerExecutor(String queueResourceName, int queueCapacity) {
        return new ThreadPoolExecutor(
                1,
                1,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(Math.max(10, queueCapacity)),
                namedThreadFactory("schedule-consumer-" + queueResourceName),
                new ThreadPoolExecutor.CallerRunsPolicy());
    }

    @Override
    public ThreadPoolExecutor createRunnerExecutor(
            String queueResourceName, int coreSize, int maxSize, int queueCapacity) {
        return new ThreadPoolExecutor(
                coreSize,
                maxSize,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(Math.max(1, queueCapacity)),
                namedThreadFactory("schedule-runner-" + queueResourceName),
                new ThreadPoolExecutor.AbortPolicy());
    }

    @Override
    public ScheduledExecutorService createStatusMonitorExecutor(String queueResourceName) {
        return Executors.newScheduledThreadPool(
                1, namedThreadFactory("schedule-job-status-monitor-" + queueResourceName));
    }

    @Override
    public ThreadPoolExecutor createEnqueueRetryExecutor(String queueResourceName) {
        return new ThreadPoolExecutor(
                1,
                1,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1),
                namedThreadFactory("schedule-enqueue-retry-" + queueResourceName),
                new ThreadPoolExecutor.CallerRunsPolicy());
    }

    @Override
    public ThreadPoolExecutor createSubmitConsumerExecutor(String queueResourceName) {
        return new ThreadPoolExecutor(
                1,
                1,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1),
                namedThreadFactory("schedule-submit-consumer-" + queueResourceName),
                new ThreadPoolExecutor.CallerRunsPolicy());
    }

    @Override
    public ScheduledExecutorService createQueueRescanExecutor(String name) {
        return Executors.newScheduledThreadPool(
                1, namedThreadFactory("schedule-queue-rescan-" + name));
    }

    @Override
    public ScheduledExecutorService createNoResourceRescanExecutor(String name) {
        return Executors.newScheduledThreadPool(
                1, namedThreadFactory("schedule-no-resource-rescan-" + name));
    }

    private ThreadFactory namedThreadFactory(String prefix) {
        AtomicInteger sequence = new AtomicInteger(1);
        return runnable -> {
            Thread thread = new Thread(runnable, prefix + "-" + sequence.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
    }
}
