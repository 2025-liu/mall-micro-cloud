package itcast.cloud.mall.services.es.controller;

import itcast.cloud.mall.api.es.dto.SkuInfoDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.es.service.ISkuInfoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/search")
public class SkuInfoController {
    @Autowired
    private ISkuInfoService skuInfoService;
    @GetMapping("/importAll")
    public Result importAll() {
        skuInfoService.saveAll();
        return Result.success();
    }
    @PostMapping("/save")
    public Result save(@RequestBody SkuInfoDTO skuInfoDTO) {
        skuInfoService.save(skuInfoDTO);
        return Result.success();
    }
    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Long id) {
        skuInfoService.deleteById(String.valueOf(id));
        return Result.success();
    }
    @PutMapping("/update")
    public Result update(@RequestBody SkuInfoDTO skuInfoDTO) {
        skuInfoService.updateById(skuInfoDTO);
        return Result.success();
    }

}
