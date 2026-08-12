# Java核心与面向对象——实训项目面试题精讲

> 本文档面向校招/社招Java后端岗位，以"移动公司业务办理系统"实训项目为背景，深度剖析Java核心知识在真实业务场景中的应用。从第一性原理出发，逐层深入：基础篇夯实校招必问考点，进阶篇探究底层原理，高级篇推演架构设计思路。

---

# 1. 基础篇（校招必问）

## 1.1 面向对象三大特性

### ❓ 面试题：请结合"移动公司业务办理系统"，说明面向对象三大特性（封装、继承、多态）在实际项目中是如何体现的？

### 🎯 考察点
1. 对封装、继承、多态概念的本质理解，而非背定义
2. 能否将抽象概念映射到真实的代码结构和业务场景
3. 对"is-a"与"can-do"两种设计思路的区分能力
4. 对继承带来的代码复用与多态带来的扩展性之间关系的理解
5. 能否结合异常处理、函数式接口等进阶特性说明多态的深层应用

### 📖 源码印证

**封装：通过getter/setter和访问修饰符保护数据**

```java
// 文件：cmcc-business-service/src/main/java/.../packagebase/ServicePackage.java:29-41
@Setter
public abstract class ServicePackage {
    protected String name;   // protected：子类可访问，外部不可直接访问
    protected int price;

    public String getName() { return name; }  // 公开getter，只读暴露
    public int getPrice() { return price; }
}
```

**继承：TalkPackage extends ServicePackage，复用公共属性和模板方法**

```java
// 文件：cmcc-business-service/src/main/java/.../impl/TalkPackage.java:30
public class TalkPackage extends ServicePackage implements CallService, SendService {
    // 继承父类的 name、price 属性和 consume() 模板方法
    // 只需关注自身特有的业务逻辑
    @Override
    public void call(int time, MobileCard card) {
        consume(time, talkTime, CALL_OVER_PRICE, card,     // 调用父类模板方法
                card.getRealTalkTime(),
                card::setRealTalkTime,
                card::setBalance,
                card::setConsumAmount);
    }
}
```

**多态：父类引用指向子类对象，实现灵活切换**

```java
// 文件：cmcc-business-service/src/main/java/.../packagebase/ServicePackage.java:82-119
// 父类中定义的 consume() 模板方法，被子类复用
// 子类只需传入不同的参数（套餐额度、超额单价、setter引用），行为随之变化
// 这就是多态在方法层面的体现——同一套算法骨架，不同的行为表现
```

### 💡 解答思路

从第一性原理出发，面向对象三大特性解决的核心问题是"如何管理复杂系统的依赖关系"：

**封装**的本质是**信息隐藏**。人类大脑的工作记忆有限（7±2个单元），封装通过定义清晰的边界（public/protected/private），将系统的复杂度控制在可理解的范围内。在计费系统中，`MobileCard`的余额字段不直接对外暴露，而是通过`consume()`方法内部的余额校验逻辑来间接修改——调用者无需关心余额校验的细节，只需调用即可。这降低了模块间的耦合度。

**继承**的本质是**复用与差异化管理**。当多个套餐（话唠套餐、网虫套餐、超级套餐）共享月费、名称属性和计费流程时，将这些共性抽取到`ServicePackage`抽象父类中，子类只关注自身差异（话唠套餐关心通话和短信、网虫套餐关心上网）。这正是"模板方法模式"的核心思想——父类定义算法骨架，子类填充具体实现。

**多态**的本质是**面向接口编程**。在计费系统中，`TalkPackage`虽然同时继承了`ServicePackage`并实现了`CallService`、`SendService`，但调用方只关心对象"能做什么"（接口），而不关心"它是什么"（具体类）。这就是"针对接口编程，而非针对实现编程"的设计原则。多态让系统可以在运行时动态选择行为，这是框架设计的基石。

### 📊 举一反三
- **变体问题**：Java中多态的实现机制是什么？方法重载（Overload）和方法重写（Override）的区别？
- **变体问题**：如果不用继承，如何实现代码复用？组合（Composition）相比继承有哪些优势？
- **变体问题**：封装破坏了性能吗？反射为何能绕过封装？

### 🔗 关联
- 与**抽象类vs接口**的对比（见1.2节）：继承和接口分别对应"is-a"和"can-do"两种设计思路
- 与**反射机制**（见2.3节）：反射通过`setAccessible(true)`打破封装，正是对封装的逆向操作
- 与**动态代理**（见3.2节）：JDK动态代理要求被代理对象必须实现接口，正是多态特性的应用

---

## 1.2 抽象类 vs 接口

### ❓ 面试题：在"移动公司业务办理系统"中，为什么套餐使用抽象类设计，而通话、短信、上网服务使用接口设计？请说明抽象类和接口的核心区别。

### 🎯 考察点
1. 抽象类与接口的语法区别（Java 8+的演进）
2. 从业务角度理解"is-a"和"can-do"的设计差异
3. 模板方法模式在抽象类中的应用
4. 接口隔离原则（ISP）在接口设计中的体现
5. 对单继承多实现的语言机制的理解

### 📖 源码印证

**抽象类（is-a关系）：ServicePackage定义套餐的公共模板**

```java
// 文件：cmcc-business-service/src/main/java/.../packagebase/ServicePackage.java:27-43
@Setter
public abstract class ServicePackage {
    protected String name;      // 公共属性
    protected int price;

    public abstract void showInfo();  // 抽象方法，强制子类实现

    // 模板方法：定义计费通用流程，子类复用
    protected void consume(int usage, int packageLimit, double overPrice,
                          MobileCard card, int currentUsage, ...) {
        // 通用计费逻辑：套餐内免费，超额扣费
    }
}
```

**接口（can-do关系）：定义行为规范，灵活组合**

```java
// 文件：cmcc-business-service/src/main/java/.../service/CallService.java:17
public interface CallService {
    void call(int time, MobileCard card);
}

// 文件：cmcc-business-service/src/main/java/.../service/SendService.java:17
public interface SendService {
    void send(int count, MobileCard card);
}

// 文件：cmcc-business-service/src/main/java/.../service/NetService.java:17
public interface NetService {
    void net(int flow, MobileCard card);
}
```

**TalkPackage同时继承父类并实现多个接口：**

```java
// 文件：cmcc-business-service/src/main/java/.../impl/TalkPackage.java:30
public class TalkPackage extends ServicePackage implements CallService, SendService {
    // 话唠套餐：支持通话和短信，不支持上网
    // 只实现 CallService 和 SendService，不实现 NetService
}
```

### 💡 解答思路

从第一性原理出发，抽象类和接口的选择本质上是**对"是什么"和"能做什么"两种抽象层次的区分**：

**抽象类（is-a）** 解决的是"是什么"的问题。话唠套餐、网虫套餐、超级套餐都是"套餐"——它们共享月费、名称这些属性，共享计费流程这个行为。抽象类提供了**状态共享**和**代码复用**的机制。`ServicePackage`中定义的`consume()`模板方法包含了完整的计费流程（参数校验、套餐内免费、超额扣费、余额不足异常），子类无需重复编写这些逻辑。

**接口（can-do）** 解决的是"能做什么"的问题。有些套餐能打电话，有些能上网，有些能发短信——这是能力维度，不是身份维度。接口提供了**行为契约**和**能力组合**的机制。`TalkPackage`实现`CallService`和`SendService`，`NetPackage`只实现`NetService`，`SuperPackage`实现三者——通过接口的组合，系统可以灵活地赋予不同套餐不同的能力。

**核心区别**在于：
- 抽象类可以包含**状态**（字段），接口不能（Java 8+允许default方法，但不能持有状态）
- 一个类只能继承一个抽象类，但可以实现多个接口——Java语言的单继承限制决定了接口是组合能力的主要方式
- 抽象类适合**模板方法模式**（定义骨架，子类填空），接口适合**策略模式**（定义契约，独立实现）

