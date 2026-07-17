package itcast.cloud.mall.exercise.aop;

import itcast.cloud.mall.exercise.MallExerciseApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/18 21:21
 */
@SpringBootTest(classes = MallExerciseApplication.class)
class PerformanceMonitorAspectTest {

    @Autowired
    private PerformanceTestService testService;

    @Autowired
    private PerformanceMonitorAspect monitorAspect;

    @BeforeEach
    void setUp() {
        // 每个测试前清空统计信息
        monitorAspect.clearStatistics();
    }

    @Test
    void testPerformanceMonitor() {
        // 执行多次,收集统计信息
        for (int i = 0; i < 10; i++) {
            testService.queryProduct(1L);
        }

        // 获取统计信息
        Map<String, PerformanceMonitorAspect.MethodStatistics> stats =
                monitorAspect.getStatistics();

        assertFalse(stats.isEmpty());

        stats.forEach((method, stat) -> {
            System.out.println("方法: " + method);
            System.out.println("调用次数: " + stat.getCount());
            System.out.println("平均耗时: " + stat.getAvgTime() + "ms");
            System.out.println("最大耗时: " + stat.getMaxTime() + "ms");
            System.out.println("最小耗时: " + stat.getMinTime() + "ms");

            assertEquals(10, stat.getCount().get());
        });
    }

    @Test
    void testSlowQuery() {
        // 执行慢查询
        testService.slowQuery();

        // 验证统计信息中有慢查询
        Map<String, PerformanceMonitorAspect.MethodStatistics> stats =
                monitorAspect.getStatistics();

        assertTrue(stats.containsKey("PerformanceTestService.slowQuery"));
    }
}