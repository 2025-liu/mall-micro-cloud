package itcast.cloud.mall.services.product.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.product.service.ICategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * <p>
 * 商品类目 前端控制器
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Tag(name = "类别模块", description = "类别增删改查接口")
@RestController
@RequestMapping("/product/category")
public class CategoryController {

    @Autowired
    private ICategoryService categoryService;

    @Operation(summary = "获取所有分类", description = "获取所有分类（包含层级children）")
    @GetMapping("/listAll")
    public Result<List<CategoryDTO>> listAll() {
        return Result.success(categoryService.listAll());
    }

    @Operation(summary = "获取一级类目", description = "获取一级类目接口")
    @GetMapping("/listLevelOne")
    public Result<List<CategoryDTO>> listLevelOne() {
        return Result.success(categoryService.listLevelOne());
    }

    @Operation(
            summary = "获取子级类目",
            description = "获取子级类目接口",
            parameters = {
                    @Parameter(name = "parentId", description = "父级类目ID", example = "2")
            }
    )
    @GetMapping("/listChildren/{parentId}")
    public Result<List<CategoryDTO>> listChildren(@PathVariable Integer parentId) {
        return Result.success(categoryService.listChildren(parentId));
    }
}
