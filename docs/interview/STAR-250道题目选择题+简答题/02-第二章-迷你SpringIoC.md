# 第二章 迷你Spring IoC容器 面试题库

> 本题库基于江西农业大学软件工程实训项目 **spring-ioc-mini**（手写迷你 Spring IoC 容器 + AOP 切面增强）编写。
> 项目手写实现了轻量级 IoC 容器（包扫描、BeanDefinition、单例缓存、按类型/名称获取、@Autowired 字段注入）与基于 JDK 动态代理的 AOP 切面增强。
>
> **核心源码位置**：`D:\code\codeClaudeCode\demo-practicalTrainingProject\spring-ioc-mini\src\main\java\com\spring\ioc\`
>
> **题目构成**：选择题 35 道（★7 道 / ★★14 道 / ★★★14 道）+ 简答题 10 道 = 共 45 题。
> **覆盖知识点**：多线程、反射、单例模式、工厂模式、代理模式、Java 注解、IoC 容器原理、AOP 原理。
> 所有「源码印证」均为项目真实文件与真实行号，可对照源码核验。

---

## 一、选择题（35 题）

### 选择题 2.1（难度：★）— 知识点：多线程（synchronized 互斥）

**场景**：迷你Spring IoC容器中，`MiniSpringContext.getInstance("com.spring.ioc")` 通过双重检查锁返回单例容器。在 `synchronized (MiniSpringContext.class)` 代码块中锁定的对象与目的是什么？

A. 锁定当前实例对象 this，防止同一个实例被重复获取
B. 锁定 `MiniSpringContext.class` 的 Class 对象，保证多线程并发下只创建一个容器实例
C. 锁定 beanFactory，防止多个 Bean 工厂
D. 锁定 beanScanner，防止重复扫描包

> **【答案】** B
> **【解析】** `synchronized (MiniSpringContext.class)` 锁的是类的 Class 对象（类锁），对所有调用方全局可见。锁的目的是让多个线程同时进入 `getInstance` 时，`new MiniSpringContext(basePackage)` 只能被一个线程执行，保证容器单例。注意：锁的对象不是实例（实例还没创建出来）。
> **【思维链】** 看到"synchronized (类.class)" → 联想类锁/对象锁区别 → 双检锁里锁类是因为此时还没有实例 → 推导答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/MiniSpringContext.java:23-32`
> **【举一反三】** 区分对象锁（`synchronized(this)` / 同步方法）与类锁（`synchronized(类.class)` / static 同步方法）；追问：为什么外层还要再判空一次？→ 减少加锁开销，只有第一次多线程竞争才进入同步块。

---

### 选择题 2.2（难度：★★）— 知识点：多线程（ConcurrentHashMap 并发安全）

**场景**：迷你Spring IoC容器的单例 Bean 缓存池定义为 `private static final Map<String,Object> singletonObjects = new ConcurrentHashMap<String,Object>();`。下列关于选用 ConcurrentHashMap 而非 HashMap 的说法，**错误**的是？

A. ConcurrentHashMap 在 JDK8 采用 CAS + 局部 synchronized（锁桶首节点）保证并发安全
B. ConcurrentHashMap 在 JDK7 通过 Segment 分段锁（继承 ReentrantLock）实现并发安全
C. ConcurrentHashMap 允许存储 null 键和 null 值
D. 单例 Bean 缓存会被创建、AOP 替换、按类型遍历等并发读写，需要线程安全的 Map

> **【答案】** C
> **【解析】** ConcurrentHashMap 与 HashMap 一样**不允许 null 键和 null 值**（区别于线程安全的 Hashtable 之外的另一约束），因为它无法区分"值为 null"与"未命中"。JDK7 用分段锁（Segment 数组，每段一把 ReentrantLock，锁粒度较大）；JDK8 改为数组元素（桶）级别的 CAS + synchronized，锁粒度更细、并发度更高。本项目 BeanFactory 对缓存池有"步骤3写入 → 步骤4替换 → 步骤5再写入"以及 `getBeanByType` 的遍历读，用 HashMap 会有并发风险。
> **【思维链】** 看到"ConcurrentHashMap 线程安全" → 回忆 JDK7 分段锁与 JDK8 CAS+桶锁 → 排查四个选项 → C 说允许 null 键值，而 CHM 实际禁止 → 答案为 C
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:18`
> **【举一反三】** 追问：为什么单例缓存要静态且 final？→ static 保证全局共享一份，final 保证引用不可被替换；追问：`getBeanByType` 遍历时其他线程正在 put 会发生什么？→ CHM 弱一致性迭代器，不会抛 ConcurrentModificationException。

---

### 选择题 2.3（难度：★★）— 知识点：多线程（synchronized vs Lock）

**场景**：迷你Spring IoC容器用 synchronized 实现双重检查锁。面试官追问 Java 并发锁机制，下列关于 `synchronized` 与 `ReentrantLock` 的说法，**错误**的是？

A. ReentrantLock 需要手动 lock，并在 finally 中 unlock，否则可能死锁
B. synchronized 是 JVM 内置锁，发生异常时 JVM 自动释放锁
C. ReentrantLock 支持 tryLock 非阻塞尝试获取锁
D. synchronized 可以设置公平锁与非公平锁策略

> **【答案】** D
> **【解析】** synchronized 是不可中断、默认非公平的内置锁，**不能**设置公平策略；ReentrantLock 通过构造器 `new ReentrantLock(true)` 支持公平锁，还支持 tryLock、lockInterruptibly 等高级能力。两者都是可重入锁（同一线程可重复获取）。项目用 synchronized 足够满足双检锁场景，且写法简洁、异常安全。
> **【思维链】** 看到"错误的是" → 逐一比对 synchronized 与 ReentrantLock 能力清单 → synchronized 无公平性参数 → 答案为 D
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/MiniSpringContext.java:25`
> **【举一反三】** 追问：可重入锁是什么？→ 同一线程可多次获取同一把锁，项目里 refresh 流程中的嵌套调用若都用锁也不会死锁；追问：synchronized 锁升级？→ 无锁→偏向锁→轻量级锁→重量级锁。

---

### 选择题 2.4（难度：★★★）— 知识点：多线程（双重检查锁 volatile 可见性与指令重排）

**场景**：迷你Spring IoC容器 `MiniSpringContext` 的实例字段定义为 `private static MiniSpringContext INSTANCE;`（未加 volatile），通过双重检查锁创建。下列关于该双重检查锁的说法正确的是？

A. 双重检查锁无需任何修饰符，JVM 自动保证可见性
B. `INSTANCE` 未声明 volatile，存在指令重排导致另一线程拿到"未完全初始化"实例的隐患
C. synchronized 块内的第二次判空是多余的
D. 双重检查锁只适用于单例模式，不能用于其他初始化场景

> **【答案】** B
> **【解析】** `INSTANCE = new MiniSpringContext(basePackage)` 在字节码层面包含三步：分配内存 → 调用构造器初始化 → 建立引用指向。由于指令重排，第 2、3 步可能被颠倒，此时另一线程读到非 null 但尚未执行 refresh() 的实例。正确做法是给 INSTANCE 加 volatile（禁止重排序 + 保证可见性）。本项目 refresh() 在构造器中执行，未加 volatile 在特定 CPU/内存模型下有理论隐患，但双检锁整体设计正确。
> **【思维链】** 看到"DCL + 未加 volatile" → 联想 JMM 指令重排与可见性 → 重排导致半初始化对象泄漏 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/MiniSpringContext.java:10`
> **【举一反三】** 追问：如何彻底修复？→ ① 加 volatile；② 用静态内部类 Holder；③ 用枚举；④ 用 AtomicReference 的 CAS。追问：volatile 语义？→ 可见性 + 禁止指令重排，不保证原子性。

---

### 选择题 2.5（难度：★★★）— 知识点：多线程（Callable + FutureTask）

**场景**：如果希望把容器初始化 `refresh()`（扫描、创建单例、AOP 代理、注入）放到子线程执行，并获取"是否初始化成功"的 boolean 结果，下列哪种实现最合适？

A. 继承 Thread 并重写 run() 方法，用实例字段保存结果
B. 实现 Runnable 接口，在外部轮询标志位
C. 实现 Callable<Boolean> 接口，通过 FutureTask + get() 阻塞获取执行结果
D. 不用子线程，直接在主线程调用

> **【答案】** C
> **【解析】** Thread/Runnable 的 run() 返回 void，无法直接返回结果，只能通过共享字段 + 轮询等别扭方式；Callable<V> 的 call() 可以返回值并抛受检异常，配合 FutureTask（实现了 RunnableFuture）既可在线程中执行，又能通过 `futureTask.get()` 阻塞获取结果。这正是"执行任务 + 返回结果"场景的标准答案。
> **【思维链】** 看到"需要返回结果" → 排除无返回值的 Thread/Runnable → Callable 返回值 + FutureTask 异步获取 → 答案为 C
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/MiniSpringContext.java:46-61`（refresh 为可被异步执行的任务）
> **【举一反三】** 追问：Callable 与 Runnable 区别？→ call() 有返回值、可抛异常；追问：Future.get() 阻塞与超时？→ get(timeout) 防止永久阻塞；追问：JDK8 以后更推荐什么？→ CompletableFuture。

---

### 选择题 2.6（难度：★）— 知识点：反射（Class.forName 加载类）

**场景**：迷你Spring IoC容器的 `BeanScanner.scanClass` 中，通过 `Class<?> clazz = Class.forName(className);` 加载扫描到的类。下列关于获取 Class 对象三种方式的说法正确的是？

A. 只能用 `对象.getClass()` 获取 Class 对象
B. `类名.class` 必须实例化对象后才能使用
C. `Class.forName("完整类名")` 会触发类的初始化（静态代码块执行）
D. 三种方式获取的 Class 对象不是同一个

