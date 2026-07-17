package itcast.cloud.mall.exercise.aop;

import org.springframework.stereotype.Service;

@Service
class PerformanceTestService {

        @PerformanceMonitor("查询商品")
        public String queryProduct(Long id) {
            // 模拟业务处理
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "商品" + id;
        }

        @PerformanceMonitor("慢查询测试")
        public String slowQuery() {
            // 模拟慢查询
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return "慢查询结果";
        }
    }