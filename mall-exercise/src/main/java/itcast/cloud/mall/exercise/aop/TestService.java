package itcast.cloud.mall.exercise.aop;

import org.springframework.stereotype.Service;

/**
 * 测试服务类 - 用于测试OperationLogAspect切面
 * @author Yjson
 * @date 2026/6/18
 */
@Service
public class TestService {

    @OperationLog(value = "添加商品", module = "商品管理")
    public String addProduct(String name, Double price) {
        return "添加成功：" + name;
    }

    @OperationLog(value = "删除商品", module = "商品管理")
    public void deleteProduct(Long id) {
        if (id < 0) {
            throw new RuntimeException("商品ID不能为负数");
        }
    }
}