> **【答案】** C
> **【解析】** 获取 Class 对象的三种方式：① `Class.forName(全限定名)`，需要传入字符串类名，会执行类加载全流程并触发静态初始化（适合"只有字符串类名"的扫描场景，本项目正如此）；② `类名.class`，编译期确定，不触发静态初始化；③ `对象.getClass()`，运行时实例方法。三者得到的 Class 对象是同一个（同一类加载器下 Class 对象唯一）。BeanScanner 拿到的是文件名拼接出的字符串，所以只能用 Class.forName。
> **【思维链】** 看到"三种方式获取 Class" → 回忆 forName / .class / getClass 差异 → 关键区别在是否触发初始化 → 答案为 C
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanScanner.java:71-72`
> **【举一反三】** 追问：Class.forName 与 ClassLoader.loadClass 的区别？→ forName 默认触发类初始化，loadClass 默认不触发（用于加载依赖时）；追问：本项目为何不用 loadClass？→ 扫描注册 Bean 需要完成初始化以便后续 newInstance。

---

### 选择题 2.7（难度：★★）— 知识点：反射（getMethod vs getDeclaredMethod）

**场景**：迷你Spring IoC容器通过反射操作类与字段（`getDeclaredConstructor`、`getDeclaredFields`）。下列关于 `getMethod` 与 `getDeclaredMethod` 的说法正确的是？

A. getMethod 能获取类中声明的私有方法
B. getDeclaredMethod 只返回 public 方法
C. getMethod 返回本类声明的所有方法（含私有）
D. getDeclaredMethod 返回本类声明的所有方法（含私有，但**不含**从父类/接口继承的方法）

> **【答案】** D
> **【解析】** 规则核心："getMethod 系列是公开视角"——`getMethod` 只能拿到 public 方法（含继承的 public 方法）；"getDeclaredMethod 是声明视角"——`getDeclaredMethod` 能拿到本类声明的方法（含 private，**不含**继承的方法）。同理 `getDeclaredFields` 只返回本类声明的字段，这正是项目 `@Autowired` 注入只用 `getDeclaredFields` 而非 `getFields`（后者只返回 public 字段）的原因。
> **【思维链】** 看到"getMethod vs getDeclaredMethod" → 记住公开视角 vs 声明视角 → 声明的含私有不含继承 → 答案为 D
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:89`（`getDeclaredFields` 遍历字段做注入）
> **【举一反三】** 追问：getFields 与 getDeclaredFields 区别？→ getFields 只返回 public（含继承），getDeclaredFields 返回本类全部字段；追问：方法无参/有参获取？→ getMethod(name, paramTypes)。

---

### 选择题 2.8（难度：★★）— 知识点：反射（setAccessible 绕过访问检查）

**场景**：迷你Spring IoC容器的依赖注入中执行 `field.setAccessible(true);` 后，才能对 `OrderServiceImpl` 中 private 的 `userService` 字段赋值。`setAccessible(true)` 的作用是？

A. 把 private 字段临时改成 public
B. 关闭 Java 语言访问检查，使私有字段可以被反射读写
C. 给字段分配内存并实例化
D. 使字段可以被序列化

> **【答案】** B
> **【解析】** Java 反射默认遵循语言访问控制：private 字段在 `set`/`get` 时会抛 `IllegalAccessException`。`setAccessible(true)` 本质是关闭 JVM 的访问权限检查（并可能触发模块系统开放），让反射可以读写私有字段。它不是修改字段的声明权限，也不负责实例化或序列化。Spring 的字段注入、MyBatis 的 ORM 映射等框架都依赖这一机制。
> **【思维链】** 看到"private 字段 + setAccessible" → 联想访问检查与 IllegalAccessException → 关闭检查即可反射读写 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:91-96`
> **【举一反三】** 追问：setAccessible(true) 的代价/风险？→ JDK9 起模块系统下可能抛 InaccessibleObjectException，且存在安全隐患；追问：final 字段 setAccessible 后能修改吗？→ 对实例 final 字段在 JDK 高版本一般不可变。

---

### 选择题 2.9（难度：★★★）— 知识点：反射（Constructor.newInstance 演进）

**场景**：迷你Spring IoC容器中创建 Bean 实例统一使用 `beanDefinition.getBeanClass().getDeclaredConstructor().newInstance();`。相较于已被废弃的 `Class.newInstance()`，下列关于 `getDeclaredConstructor().newInstance()` 的说法正确的是？

A. 两者功能完全相同，可以互换
B. 被废弃的 `Class.newInstance()` 只能调用 public 无参构造方法，且会把构造器异常统一包装
C. `getDeclaredConstructor().newInstance()` 无法调用无参构造
D. `getDeclaredConstructor().newInstance()` 比 `Class.newInstance()` 性能必然更差

> **【答案】** B
> **【解析】** Java 9 起 `Class.newInstance()` 被标记 @Deprecated：① 它只能调用 public 无参构造；② 它把构造器抛出的异常包装成 InvocationTargetException 再拆包，语义混乱。推荐的写法是 `clazz.getDeclaredConstructor().newInstance()`：先拿构造器（配合 setAccessible(true) 可访问私有构造），再统一用 `Constructor.newInstance()` 反射创建。性能差异并非选择主因，安全性、可访问性与异常语义才是关键。本项目 Bean 全部为无参构造，用该写法规范且兼容私有构造场景。
> **【思维链】** 看到"废弃 + newInstance" → 联想 Java9 废弃原因 → public 限制 + 异常包装 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:51`
> **【举一反三】** 追问：Constructor.newInstance 抛什么异常？→ InstantiationException / IllegalAccessException / InvocationTargetException；追问：哪些类无法反射实例化？→ 抽象类、接口、无构造方法的内置类。

---

### 选择题 2.10（难度：★★★）— 知识点：反射（Method.invoke 目标对象）

**场景**：迷你Spring IoC容器的 `AspectHandler.invoke` 中调用 `Object result = method.invoke(target, args);` 执行真实业务方法。如果误把 JDK 生成的代理对象 proxy 当作第一个参数传入（即 `method.invoke(proxy, args)`），会发生什么？

A. 正常执行业务逻辑并返回结果
B. 抛出 ClassCastException
C. 代理方法再次进入 invoke 形成无限递归，最终栈溢出 StackOverflowError
D. 抛出 NullPointerException

> **【答案】** C
> **【解析】** `method.invoke` 的第一个参数是"调用该方法的宿主对象"。若传 proxy，JVM 会调用 proxy 上该接口方法，而 proxy 的调用又会被 InvocationHandler 的 invoke 拦截 → 再次执行 `method.invoke(proxy, args)` → 无限循环，栈溢出。正确做法必须传入真实目标对象 target（本项目的 target 字段），让 method 在 target 上执行，这才是"代理转发给目标"的核心。
> **【思维链】** 看到"invoke 参数传错" → 联想代理转发语义 → proxy 上调用会再次进入 invoke 拦截 → 无限递归 → 答案为 C
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/AspectHandler.java:35-44`
> **【举一反三】** 追问：method.invoke 参数为 null 的场景？→ static 方法可传 null；追问：InvocationHandler.invoke 的 method 是接口方法还是实现类方法？→ 接口方法，invoke 到 target 时按实现解析。

---

### 选择题 2.11（难度：★）— 知识点：单例模式（饿汉式）

**场景**：迷你Spring IoC容器的 `BeanFactory` 定义为 `private static final BeanFactory INSTANCE = new BeanFactory();` 且构造方法私有。这种单例实现方式属于？

A. 懒汉式（需要时才创建）
B. 饿汉式（类加载即创建，静态 final 字段）
C. 静态内部类登记式
D. 枚举单例

> **【答案】** B
> **【解析】** `static final` 字段在类加载阶段完成初始化，JVM 保证类加载只会发生一次，因此天然线程安全。这叫**饿汉式**：不管是否使用，类一加载实例就已创建。项目里 `BeanFactory` 和 `AopProxyFactory` 都采用此方式，写法最简单，容器启动后必然使用，不存在"创建了却不用"的浪费。
> **【思维链】** 看到"static final INSTANCE = new X()" → 特征识别饿汉式 → 类加载即创建 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:16`
> **【举一反三】** 追问：饿汉式缺点？→ 类加载即初始化，可能造成资源浪费（本项目容器必然使用，可接受）；追问：AopProxyFactory 是否同样写法？→ 是，`AopProxyFactory.java:15`。

---

### 选择题 2.12（难度：★★）— 知识点：单例模式（饿汉式线程安全原理）

**场景**：`BeanFactory` 饿汉式单例没有加任何锁。面试官问：为什么饿汉式天然线程安全？

A. 因为编译器为 static 字段自动加了 synchronized
B. 因为 JVM 的类加载机制保证同一个类只被初始化一次，且初始化期间其他线程被阻塞
C. 因为加了 volatile 修饰
D. 因为用了 CAS 原子操作

> **【答案】** B
> **【解析】** JVM 规范规定：类在首次使用时（加载→验证→准备→解析→初始化），`<clinit>` 类初始化方法由 JVM 保证互斥执行——多个线程同时触发类初始化时，只有一个线程执行静态字段赋值，其余线程等待并直接读取初始化后的结果。所以"类加载即创建"的饿汉式天然线程安全，无需锁。这与懒汉式（创建时机在方法调用时，必须加锁）形成对比。
> **【思维链】** 看到"饿汉式为何线程安全" → 联想 JVM 类加载与 <clinit> 互斥 → 类初始化一次 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:16`
> **【举一反三】** 追问：类加载时机？→ 首次 new、访问静态成员、Class.forName 等；追问：<clinit> 与 <init> 区别？→ 静态初始化块 vs 实例构造方法。

---

### 选择题 2.13（难度：★★）— 知识点：单例模式（静态内部类登记式）

**场景**：如果要改造 `MiniSpringContext` 的单例实现，使其既延迟加载又线程安全且不加锁，下列哪种方式最合适？

A. 继续使用双重检查锁
B. 静态内部类：`private static class Holder { static final MiniSpringContext INSTANCE = new MiniSpringContext(basePackage); }`
C. 懒汉式直接 new 不锁
D. 在 getInstance 中加 Thread.sleep

> **【答案】** B
> **【解析】** 静态内部类（Holder 登记式）原理：外部类加载时，内部静态类**不**被加载，只有首次调用 `getInstance()` 访问 `Holder.INSTANCE` 时才触发 Holder 的类加载并完成实例创建——既实现了延迟加载（懒），又利用了 JVM 类加载互斥机制（线程安全），且无需 synchronized 和 volatile，是"懒 + 安全 + 高效"的最佳折中。注意它需要把 basePackage 等信息在构造时传入。
> **【思维链】** 看到"延迟加载 + 线程安全 + 不加锁" → 联想 Holder 模式 → 类加载时机即实例化时机 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/MiniSpringContext.java:23-32`（现为双检锁，可对比改造）
> **【举一反三】** 追问：静态内部类与饿汉式区别？→ 内部类不随外部类加载而加载，延迟初始化；追问：枚举单例优点？→ 防反射、防序列化破坏。

---

### 选择题 2.14（难度：★★★）— 知识点：单例模式（破坏单例与防御）

**场景**：`BeanFactory` 是饿汉式单例（private 构造）。下列哪种方式**可以**破坏这个单例，创建出第二个实例？

