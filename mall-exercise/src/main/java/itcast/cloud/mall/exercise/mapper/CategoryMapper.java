package itcast.cloud.mall.exercise.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import itcast.cloud.mall.exercise.entity.Category;
import org.apache.ibatis.annotations.Mapper;

/**
 * 分类Mapper接口
 * @author Yjson
 * @date 2026/6/18
 */
@Mapper
public interface CategoryMapper extends BaseMapper<Category> {
}
