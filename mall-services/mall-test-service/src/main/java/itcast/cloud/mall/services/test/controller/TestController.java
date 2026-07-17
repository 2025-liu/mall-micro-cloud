package itcast.cloud.mall.services.test.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.test.domain.dto.ConnectDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "测试服务")
@RestController
@RequestMapping("/test")
public class TestController {
    @Autowired
    private ConnectDTO connect;

    @Operation(summary = "健康检查")
    @GetMapping("/connect")
    public Result<ConnectDTO> getConnect(){
        return Result.success(connect);
    }
}