### 📊 举一反三
- **变体问题**：Java 8之后接口增加了default方法和static方法，那抽象类和接口还有什么区别？
- **变体问题**：什么时候应该用抽象类，什么时候应该用接口？能否举一个用抽象类反而更糟糕的例子？
- **变体问题**：接口中的default方法会导致"菱形继承问题"吗？Java是如何解决的？

### 🔗 关联
- 与**多态**（见1.1节）：接口是运行时多态的核心载体
- 与**动态代理**（见3.2节）：JDK动态代理只能代理接口，不能代理类
- 与**函数式接口**（见3.4节）：`@FunctionalInterface`是接口的一种特殊形式

---

## 1.3 集合框架核心知识点

### ❓ 面试题：请说明Java集合框架中List、Set、Map的核心区别，以及在"移动公司业务办理系统"和"商品管理"项目中分别用在哪些场景？

### 🎯 考察点
1. 三种集合类型的数据结构本质差异
2. 各集合的典型应用场景判断
3. ArrayList和LinkedList的底层实现差异
4. HashMap的底层原理（数组+链表+红黑树）
5. 线程安全集合与非线程安全集合的选择

### 📖 源码印证

**List：有序可重复，随机访问场景**

```java
// 文件：mall-exercise/.../collection/CategoryTreeBuilder.java:27-29
public List<CategoryTreeDTO> buildTree(List<Category> allCategories) {
    if (allCategories == null || allCategories.isEmpty()) {
        return new ArrayList<>();  // ArrayList：适合随机访问和遍历
    }
    // 后续使用Stream处理，ArrayList的随机访问特性完美适配Stream的Spliterator
}
```

**Map：键值对映射，分组/统计场景**

```java
// 文件：mall-exercise/.../collection/CategoryTreeBuilder.java:34-35
Map<Integer, List<Category>> parentMap = allCategories.stream()
    .collect(Collectors.groupingBy(Category::getParentId));
// HashMap：按parentId分组，建立父子映射，O(1)查询效率
```

**Map：价格区间统计，自定义分组+排序**

```java
// 文件：mall-exercise/.../collection/SkuPriceStatistics.java:40-45
return skuList.stream().collect(
    Collectors.groupingBy(
        this::getPriceRange,         // 按价格区间分组
        LinkedHashMap::new,          // 保持插入顺序
        Collectors.counting()        // 计数统计
    ));
```

**Set：集合去重，属性值去重场景**

```java
// 文件：mall-exercise/.../collection/ProductAttributeAggregator.java:61-68
return attributeValues.stream()
    .collect(Collectors.groupingBy(
        SaleAttributeValue::getAttributeName,
        Collectors.mapping(
            SaleAttributeValue::getAttributeValue,
            Collectors.toSet()  // Set自动去重，无需手动判断
        )
    ));
```

### 💡 解答思路

从第一性原理出发，List、Set、Map的差异源于**数据组织方式的不同**：

**List（线性表）** 维护元素的**有序性**和**可重复性**。底层是数组（ArrayList）或双向链表（LinkedList）。ArrayList通过数组下标实现O(1)随机访问，但插入/删除需要移动元素（O(n)）；LinkedList相反，插入/删除快（O(1)），但随机访问慢（O(n)）。在项目中，`CategoryTreeBuilder.buildTree()`接收一个扁平的分类列表，用ArrayList存储是因为后续要多次遍历和随机访问。

**Map（映射表）** 维护**键到值的映射**。底层是哈希表（数组+链表+红黑树）。HashMap通过key的hashCode()确定存储位置，平均O(1)的查询效率。在`CategoryTreeBuilder`中，将所有分类按`parentId`分组到Map中，建立父子关系映射，后续递归构建树时只需O(1)查询子节点列表。

**Set（集合）** 维护元素的**唯一性**。底层通常基于Map实现（HashSet底层是HashMap）。在`ProductAttributeAggregator`中，使用`Collectors.toSet()`自动完成属性值去重，比手动equals判断更高效、更简洁。

### 📊 举一反三
- **变体问题**：HashMap的扩容机制是什么？为什么负载因子默认是0.75？
- **变体问题**：ArrayList和LinkedList在什么场景下应该选择哪一个？能否用实际数据说明性能差异？
- **变体问题**：HashSet如何保证元素不重复？如果自定义对象作为Set元素，需要重写哪些方法？
- **变体问题**：ConcurrentHashMap的线程安全实现原理是什么？与HashTable、Collections.synchronizedMap有什么区别？

### 🔗 关联
- 与**Stream API**（见1.4节）：Stream的collect操作依赖集合框架的Collector
- 与**Lambda表达式**（见2.2节）：Stream操作中大量使用Lambda表达式
- 与**泛型**（见3.3节）：集合框架是泛型的主要应用场景

---

## 1.4 Stream API基础用法

### ❓ 面试题：请说明Stream API的三大组成部分（创建、中间操作、终端操作），并结合商品管理项目的实际代码说明filter/map/flatMap/collect/groupingBy的用法。

### 🎯 考察点
1. Stream的惰性求值特性（中间操作不执行，终端操作触发）
2. filter/map/flatMap/collect/groupingBy的语义理解
3. 链式编程风格的理解
4. 与传统的for循环相比的优势
5. 收集器（Collector）的组合使用

### 📖 源码印证

**filter + map + collect：基本过滤和映射**

```java
// 文件：mall-exercise/.../collection/BatchDataProcessor.java:41-44
// partitioningBy：按条件分区，本质是特殊的filter + 分组
return skuList.stream()
    .collect(Collectors.partitioningBy(
        sku -> sku.getPrice() > threshold   // 条件→ true/false两组
    ));
```

**groupingBy：分组聚合（核心操作）**

```java
// 文件：mall-exercise/.../collection/CategoryTreeBuilder.java:34-35
Map<Integer, List<Category>> parentMap = allCategories.stream()
    .collect(Collectors.groupingBy(Category::getParentId));
// 按parentId分组，将扁平列表转化为Map结构
// 等价于传统写法：Map<Integer, List<Category>> map = new HashMap<>();
// for (Category c : allCategories) {
//     map.computeIfAbsent(c.getParentId(), k -> new ArrayList<>()).add(c);
// }
```

**groupingBy + mapping + toSet/toList：组合收集器**

```java
// 文件：mall-exercise/.../collection/ProductAttributeAggregator.java:39-45
return attributeValues.stream()
    .collect(Collectors.groupingBy(
        SaleAttributeValue::getAttributeName,          // 外层分组键
        Collectors.mapping(
            SaleAttributeValue::getAttributeValue,     // 提取属性值
            Collectors.toList()                         // 收集为List
        )
    ));
```

**groupingBy + collectingAndThen：分组后二次处理**

```java
// 文件：mall-exercise/.../collection/BatchDataProcessor.java:59-78
return skuList.stream()
    .collect(Collectors.groupingBy(
        SkuData::getBrandName,
        Collectors.collectingAndThen(
            Collectors.toList(),
            list -> {                                    // 对分组结果再次处理
                BrandStatistics stats = new BrandStatistics();
                stats.setBrandName(list.get(0).getBrandName());
                stats.setCount(list.size());
                stats.setTotalPrice(list.stream().mapToDouble(SkuData::getPrice).sum());
                stats.setAvgPrice(stats.getTotalPrice() / stats.getCount());
                return stats;
            }
        )
    ));
```

**flatMap：多数据源合并**

```java
// 文件：mall-exercise/.../collection/ProductDeduplicator.java:88-89
return Arrays.stream(sources)
    .flatMap(List::stream)  // 将多个List<SkuProduct>扁平化为一个流
    .collect(Collectors.toMap(...));
```

### 💡 解答思路

从第一性原理出发，Stream API的本质是**将数据处理抽象为数据流上的操作管道**：