A. 多个线程同时调用 getInstance()
B. 反射 `BeanFactory.class.getDeclaredConstructor()` 获取构造器后 `setAccessible(true)` 再 newInstance
C. 在类中调用 toString()
D. 使用 ConcurrentHashMap 缓存

> **【答案】** B
> **【解析】** 私有构造只是"语言层约束"，反射可通过 `getDeclaredConstructor().setAccessible(true).newInstance()` 绕过访问检查创建新实例，从而破坏单例。多线程并发（B 选项之外）对饿汉式无效（类加载互斥）；序列化反序列化是另一破坏途径（需实现 readResolve 防御）。最稳妥的防御是**枚举单例**：JVM 规定枚举不可反射创建（反射创建枚举会抛 IllegalArgumentException）、序列化也天然单例。
> **【思维链】** 看到"破坏单例" → 回忆反射 + 序列化两大破坏手段 → 反射可绕过 private 构造 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:16,22`
> **【举一反三】** 追问：如何防御反射破坏？→ 构造器内加标志位检查（第二次 newInstance 抛异常）、用枚举；追问：readResolve 作用？→ 反序列化时返回同一实例。

---

### 选择题 2.15（难度：★★★）— 知识点：单例模式（容器式单例 vs 类单例）

**场景**：迷你Spring IoC容器把 `singletonObjects` 缓存池作为"单例注册表"，与手写单例类（private 构造 + getInstance）相比，容器式单例管理的优势在于？

A. 必须给每个类写 private 构造方法
B. 容器统一控制 Bean 的创建时机与生命周期，且可对缓存中的对象整体替换（如替换为 AOP 代理），对调用方完全透明
C. 容器式单例无需考虑线程安全
D. 容器式单例只能存一个对象

> **【答案】** B
> **【解析】** 容器式（登记式/注册表单例）单例把"单例判定"收敛到容器：所有 `@Component` 类默认由容器创建一份并放入缓存，`getBean` 永远返回同一实例。最大优势是**统一管理 + 可替换**：`createAopProxyBean` 通过 `modifyBeanByType` 把缓存中的原始对象整体替换成代理对象，调用方 `context.getBean` 拿到的仍是"同一个 Bean"（对类型接口透明），这是手写类单例无法做到的。同时容器还能支持多例（`@Scope("prototype")`），扩展性更强。
> **【思维链】** 看到"容器式单例 vs 类单例" → 联想注册表模式 → 统一创建 + 可替换（AOP 代理） → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:18,62-75`
> **【举一反三】** 追问：容器支持多例吗？→ BeanDefinition.isSingleton() 判定，非 singleton 不放入缓存即可实现 prototype；追问：modifyBeanByType 用了什么 API？→ `clazz.isAssignableFrom(...)` 按类型替换（BeanFactory.java:136）。

---

### 选择题 2.16（难度：★）— 知识点：工厂模式（简单工厂识别）

**场景**：迷你Spring IoC容器的 `BeanFactory` 对外提供 `getBean(name)`、`getBeanByType(Class)` 两种获取产品的方法，内部直接查缓存返回对象。从工厂模式角度，该 BeanFactory 最接近哪一种？

A. 抽象工厂（创建一族产品）
B. 工厂方法（一个抽象工厂方法由子类实现）
C. 简单工厂（由一个中心工厂类根据条件/入参直接返回产品）
D. 不属于任何工厂模式

> **【答案】** C
> **【解析】** 简单工厂的特征：一个工厂类 + 一个/一组按参数返回产品的创建方法，创建逻辑集中在一个类中。本项目 `BeanFactory` 通过 beanName 或 Class 直接返回单例对象，创建逻辑（缓存查找/反射创建）都集中在该类，符合简单工厂定义。缺点也典型：产品种类增加时工厂类需修改，不够开放。
> **【思维链】** 看到"中心工厂直接返回产品" → 匹配简单工厂定义 → 无抽象工厂方法、无子类工厂 → 答案为 C
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:111-127`
> **【举一反三】** 追问：Spring 的 BeanFactory 是什么工厂？→ 更偏向工厂方法/抽象工厂的综合体（通过 BeanDefinition + 多个工厂类）；追问：简单工厂如何做到开闭原则？→ 参数化 + 反射注册（本项目用反射 newInstance 已降低耦合）。

---

### 选择题 2.17（难度：★★）— 知识点：工厂模式（工厂方法核心特征）

**场景**：如果要为不同的 Bean 创建策略（如"按名字创建"与"按类型创建"）分别提供实现，使用**工厂方法模式**时，其核心结构特征是？

A. 只用一个静态方法创建所有产品
B. 定义抽象的"工厂方法"，由多个具体工厂子类各自决定实例化哪种产品，产品创建延迟到子类
C. 不需要任何接口或抽象类
D. 工厂方法只能创建无参产品

> **【答案】** B
> **【解析】** 工厂方法模式的骨架：抽象工厂（声明抽象工厂方法）→ 具体工厂（实现工厂方法、返回具体产品）→ 抽象产品 → 具体产品。调用方依赖抽象工厂，具体创建哪种产品由子类工厂决定，符合开闭原则（新增产品=新增工厂类，不改旧代码）。对比简单工厂：简单工厂把 if/switch 创建逻辑堆在一个类里，扩展需修改工厂类。
> **【思维链】** 看到"工厂方法模式核心特征" → 联想"抽象工厂方法 + 子类决定产品" → 创建延迟到子类 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:43-102`（当前是集中式创建，可对比重构为工厂方法）
> **【举一反三】** 追问：工厂方法解决了简单工厂的什么问题？→ 开闭原则/单一职责（一个工厂只负责一种产品）；追问：Spring 的 FactoryBean 与之关系？→ FactoryBean 是一种工厂方法思想的实现。

---

### 选择题 2.18（难度：★★★）— 知识点：工厂模式（三类工厂辨析）

**场景**：面试官把简单工厂、工厂方法、抽象工厂放在一起对比，下列说法正确的是？

A. 简单工厂新增一种产品时需要修改工厂类（if/switch 增加分支），违反开闭原则
B. 工厂方法用一个"万能工厂"创建所有产品
C. 抽象工厂只负责创建单个产品对象
D. 简单工厂、工厂方法、抽象工厂三者的创建逻辑都必须使用接口

> **【答案】** A
> **【解析】** 三者递进关系：**简单工厂**：一个工厂类按参数 if/switch 返回不同产品，扩展需改工厂类（开闭原则的破坏点）；**工厂方法**：把工厂抽象化，每个具体工厂只创建一种产品，新增产品 = 新增工厂类，不修改旧代码；**抽象工厂**：在工厂方法之上，让一个具体工厂能创建**一族**（多个）相关产品，解决"产品族"约束问题。B 是简单工厂的描述，C 反了（抽象工厂创建产品族），D 错误（简单工厂可不依赖接口）。
> **【思维链】** 看到"三类工厂对比" → 先分清各自职责与粒度 → 简单工厂最易违反开闭原则 → 答案为 A
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:16`（项目采用简单工厂思想）
> **【举一反三】** 追问：Spring 容器属于哪类？→ 抽象工厂思想的升华（每个 @Bean 方法相当于一个工厂方法）；追问：实际项目如何选？→ 产品少用简单工厂、产品结构稳定用工厂方法、产品族用抽象工厂。

---

### 选择题 2.19（难度：★）— 知识点：代理模式（JDK 动态代理识别）

**场景**：迷你Spring IoC容器的 AOP 增强通过 `AopProxyFactory.createProxy` → `AspectHandler.getProxy()` 实现，核心代码是 `Proxy.newProxyInstance(classLoader, interfaces, this)`。该机制属于哪种代理方式？

A. 静态代理（手写代理类）
B. JDK 动态代理（基于接口 + InvocationHandler）
C. CGLIB 动态代理（基于子类）
D. 装饰器模式

> **【答案】** B
> **【解析】** `Proxy.newProxyInstance` 是 JDK 动态代理的入口：运行时在内存中动态生成实现了指定接口的 `$Proxy` 代理类，所有接口方法调用都被转发到 `InvocationHandler.invoke`。它**基于接口**实现（第二个参数是目标类的接口数组 `target.getClass().getInterfaces()`），而不是手写代理类（静态代理），也不是 CGLIB 的子类继承方案。装饰器模式是结构型模式，与此不同。
> **【思维链】** 看到"newProxyInstance + InvocationHandler" → 特征直指 JDK 动态代理 → 运行时生成 + 基于接口 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/AspectHandler.java:52-58`
> **【举一反三】** 追问：为什么传 `target.getClass().getInterfaces()`？→ JDK 代理必须面向接口，取目标类实现的接口生成代理类；追问：`$Proxy` 类在哪？→ 运行时内存中生成，可用 `-Dsun.misc.ProxyGenerator.saveGeneratedFiles` 导出查看。

---

### 选择题 2.20（难度：★★）— 知识点：代理模式（JDK 动态代理前提条件）

**场景**：迷你Spring IoC容器为 `UserServiceImpl` 生成 AOP 代理的前提是 `UserServiceImpl implements UserService`。若目标类**没有实现任何接口**，仅靠项目的 `AspectHandler.getProxy()` 会怎样？

A. 正常运行，代理照常生成
B. 运行时抛 ClassCastException，因为 `Proxy.newProxyInstance` 要求目标类实现至少一个接口
C. 自动退化为 CGLIB 代理
D. 编译期报错

