package itcast.cloud.mall.services.product.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.product.service.IBrandService;
import itcast.cloud.mall.services.product.service.ICategoryBrandService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * <p>
 * 品牌表 前端控制器
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Tag(name = "品牌模块", description = "品牌增删改查接口")
@RestController
@RequestMapping("/product/brand")
public class BrandController {

    @Autowired
    private IBrandService brandService;
    @Autowired
    private ICategoryBrandService categoryBrandService;

    @Operation(summary = "获取所有品牌", description = "获取所有品牌接口")
    @GetMapping("/listAll")
    public Result<List<BrandDTO>> listAll() {
        return Result.success(brandService.listAll());
    }

    @Operation(
            summary = "获取一级类目的品牌",
            description = "根据一级分类ID获取其下所有品牌（聚合所有二三级分类的品牌）",
            parameters = {
                    @Parameter(name = "categoryId", description = "一级类目ID (如: 2=手机, 3=家用电器)", example = "2")
            }
    )
    @GetMapping("/category/1/{categoryId}")
    public Result<List<BrandDTO>> listByFirstCategoryId(@PathVariable Integer categoryId) {
        return Result.success(categoryBrandService.listByFirstCategoryId(categoryId));
    }

    @Operation(
            summary = "获取二级类目的品牌",
            description = "根据二级分类ID获取其下所有品牌（聚合所有三级分类的品牌）",
            parameters = {
                    @Parameter(name = "categoryId", description = "二级类目ID (如: 13=手机通讯, 16=大家电, 92=手机配件)", example = "13")
            }
    )
    @GetMapping("/category/2/{categoryId}")
    public Result<List<BrandDTO>> listBySecondCategoryId(@PathVariable Integer categoryId) {
        return Result.success(categoryBrandService.listBySecondCategoryId(categoryId));
    }

    @Operation(
            summary = "获取三级类目的品牌",
            description = "根据三级分类ID获取关联的品牌列表",
            parameters = {
                    @Parameter(name = "categoryId", description = "三级类目ID (如: 61=手机, 86=平板电视, 97=游戏手机)", example = "61")
            }
    )
    @GetMapping("/category/3/{categoryId}")
    public Result<List<BrandDTO>> listByThirdCategoryId(@PathVariable Integer categoryId) {
        return Result.success(categoryBrandService.listByThirdCategoryId(categoryId));
    }
}