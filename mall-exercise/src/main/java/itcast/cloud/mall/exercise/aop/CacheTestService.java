package itcast.cloud.mall.exercise.aop;

import org.springframework.stereotype.Service;

@Service
public class CacheTestService {

        @Cacheable(value = "category", expire = 60)
        public String getCategoryName(Integer id) {
            // 模拟数据库查询
            System.out.println("查询数据库: " + id);
            return "电子产品";
        }

        @CacheEvict(value = "category")
        public void updateCategory(Integer id, String name) {
            // 模拟更新数据库
            System.out.println("更新数据库: " + id + " -> " + name);
        }
    }