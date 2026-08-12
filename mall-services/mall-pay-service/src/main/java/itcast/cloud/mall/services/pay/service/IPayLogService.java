package itcast.cloud.mall.services.pay.service;

import itcast.cloud.mall.services.pay.domain.entity.PayLog;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 * 支付记录表 服务类
 * </p>
 *
 * @author Yjson
 * @since 2026-07-30
 */
public interface IPayLogService extends IService<PayLog> {
    /**
     * 按订单查询交易记录
     * @param orderId
     * @return
     */
    PayLog getByOrderId(String orderId);

}