> **【答案】** B
> **【解析】** JDK 动态代理的前提是**目标必须实现接口**，因为生成的 `$Proxy` 类只能 `implements` 指定接口。`UserServiceImpl` 没有接口时，`getInterfaces()` 返回空数组，`newProxyInstance` 会抛异常（代理类不实现任何接口，无法约束方法签名）。此时只能改用 CGLIB（基于子类）。这也是 Spring 的规则：有接口默认 JDK 代理，无接口自动 CGLIB。
> **【思维链】** 看到"无接口 + JDK 代理" → 回忆 newProxyInstance 的接口参数 → 空接口数组无法生成代理 → 运行时异常 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/AspectHandler.java:53-57`
> **【举一反三】** 追问：CGLIB 如何代理无接口类？→ 生成目标类的子类并重写方法，需注意 final 类/方法不可代理；追问：Spring 默认策略？→ 目标实现接口用 JDK 代理，否则 CGLIB。

---

### 选择题 2.21（难度：★★）— 知识点：代理模式（静态代理 vs 动态代理）

**场景**：对比静态代理与 JDK 动态代理，下列说法正确的是？

A. 静态代理在编译期编写独立的代理类，一个目标类通常对应一个代理类，代码量大
B. 静态代理只能代理私有方法
C. JDK 动态代理在编译期生成代理类文件
D. 静态代理无需实现与目标相同的接口

> **【答案】** A
> **【解析】** **静态代理**：开发阶段手写代理类，实现与目标相同的接口，持有目标对象引用，在方法前后织入增强——一个接口就要写一个代理类，目标一多代码爆炸。**JDK 动态代理**：运行时由 `Proxy` 在内存中动态生成代理类，一个 `InvocationHandler` 可服务多个目标类，增强逻辑集中管理，动态代理解决的是"代理类数量爆炸"问题。B/C/D 描述均与事实相反。
> **【思维链】** 看到"静态 vs 动态代理" → 核心差异在"代理类何时生成、谁来写" → 静态手写、动态运行时生成 → 答案为 A
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/AspectHandler.java:52-58`（一个 Handler 通用所有目标）
> **【举一反三】** 追问：静态代理的优点？→ 简单直观、性能略优（无反射）；追问：为什么动态代理还要写 InvocationHandler？→ 把"增强逻辑"与"代理类生成"分离。

---

### 选择题 2.22（难度：★★★）— 知识点：代理模式（CGLIB 动态代理）

**场景**：如果项目改用 CGLIB 为没有接口的业务类生成 AOP 代理，下列关于 CGLIB 的说法**错误**的是？

A. CGLIB 基于生成目标类的子类来实现代理，方法调用通过 MethodInterceptor.intercept 拦截
B. CGLIB 无法代理 final 类或 final 方法
C. CGLIB 通过 Enhancer 创建代理对象
D. CGLIB 要求目标类必须实现接口

> **【答案】** D
> **【解析】** CGLIB 的核心是"继承式增强"：运行时用 Enhancer 生成目标类的子类，通过 MethodInterceptor 拦截父类方法（底层 ASM 字节码技术）。因此**恰恰不需要接口**（这是与 JDK 代理互补的场景），但**不能代理 final 类/final 方法/static 方法**（无法生成可重写的子类/方法）。D 是 JDK 代理的前提，被张冠李戴到 CGLIB 上。
> **【思维链】** 看到"CGLIB 错误说法" → 回忆 CGLIB = 子类继承 + 无接口要求 + final 不可代理 → D 说"必须实现接口"与事实相反 → 答案为 D
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/AspectHandler.java:53-57`（项目用 JDK 代理，可对比 CGLIB 改造点）
> **【举一反三】** 追问：Spring 默认用哪种？→ 有接口 JDK 代理，无接口自动 CGLIB（Spring Boot 2.x+ 可配置）；追问：CGLIB 代理后能不能强转成目标类？→ 可以（代理是目标类的子类），但 JDK 代理只能强转为接口。

---

### 选择题 2.23（难度：★★★）— 知识点：代理模式（AOP 代理与注入的顺序）

**场景**：迷你Spring IoC容器 `refresh()` 中第 4 步 `createAopProxyBean()` 创建 AOP 代理，第 5 步 `createOriginalBean()` 才做 @Autowired 依赖注入。为什么要保证"先代理、后注入"的顺序？

A. 因为代理对象需要依赖注入后才能创建
B. 因为必须先有代理，@Autowired 按类型查找时才能把**代理对象**注入进依赖方，切面才能生效
C. 顺序无关紧要，随便调整
D. 因为代理必须在最后一步创建，作为收尾动作

> **【答案】** B
> **【解析】** 关键在 `createOriginalBean` 里 `getBeanByType(field.getType())` 是**从 singletonObjects 缓存池按类型找 Bean**。如果先做注入（步骤5）再做代理（步骤4），那么 `OrderServiceImpl` 注入的将是 `UserServiceImpl` 的**原始对象**（切面不生效）；只有先让代理通过 `modifyBeanByType` 把缓存里的原始对象替换成代理，注入时按类型 `UserService.class.isAssignableFrom($Proxy.class)` 才能找到代理并注入，之后 `orderService.test()` 调 `userService.sayHello()` 才会触发 before/after 增强。步骤顺序即"注入的是代理而非原件"的保证。
> **【思维链】** 看到"先代理后注入" → 联想 getBeanByType 查缓存 → 缓存里必须先放代理 → 注入到的才是代理 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/MiniSpringContext.java:52-57`；`BeanFactory.java:62-75,82-102`
> **【举一反三】** 追问：代理按什么规则替换缓存？→ `modifyBeanByType` 用 `isAssignableFrom` 按类型替换（BeanFactory.java:134-139）；追问：如果注入发生在代理之前会怎样？→ 依赖方拿到原始对象，AOP 失效，这是真实面试高频追问点。

---

### 选择题 2.24（难度：★）— 知识点：Java 注解（@Retention 运行时保留）

**场景**：迷你Spring IoC容器的 `@Component`、`@Autowired`、`@Aspect` 等注解都声明了 `@Retention(RetentionPolicy.RUNTIME)`。该元注解的作用是？

A. 让注解只保留在 .java 源码中，编译后丢弃
B. 让注解保留到 .class 字节码中，但运行时不可反射读取
C. 让注解保留到运行时，可通过反射 API 读取并驱动容器逻辑
D. 限制注解只能标注在 public 类上

> **【答案】** C
> **【解析】** `@Retention` 决定注解的生命周期：`SOURCE`（仅源码，编译丢弃，如 @Override）、`CLASS`（进字节码但不进运行时，默认值）、`RUNTIME`（保留到运行时，可被反射读取）。本项目 `BeanScanner` 用 `clazz.isAnnotationPresent(Component.class)`、`BeanFactory` 用 `field.isAnnotationPresent(Autowired.class)` 在运行时读取注解，所以三个核心注解都必须声明为 RUNTIME，否则反射读不到。
> **【思维链】** 看到"@Retention(RUNTIME)" → 联想注解生命周期三档 → RUNTIME 才能反射读取 → 答案为 C
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/annotation/Component.java:14-17`
> **【举一反三】** 追问：不写 @Retention 默认值？→ CLASS；追问：RUNTIME 注解如何被读取？→ isAnnotationPresent / getAnnotation / 反射遍历字段或方法。

---

### 选择题 2.25（难度：★★）— 知识点：Java 注解（@Target 使用位置）

**场景**：迷你Spring IoC容器中 `@Component` 标注为 `@Target(ElementType.TYPE)`，`@Autowired` 标注为 `@Target(ElementType.FIELD)`。这说明？

A. @Component 只能标注在类/接口上，@Autowired 只能标注在字段上
B. 两者可以互相替换使用位置
C. @Autowired 可以标注在类上声明一个 Bean
D. 两者都只能标注在方法上

> **【答案】** A
> **【解析】** `@Target` 用 ElementType 枚举限定注解可标注的目标：TYPE（类、接口、枚举）、FIELD（字段）、METHOD、PARAMETER、CONSTRUCTOR、ANNOTATION_TYPE 等。本项目职责划分清晰：`@Component` 是"类级组件标记"（扫到它才注册 BeanDefinition），所以只能是 TYPE；`@Autowired` 是"字段级注入标记"（扫到它才做依赖注入），所以只能是 FIELD。若用错位置，编译期直接报错。
> **【思维链】** 看到"@Target 限制位置" → 联想各 ElementType 枚举含义 → Component=类、Autowired=字段 → 答案为 A
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/annotation/Component.java:14`；`Autowired.java:15`
> **【举一反三】** 追问：若一个注解想同时标类和方法？→ `@Target({TYPE, METHOD})`；追问：不写 @Target 默认？→ 可用于所有位置。

---

### 选择题 2.26（难度：★★）— 知识点：Java 注解（属性定义规则）

**场景**：迷你Spring IoC容器的注解都定义了带默认值的属性（如 `String value() default "singleton"`）。下列关于注解属性定义规则的说法**错误**的是？

A. 属性类型只能是基本类型、String、Class、枚举、注解以及上述类型的数组
B. 可以使用 `default` 关键字为属性提供默认值
C. 属性的默认值可以设置为 null
D. 没有属性的注解称为"标记注解"，如项目中的 @Autowired

> **【答案】** C
> **【解析】** 注解属性的**默认值不能是 null**——这是注解语法的硬性约束，因为注解在编译期就需确定完整信息，null 无法在常量池中表达。属性类型被限定为基本类型/String/Class/枚举/注解/其数组（不能是任意对象）。@Autowired 无任何属性，是典型的标记注解。项目 @Scope 默认 "singleton"、@Aspect 默认 "" 都是合法默认值写法。
> **【思维链】** 看到"属性规则 + 错误的是" → 逐条核对语法约束 → "默认值可为 null"违反语法 → 答案为 C
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/annotation/Scope.java:17-19`
> **【举一反三】** 追问：注解属性名为 value 有什么特殊性？→ 只有一个属性且名为 value 时可省略"value="直接传参；追问：数组属性怎么写？→ `String[] value() default {}`，使用时 `@X({"a","b"})`。

---

### 选择题 2.27（难度：★★★）— 知识点：Java 注解（isAnnotationPresent vs getAnnotation）

**场景**：迷你Spring IoC容器中既有 `clazz.isAnnotationPresent(Component.class)`（BeanScanner 判断），又有 `clazz.getAnnotation(Scope.class).value()`（BeanDefinition 解析）。关于这两个反射 API，下列说法正确的是？

A. `isAnnotationPresent` 返回注解实例本身
B. `getAnnotation` 存在性判断上等价于 `isAnnotationPresent`（后者内部即判断 getAnnotation 是否为 null）
C. `getAnnotation` 只能用于类，不能用于字段
D. 两者都必须在使用前 setAccessible(true)

> **【答案】** B
> **【解析】** `getAnnotation(Class<A>)` 返回注解实例，若目标上没有该注解则返回 null；`isAnnotationPresent(Class<A>)` 返回 boolean，JDK 源码实现即为 `getAnnotation(annotationType) != null`。两者语义一致，只是返回值形态不同，且都同时适用于类、字段、方法等 AnnotatedElement。项目里 `isAnnotationPresent` 用于"有没有"的判断，`getAnnotation` 用于"拿注解再取属性"，配合使用。setAccessible 与注解读取无关（那是字段/方法访问控制的问题）。
> **【思维链】** 看到"isAnnotationPresent vs getAnnotation" → 联想 JDK 源码关系 → 前者是后者的布尔包装 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanScanner.java:75`；`BeanDefinition.java:29-30`
> **【举一反三】** 追问：getAnnotations vs getDeclaredAnnotations 区别？→ 前者含继承的注解（受 @Inherited 影响），后者只含本类直接声明的；追问：如何拿到注解上的元注解？→ annotationType()。

