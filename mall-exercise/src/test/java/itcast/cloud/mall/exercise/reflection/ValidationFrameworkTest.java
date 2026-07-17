package itcast.cloud.mall.exercise.reflection;

import lombok.Data;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/17 21:30
 */
class ValidationFrameworkTest {

    @Test
    void testValidateNotNull() {
        TestDTO dto = new TestDTO();
        dto.setUserName(null); // 违反@NotNull

        ValidationFramework.ValidationResult result =
                ValidationFramework.validate(dto);

        assertFalse(result.isValid());
        assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.contains("不能为空")));
    }

    @Test
    void testValidateLength() {
        TestDTO dto = new TestDTO();
        dto.setUserName("ab"); // 长度小于3
        dto.setEmail("test@example.com");

        ValidationFramework.ValidationResult result =
                ValidationFramework.validate(dto);

        assertFalse(result.isValid());
        assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.contains("长度")));
    }

    @Test
    void testValidateRange() {
        TestDTO dto = new TestDTO();
        dto.setUserName("张三");
        dto.setAge(200); // 超出范围
        dto.setEmail("test@example.com");

        ValidationFramework.ValidationResult result =
                ValidationFramework.validate(dto);

        assertFalse(result.isValid());
        assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.contains("之间")));
    }

    @Test
    void testValidatePattern() {
        TestDTO dto = new TestDTO();
        dto.setUserName("张三");
        dto.setEmail("invalid-email"); // 不符合邮箱格式
        dto.setAge(25);

        ValidationFramework.ValidationResult result =
                ValidationFramework.validate(dto);

        assertFalse(result.isValid());
        assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.contains("格式")));
    }

    @Test
    void testValidateSuccess() {
        TestDTO dto = new TestDTO();
        dto.setUserName("张三丰"); // 长度3，符合 min=3 的要求
        dto.setAge(25);
        dto.setEmail("test@example.com");

        ValidationFramework.ValidationResult result =
                ValidationFramework.validate(dto);

        assertTrue(result.isValid());
        assertEquals(0, result.getErrors().size());
    }

    @Test
    void testValidateNullObject() {
        ValidationFramework.ValidationResult result =
                ValidationFramework.validate(null);

        assertFalse(result.isValid());
        assertTrue(result.getErrors().stream()
                .anyMatch(e -> e.contains("对象不能为空")));
    }

    // 测试用DTO
    @Data
    static class TestDTO {
        @ValidationFramework.NotNull(message = "用户名不能为空")
        @ValidationFramework.Length(min = 3, max = 20, message = "用户名长度应为3-20")
        private String userName;

        @ValidationFramework.Range(min = 0, max = 150, message = "年龄应在0-150之间")
        private Integer age;

        @ValidationFramework.Pattern(regex = "^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$",
                message = "邮箱格式不正确")
        private String email;
    }
}