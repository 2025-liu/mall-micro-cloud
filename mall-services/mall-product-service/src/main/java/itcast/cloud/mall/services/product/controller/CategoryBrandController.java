package itcast.cloud.mall.services.product.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.product.service.ICategoryBrandService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * <p>
 * 类目品牌关联 前端控制器
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Tag(name = "类目品牌模块", description = "类目品牌关联查询接口")
@RestController
@RequestMapping("/product/categoryBrand")
public class CategoryBrandController {

    @Autowired
    private ICategoryBrandService categoryBrandService;

    @Operation(
            summary = "按一级类目查询品牌",
            description = "根据一级类目ID查询关联的品牌列表",
            parameters = {
                    @Parameter(name = "categoryId", description = "一级类目ID", example = "2")
            }
    )
    @GetMapping("/listByFirstCategory/{categoryId}")
    public Result<List<BrandDTO>> listByFirstCategoryId(@PathVariable Integer categoryId) {
        return Result.success(categoryBrandService.listByFirstCategoryId(categoryId));
    }

    @Operation(
            summary = "按二级类目查询品牌",
            description = "根据二级类目ID查询关联的品牌列表",
            parameters = {
                    @Parameter(name = "categoryId", description = "二级类目ID", example = "13")
            }
    )
    @GetMapping("/listBySecondCategory/{categoryId}")
    public Result<List<BrandDTO>> listBySecondCategoryId(@PathVariable Integer categoryId) {
        return Result.success(categoryBrandService.listBySecondCategoryId(categoryId));
    }

    @Operation(
            summary = "按三级类目查询品牌",
            description = "根据三级类目ID查询关联的品牌列表",
            parameters = {
                    @Parameter(name = "categoryId", description = "三级类目ID", example = "61")
            }
    )
    @GetMapping("/listByThirdCategory/{categoryId}")
    public Result<List<BrandDTO>> listByThirdCategoryId(@PathVariable Integer categoryId) {
        return Result.success(categoryBrandService.listByThirdCategoryId(categoryId));
    }
}
