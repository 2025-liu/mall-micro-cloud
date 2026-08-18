package itcast.cloud.mall.services.test.seckill;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/**
 * @author Yjson
 * @date 2026/8/13 10:46
 */
@Slf4j
@Service
public class ReentrantLockService {

    @Resource
    private ReentrantLock reentrantLock;

    public void outerMethod(String resourceId){
        Lock lock = reentrantLock;

        lock.lock(); // 第一次加锁
        try{
            log.info("外层方法获取锁");
            innerMethod(resourceId); // 再次获取同一把锁
        }finally {
            lock.unlock(); // 释放第一次锁
        }
    }

    public void innerMethod(String resourceId){

        Lock lock = reentrantLock;

        lock.lock(); // 第二次加锁(可重入)
        try{
            log.info("内层方法再次获取锁");
            // 业务逻辑
        }finally {
            lock.unlock(); // 释放第二次锁
        }
    }


}