---

### 选择题 2.28（难度：★）— 知识点：IoC 容器原理（refresh 五步流程）

**场景**：迷你Spring IoC容器 `MiniSpringContext.refresh()` 定义了容器初始化的核心流程。请问**第一步**执行的是什么？

A. `beanFactory.createAopProxyBean()` 创建 AOP 代理
B. `beanScanner.scan(basePackage)` 包扫描
C. `beanFactory.createOriginalBean()` 依赖注入
D. `beanFactory.createSingletonBeans()` 创建单例 Bean

> **【答案】** B
> **【解析】** refresh() 是标准 IoC 容器的"初始化骨架"：① 包扫描（把类路径下的 @Component 收集成 BeanDefinition）→ ② 初始化工厂（把 BeanDefinition 传入 BeanFactory）→ ③ 创建单例 Bean（反射 newInstance 放入缓存）→ ④ 创建 AOP 代理（@Aspect 生成代理并替换缓存）→ ⑤ 创建原始 Bean 并完成 @Autowired 依赖注入。扫描是第一步，因为后续所有步骤都依赖扫描产物 beanDefinitionMap。这与 Spring 的 refresh()（prepareBeanFactory → invokeBeanFactoryPostProcessors → getBean 等）思想同源。
> **【思维链】** 看到"refresh 第一步" → 按依赖顺序推：没有 BeanDefinition 就无法创建 Bean → 扫描先行 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/MiniSpringContext.java:46-61`
> **【举一反三】** 追问：五步顺序能否调整？→ 代理必须先于注入（否则注入到原件），扫描必然最先；追问：refresh 抛异常怎么处理？→ 本项目 catch 后 printStackTrace，Spring 则是失败即终止并销毁已创建 Bean。

---

### 选择题 2.29（难度：★★）— 知识点：IoC 容器原理（Bean 名称生成规则）

**场景**：迷你Spring IoC容器的 `BeanScanner.registerBeanDefinition` 按规则生成 Bean 名称：`component.value()` 为空时取类名首字母小写，且若以 "Impl" 结尾则去掉后缀。那么 `OrderServiceImpl` 注册后的 Bean 名称是？

A. orderServiceImpl
B. orderService
C. OrderServiceImpl
D. OrderService

> **【答案】** B
> **【解析】** 规则执行顺序（BeanScanner.java:93-97）：① 类名首字母小写 → `orderServiceImpl`；② 判断 `endsWith("Impl")` → 是，则 `substring(0, length-4)` 去掉 "Impl" → `orderService`。这就是 `TestContainer` 中 `context.getBean("orderService")` 能拿到订单服务的原因（与按类型 `getBean(OrderService.class)` 返回同一个单例实例）。注意该规则与 Spring 默认"首字母小写保留 Impl"不同，属于本项目自定义的命名约定。
> **【思维链】** 看到"Bean 名称生成" → 分步执行：小写首字母 → 去 Impl 后缀 → 得到 orderService → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanScanner.java:93-97`
> **【举一反三】** 追问：若 @Component(value="xxx") 指定了名称呢？→ 用指定值，跳过默认规则；追问：这个命名约定有什么好处？→ 按接口名取 Bean（orderService 对应 OrderService），与 Spring 的"接口名首字母小写"习惯一致，便于按名称获取。

---

### 选择题 2.30（难度：★★★）— 知识点：IoC 容器原理（@Autowired 按类型注入匹配）

**场景**：迷你Spring IoC容器的 `BeanFactory.createOriginalBean` 中，通过 `Object dependBean = getBeanByType(field.getType());` 查找依赖。`getBeanByType` 遍历 `singletonObjects.values()` 时使用的类型匹配判断是？

A. `bean.getClass().equals(clazz)`
B. `clazz.isAssignableFrom(bean.getClass())`
C. `clazz == bean.getClass()`
D. `field.getType().getName().equals(bean.getClass().getName())`

> **【答案】** B
> **【解析】** `clazz.isAssignableFrom(bean.getClass())` 语义：`clazz` 是 `bean.getClass()` 的父类型/接口/相同类型。用它做按类型匹配，才能让 `OrderServiceImpl.userService`（类型为 UserService 接口）匹配到缓存中的 `UserServiceImpl` 实例或它的 AOP 代理（`$Proxy` 实现了 UserService 接口），即"按接口找实现类"。若用 equals/== 做精确类型比较，接口字段永远匹配不到实现类，注入会失败返回 null。
> **【思维链】** 看到"按类型注入匹配" → 关键在接口字段匹配实现类/代理 → isAssignableFrom 语义即"是父类型或同类" → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:111-119`
> **【举一反三】** 追问：isAssignableFrom 与 instanceof 关系？→ 反射中 x.isAssignableFrom(y) 等价于 y 的实例 instanceof x；追问：若缓存中有多个实现类会怎样？→ 本项目按遍历顺序返回第一个，Spring 会报 NoUniqueBeanDefinitionException。

---

### 选择题 2.31（难度：★★★）— 知识点：IoC 容器原理（createOriginalBean 缓存写入细节）

**场景**：迷你Spring IoC容器的 `createOriginalBean()` 中，`singletonObjects.put(beanName, instance)` 这行代码写在**字段 for 循环内部**。若某个 @Component Bean 没有任何字段（如 `UserServiceImpl`），会发生什么？

A. 抛出 NullPointerException
B. 该 Bean 会被重新实例化并覆盖缓存中的原始实例
C. 该 Bean 不会重新覆盖缓存，缓存中保留的是第 3 步创建的原始实例（或被第 4 步替换成的 AOP 代理）
D. 编译报错

> **【答案】** C
> **【解析】** 这是源码级细节题。`put` 位于 `for (Field field : fields)` 内，只有进入循环（字段数 ≥1）才执行。`UserServiceImpl` 没有字段，循环体不执行，`put` 永远不会被调用——但它不会被丢弃：`UserServiceImpl` 已在第 3 步 `createSingletonBeans` 创建并放入缓存，第 4 步又被 `modifyBeanByType` 替换成 AOP 代理，所以最终缓存中保留的是**代理对象**（这正是设计上想要的：注入的是代理）。第 5 步额外 new 出的实例因未入缓存成为垃圾被回收。这是代码里"无意但正确"的隐藏行为，也是很好的面试挖坑点。
> **【思维链】** 看到"put 在字段循环内" → 分析无字段 Bean 的循环不执行 → 缓存不被覆盖 → 保留第3步实例/第4步代理 → 答案为 C
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:89-100`
> **【举一反三】** 追问：有 @Autowired 字段的 OrderServiceImpl 会被覆盖成什么？→ 覆盖为"已注入代理"的新实例，保证注入完成；追问：这个写法是缺陷吗？→ 若 Bean 无字段却需要初始化其他逻辑（如 @PostConstruct）则会漏执行，正确做法是 put 移到循环外。

---

### 选择题 2.32（难度：★★）— 知识点：AOP 原理（增强执行顺序）

**场景**：迷你Spring IoC容器中，`Log` 切面增强 `UserServiceImpl`。当调用 `orderService.test()`（内部调用 `userService.sayHello()`）时，`AspectHandler.invoke` 中增强与业务方法的执行顺序是？

A. before → method.invoke(target) → after → 返回结果
B. method.invoke(target) → before → after
C. after → method.invoke(target) → before
D. 只执行 method.invoke(target)，不执行增强

> **【答案】** A
> **【解析】** `AspectHandler.invoke` 的三步固定编排（AspectHandler.java:35-44）：先 `aspect.before()` 前置增强 → 再 `method.invoke(target, args)` 反射调用真实业务方法 → 后 `aspect.after()` 后置增强 → 最后返回业务结果。这实现了对 `sayHello` 的"包夹式"增强：控制台会依次打印 `Log 切面执行：before` → `UserService 执行：Hello IoC+AOP容器！` → `Log 切面执行：after`。顺序错乱会导致增强逻辑失效或提前执行。
> **【思维链】** 看到"AOP 执行顺序" → 回顾 invoke 三段式编排 → 前置→业务→后置 → 答案为 A
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/AspectHandler.java:35-44`；`aop/Log.java:21-32`
> **【举一反三】** 追问：若目标方法返回结果，增强后如何透传？→ invoke 最后 return result 把结果返回给调用方（AspectHandler.java:43）；追问：多个切面叠加时顺序？→ 本项目仅 Log 一个切面，Spring 中按 @Order 决定。

---

### 选择题 2.33（难度：★★）— 知识点：AOP 原理（@Aspect value 切点语义）

**场景**：迷你Spring IoC容器的切面类声明为 `@Aspect("com.spring.ioc.service.impl.UserServiceImpl")`。`@Aspect` 的 value 属性在此处扮演的是 AOP 中的哪个角色？

A. 切面（Aspect）名称
B. 切点（Pointcut）——增强目标类的全限定名，指定"哪些类被增强"
C. Bean 名称
D. 切面优先级（值越大越先执行）

> **【答案】** B
> **【解析】** 在 AOP 术语中，**切点（Pointcut）** 决定"增强织入到哪些目标方法/类"。本项目的 `@Aspect` 用 value 指定目标类全限定名，`AopProxyFactory.createProxy` 通过 `aspect.value()` 拿到字符串后 `Class.forName(targetName)` 加载目标类并创建代理——value 就是切点（按类粒度匹配）。相比 Spring 用 `execution(* com.xxx.*.*(..))` 表达式做方法级切点，本项目是"类级切点"的简化实现。**切面（Aspect）= 切点 + 通知**，即 `Log` 这个类整体。
> **【思维链】** 看到"@Aspect value 角色" → 联想 AOP 概念四件套 → value 指定增强目标 = 切点 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/Log.java:15`；`context/AopProxyFactory.java:39-47`
> **【举一反三】** 追问：value 为空会怎样？→ `AopProxyFactory` 抛 IllegalArgumentException（AopProxyFactory.java:43-45）；追问：Spring 切点表达式与这里区别？→ Spring 用 execution 表达式可精确到方法签名。

---

### 选择题 2.34（难度：★★★）— 知识点：AOP 原理（异常时后置通知是否执行）

**场景**：迷你Spring IoC容器中，若 `UserServiceImpl.sayHello()` 抛出一个 RuntimeException，`AspectHandler.invoke` 里的 `aspect.after()` 会执行吗？