传统for循环的问题在于，它混合了**"遍历什么"**和**"做什么"**两个关注点。Stream API通过将操作分为**中间操作**（Intermediate）和**终端操作**（Terminal），实现了**声明式编程**——你只声明"做什么"，不关心"怎么遍历"。

**惰性求值**是理解Stream的关键：中间操作（filter、map、groupingBy）不会立即执行，它们只是构建了一个操作链。只有当终端操作（collect、forEach、reduce）被调用时，整个操作链才会被触发执行。这种设计允许Stream进行**优化**——比如filter和map可以合并成一次遍历，而不需要先过滤完再遍历映射。

**Collector**是Stream的终端操作核心，它将流中的元素"收集"到目标容器中。`Collectors.groupingBy`是最常用的收集器，它将流中的元素按某个键分组，相当于SQL中的GROUP BY。在`CategoryTreeBuilder`中，通过`groupingBy(Category::getParentId)`将扁平列表转化为父子映射，这是Stream声明式编程的典型应用——一行代码替代了传统for循环的5-6行代码。

### 📊 举一反三
- **变体问题**：Stream的并行流（parallelStream）是如何实现的？与普通for循环在多线程场景下的性能差异？
- **变体问题**：Stream的collect方法与reduce方法有什么区别？分别适合什么场景？
- **变体问题**：自定义Collector如何实现？能否实现一个`Collectors.toMap`的替代方案？
- **变体问题**：Stream的Spliterator原理是什么？它与Iterator有什么区别？

### 🔗 关联
- 与**集合框架**（见1.3节）：Stream是操作集合数据的现代方式
- 与**Lambda表达式**（见2.2节）：Stream操作依赖Lambda表达式作为行为参数
- 与**函数式编程**（见3.4节）：Stream是函数式编程在Java中的核心实践

---

# 2. 进阶篇（深入原理）

## 2.1 集合底层数据结构分析

### ❓ 面试题：以`CategoryTreeBuilder`中使用的`HashMap`和`Collectors.groupingBy`为例，说明HashMap的底层数据结构（数组+链表+红黑树）以及groupingBy在底层的实现原理。

### 🎯 考察点
1. HashMap的哈希算法和寻址过程
2. 链表转红黑树的阈值设计（TREEIFY_THRESHOLD=8）及其原因
3. 扩容机制（resize）和负载因子（0.75）的设计权衡
4. groupingBy的底层收集器实现
5. 哈希冲突的解决方案（拉链法 vs 开放地址法）

### 📖 源码印证

**HashMap的底层存储结构（数组+链表+红黑树）**

```java
// 对应：mall-exercise/.../collection/CategoryTreeBuilder.java:34-35
Map<Integer, List<Category>> parentMap = allCategories.stream()
    .collect(Collectors.groupingBy(Category::getParentId));
// 底层存储：Node<K,V>[] table
// static class Node<K,V> {
//     final int hash;
//     final K key;
//     V value;
//     Node<K,V> next;  // 链表解决哈希冲突
// }
// 当链表长度 >= TREEIFY_THRESHOLD(8) 且数组长度 >= 64 时，转为红黑树：
// static final class TreeNode<K,V> extends LinkedHashMap.Entry<K,V> {
//     TreeNode<K,V> parent;
//     TreeNode<K,V> left;
//     TreeNode<K,V> right;
//     TreeNode<K,V> prev;  // 方便遍历
//     boolean red;
// }
```

**groupingBy底层实现**

```java
// 对应：ProductAttributeAggregator.java:39-45
// groupingBy底层调用的是Collectors.groupingBy(classifier, HashMap::new, toList())
// 1. classifier：提取分组键（Category::getParentId）
// 2. mapFactory：创建Map实例（默认HashMap）
// 3. downstream：下游收集器（默认toList()）
// 实际执行流程：
//    - 遍历流元素
//    - 对每个元素应用classifier获取分组键
//    - 按分组键在Map中查找或创建列表
//    - 将元素添加到对应列表中
// 本质上等价于：
//    Map<K, List<T>> map = new HashMap<>();
//    for (T element : stream) {
//        K key = classifier.apply(element);
//        map.computeIfAbsent(key, k -> new ArrayList<>()).add(element);
//    }
```

### 💡 解答思路

从第一性原理出发，HashMap要解决的核心问题是：**如何在海量数据中实现O(1)级别的查找**？

数组的查找是O(1)（通过下标），但插入和删除需要移动元素。链表的插入和删除是O(1)，但查找是O(n)。HashMap结合了两者的优点：**通过哈希函数将key映射到数组下标，用链表（或红黑树）解决哈希冲突**。

**哈希算法**：key的hashCode()经过高16位与低16位异或（扰动函数）后，再与数组长度-1进行与运算，得到数组下标。扰动函数的目的是让高16位也参与寻址，减少哈希碰撞概率。

**链表转红黑树的阈值设计为8**，源于泊松分布的概率计算：在随机哈希函数下，链表长度达到8的概率约为0.00000006，几乎不可能发生。这意味着正常情况下链表长度不会超过8，转红黑树是为了应对极端情况下的哈希碰撞攻击。

**负载因子0.75**是时间和空间的权衡：负载因子越大（如1.0），空间利用率越高，但哈希冲突概率增大，查询效率降低；负载因子越小（如0.5），查询效率越高，但空间浪费严重。0.75是经过大量实验得出的平衡点。

**groupingBy的本质**是遍历流元素，应用分类函数获取键，然后按键将元素添加到Map相应位置的列表中。它与手动for循环的核心区别在于：Stream的groupingBy是**声明式**的，表达的是"做什么"（按什么分组），而非"怎么做"（如何遍历、如何判断、如何添加）。

### 📊 举一反三
- **变体问题**：ConcurrentHashMap的底层实现与HashMap有什么区别？如何保证线程安全？
- **变体问题**：为什么HashMap的数组长度必须是2的n次幂？
- **变体问题**：HashMap在JDK 7和JDK 8中的实现有什么不同？为什么JDK 8改用尾插法？
- **变体问题**：LinkedHashMap如何保持插入顺序？在`SkuPriceStatistics`中为什么使用`LinkedHashMap`？

### 🔗 关联
- 与**Stream API**（见1.4节）：groupingBy是Stream的核心收集器之一
- 与**HashSet**（见1.3节）：HashSet底层就是HashMap
- 与**ConcurrentHashMap**（见2.1节进阶）：HashMap的线程安全版本

---

## 2.2 Stream API与Lambda原理

### ❓ 面试题：Stream API中的Lambda表达式是如何工作的？以`BatchDataProcessor`中`sku -> sku.getPrice() > threshold`为例，说明Lambda表达式的本质和编译过程。

### 🎯 考察点
1. Lambda表达式的本质是函数式接口的实例
2. 函数式接口（@FunctionalInterface）的概念
3. Lambda的编译过程（invokedynamic指令）
4. 变量捕获（Variable Capture）的规则
5. 方法引用（Method Reference）的几种形式

### 📖 源码印证

**Lambda表达式作为函数式接口实例**

```java
// 文件：mall-exercise/.../collection/BatchDataProcessor.java:42-44
Map<Boolean, List<SkuData>> priceMap = skuList.stream()
    .collect(Collectors.partitioningBy(
        sku -> sku.getPrice() > threshold  // Lambda: 实现Predicate<SkuData>
    ));
// partitioningBy 接收 Predicate<? super T> predicate
// @FunctionalInterface
// public interface Predicate<T> {
//     boolean test(T t);  // 唯一抽象方法
// }
// Lambda sku -> sku.getPrice() > threshold 等价于匿名内部类：
// new Predicate<SkuData>() {
//     @Override
//     public boolean test(SkuData sku) {
//         return sku.getPrice() > threshold;
//     }
// }
```

**方法引用：Lambda的简化写法**

