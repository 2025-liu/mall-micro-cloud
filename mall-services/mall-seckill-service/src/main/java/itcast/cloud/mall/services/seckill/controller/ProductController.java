package itcast.cloud.mall.services.seckill.controller;

import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.api.seckill.dto.StockDeductDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.seckill.service.IProductService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/seckill/product")
public class ProductController {
    @Autowired
    private IProductService productService;

    @GetMapping("/listTodaySeckillGoods")
    public List<SeckillGoodsDTO> listTodaySeckillGoods() {
        return productService.listTodaySeckillGoods();
    }

    @GetMapping("/generateHtml")
    public void generateHtml() throws Exception {
        productService.generateHtml();
    }
    @GetMapping("/loadStockCache")
    public void loadStockCache() {
        productService.loadStockCache();
    }

    @PutMapping("/decreaseStock")
    public Result decreaseStock(@RequestBody StockDeductDTO stockDeductDTO) {
        productService.decreaseStock(stockDeductDTO);
        return Result.success();
    }

    @PutMapping("/restoreStock")
    public Result restoreStock(@RequestBody StockDeductDTO stockDeductDTO) {
        productService.restoreStock(stockDeductDTO);
        return Result.success();
    }
}