A. 会执行，因为 after 写在 finally 块中
B. 不会执行，异常从 `method.invoke` 向上抛出，after 被跳过
C. 会执行，先执行 after 再抛异常
D. 会执行两次

> **【答案】** B
> **【解析】** 看源码：`Object result = method.invoke(target, args);` 若抛异常，控制流直接跳出不执行后续 `aspect.after()`，异常继续向上传播给调用方（TestContainer 的 main）。因此本项目的 `after()` 语义相当于 Spring 的 **@AfterReturning**（仅正常返回后执行），而非 @After（异常也执行，类似 finally）或 @AfterThrowing（异常时执行）。若需"异常也触发后置"，应在 try-finally 中包裹 `method.invoke`。这是手写 AOP 与 Spring AOP 的差异点，面试官常借此考察对通知类型的理解。
> **【思维链】** 看到"异常时 after 执行吗" → 看 invoke 是否有 finally → 没有 → after 被跳过 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/AspectHandler.java:35-44`
> **【举一反三】** 追问：Spring 五类通知如何对应？→ @Before/@AfterReturning/@AfterThrowing/@After(类似finally)/@Around；追问：如何改造让 after 一定执行？→ try { invoke } finally { aspect.after() }。

---

### 选择题 2.35（难度：★★★）— 知识点：AOP 原理（@Around 环绕通知）

**场景**：Spring 的 @Around 环绕通知与迷你Spring IoC容器手写的 before/after 组合相比，核心特点是？

A. @Around 只能做前置增强，无法访问方法执行过程
B. @Around 通过 `ProceedingJoinPoint.proceed()` 手动控制目标方法是否执行，能合并前置、后置甚至异常处理，是能力最强的通知类型
C. @Around 与 @Before 完全等价
D. @Around 只能用于异常场景

> **【答案】** B
> **【解析】** 五类通知能力对比：@Before（前置）、@AfterReturning（正常返回后）、@AfterThrowing（异常后）、@After（最终，类似 finally）、@Around（环绕）。@Around 的参数 `ProceedingJoinPoint` 拥有 `proceed()` 方法——调用它才执行目标方法，不调用则目标方法**不执行**，因此可在 proceed 前后分别织入逻辑，甚至 catch 异常、改写返回值，能力最强但需要手动管理。本项目 `AspectHandler.invoke` 的手工编排（before → invoke → after）本质上就是手写了一个"类 @Around"的织入逻辑，只是没有 proceed 语义。
> **【思维链】** 看到"@Around 特点" → 联想 ProceedingJoinPoint.proceed 的手动控制 → 前后置+异常全包 → 答案为 B
> **【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/AspectHandler.java:35-44`（手写实现可类比 @Around）
> **【举一反三】** 追问：@Around 与 @Before+@After 区别？→ @Around 能控制目标是否执行、捕获异常、修改返回值；追问：proceed() 不调用会发生什么？→ 目标方法被"拦截"不执行，仅执行增强逻辑。

---

## 二、简答题（10 题）

### 简答题 2.36（难度：★★★）— 知识点：IoC 容器原理（refresh 初始化流程）

**【STAR 场景】**
- **Situation**：手写迷你 Spring IoC 容器，需要一套可复用的容器初始化流程，把"扫描、注册、实例化、代理、注入"有序编排。
- **Task**：设计并实现容器启动时的核心流程 `refresh()`，保证各步骤依赖正确。
- **Action**：在 `MiniSpringContext.refresh()` 中按五步执行：① `beanScanner.scan(basePackage)` 将包路径转文件路径递归扫描，收集 @Component 类为 BeanDefinition；② `beanFactory.init(beanDefinitionMap)` 把定义注入工厂；③ `createSingletonBeans()` 反射 newInstance 创建单例并放缓存；④ `createAopProxyBean()` 为 @Aspect 目标类生成 JDK 代理并按类型替换缓存；⑤ `createOriginalBean()` 重新实例化并完成 @Autowired 字段注入。
- **Result**：容器启动后 `context.getBean(OrderService.class)` 与 `getBean("orderService")` 返回同一实例，且注入的 userService 是代理对象，AOP 生效。

**【参考答案】**
容器初始化的核心是"定义收集 → 实例创建 → 能力增强 → 依赖装配"的顺序编排。第一步包扫描：把包名 `com.spring.ioc` 的点替换为斜杠，用类加载器 `getResource` 定位 classpath 目录，递归遍历 .class 文件，`Class.forName` 加载后通过 `isAnnotationPresent(Component.class)` 判断是否注册，注册时解析 Bean 名称（首字母小写、去 Impl 后缀）并生成 BeanDefinition，内部顺带解析 @Scope 作用域。第二步把定义交给 BeanFactory。第三步按 isSingleton 批量创建并缓存。第四步是关键：对 @Aspect 切面类，反射实例化切面、按 value 加载目标类、组装 AspectHandler 生成 JDK 动态代理，再用 `modifyBeanByType` 按类型把缓存中的原始对象替换成代理。第五步重新创建原始 Bean，遍历 `getDeclaredFields`，对 @Autowired 字段 `setAccessible(true)` 后按类型 `getBeanByType` 查缓存并 set 注入。顺序上"先代理后注入"保证了注入到依赖方的永远是代理对象。

**【思维链】**
1. 为什么用这套流程？→ IoC 本质是"把创建与装配的活收归容器"，五步对应 Spring refresh 的精简版。
2. 核心原理是什么？→ 先有定义（BeanDefinition）后有实例（反射），增强与注入都基于"查缓存、改缓存"。
3. 踩过什么坑？→ 代理必须先生成再注入，否则切面失效；扫描要递归处理子目录，否则嵌套包丢失 Bean。

**【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/MiniSpringContext.java:46-61`
**【延伸考点】** 追问：refresh 中异常怎么处理？→ 本项目 catch+printStackTrace，Spring 会走销毁流程；追问：如果我把第 4、5 步调换会怎样？→ 注入到原始对象，AOP 失效。

---

### 简答题 2.37（难度：★★★）— 知识点：IoC 容器原理（@Autowired 按类型注入实现）

**【STAR 场景】**
- **Situation**：`OrderServiceImpl` 声明 `@Autowired private UserService userService;`，容器需要在不修改业务代码的前提下自动完成赋值。
- **Task**：实现字段级依赖注入，且要注入 AOP 代理而非原始对象。
- **Action**：`createOriginalBean()` 反射实例化 Bean 后遍历 `getDeclaredFields()`，对标注 @Autowired 的字段执行 `setAccessible(true)` 关闭访问检查，调用 `getBeanByType(field.getType())` 遍历 `singletonObjects` 缓存，用 `clazz.isAssignableFrom(bean.getClass())` 判断类型兼容（接口能匹配实现类、代理类），最后 `field.set(instance, dependBean)` 完成注入，并把装配好的实例写回缓存。
- **Result**：`orderService.test()` 内部调 `userService.sayHello()` 时，userService 是代理对象，before/after 增强正常触发。

**【参考答案】**
按类型注入的本质是"反射 + 缓存查找"两步。反射层面：因为 @Autowired 标注的是 private 字段，直接 set 会抛 IllegalAccessException，必须 `field.setAccessible(true)` 关闭 Java 语言访问检查；字段可能来自父类，但项目约定注入本类声明字段，用 getDeclaredFields 即可。查找层面：`getBeanByType` 遍历单例缓存的值集合，用 `clazz.isAssignableFrom(bean.getClass())` 判断——这个方法判断"clazz 是否为 bean 类型的父类型/接口/相同类型"，因此当注入目标类型是 UserService 接口时，缓存中 `$Proxy`（实现 UserService 接口）与 UserServiceImpl 都能匹配，第一个命中的被注入。这里之所以能注入代理，是因为容器第 4 步已经把缓存里的原始对象替换成了代理，注入天然拿到增强对象。整个流程把"谁依赖谁、怎么装配"的控制权从业务代码反转给了容器，这正是 IoC/DI 思想的落地：控制权反转（创建与注入交给容器）+ 依赖注入（容器把依赖装进字段）。

**【思维链】**
1. 为什么字段能注入？→ 反射 setAccessible 突破 private 限制。
2. 为什么匹配要 isAssignableFrom？→ 接口字段匹配实现类/代理，equals 做不到。
3. 踩过什么坑？→ 注入时机必须在代理替换之后，否则拿到原件切面失效；无字段 Bean 的缓存写入在循环内是隐患。

**【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:89-119`
**【延伸考点】** 追问：按类型注入与按名称注入的区别？→ 本项目只按类型；Spring 先 byType 再 byName；追问：两个实现类都匹配会怎样？→ 本项目返回第一个，Spring 抛 NoUniqueBeanDefinitionException。

---

### 简答题 2.38（难度：★★★）— 知识点：代理模式 / AOP（JDK 动态代理实现 AOP）

**【STAR 场景】**
- **Situation**：需要为 `UserServiceImpl` 织入 before/after 日志增强，但不允许修改业务类代码。
- **Task**：用 JDK 动态代理实现 AOP 切面增强。
- **Action**：定义抽象切面基类 `BaseAspect` 约束 before/after 通知规范；`Log` 切面类标注 `@Aspect("...UserServiceImpl")` 指定目标；`AopProxyFactory` 反射实例化切面、`Class.forName` 加载目标类并实例化；`AspectHandler` 实现 InvocationHandler，invoke 中按"before → method.invoke(target) → after"编排；`getProxy()` 用 `Proxy.newProxyInstance(目标类加载器, 目标类接口数组, handler)` 生成代理。
- **Result**：调用 `orderService.test()` 时控制台打印 before、业务日志、after，业务代码零侵入。

**【参考答案】**
JDK 动态代理做 AOP 的链路是：切面定义 → 目标绑定 → 拦截编排 → 代理生成。第一，切面规范：`BaseAspect` 抽象类定义 `before()` 与 `after()`，所有切面继承它并实现通知逻辑，Log 切面就是具体实现。第二，绑定：`AopProxyFactory` 读取 @Aspect 的 value（切点，目标类全限定名），`Class.forName` 加载目标类并 newInstance 出真实对象，同时实例化切面，把两者交给 AspectHandler。第三，拦截编排：AspectHandler 实现 InvocationHandler，它的 invoke 方法就是增强的织入点——先执行 before，再用 `method.invoke(target, args)` 反射调用真实业务方法，最后执行 after 并返回结果。第四，代理生成：`Proxy.newProxyInstance` 在运行时动态生成实现了 UserService 接口的 `$Proxy` 类，调用方持有的是接口引用，所有接口方法调用都会被转发到 invoke。前提是目标类必须实现接口（JDK 代理只能面向接口）；若目标类无接口，需改用 CGLIB 基于子类代理。