```java
// 文件：mall-exercise/.../collection/CategoryTreeBuilder.java:35
Map<Integer, List<Category>> parentMap = allCategories.stream()
    .collect(Collectors.groupingBy(Category::getParentId));
// Category::getParentId 是 sku -> sku.getParentId() 的方法引用形式
// 方法引用类型：对象::实例方法（Category::getParentId）
```

**函数式接口在模板方法中的应用**

```java
// 文件：cmcc-business-service/.../packagebase/ServicePackage.java:124-143
@FunctionalInterface
protected interface UsageSetter {
    void set(int value);
}

@FunctionalInterface
protected interface BalanceSetter {
    void set(double value);
}

@FunctionalInterface
protected interface ConsumSetter {
    void set(double value);
}
// 在 TalkPackage.call() 中：
// card::setRealTalkTime 是对 UsageSetter.set(int) 的方法引用
// card::setBalance 是对 BalanceSetter.set(double) 的方法引用
```

### 💡 解答思路

从第一性原理出发，Lambda表达式的本质是**将行为作为数据传递**。

在传统的面向对象编程中，行为被封装在对象的方法中，要传递行为必须先创建对象。Lambda表达式打破了这种限制，允许将一段代码直接作为参数传递给方法。

**编译过程**：Lambda表达式并不像匿名内部类那样在编译时生成一个独立的class文件。Java编译器将Lambda表达式转换为`invokedynamic`指令，在运行时通过`LambdaMetafactory`动态生成函数式接口的实现。这种设计带来了性能优势：
- 匿名内部类每次调用都创建一个新实例
- Lambda表达式在首次调用时生成一个常量引用，后续调用复用该引用

**变量捕获**：Lambda表达式可以访问外部的`threshold`变量，但要求该变量必须是"事实最终"的（effectively final）。这是因为Lambda表达式在底层是作为独立的方法实现的，如果外部变量可能被修改，会导致并发安全问题。

### 📊 举一反三
- **变体问题**：Lambda表达式和匿名内部类在性能上有什么区别？为什么Lambda更优？
- **变体问题**：什么是"变量捕获"？为什么Lambda要求外部变量是effectively final的？
- **变体问题**：方法引用有几种类型？`Category::getParentId`、`this::method`、`ClassName::new`分别是什么？

### 🔗 关联
- 与**函数式接口**（见3.4节）：`@FunctionalInterface`注解的作用
- 与**Stream API**（见1.4节）：Lambda是Stream操作的行为参数
- 与**模板方法模式**（见1.2节）：`ServicePackage`中的函数式接口实现行为参数化

---

## 2.3 反射机制在框架中的应用

### ❓ 面试题：请结合`BeanConverter`和`DynamicSqlBuilder`两个类的实现，说明反射机制在框架开发中的核心作用，以及`setAccessible(true)`对封装的影响。

### 🎯 考察点
1. 反射的Class对象获取方式（三种方法）
2. 反射的核心API：Field、Method、Constructor
3. setAccessible打破封装的原则和风险
4. 反射在ORM框架（如MyBatis-Plus）中的应用
5. 反射的性能开销和优化手段

### 📖 源码印证

**BeanConverter：反射实现通用对象复制**

```java
// 文件：mall-exercise/.../reflection/BeanConverter.java:25-71
public static <T> T copy(Object source, Class<T> targetClass) {
    // 1. 创建目标对象实例
    T target = targetClass.getDeclaredConstructor().newInstance();

    // 2. 获取源对象所有字段
    Field[] sourceFields = source.getClass().getDeclaredFields();

    // 3. 遍历字段，同名同类型复制
    for (Field sourceField : sourceFields) {
        sourceField.setAccessible(true);    // 打破封装
        String fieldName = sourceField.getName();
        Field targetField = targetClass.getDeclaredField(fieldName);
        targetField.setAccessible(true);    // 打破封装
        Object value = sourceField.get(source);
        targetField.set(target, value);     // 字段值复制
    }
    return target;
}
```

**DynamicSqlBuilder：反射读取注解，动态生成SQL**

```java
// 文件：mall-exercise/.../reflection/DynamicSqlBuilder.java:25-34
public static String getTableName(Class<?> entityClass) {
    // 读取类上的@TableName注解
    TableName tableName = entityClass.getAnnotation(TableName.class);
    if (tableName != null && !tableName.value().isEmpty()) {
        return tableName.value();
    }
    // 默认：类名转下划线
    return camelToUnderscore(entityClass.getSimpleName());
}

// 字段级注解读取
private static String getColumnName(Field field) {
    // 优先@TableField，其次@TableId，最后驼峰转下划线
    TableField tableField = field.getAnnotation(TableField.class);
    if (tableField != null && !tableField.value().isEmpty()) {
        return tableField.value();
    }
    TableId tableId = field.getAnnotation(TableId.class);
    if (tableId != null && !tableId.value().isEmpty()) {
        return tableId.value();
    }
    return camelToUnderscore(field.getName());
}
```

**DynamicSqlBuilder：动态生成INSERT语句**

```java
// 文件：mall-exercise/.../reflection/DynamicSqlBuilder.java:113-155
public static String buildInsertSql(Object entity) {
    // 遍历所有字段，读取值，拼接SQL
    for (Field field : fields) {
        field.setAccessible(true);
        Object value = field.get(entity);
        if (value != null) {
            if (value instanceof String) {
                values.add("'" + value + "'");  // 字符串加引号
            } else {
                values.add(String.valueOf(value));
            }
        }
    }
    return String.format("INSERT INTO %s (%s) VALUES (%s)",
            tableName, String.join(", ", columns), String.join(", ", values));
}
```

### 💡 解答思路

从第一性原理出发，反射机制的核心作用是**在运行时获取和操作类的元信息**。

在编译时，Java编译器将类型信息写入class文件中，但JVM在运行时加载这些信息后，通常不提供访问这些元信息的途径。反射通过`Class`对象作为入口，提供了在运行时获取类结构（字段、方法、构造器、注解）并操作它们的能力。

**为什么框架需要反射？** 因为框架需要在**不知道具体类**的情况下操作对象。`BeanConverter.copy()`可以转换任意两个同名字段的DTO对象，调用者不需要编写任何转换代码——这就是反射的价值。`DynamicSqlBuilder`可以读取任意实体类的注解生成SQL语句，开发者只需在实体类上添加MyBatis-Plus的注解，SQL生成逻辑完全通用。

**`setAccessible(true)`的作用**是绕过Java语言的访问控制检查。在默认情况下，私有字段无法通过反射访问。`setAccessible(true)`将字段的`accessible`标志设为true，JVM将跳过访问权限检查。这是一种"权限提升"操作，需要谨慎使用——它破坏了封装性，可能导致数据被不恰当地修改。

**反射的性能开销**主要来自三个方面：
1. 类型检查：反射调用时JVM需要动态检查方法/字段是否存在
2. 装箱拆箱：基本类型需要通过包装类传递
3. 方法查找：`getMethod()`、`getDeclaredField()`需要遍历类的方法/字段列表

优化手段包括：缓存`Method`/`Field`对象（避免重复查找）、使用`setAccessible(true)`（跳过安全检查）、使用`MethodHandles`（JDK 7+，性能更优）。

### 📊 举一反三
- **变体问题**：`Class.forName()`和`ClassLoader.loadClass()`有什么区别？
- **变体问题**：getFields()和getDeclaredFields()有什么区别？为什么在框架中通常使用后者？
- **变体问题**：如何通过反射调用私有方法？`setAccessible(true)`对安全性有什么影响？
- **变体问题**：Spring框架中是如何使用反射来实现DI（依赖注入）的？

### 🔗 关联
- 与**动态代理**（见2.4节）：动态代理底层依赖反射的`Proxy.newProxyInstance()`
- 与**自定义注解**（见3.2节）：注解必须通过反射读取
- 与**封装**（见1.1节）：反射的setAccessible是对封装的逆向操作

---

## 2.4 集合去重/排序/分组实战

