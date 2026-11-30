package cloud.changlu.agentforge.agent.proxy.scense.model.stream;

/**
 * 流式回调接口 - 类似于 StreamingChatResponseHandler
 *
 * @param <T> 响应类型
 */
public interface StreamingCallback<T> {

    /**
     * 接收到部分响应时调用
     *
     * @param response 部分响应
     */
    void onNext(T response);

    /** 响应完成时调用 */
    void onComplete();

    /**
     * 发生错误时调用
     *
     * @param throwable 异常
     */
    void onError(Throwable throwable);
}
