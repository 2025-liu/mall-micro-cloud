package itcast.cloud.mall.exercise.aop;

import org.springframework.stereotype.Service;

// 测试服务类
@Service
public class PermissionTestService {

        @RequirePermission("product:view")
        public String viewProduct(Long id) {
            return "查看商品: " + id;
        }

        @RequirePermission(value = {"product:view", "product:edit"}, logical = RequirePermission.Logical.AND)
        public String editProduct(Long id) {
            return "编辑商品: " + id;
        }

        @RequireRole("admin")
        public String adminOperation() {
            return "管理员操作";
        }

}