### ❓ 面试题：请分析`ProductDeduplicator`中三种去重策略（简单去重、合并去重、多数据源合并）的设计思路，并说明`Collectors.toMap`的合并函数（mergeFunction）在其中的作用。

### 🎯 考察点
1. 去重策略的选择：保留第一个 vs 合并 vs 覆盖
2. toMap的四个参数含义（keyMapper, valueMapper, mergeFunction, mapSupplier）
3. flatMap在多数据源合并中的应用
4. 不可变集合与可变集合的取舍（HashSet的复制）
5. 对Stream API组合使用的能力

### 📖 源码印证

**简单去重：保留第一个**

```java
// 文件：mall-exercise/.../collection/ProductDeduplicator.java:30-39
return skuList.stream()
    .collect(Collectors.toMap(
        SkuProduct::getId,                    // keyMapper：提取ID作为键
        sku -> sku,                            // valueMapper：值为商品本身
        (existing, replacement) -> existing,   // mergeFunction：保留第一个
        LinkedHashMap::new                     // mapSupplier：保持插入顺序
    ))
    .values().stream()
    .collect(Collectors.toList());
```

**合并去重：合并标签**

```java
// 文件：mall-exercise/.../collection/ProductDeduplicator.java:53-71
return skuList.stream()
    .collect(Collectors.toMap(
        SkuProduct::getId,
        sku -> new SkuProduct(
            sku.getId(), sku.getSkuName(), sku.getPrice(),
            new HashSet<>(sku.getTags())  // 复制标签集合，保护原始数据
        ),
        (existing, replacement) -> {
            existing.getTags().addAll(replacement.getTags());  // 合并标签
            return existing;
        },
        LinkedHashMap::new
    ))
    .values().stream()
    .collect(Collectors.toList());
```

**多数据源合并：flatMap + 合并**

```java
// 文件：mall-exercise/.../collection/ProductDeduplicator.java:82-111
return Arrays.stream(sources)
    .flatMap(List::stream)                    // 扁平化多个数据源
    .collect(Collectors.toMap(
        SkuProduct::getId,
        sku -> new SkuProduct(..., new HashSet<>(sku.getTags())),
        (existing, replacement) -> {
            existing.getTags().addAll(replacement.getTags());
            if (replacement.getPrice() < existing.getPrice()) {
                existing.setPrice(replacement.getPrice());  // 取较低价格
            }
            return existing;
        },
        LinkedHashMap::new
    ))
    .values().stream()
    .collect(Collectors.toList());
```

### 💡 解答思路

从第一性原理出发，去重的本质是**确定"唯一性"的判定标准**以及**冲突时的合并策略**。

**唯一性判定**：在`ProductDeduplicator`中，通过`SkuProduct::getId`作为Map的key来判定唯一性。这不是唯一的去重方式——也可以基于多个字段的组合（如品牌+规格）来判定。

**合并策略**是去重设计的核心。三种策略对应不同的业务需求：
1. **保留第一个**（简单去重）：适用于数据源可靠，重复只是偶然错误的情况
2. **合并标签**（合并去重）：适用于多数据源各有部分信息，需要汇总的场景
3. **取较低价格+合并标签**（多数据源合并）：适用于价格策略需要最优化的场景

**为什么需要复制HashSet？** 在合并去重中，`new HashSet<>(sku.getTags())`创建了一个新的HashSet来复制原始标签。如果不复制，直接使用原始引用，后续的`addAll`操作会修改原始数据——这违背了函数式编程的"不变性"原则，可能导致调用方数据被意外修改。

**`Collectors.toMap`的四个参数**是Stream API灵活性的体现：
- `keyMapper`：提取键的规则
- `valueMapper`：提取值的规则
- `mergeFunction`：键冲突时的合并策略
- `mapSupplier`：指定Map的实现类型（如LinkedHashMap保持顺序）

### 📊 举一反三
- **变体问题**：Stream的distinct()去重和Collectors.toMap去重有什么区别？distinct()基于什么判断相等？
- **变体问题**：如果需要对多个字段组合去重，应该如何实现？能否用Collectors.toMap实现？
- **变体问题**：HashSet的addAll()和add()在去重中的行为有什么不同？
- **变体问题**：如果数据量很大（百万级），使用Stream去重和传统的for循环+Set去重哪个性能更好？

### 🔗 关联
- 与**Stream API**（见1.4节）：去重是Stream的典型应用场景
- 与**HashMap底层原理**（见2.1节）：toMap底层依赖HashMap的键唯一性
- 与**函数式编程**（见3.4节）：不变性（Immutability）是函数式编程的核心原则

---

# 3. 高级篇（架构设计）

## 3.1 自定义集合工具类设计

### ❓ 面试题：以`CategoryTreeBuilder`为例，说明如何设计一个通用的树形结构构建工具类？需要考虑哪些扩展点和边界条件？

### 🎯 考察点
1. 泛型设计：如何让树形构建器支持任意类型
2. 递归与迭代：递归构建的优缺点及替代方案
3. 函数式接口在工具类设计中的应用
4. 空集合与空指针的处理
5. 性能优化：Map分组避免N+1查询

### 📖 源码印证

**当前实现：针对Category的特定树构建**

```java
// 文件：mall-exercise/.../collection/CategoryTreeBuilder.java:27-44
public List<CategoryTreeDTO> buildTree(List<Category> allCategories) {
    // 1. 空值保护
    if (allCategories == null || allCategories.isEmpty()) {
        return new ArrayList<>();
    }

    // 2. 按parentId分组，建立父→子映射
    Map<Integer, List<Category>> parentMap = allCategories.stream()
        .collect(Collectors.groupingBy(Category::getParentId));

    // 3. 找到根节点
    List<Category> rootCategories = parentMap.getOrDefault(0, new ArrayList<>());

    // 4. 递归构建
    return rootCategories.stream()
        .map(root -> buildTreeNode(root, parentMap))
        .collect(Collectors.toList());
}
```

**通用树形构建器设计思路**

```java
// 通用化设计的关键点：
// 1. 使用泛型 <T>，而非固定Category
// 2. 通过函数式接口提取ID和parentId
// 3. 通过Function<T, R>提取节点转换逻辑
public class GenericTreeBuilder<T, R> {
    // 需要注入的函数：
    // - Function<T, ?> getId       → 提取节点ID
    // - Function<T, ?> getParentId → 提取父节点ID
    // - Function<T, R> converter   → 节点类型转换
    // - ? rootValue                → 根节点标识
}
```

### 💡 解答思路

从第一性原理出发，设计通用工具类的核心是**识别不变的部分和可变的部分**。

**不变的部分**是算法骨架：按parentId分组、找根节点、递归构建子节点——这个流程在任何树形结构中都一样。

**可变的部分**是具体的业务逻辑：节点ID的提取方式、父节点ID的提取方式、DTO的转换方式、根节点的判定条件。

设计通用工具类时，可变的部分通过**函数式接口**注入：

```java
public class GenericTreeBuilder<T, R> {
    public List<R> buildTree(List<T> allNodes,
                             Function<T, ?> idExtractor,
                             Function<T, ?> parentIdExtractor,
                             Function<T, R> converter,
                             Object rootValue) {
        // 1. Map分组
        Map<Object, List<T>> groupMap = allNodes.stream()
            .collect(Collectors.groupingBy(parentIdExtractor));

        // 2. 找根节点
        List<T> roots = allNodes.stream()
            .filter(n -> Objects.equals(parentIdExtractor.apply(n), rootValue))
            .collect(Collectors.toList());

        // 3. 递归构建
        return roots.stream()
            .map(root -> buildNode(root, groupMap, idExtractor, converter))
            .collect(Collectors.toList());
    }
}
```

**边界条件处理**：
- 空列表：返回空列表，而非null
- 循环引用：需要设置递归深度限制或用Set记录已访问节点
- 根节点不存在：返回空列表
- 大数据量：递归可能导致栈溢出，可改用栈+迭代方式

