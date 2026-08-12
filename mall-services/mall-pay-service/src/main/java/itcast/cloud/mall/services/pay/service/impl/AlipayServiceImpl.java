package itcast.cloud.mall.services.pay.service.impl;

import com.alibaba.fastjson.JSONObject;
import com.alipay.api.AlipayClient;
import com.alipay.api.DefaultAlipayClient;
import com.alipay.api.domain.AlipayTradeQueryModel;
import com.alipay.api.request.AlipayTradePagePayRequest;
import com.alipay.api.request.AlipayTradeQueryRequest;
import com.alipay.api.response.AlipayTradeQueryResponse;
import itcast.cloud.mall.api.pay.dto.PayCreateDTO;
import itcast.cloud.mall.common.constant.TradeEnum;
import itcast.cloud.mall.services.pay.config.AlipayConfiguration;
import itcast.cloud.mall.services.pay.domain.entity.PayLog;
import itcast.cloud.mall.services.pay.service.IAlipayService;
import itcast.cloud.mall.services.pay.service.IMessageSendService;
import itcast.cloud.mall.services.pay.service.IPayLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static itcast.cloud.mall.common.constant.TradeEnum.TRADE_SUCCESS;

@Slf4j
@Service
public class AlipayServiceImpl implements IAlipayService {
//
//    public static final String TRADE_SUCCESS = "TRADE_SUCCESS";
//    public static final String TRADE_FAIL = "TRADE_FAIL";

    @Autowired
    private IMessageSendService messageSendService;
    @Autowired
    private AlipayConfiguration alipayConfiguration;
    @Autowired
    private IPayLogService payLogService;

    @Override
    public String pay(PayCreateDTO payCreateDTO) throws Exception {
        // 1. 创建默认的支付宝客户端实例
        AlipayClient alipayClient = new DefaultAlipayClient(alipayConfiguration.getAlipayConfig());
        // 2. 发送支付请求
        AlipayTradePagePayRequest alipayTradePagePayRequest = new AlipayTradePagePayRequest();
        // 设置异步通知地址
        alipayTradePagePayRequest.setNotifyUrl(alipayConfiguration.getNotifyUrl());
        // 设置返回地址
        alipayTradePagePayRequest.setReturnUrl(alipayConfiguration.getReturnUrl());
        // 构造业务请求参数
        JSONObject jsonObject = new JSONObject();
        jsonObject.put("out_trade_no", payCreateDTO.getOrderId());
        jsonObject.put("subject", payCreateDTO.getSubject());
        jsonObject.put("body", payCreateDTO.getBody());
        jsonObject.put("total_amount", payCreateDTO.getTotalAmount());
        jsonObject.put("product_code", "FAST_INSTANT_TRADE_PAY");
        alipayTradePagePayRequest.setBizContent(jsonObject.toJSONString());
        // 3.请求支付宝接口，拿到响应结果
        String result = alipayClient.pageExecute(alipayTradePagePayRequest).getBody();
        return result;
    }

    @Transactional
    @Override
    public void payNotify(Map<String, String[]> result) {
        // 支付流水号
        String no = result.get("trade_no")[0];
        // 订单编号
        String orderId = result.get("out_trade_no")[0];
        // 订单金额（支付宝返回格式：3927.00）
        String totalAmountStr = result.get("total_amount")[0];

        // 写支付存根
        PayLog payLog = new PayLog();
        payLog.setId(no);
        payLog.setOrderId(orderId);
        // 将元为单位的 decimal 转分为单位的 long：3927.00 → 392700
        payLog.setAmount(Double.parseDouble(totalAmountStr));
        payLogService.save(payLog);

        log.info("支付回调成功，保存支付记录: trade_no={}, orderId={}, amount={}", no, orderId, totalAmountStr);

        // 发送消息，修改订单状态（消息发送独立于事务，不影响本地数据保存）
        try {
            messageSendService.sendUpdateStatusMsg(orderId, no);
            // 发送延迟恢复消息，2 分钟后兜底检查，若 status 被改回 0 则恢复为 1
            messageSendService.sendOrderRecoveryMsg(orderId);
        } catch (Exception e) {
            log.error("支付回调后发送更新订单状态消息失败，orderId={}", orderId, e);
        }
    }

    @Override
    public String paymentCallbackVerify(String outTradeNo) throws Exception {
        /*
         * 如果支付日志表存在数据，则直接返回
         * 否则查询支付宝交易订单
         */
        // 1.查询支付日志表
        PayLog payLog = payLogService.getByOrderId(outTradeNo);
        if(payLog != null){
            return TradeEnum.TRADE_SUCCESS.name();
        }
        // 2.查询支付宝交易订单
        // 2.1 创建默认的支付宝客户端实例
        AlipayClient alipayClient = new DefaultAlipayClient(alipayConfiguration.getAlipayConfig());
        // 2.2 构造请求参数以调用接口
        AlipayTradeQueryRequest request = new AlipayTradeQueryRequest();
        AlipayTradeQueryModel model = new AlipayTradeQueryModel();
        // 2.3 设置订单支付时传入的商户订单号
        model.setOutTradeNo(outTradeNo);
        // 2.4 发送查询请求
        request.setBizModel(model);
        AlipayTradeQueryResponse response = alipayClient.execute(request);
        // 如果返回成功，则写入支付日志表
        if(response.isSuccess()){
            payLog = new PayLog();
            payLog.setId(response.getTradeNo());
            payLog.setOrderId(outTradeNo);
            payLog.setAmount(Double.parseDouble(response.getTotalAmount()));
            payLogService.save(payLog);
            return TRADE_SUCCESS.name();
        }else {
            return TradeEnum.TRADE_FAIL.name();
        }
    }

}
