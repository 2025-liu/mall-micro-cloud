package itcast.cloud.mall.exercise.aop;

import itcast.cloud.mall.exercise.MallExerciseApplication;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OperationLogAspect切面测试
 * @author Yjson
 * @date 2026/6/18 20:41
 */
@SpringBootTest(classes = MallExerciseApplication.class)
class OperationLogAspectTest {

    @Autowired
    private TestService testService;

    @BeforeEach
    void setUp() {
        UserContextHolder.setCurrentUser("admin");
        UserContextHolder.setCurrentIp("127.0.0.1");
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void testOperationLogSuccess() {
        String result = testService.addProduct("iPhone 15", 6999.0);

        assertEquals("添加成功：iPhone 15", result);
    }

    @Test
    void testOperationLogException() {
        assertThrows(RuntimeException.class, () -> {
            testService.deleteProduct(-1L);
        });
    }
}