### 📊 举一反三
- **变体问题**：递归构建树形结构在数据量很大时会出现什么问题？如何用迭代方式替代递归？
- **变体问题**：如果分类数据中存在循环引用（A的父节点是B，B的父节点是A），如何检测和处理？
- **变体问题**：如何实现一颗多根树（森林）的构建？与单根树有什么区别？
- **变体问题**：树形结构的扁平化（将树转为列表）如何实现？与构建树是互逆操作吗？

### 🔗 关联
- 与**泛型**（见3.3节）：通用工具类设计依赖泛型
- 与**函数式接口**（见3.4节）：通过函数式接口实现策略注入
- 与**递归算法**：树的构建天然适合递归实现

---

## 3.2 反射在ORM框架中的设计

### ❓ 面试题：请结合`DynamicSqlBuilder`和`ValidationFramework`，说明如何利用反射和注解设计一个简易ORM框架？如果让你设计一个类似于MyBatis-Plus的通用Mapper，你会如何设计？

### 🎯 考察点
1. 注解定义与反射读取的完整流程
2. 动态SQL生成的策略模式
3. 类型转换与兼容性处理
4. 缓存优化：反射元信息的缓存
5. ORM框架的CRUD通用设计思路

### 📖 源码印证

**自定义注解定义**

```java
// 文件：mall-exercise/.../reflection/ValidationFramework.java:23-60
@Retention(RetentionPolicy.RUNTIME)   // 运行时保留，反射可读取
@Target(ElementType.FIELD)            // 注解目标：字段
public @interface NotNull {
    String message() default "字段不能为空";
}

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Length {
    int min() default 0;
    int max() default Integer.MAX_VALUE;
    String message() default "字段长度不符合要求";
}

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Range {
    double min() default Double.MIN_VALUE;
    double max() default Double.MAX_VALUE;
    String message() default "数值不在有效范围内";
}
```

**反射读取注解进行验证**

```java
// 文件：mall-exercise/.../reflection/ValidationFramework.java:93-127
public static ValidationResult validate(Object object) {
    ValidationResult result = new ValidationResult();
    Class<?> clazz = object.getClass();
    Field[] fields = clazz.getDeclaredFields();

    for (Field field : fields) {
        field.setAccessible(true);
        Object value = field.get(object);

        // 依次验证各注解
        validateNotNull(field, value, result);   // 非空验证
        validateLength(field, value, result);    // 长度验证
        validateRange(field, value, result);     // 范围验证
        validatePattern(field, value, result);   // 正则验证
    }
    return result;
}

private static void validateNotNull(Field field, Object value, ValidationResult result) {
    NotNull notNull = field.getAnnotation(NotNull.class);
    if (notNull != null && value == null) {
        result.addError(field.getName() + ": " + notNull.message());
    }
}
```

**动态SQL生成：读取MyBatis-Plus注解**

```java
// 文件：mall-exercise/.../reflection/DynamicSqlBuilder.java:25-34
public static String getTableName(Class<?> entityClass) {
    TableName tableName = entityClass.getAnnotation(TableName.class);
    if (tableName != null && !tableName.value().isEmpty()) {
        return tableName.value();
    }
    return camelToUnderscore(entityClass.getSimpleName());
}

// 文件：mall-exercise/.../entity/Category.java:24-25
@TableName("category")
public class Category implements Serializable {
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Integer id;

    @TableField("name")
    private String name;

    @TableField("parent_id")
    private Integer parentId;
}
```

### 💡 解答思路

从第一性原理出发，ORM框架的核心是**解决对象模型与关系模型之间的"阻抗不匹配"**。

Java是面向对象的，数据库是关系型的。一个Java对象由字段、方法、继承关系构成，但数据库表由行、列、主外键构成。ORM框架通过**元数据映射**来解决这个差异。

**注解**是Java 5引入的元数据机制，它允许在代码中嵌入结构化的元信息。`@TableName("category")`告诉框架：`Category`类对应数据库的`category`表。`@TableId("id")`告诉框架：`id`字段是主键。

**反射**是读取这些元数据的手段。`DynamicSqlBuilder`通过`entityClass.getAnnotation(TableName.class)`读取类上的注解，通过`entityClass.getDeclaredFields()`获取所有字段，通过`field.getAnnotation(TableField.class)`读取字段上的注解——这些操作都是在运行时完成的，不依赖编译器。

**通用Mapper设计**的关键是抽取CRUD操作的共性：
- **INSERT**：遍历所有非空字段，读取注解获取列名，拼接VALUES
- **SELECT**：读取所有字段注解获取列名，拼接SELECT...FROM
- **UPDATE**：遍历非空字段，读取主键注解作为WHERE条件
- **DELETE**：根据主键值拼接DELETE语句

**缓存优化**：反射操作（如`getDeclaredFields()`、`getAnnotation()`）是昂贵的，因为它需要遍历类的内部数据结构。在真正的ORM框架中，这些元信息会被缓存起来——首次查询时解析并缓存，后续操作直接使用缓存。这就是为什么MyBatis-Plus在启动时会扫描并缓存所有实体类的映射信息。

### 📊 举一反三
- **变体问题**：MyBatis-Plus的`@TableField(exist = false)`是如何实现的？如果字段在Java中存在但数据库中没有对应列，应该如何处理？
- **变体问题**：`@Retention(RetentionPolicy.RUNTIME)`和`RetentionPolicy.CLASS`、`RetentionPolicy.SOURCE`有什么区别？为什么框架注解必须使用RUNTIME？
- **变体问题**：如果实体类中字段类型与数据库字段类型不匹配（如Java的LocalDateTime与数据库的datetime），应该如何做类型转换？
- **变体问题**：Spring Data JPA和MyBatis-Plus在ORM设计上有什么本质区别？

### 🔗 关联
- 与**反射机制**（见2.3节）：ORM框架广泛使用反射
- 与**自定义注解**（见3.2节）：注解是ORM框架的元数据载体
- 与**动态代理**（见3.2节扩展）：MyBatis的Mapper接口通过动态代理实现

---

## 3.3 泛型与类型擦除

### ❓ 面试题：请结合`BatchDataProcessor.processInBatch`和`BeanConverter.copy`的泛型设计，说明Java泛型的原理、类型擦除的影响以及泛型在框架设计中的最佳实践。

### 🎯 考察点
1. 泛型擦除（Type Erasure）的机制
2. 泛型方法的设计模式
3. 桥接方法的生成
4. 泛型通配符（? extends T / ? super T）的使用场景
5. 泛型在框架设计中的价值

### 📖 源码印证

**泛型方法：类型参数化**

```java
// 文件：mall-exercise/.../collection/BatchDataProcessor.java:88-108
public <T> List<T> processInBatch(
        List<SkuData> skuList,
        Function<List<SkuData>, List<T>> processor) {
    // <T> 声明类型参数，T在方法签名中作为返回值类型
    // 调用方无需强制类型转换，编译器自动推断类型
    // 例如：List<String> result = processor.processInBatch(list, p -> ...)
}
```

**泛型在工具类中的应用**

```java
// 文件：mall-exercise/.../reflection/BeanConverter.java:25-26
public static <T> T copy(Object source, Class<T> targetClass) {
    // 通过Class<T>参数提供类型信息，绕过类型擦除
    // 因为在运行时，T 被擦除为 Object，无法直接创建 T 的实例
    // 所以必须传入 targetClass.getDeclaredConstructor().newInstance()
}

// 文件：mall-exercise/.../reflection/BeanConverter.java:81-92
public static <S, T> List<T> copyList(List<S> sourceList, Class<T> targetClass) {
    // 多个类型参数：<S, T>
    // S 源类型，T 目标类型
    List<T> targetList = new ArrayList<T>();
    for (S source : sourceList) {
        targetList.add(copy(source, targetClass));
    }
    return targetList;
}
```

