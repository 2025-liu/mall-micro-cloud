package itcast.cloud.mall.services.seckill.controller;

import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.api.seckill.dto.SeckillGoodsUpdateDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.seckill.service.ISeckillGoodsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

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
@RequestMapping("/seckillGoods")
public class SeckillGoodsController {
    @Autowired
    private ISeckillGoodsService seckillGoodsService;

    @GetMapping("/activity/{id}")
    public Result<List<SeckillGoodsDTO>> listByActivityId(@PathVariable("id") Integer id) {
        List<SeckillGoodsDTO> list = seckillGoodsService.listByActivityId(id);
        return Result.success(list);
    }

    @DeleteMapping("/activity/{id}")
    public Result deleteByActivityId(@PathVariable("id") Integer id) {
        seckillGoodsService.removeByActivityId(id);
        return Result.success();
    }

    @PutMapping("/activity/update")
    public Result updateByActivityId(@RequestBody SeckillGoodsUpdateDTO seckillGoodsUpdateDTO) {
        seckillGoodsService.updateByActivityId(seckillGoodsUpdateDTO);
        return Result.success();
    }
}