**【思维链】**
1. 为什么用动态代理？→ 静态代理每接口写一个代理类，爆炸；动态代理一个 Handler 通用。
2. 核心原理？→ newProxyInstance 生成接口实现类，方法调用统一进 InvocationHandler.invoke 拦截。
3. 踩过什么坑？→ invoke 中必须传 target 而非 proxy，否则无限递归栈溢出；目标无接口会运行时报错。

**【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/AspectHandler.java:16-58`
**【延伸考点】** 追问：invoke 的 method 参数是什么方法？→ 接口方法，invoke 到 target 上动态解析实现；追问：如何拦截指定方法而非全部？→ 在 invoke 里按 method.getName 过滤，即方法级切点。

---

### 简答题 2.39（难度：★★★）— 知识点：IoC 容器原理 / AOP（代理创建先于依赖注入）

**【STAR 场景】**
- **Situation**：容器既要单例管理，又要 AOP 增强，还要自动注入，三者时序关系必须正确。
- **Task**：回答"为什么第 4 步创建 AOP 代理要在第 5 步依赖注入之前"。
- **Action**：分析依赖注入的查找逻辑 `getBeanByType`：它从 singletonObjects 缓存里按类型找 Bean。若先注入后代理，注入时缓存里是原始 UserServiceImpl，orderService 持有原件，切面永不触发；必须先让 `createAopProxyBean` 用 `modifyBeanByType` 把缓存中的原始对象按类型替换成代理，再执行注入，此时按类型匹配到的就是 `$Proxy`。
- **Result**：orderService.userService 指向代理，调用链路触发 before/after 增强，AOP 与 DI 完美协同。

**【参考答案】**
时序问题的核心是"依赖注入的查找发生在缓存之上"。`createOriginalBean` 注入依赖时调用 `getBeanByType(field.getType())`，它遍历的是 singletonObjects 缓存，谁在缓存里就被注入谁。如果第 5 步依赖注入先执行，缓存里只有第 3 步创建的原始 UserServiceImpl，注入的自然就是原始对象，后面再生成代理也来不及了——orderService 已经持有原件引用，切面永远不生效。反过来，先让第 4 步 `createAopProxyBean` 运行：检测到 Log 类是 @Aspect，生成代理后 `modifyBeanByType` 遍历缓存，用 `clazz.isAssignableFrom(...)` 把 UserService 类型匹配到的原始对象替换成 `$Proxy`；此时再执行注入，`getBeanByType(UserService.class)` 在缓存里命中代理，注入的就是增强对象。所以"先代理、后注入"是 AOP 生效的结构性前提。另外，第 3 步先创建原始单例是给第 4 步"可被替换的缓存"兜底，三步构成"原始创建 → 代理替换 → 注入代理"的完整闭环。

**【思维链】**
1. 为什么顺序敏感？→ 注入查缓存，缓存里必须是代理。
2. 核心原理？→ 缓存"原地替换"（modifyBeanByType）让注入点透明地拿到代理。
3. 踩过什么坑？→ 若把第 4、5 步调换，AOP 静默失效，且不易排查——这是典型的时序耦合 bug。

**【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/MiniSpringContext.java:52-57`；`BeanFactory.java:62-75`
**【延伸考点】** 追问：modifyBeanByType 为什么按类型替换？→ 因为注入按类型查找，替换也必须按类型对齐；追问：Spring 如何解决？→ 在 getBean 创建时就把代理生成纳入 Bean 生命周期，非"先建后换"两段式。

---

### 简答题 2.40（难度：★★★）— 知识点：单例模式 / 多线程（容器级线程安全设计）

**【STAR 场景】**
- **Situation**：容器可能被多线程并发获取与使用，单例容器与单例 Bean 缓存都必须线程安全。
- **Task**：设计一套完整的线程安全方案。
- **Action**：分三层解决：① 容器本身 `MiniSpringContext.getInstance` 用双重检查锁（synchronized + 双重判空）；② `BeanFactory` 与 `AopProxyFactory` 用饿汉式 static final 单例，借助 JVM 类加载互斥保证安全；③ 单例 Bean 缓存用 `ConcurrentHashMap`，利用 CAS + 局部 synchronized 保证并发读写安全。
- **Result**：并发场景下容器唯一、Bean 工厂唯一、缓存读写不抛 ConcurrentModificationException，`orderService1 == orderService2` 恒成立。

**【参考答案】**
线程安全要分"容器实例"和"缓存数据"两个层面。第一层，容器实例：`MiniSpringContext` 采用双重检查锁——外层判空避免每次获取都加锁，进入 synchronized(MiniSpringContext.class) 后二次判空保证真正单例。理论上 DCL 需要 volatile 防止指令重排导致半初始化对象泄漏，项目未加 volatile 属于可讨论的简化点，更稳妥的替代是静态内部类 Holder 或枚举。第二层，工厂实例：BeanFactory 与 AopProxyFactory 直接用 `private static final INSTANCE = new X()` 饿汉式，类加载阶段 JVM 保证 <clinit> 互斥执行，天然线程安全且零同步开销。第三层，缓存数据：singletonObjects 选 ConcurrentHashMap 而非 HashMap，因为步骤 3/4/5 的写入与 getBeanByType 的遍历可能并发发生；JDK8 的 CHM 用"数组槽位 CAS + 首节点 synchronized"把锁粒度压到桶级，并发度高，且迭代器弱一致不会抛并发修改异常。三个层面各司其职，就覆盖了"创建单例"与"缓存读写"两条并发路径。

**【思维链】**
1. 为什么分层？→ 实例唯一性问题与数据并发访问问题是两类问题，方案不同。
2. 核心原理？→ 类加载互斥（饿汉）、双检锁（懒加载）、桶级锁（缓存）。
3. 踩过什么坑？→ DCL 忘记 volatile、用 HashMap 缓存并发 put、懒汉式不加锁，都是经典翻车点。

**【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/MiniSpringContext.java:23-32`；`BeanFactory.java:16-18`
**【延伸考点】** 追问：DCL 一定需要 volatile 吗？→ 需要，防止重排序；追问：ConcurrentHashMap 的 get 需要加锁吗？→ JDK8 的 get 无锁（volatile 读桶节点），高并发读友好。

---

### 简答题 2.41（难度：★★★）— 知识点：代理模式（JDK 动态代理 vs CGLIB）

**【STAR 场景】**
- **Situation**：项目当前用 JDK 动态代理，但面试官要评估如果业务类没有接口（纯 POJO）时的代理方案。
- **Task**：对比 JDK 动态代理与 CGLIB 的差异并给出选型结论。
- **Action**：分析两个维度——机制：JDK 运行时生成实现接口的 `$Proxy`（InvocationHandler 转发），CGLIB 用 ASM 生成目标类的子类（MethodInterceptor 拦截）；约束：JDK 要求目标实现接口，CGLIB 不能代理 final 类/final/static 方法；扩展：JDK 代理对象只能强转为接口，CGLIB 代理可强转为目标类。
- **Result**：得出"面向接口用 JDK、无接口用 CGLIB"的选型结论，并指出本项目 UserServiceImpl 有 UserService 接口，JDK 代理适用。

**【参考答案】**
两种代理本质区别在"织入载体"：JDK 动态代理生成的 `$Proxy` 是**目标接口的实现类**，它通过 Proxy.newProxyInstance 在运行时用反射生成，所有接口方法调用被转发给 InvocationHandler.invoke，因此**目标类必须实现至少一个接口**，且生成的代理对象只能以接口类型使用。CGLIB 则是**目标类的子类**，用 Enhancer 创建代理，通过继承重写父类方法并在 MethodInterceptor.intercept 中织入逻辑，**不需要接口**，代理对象可直接强转为目标类；但代价是 final 类、final 方法、static 方法无法被继承/重写，因而无法代理。性能上，CGLIB 早期因生成 FastClass 索引反而在调用时略优于 JDK 反射，但 JDK8+ 反射调用优化后差距缩小。Spring 的默认策略正是"目标实现接口优先 JDK 动态代理，否则自动 CGLIB"。本项目 AOP 增强的是实现了 UserService 接口的 UserServiceImpl，所以 JDK 动态代理完全够用；若未来引入无接口的 Bean 需要增强，再为它单独走 CGLIB 分支即可。

**【思维链】**
1. 为什么 JDK 代理要接口？→ 生成类只能 implements，靠接口约束方法签名。
2. 核心差异？→ implements（JDK）vs extends（CGLIB）。
3. 踩过什么坑？→ 无接口类用 JDK 代理运行时报错；final 类用 CGLIB 报错，两者都是"选错代理类型"的典型异常。

**【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/aop/AspectHandler.java:52-58`
**【延伸考点】** 追问：为什么 Spring 早期对 CGLIB 有顾虑？→ 生成子类代理使目标类必须可继承、构造被调两次；追问：项目如何扩展支持 CGLIB？→ 判断 getInterfaces().length > 0 走 JDK，否则走 Enhancer 分支。

---

### 简答题 2.42（难度：★★★）— 知识点：反射（Class 获取方式与 setAccessible）

**【STAR 场景】**
- **Situation**：容器需要"扫描类名 → 加载类 → 实例化 → 操作私有字段"，全程依赖反射。
- **Task**：说明三种获取 Class 的方式、BeanScanner 的选择理由，以及为什么注入私有字段必须 setAccessible(true)。
- **Action**：对比 `Class.forName` / `类名.class` / `对象.getClass()`；BeanScanner 只有字符串类名故用 forName（触发类初始化，符合"加载后要 newInstance"的需求）；注入时对 private 字段 setAccessible(true) 关闭访问检查。
- **Result**：容器能仅凭包名字符串完成类发现、实例化与私有字段装配，业务代码零反射痕迹。

**【参考答案】**
获取 Class 有三种方式：① `Class.forName(全限定名字符串)`——传入字符串，触发完整类加载并执行静态初始化，适合"运行时才知道类名"的场景，BeanScanner 扫描到 className 字符串后正是用它；② `类名.class`——编译期确定，不触发静态初始化；③ `对象.getClass()`——运行时实例方法。三者本质都是同一个 Class 对象（同一加载器下唯一）。选型上，扫描器只有文件名拼出的字符串，只能用 forName。实例化用 `getDeclaredConstructor().newInstance()`：因为要兼容私有/无参构造并规范异常语义，而废弃的 Class.newInstance() 只能调 public 无参构造。setAccessible(true) 的必要性：@Autowired 字段是 private，Java 语言访问控制默认阻止反射读写，set 会抛 IllegalAccessException；setAccessible(true) 关闭 JVM 的访问检查后即可对私有字段赋值。这是 Spring、MyBatis 等框架读写实体私有字段的通用手段，代价是绕过封装，需在可信代码中谨慎使用。

