package itcast.cloud.mall.services.pay.service;

public interface IMessageSendService {
    /**
     * 发送修改订单状态事务消息
     * @param orderId 订单ID
     * @param tradeNo 支付宝交易流水号（trade_no），用于写入 order_info.transaction_id
     */
    void sendUpdateStatusMsg(String orderId, String tradeNo);

    /**
     * 发送订单状态恢复兜底消息（延迟投递）
     * @param orderId 订单ID
     */
    void sendOrderRecoveryMsg(String orderId);
}