**泛型通配符在框架中的应用**

```java
// 文件：mall-exercise/.../collection/ProductDeduplicator.java:82-111
@SafeVarargs
public final List<SkuProduct> mergeMultipleSources(List<SkuProduct>... sources) {
    // 变长参数 + 泛型：@SafeVarargs 抑制堆污染警告
    // 因为变长参数在运行时会被转换为数组，而泛型数组创建是不安全的
}
```

### 💡 解答思路

从第一性原理出发，泛型的核心作用是**在编译期提供类型安全保障，避免运行时强制类型转换**。

**类型擦除**是Java泛型的实现方式：在编译时，泛型信息被用于类型检查，但在编译后的字节码中，泛型类型参数被擦除为它的上界（如果没有指定上界，则擦除为Object）。这意味着：
- `List<String>`在运行时和`List<Object>`是同一个类
- 无法在运行时获取泛型类型参数（除非通过反射获取Signature属性）
- 无法创建泛型数组（`new T[]`不合法）
- 无法使用`instanceof`判断泛型类型

**为什么Java采用类型擦除而非具体化（Reified）？** 这是为了兼容旧版本。Java 5之前没有泛型，如果采用具体化，所有使用了原始类型（Raw Type）的旧代码都无法运行。类型擦除让泛型只存在于编译期，运行时与旧代码完全兼容。

**绕过类型擦除的技巧**：在`BeanConverter`中，泛型`T`在运行时被擦除为`Object`，无法直接`new T()`。解决方案是传入`Class<T> targetClass`参数，通过`targetClass.getDeclaredConstructor().newInstance()`创建实例——这就是框架设计中常见的"类型令牌"（Type Token）模式。

**泛型通配符**：`? extends T`（生产者，只读）和`? super T`（消费者，只写）遵循PECS原则（Producer Extends, Consumer Super）。在框架设计中，通配符提供了更灵活的API——比如`Function<List<SkuData>, List<T>>`中的`T`可以是任意类型，这使得`processInBatch`可以处理任意类型的转换结果。

### 📊 举一反三
- **变体问题**：什么是"堆污染"（Heap Pollution）？`@SafeVarargs`注解的作用是什么？
- **变体问题**：Java的泛型为什么不支持基本类型（如`List<int>`）？未来会支持吗？
- **变体问题**：什么是"桥接方法"（Bridge Method）？泛型擦除后为什么需要桥接方法？
- **变体问题**：Kotlin的泛型与Java的泛型有什么区别？Kotlin的`reified`关键字解决了什么问题？

### 🔗 关联
- 与**集合框架**（见1.3节）：集合框架是泛型最主要的应用场景
- 与**反射机制**（见2.3节）：反射可以获取泛型信息（通过ParameterizedType）
- 与**Stream API**（见1.4节）：Stream的操作大量使用泛型

---

## 3.4 函数式编程思维

### ❓ 面试题：请结合`ServicePackage`中`consume`方法的函数式接口参数设计，以及`BatchDataProcessor`中`Function`和`Consumer`的使用，说明函数式编程思维在Java项目中的应用价值。

### 🎯 考察点
1. 行为参数化（Behavior Parameterization）的概念
2. 函数式接口的四种分类（Consumer/Supplier/Function/Predicate）
3. 函数组合（Function Composition）的技巧
4. 不变性（Immutability）与副作用管理
5. 函数式风格与命令式风格的对比

### 📖 源码印证

**行为参数化：函数式接口作为方法参数**

```java
// 文件：cmcc-business-service/.../packagebase/ServicePackage.java:82-119
protected void consume(int usage, int packageLimit, double overPrice,
                      MobileCard card,
                      int currentUsage,
                      UsageSetter usageSetter,      // 设置使用量
                      BalanceSetter balanceSetter,  // 设置余额
                      ConsumSetter consumSetter) {  // 设置消费金额
    // 通用计费流程
    for (int i = 0; i < usage; i++) {
        if (tempUsage < packageLimit) {
            tempUsage++;  // 套餐内
        } else {
            // 超额扣费
            balanceSetter.set(card.getBalance() - overPrice);
            consumSetter.set(card.getConsumAmount() + overPrice);
        }
    }
    usageSetter.set(tempUsage);
}

// 调用时传入方法引用（行为参数化）
// TalkPackage.call():
consume(time, talkTime, CALL_OVER_PRICE, card,
        card.getRealTalkTime(),
        card::setRealTalkTime,    // 方法引用作为行为参数
        card::setBalance,
        card::setConsumAmount);
```

**Function和Consumer在批量处理中的应用**

```java
// 文件：mall-exercise/.../collection/BatchDataProcessor.java:88-108
// Function：输入List<SkuData>，输出List<T>
public <T> List<T> processInBatch(
        List<SkuData> skuList,
        Function<List<SkuData>, List<T>> processor) {
    // 分批处理，每批调用processor.apply(batch)
    List<T> batchResult = processor.apply(batch);
}

// 文件：mall-exercise/.../collection/BatchDataProcessor.java:116-139
// Consumer：消费SkuData，无返回值
public ProcessResult parallelProcess(
        List<SkuData> skuList,
        Consumer<SkuData> processor) {
    skuList.parallelStream().forEach(sku -> {
        processor.accept(sku);  // 并行处理每个SKU
    });
}
```

**partitioningBy的本质：Predicate函数式接口**

```java
// 文件：mall-exercise/.../collection/BatchDataProcessor.java:41-44
return skuList.stream()
    .collect(Collectors.partitioningBy(
        sku -> sku.getPrice() > threshold  // Predicate<SkuData>
    ));
// Predicate<T>：输入T，输出boolean
// 将行为（比较价格）作为参数传递给partitioningBy
```

### 💡 解答思路

从第一性原理出发，函数式编程的核心思想是**将计算视为函数的求值，而非指令的执行**。

**命令式编程**关注"怎么做"：创建一个变量，循环遍历，判断条件，修改变量——代码描述的是"步骤"。
**函数式编程**关注"做什么"：将数据传入函数，函数返回新数据——代码描述的是"转换"。

**行为参数化**是函数式编程在Java中的核心实践。在`ServicePackage.consume()`中，`UsageSetter`、`BalanceSetter`、`ConsumSetter`这三个函数式接口作为参数传入，使得`consume()`方法将"怎么做"（算法骨架）和"做什么"（具体设置哪个字段）分离开来。`TalkPackage`调用时传入`card::setRealTalkTime`，`NetPackage`调用时传入`card::setRealFlow`——相同的算法，不同的行为。

**函数式接口的四大分类**：
- `Consumer<T>`：消费一个T，无返回值——`processor.accept(sku)`
- `Supplier<T>`：提供（生产）一个T——`() -> new ArrayList<>()`
- `Function<T, R>`：输入T，输出R——`sku -> sku.getPrice() > threshold`
- `Predicate<T>`：输入T，输出boolean——`sku -> sku.getPrice() > threshold`

**不变性（Immutability）**是函数式编程的重要原则。在`ProductDeduplicator.mergeAndDeduplicate()`中，`new HashSet<>(sku.getTags())`创建了标签集合的副本，而不是直接使用原始引用。这避免了函数内部的修改影响到外部数据——函数式编程中，函数不应该有副作用（Side Effect）。

### 📊 举一反三
- **变体问题**：Java中的Optional是如何应用函数式编程思想的？如何避免空指针异常？
- **变体问题**：函数式编程中的"惰性求值"（Lazy Evaluation）在Java中如何实现？Stream的惰性求值有什么好处？
- **变体问题**：Java 8中的CompletableFuture是如何应用函数式编程的？它与回调（Callback）有什么区别？
- **变体问题**：函数式接口和策略模式（Strategy Pattern）有什么关系？能否用Lambda表达式替代策略模式？

