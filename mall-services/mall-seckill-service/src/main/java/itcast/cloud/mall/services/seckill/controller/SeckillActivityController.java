package itcast.cloud.mall.services.seckill.controller;

import itcast.cloud.mall.api.seckill.dto.SeckillActivityDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.seckill.service.ISeckillActivityService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 * @author Yjson
 * @since 2026-08-06
 */
@RestController
@RequestMapping("/seckillActivity")
public class SeckillActivityController {

    @Autowired
    private ISeckillActivityService seckillActivityService;

    @GetMapping("/list")
    public Result<List<SeckillActivityDTO>> list() {
        List<SeckillActivityDTO> list = seckillActivityService.listActivity();
        return Result.success(list);
    }
}
