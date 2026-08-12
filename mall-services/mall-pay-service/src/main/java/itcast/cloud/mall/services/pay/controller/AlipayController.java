package itcast.cloud.mall.services.pay.controller;

import itcast.cloud.mall.api.pay.dto.PayCreateDTO;
import itcast.cloud.mall.common.constant.TradeEnum;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.pay.config.AlipayConfiguration;
import itcast.cloud.mall.services.pay.service.IAlipayService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static com.alipay.api.AlipayConstants.CHARSET_UTF8;

@Slf4j
@RestController
@RequestMapping("/alipay")
public class AlipayController {
    @Autowired
    private IAlipayService alipayService;
    @Autowired
    private AlipayConfiguration alipayConfiguration;
    @GetMapping("/pay")
    public void pay(PayCreateDTO payCreateDTO, HttpServletResponse response) throws Exception {
        // 调用业务
        String result = alipayService.pay(payCreateDTO);
        // 返回结果给前端:将表单直接输出到页面，用户点击后会跳转到支付宝支付页面
        response.setContentType("text/html;charset=" + CHARSET_UTF8);
        response.getWriter().write(result);
        response.getWriter().flush();
        response.getWriter().close();
    }

    @PostMapping("/notify")
    public String payNotify(HttpServletRequest request) {
        // 获取支付宝返回的各个参数
        Map<String, String[]> result = request.getParameterMap();
        // 检查交易状态是否为成功
        if ("TRADE_SUCCESS".equals(request.getParameter("trade_status"))) {
            // 通知处理
            alipayService.payNotify(result);
            return "success";
        }
        return "fail";
    }

    /**
     * 手动模拟支付回调 — 开发环境专用，因为支付宝沙箱异步通知无法到达 localhost
     * <p>
     * 调用方式：POST /alipay/mockNotify
     * Content-Type: application/x-www-form-urlencoded
     * Body: trade_no=xxx&out_trade_no=xxx&total_amount=3927.00&trade_status=TRADE_SUCCESS
     */
    @PostMapping("/mockNotify")
    public String mockNotify(HttpServletRequest request) {
        Map<String, String[]> params = request.getParameterMap();
        System.out.println("========== 手动模拟支付回调 ==========");
        System.out.println("参数: " + params);
        System.out.println("trade_status: " + request.getParameter("trade_status"));
        System.out.println("out_trade_no: " + request.getParameter("out_trade_no"));
        System.out.println("trade_no: " + request.getParameter("trade_no"));
        System.out.println("total_amount: " + request.getParameter("total_amount"));

        if ("TRADE_SUCCESS".equals(request.getParameter("trade_status"))) {
            alipayService.payNotify(params);
            return "success";
        }
        return "fail";
    }

    @GetMapping("/payment/query/{orderId}")
    public Result queryPaymentResult(@PathVariable  String orderId) throws Exception {
        String result = alipayService.paymentCallbackVerify(orderId);
        return Result.success(result);
    }

}