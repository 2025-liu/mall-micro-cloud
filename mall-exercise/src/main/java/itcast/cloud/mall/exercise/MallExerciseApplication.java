package itcast.cloud.mall.exercise;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Mall Exercise 测试启动类
 * 只扫描exercise模块内的组件，避免依赖其他模块
 * @author Yjson
 * @date 2026/6/18
 */
@SpringBootApplication
@MapperScan("itcast.cloud.mall.exercise.mapper")
public class MallExerciseApplication {
    public static void main(String[] args) {
        SpringApplication.run(MallExerciseApplication.class, args);
    }
}