### 🔗 关联
- 与**Lambda表达式**（见2.2节）：Lambda是函数式接口的实例
- 与**Stream API**（见1.4节）：Stream是函数式编程在Java中的核心API
- 与**模板方法模式**（见1.2节）：行为参数化是模板方法模式的演进

---

## 3.5 动态代理与AOP设计

### ❓ 面试题：请结合`DataPermissionProxy`的实现，说明JDK动态代理的原理及其在AOP（面向切面编程）中的应用。如果目标类没有实现接口，应该如何使用动态代理？

### 🎯 考察点
1. JDK动态代理的核心原理（InvocationHandler + Proxy）
2. 动态代理与静态代理的区别
3. JDK动态代理 vs CGLIB动态代理的对比
4. AOP的核心概念（切面、连接点、通知、切入点）
5. 代理模式在权限控制、事务管理、日志记录中的应用

### 📖 源码印证

**JDK动态代理实现**

```java
// 文件：mall-exercise/.../reflection/DataPermissionProxy.java:18-52
public class DataPermissionProxy implements InvocationHandler {
    private Object target;        // 被代理对象
    private String currentUser;   // 当前用户

    // 创建代理对象
    @SuppressWarnings("unchecked")
    public static <T> T createProxy(T target, String currentUser) {
        return (T) Proxy.newProxyInstance(
            target.getClass().getClassLoader(),      // 类加载器
            target.getClass().getInterfaces(),        // 接口列表
            new DataPermissionProxy(target, currentUser)  // InvocationHandler
        );
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        // 前置处理：权限校验
        checkPermission(method);

        // 执行原方法
        Object result = method.invoke(target, args);

        // 后置处理：数据脱敏
        result = desensitizeData(result);

        return result;
    }
}
```

**权限校验：读取自定义注解**

```java
// 文件：mall-exercise/.../reflection/DataPermissionProxy.java:57-83
private void checkPermission(Method method) {
    // 检查方法上的权限注解
    PermissionRequired permission = method.getAnnotation(PermissionRequired.class);

    // 如果接口方法上没有注解，检查实现类方法
    if (permission == null) {
        Method targetMethod = target.getClass().getMethod(
            method.getName(), method.getParameterTypes());
        permission = targetMethod.getAnnotation(PermissionRequired.class);
    }

    if (permission != null) {
        String requiredRole = permission.role();
        if (!hasPermission(currentUser, requiredRole)) {
            throw new SecurityException("用户[" + currentUser + "]没有权限");
        }
    }
}
```

**数据脱敏：递归处理对象字段**

```java
// 文件：mall-exercise/.../reflection/DataPermissionProxy.java:97-118
private Object desensitizeData(Object data) {
    // 只处理自定义对象
    if (data instanceof List) {
        List<?> list = (List<?>) data;
        for (Object item : list) {
            desensitizeObject(item);  // 遍历脱敏列表元素
        }
    } else {
        desensitizeObject(data);
    }
    return data;
}

private void desensitizeObject(Object obj) {
    for (Field field : getAllFields(clazz)) {  // 包括父类字段
        Desensitize desensitize = field.getAnnotation(Desensitize.class);
        if (desensitize != null) {
            String maskedValue = maskString((String) value, desensitize.type());
            field.set(obj, maskedValue);
        }
    }
}
```

### 💡 解答思路

从第一性原理出发，动态代理的本质是**在不修改目标对象代码的情况下，为目标对象增加额外的行为**。

**JDK动态代理的原理**：在运行时动态生成一个代理类，该代理类实现了目标对象的所有接口，并将所有方法调用重定向到`InvocationHandler.invoke()`方法。开发者只需在`invoke()`方法中编写增强逻辑（如权限校验、日志记录、事务管理等），无需修改目标对象的代码。

**JDK动态代理的限制**：只能代理实现了接口的类。这是因为`Proxy.newProxyInstance()`生成的代理类继承了`Proxy`类，而Java不支持多继承，所以代理类只能通过实现接口来扩展目标对象的行为。

**对于没有实现接口的类**，需要使用CGLIB（Code Generation Library）或Spring的CGLIB代理。CGLIB通过继承目标类（Enhancer）并重写其方法来实现代理，不需要接口。Spring AOP默认使用JDK动态代理（如果目标实现了接口）或CGLIB代理（如果目标没有实现接口）。

**AOP的核心概念**：
- **切面（Aspect）**：横切关注点的模块化（如权限控制、事务管理）
- **连接点（Join Point）**：程序执行中的某个点（如方法调用）
- **通知（Advice）**：在连接点执行的动作（如`invoke()`中的前置/后置处理）
- **切入点（Pointcut）**：匹配连接点的表达式

在`DataPermissionProxy`中，`invoke()`方法包含了权限校验（前置通知）和数据脱敏（后置通知），而`checkPermission()`中的注解检查相当于切入点匹配逻辑。

### 📊 举一反三
- **变体问题**：JDK动态代理和CGLIB动态代理在性能上有什么区别？Spring AOP中如何选择？
- **变体问题**：动态代理生成的代理类是什么样的？能否通过代码查看代理类的字节码？
- **变体问题**：如果目标方法被final修饰，动态代理还能拦截吗？CGLIB如何处理final方法？
- **变体问题**：Spring AOP中的@Transactional注解是如何通过动态代理实现事务管理的？

### 🔗 关联
- 与**反射机制**（见2.3节）：动态代理底层依赖反射的`Method.invoke()`
- 与**接口设计**（见1.2节）：JDK动态代理要求目标对象实现接口
- 与**自定义注解**（见3.2节）：`@PermissionRequired`和`@Desensitize`通过反射读取

---

# 附录：项目源码路径索引

| 文件 | 路径 |
|------|------|
| ServicePackage | `cmcc-business-service/src/main/java/.../packagebase/ServicePackage.java` |
| TalkPackage | `cmcc-business-service/src/main/java/.../packagebase/impl/TalkPackage.java` |
| NetPackage | `cmcc-business-service/src/main/java/.../packagebase/impl/NetPackage.java` |
| CallService | `cmcc-business-service/src/main/java/.../service/CallService.java` |
| SendService | `cmcc-business-service/src/main/java/.../service/SendService.java` |
| NetService | `cmcc-business-service/src/main/java/.../service/NetService.java` |
| CategoryTreeBuilder | `mall-exercise/src/main/java/.../collection/CategoryTreeBuilder.java` |
| BatchDataProcessor | `mall-exercise/src/main/java/.../collection/BatchDataProcessor.java` |
| ProductDeduplicator | `mall-exercise/src/main/java/.../collection/ProductDeduplicator.java` |
| SkuPriceStatistics | `mall-exercise/src/main/java/.../collection/SkuPriceStatistics.java` |
| ProductAttributeAggregator | `mall-exercise/src/main/java/.../collection/ProductAttributeAggregator.java` |
| BeanConverter | `mall-exercise/src/main/java/.../reflection/BeanConverter.java` |
| DynamicSqlBuilder | `mall-exercise/src/main/java/.../reflection/DynamicSqlBuilder.java` |
| ValidationFramework | `mall-exercise/src/main/java/.../reflection/ValidationFramework.java` |
| DataPermissionProxy | `mall-exercise/src/main/java/.../reflection/DataPermissionProxy.java` |
| Category | `mall-exercise/src/main/java/.../entity/Category.java` |
| ReflectionDemo | `stage1-java-core/module3-advanced-concurrent/.../reflection/ReflectionDemo.java` |
| JdkProxyDemo | `stage1-java-core/module3-advanced-concurrent/.../proxy/JdkProxyDemo.java` |
| StreamDemo | `stage1-java-core/module2-collections-stream/.../stream/StreamDemo.java` |
| HashMapDemo | `stage1-java-core/module2-collections-stream/.../map/HashMapDemo.java` |
| ArrayListDemo | `stage1-java-core/module2-collections-stream/.../list/ArrayListDemo.java` |