**【思维链】**
1. 为什么选 forName？→ 只有字符串类名，且需要类初始化完成以便 newInstance。
2. 核心原理？→ forName 触发 <clinit>，setAccessible 关闭访问检查。
3. 踩过什么坑？→ 用已废弃的 newInstance 写错异常语义；忘记 setAccessible(true) 抛 IllegalAccessException；模块系统下可能抛 InaccessibleObjectException。

**【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanScanner.java:72`；`BeanFactory.java:92`
**【延伸考点】** 追问：forName 与 loadClass 区别？→ forName 默认初始化类，loadClass 不初始化（延迟初始化）；追问：setAccessible 在现代 JDK 的替代？→ 模块 open 与 MethodHandles.privateLookupIn。

---

### 简答题 2.43（难度：★★★）— 知识点：工厂模式（BeanFactory 与 FactoryBean 辨析）

**【STAR 场景】**
- **Situation**：项目中存在一个名叫 BeanFactory 的类，面试官要区分它与 Spring 框架 BeanFactory / FactoryBean 的关系。
- **Task**：说明本项目 BeanFactory 的工厂模式归属，以及 Spring 中 BeanFactory 与 FactoryBean 的区别。
- **Action**：分析项目 BeanFactory：集中按名称/类型从缓存返回单例产品，属简单工厂思想；对照 Spring：BeanFactory 是容器顶层的 IOC 核心接口（管理 Bean 定义与生命周期），FactoryBean 是一个"可被容器管理的工厂 Bean"（getObject 产出对象）。
- **Result**：形成"本项目 BeanFactory ≈ Spring BeanFactory 的极简版，而 FactoryBean 是另一种概念"的清晰认知。

**【参考答案】**
先明确本项目 BeanFactory 的定位：它对外提供 `getBean(name)`、`getBeanByType(Class)` 按条件返回单例对象，创建/缓存逻辑集中在一个类中，属于**简单工厂**思想——一个中心工厂按入参产出产品，优点是调用方只需依赖工厂，缺点是新增产品种类需改工厂类（本项目用反射 newInstance 已把耦合降到很低）。它之所以叫 BeanFactory，是因为它复刻了 Spring BeanFactory 的最核心职责：**按名称/类型获取并管理 Bean**，但只是 Spring 顶层容器接口的"手写极简版"，不具备 Spring 的父子容器、BeanPostProcessor、生命周期回调等能力。而 Spring 的 **FactoryBean** 是另一类概念：它是一个特殊的 Bean，实现 `FactoryBean<T>` 接口后，通过 `getObject()` 返回真正的产品对象，常用于需要复杂装配的第三方对象（如 SqlSessionFactoryBean）——它解决的是"如何生产一个 Bean"，而不是"如何获取一个 Bean"。一句话总结：本项目 BeanFactory 是"取 Bean 的工厂"（简单工厂），Spring BeanFactory 是"容器本身"，Spring FactoryBean 是"产 Bean 的 Bean"。
**【思维链】**
1. 为什么叫工厂？→ 集中创建、按参返回产品。
2. 核心原理？→ 简单工厂：一个类收拢创建逻辑。
3. 踩过什么坑？→ 容易把 Spring 的 BeanFactory（容器）与 FactoryBean（特殊 Bean）混为一谈，面试高频辨析点。
**【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:111-127`
**【延伸考点】** 追问：Spring BeanFactory 与 ApplicationContext 区别？→ ApplicationContext 是 BeanFactory 的增强子接口（事件、国际化、AOP 集成）；追问：FactoryBean 的 getObject 何时被调用？→ 容器创建该 Bean 时调用，`&name` 可获取 FactoryBean 本身。

---

### 简答题 2.44（难度：★★★）— 知识点：Java 注解（自定义注解从定义到生效）

**【STAR 场景】**
- **Situation**：需要给业务类打上标记，让容器自动识别并注入，于是自定义了 @Component、@Autowired、@Scope、@Aspect 四组注解。
- **Task**：梳理"自定义注解 → 编译期元数据 → 运行时反射读取"的完整链路。
- **Action**：用 @interface 定义注解并声明属性；用元注解限定用途：@Target 限制标注位置（TYPE/FIELD）、@Retention(RUNTIME) 保证运行时可见；容器侧通过 `isAnnotationPresent` 判断存在性、`getAnnotation` 取属性值驱动逻辑。
- **Result**：仅凭注解标记，BeanScanner/BeanFactory/AopProxyFactory 即完成注册、注入与增强，业务代码零配置。

**【参考答案】**
一个注解要真正"生效"，要走过三段：定义、元注解约束、反射消费。**定义**：用 `@interface` 声明注解类型，属性就是"参数"——项目里 @Component 有 `String value() default ""`（Bean 名）、@Scope 有默认 "singleton"、@Aspect 有目标类全限定名。属性类型限定为基本类型/String/Class/枚举/注解/数组，默认值不能为 null，无属性的（如 @Autowired）是标记注解。**元注解约束**：@Target 决定它能标在哪——@Component/@Scope/@Aspect 是 @Target(TYPE) 标类，@Autowired 是 @Target(FIELD) 标字段，用错位置编译期就报错；@Retention 决定生命周期——容器要在运行时读注解，三处核心注解都必须 @Retention(RUNTIME)，若只保留到 CLASS 则反射读不到，容器形同虚设。**反射消费**：容器侧以注解为"指令"——BeanScanner 用 `isAnnotationPresent(Component.class)` 判断是否注册为 Bean，BeanDefinition 用 `getAnnotation(Scope.class).value()` 解析作用域，BeanFactory 用 `field.isAnnotationPresent(Autowired.class)` 决定是否注入，AopProxyFactory 用 `getAnnotation(Aspect.class).value()` 定位切点目标。注解只是数据，真正让它产生行为的是消费它的反射代码，这就是"声明式编程"的核心。

**【思维链】**
1. 为什么用注解？→ 声明式：标记即配置，业务代码零侵入。
2. 核心原理？→ 注解 = 编译期元数据，@Retention(RUNTIME) 使它在运行时可被反射读取。
3. 踩过什么坑？→ 忘写 @Retention(RUNTIME) 导致反射读不到；@Target 选错位置编译报错；默认值写 null 编译不通过。

**【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/annotation/Component.java:14-17`；`context/BeanScanner.java:75`
**【延伸考点】** 追问：@Inherited 作用？→ 子类继承父类的类级注解；追问：注解能否影响编译期行为？→ 结合 APT（注解处理器）可生成代码，如 Lombok、@Builder。

---

### 简答题 2.45（难度：★★★）— 知识点：多线程（ConcurrentHashMap 线程安全机制）

**【STAR 场景】**
- **Situation**：单例 Bean 缓存可能被多个线程同时"创建写入、代理替换、按类型遍历"，普通 HashMap 会出问题。
- **Task**：解释为什么选 ConcurrentHashMap，以及它的并发安全原理。
- **Action**：分析 JDK 演进：JDK7 用 Segment 分段锁（默认 16 段，每段一把 ReentrantLock，锁住一段范围）；JDK8 弃分段锁，改为"CAS 确定桶位 + synchronized 锁桶首节点"，锁粒度降到单桶，并引入扩容/计数器优化。
- **Result**：多线程读写缓存不抛 ConcurrentModificationException、不丢数据，getBeanByType 遍历安全。

**【参考答案】**
选型依据：`getBeanByType` 要遍历 `singletonObjects.values()` 判断类型匹配，同时创建/替换流程在并发下持续 put，若用 HashMap 会出现数据覆盖、扩容时竞态、遍历抛 ConcurrentModificationException。ConcurrentHashMap 在 JDK8 的实现机制：**写操作**——先按 key 的 hash 定位桶数组下标，若桶为空用 **CAS（Compare And Swap）** 无锁插入；若桶非空，用 **synchronized 锁住该桶的首节点**，在链/树结构中做插入更新，锁粒度被压到"一个桶"，不同桶的线程可并行写，并发度远高于整表锁；**读操作**——get 完全无锁，利用 volatile 读桶节点保证可见性。它禁止 null 键/值（无法区分"空值"与"未命中"），迭代器是弱一致的（不抛 ConcurrentModificationException，但可能读不到并发中的最新数据）。与之对比，JDK7 的 ConcurrentHashMap 用 **Segment 分段锁**：内部 16 段，每段是一把继承 ReentrantLock 的锁，锁粒度是"段"（一段含多个桶），并发度上限 16；JDK8 把锁粒度进一步细化到桶，并发度随数组扩容提升，且写少读多场景下 CAS 无锁路径更高效。这也是为什么现代并发缓存首选 JDK8+ 的 CHM。

**【思维链】**
1. 为什么不用 HashMap？→ 并发写丢数据 + 遍历抛异常。
2. 核心原理？→ JDK8：CAS + 桶首节点 synchronized；JDK7：Segment 分段锁。
3. 踩过什么坑？→ 误用 put 覆盖并发写；忽略它禁止 null；弱一致迭代器读不到实时数据，业务需要强一致时另做同步。

**【源码印证】** `spring-ioc-mini/src/main/java/com/spring/ioc/context/BeanFactory.java:18,111-119`
**【延伸考点】** 追问：HashMap 与 Hashtable 区别？→ HashMap 非安全可 null，Hashtable 安全但整表锁性能差；追问：什么时候用 CopyOnWriteArrayList/其他并发容器？→ 读多写极少场景；追问：volatile 与 CAS 在并发编程中的角色？→ volatile 保证可见性，CAS 保证原子性。

---

## 统计

- **选择题**：35 道（难度分布：★ 7 道 / ★★ 14 道 / ★★★ 14 道）
- **简答题**：10 道（全部 ★★★）
- **总计**：45 题
- **知识点覆盖**：多线程（2.1-2.5、2.40、2.45）、反射（2.6-2.10、2.42）、单例模式（2.11-2.15、2.40）、工厂模式（2.16-2.18、2.43）、代理模式（2.19-2.23、2.38、2.41）、Java 注解（2.24-2.27、2.44）、IoC 容器原理（2.28-2.31、2.36-2.37）、AOP 原理（2.32-2.35、2.38-2.39）
