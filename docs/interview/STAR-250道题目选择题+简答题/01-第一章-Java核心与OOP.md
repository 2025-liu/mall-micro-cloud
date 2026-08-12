# 第一章 Java核心与OOP 面试题库

> 基于江西农业大学软件工程实训项目 **cmcc-business-service**（移动公司业务办理系统 / 移动套餐计费系统）精心打磨的 Java 强基面试题库。
>
> 项目业务背景：手机卡（MobileCard）绑定三种套餐——**话唠套餐**（58元/月：500分钟通话 + 30条短信）、**网虫套餐**（68元/月：10GB流量）、**超级套餐**（78元/月：200分钟通话 + 50条短信 + 5GB流量）。超额计费统一为：通话 **0.2元/分钟**、短信 **0.1元/条**、流量 **1元/MB**。计费核心逻辑用 OOP 思想（继承、接口、多态、封装）实现。
>
> 题库共 **38 题**：选择题 **30 题**（★ 基础 9 题 / ★★ 进阶 12 题 / ★★★ 拔高 9 题） + 简答题 **8 题**（均为 ★★★）。
>
> 全部题目均可在项目真实源码中找到印证，文件路径统一以 `cmcc-business-service/src/main/java/com/cmcc/homework/` 为根。

---

## 一、选择题（30 题）

### 选择题 1.1（难度：★）— 知识点：类与对象

**场景**：`App.java` 中执行 `new MobileCard("13800138000", new SupperPackage(), 200)` 为用户办理超级套餐手机卡。关于"类"与"对象"的关系，下列说法正确的是？

A. `MobileCard` 是对象，`new` 出来的才叫类
B. `MobileCard` 是类（模板），`new` 在堆内存中创建的具体实例才是对象，同一类可以创建多个对象
C. 类一旦定义就不能再创建对象
D. 对象存储在方法区，类存储在堆内存

> **【答案】** B
> **【解析】** 类是抽象的模板（描述属性和行为），对象是类实例化的具体实体。`new` 在堆内存中开辟空间创建对象，栈上引用变量指向堆中对象。A 颠倒了类与对象；C 错误，类可实例化无数对象（如 App 中创建了 superCard、talkCard、netCard 三个 MobileCard 对象）；D 颠倒了存储位置——类元信息在方法区，对象在堆内存。
> **【思维链】** 看到"`new 类名()`" → 联想到"类=模板、对象=实例" → 构造函数在堆中初始化对象 → 答案 B
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/App.java:18` 中 `MobileCard superCard = new MobileCard("13800138000", new SupperPackage(), 200);` 即"类 MobileCard 定义结构，new 创建具体对象"的典型用法。
> **【举一反三】** 对象创建的内存过程（栈引用 + 堆对象 + 方法区类元信息）、垃圾回收如何回收无用对象、`==` 与 `equals` 比较对象。

---

### 选择题 1.2（难度：★）— 知识点：封装、private、getter/setter

**场景**：`MobileCard` 的 `cardNumber`、`balance` 等字段全部声明为 `private`，并配合 Lombok 的 `@Getter`/`@Setter` 提供访问方法。外部类 `App` 要读取用户话费余额，正确的方式是？

A. 直接通过 `card.balance` 读取，因为 private 只对同包类限制
B. 调用 `card.getBalance()`，因为 private 字段仅类内部可见，外部必须通过公共访问器
C. 反射获取，因为 private 字段外部永远无法访问
D. 把 balance 改为 public 才能被访问

> **【答案】** B
> **【解析】** private 修饰的成员只在声明它的类内部可见，其他类（即使同包）也不能直接访问，必须通过 `getBalance()` 这类公共 getter/setter（访问器）间接访问，这正是封装的体现。C 错误——反射虽然能绕过封装访问 private 字段，但违背设计原则，不应用作常规手段；D 错误，把字段改为 public 恰恰破坏了封装性。
> **【思维链】** 看到"private 字段" → 联想到"封装 = 隐藏实现细节 + 暴露公共接口" → 只能走 getter/setter → 答案 B
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/MobileCard.java:22` 声明 `private String cardNumber;`，L9-10 使用 `@Getter @Setter`，L60 内部用 `this.balance += amount`，外部则统一通过 `card.getBalance()`（如 `TalkPackage.java:64`）访问。
> **【举一反三】** 为什么不把所有字段都 public？——封装的好处（可控性、安全性、可维护性）；Lombok `@Data` 与 `@Getter/@Setter` 的区别；JavaBean 规范（私有属性 + 公共 getter/setter）。

---

### 选择题 1.3（难度：★）— 知识点：this 关键字

**场景**：`MobileCard` 构造函数中有 `this.cardNumber = cardNumber;`，同时在 `call()` 方法中调用 `callService.call(time, this)`。关于 `this` 的说法，正确的是？

A. `this` 指代父类对象，用于访问父类成员
B. `this` 代表当前正在执行的对象的引用，`this.cardNumber = cardNumber` 用于区分成员变量与形参；`this` 作为实参传递代表把当前对象传出去
C. `this` 只能在静态方法中使用
D. `this.cardNumber = cardNumber` 中两个 cardNumber 都是成员变量

> **【答案】** B
> **【解析】** `this` 是"当前对象引用"，指向正在执行方法（或构造器）的那个对象。当成员变量与局部变量（形参）同名时，用 `this.成员变量` 明确指向成员变量，消除歧义。同时 `this` 可以作为参数传给其他方法（如把当前 MobileCard 传给套餐的 call 方法做计费）。C 错误——静态方法中没有 this（静态成员属于类而非对象）；D 错误——左边是成员变量、右边是形参。
> **【思维链】** 看到"this.xxx = xxx" → 联想到"this 消除同名歧义" → this 还可作为实参传递当前对象 → 答案 B
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/MobileCard.java:43` 构造方法中 `this.cardNumber = cardNumber;`；L92 `callService.call(time, this);` 把当前手机卡对象传给套餐的 call 方法完成计费。
> **【举一反三】** `this()` 构造器链调用（本类重载构造器互调）、this 与 super 的区别、构造器中 this 的常见错误（未在首行、在 static 上下文中使用）。

---

### 选择题 1.4（难度：★）— 知识点：final 关键字

**场景**：`TalkPackage` 中定义 `public static final double CALL_OVER_PRICE = 0.2;` 表示通话超额单价。关于 `final` 的作用，正确的是？

A. final 修饰的变量赋值后不可再修改，CALL_OVER_PRICE 永远是 0.2，保证计费单价不被篡改
B. final 修饰的变量可以被重新赋值
C. final 只能修饰变量，不能修饰方法
D. final 修饰的变量存放在栈内存

> **【答案】** A
> **【解析】** final 修饰变量表示"常量"，一旦赋值不可更改，防止计费单价被意外修改，属于业务常量保护。B 错误；C 错误——final 还可修饰方法（不可被重写）、修饰类（不可被继承）；D 错误——static final 常量存放在方法区（运行时常量池，JDK7 后字面量常量在堆的常量池），非栈内存。
> **【思维链】** 看到"static final 常量" → 联想到"final=不可变" → 保证超额单价固定 0.2 → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/packagebase/Impl/TalkPackage.java:23` `public static final double CALL_OVER_PRICE = 0.2;`，L68 `card.setConsumAmount(card.getConsumAmount() + CALL_OVER_PRICE);` 每次超额扣费都读取该不可变常量。
> **【举一反三】** static final 与普通 final 的区别（类级 vs 实例级）、final 常量名的命名规范（全大写+下划线）、final 修饰引用类型时"引用不可变但指向对象内容可变"。

---

### 选择题 1.5（难度：★）— 知识点：static 关键字

**场景**：`TalkPackage.call()` 是实例方法，方法内部直接使用 `CALL_OVER_PRICE`（static final 常量）进行扣费。关于 static 的说法，正确的是？

A. static 成员属于类，所有对象共享同一份；实例方法可以直接访问静态成员
B. static 成员属于每个对象，每 new 一个对象就复制一份
C. 静态方法可以直接访问实例变量
D. 静态常量必须用 `实例名.常量` 访问，不能用类名访问

> **【答案】** A
> **【解析】** static 成员（变量/方法）属于类本身，被所有实例共享，存放在方法区，优先于对象存在。实例方法可以自由访问静态成员（`CALL_OVER_PRICE` 直接在 call() 中使用即为此场景）；但静态方法不能直接访问实例变量（此时没有 this）。B 错误；D 错误——静态成员推荐用类名访问，如 `TalkPackage.CALL_OVER_PRICE`。
> **【思维链】** 看到"实例方法里直接用 static 常量" → 联想到"static 属于类、共享一份" → 实例方法可访问静态成员 → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/packagebase/Impl/TalkPackage.java:48-77` call() 为实例方法，L64 `if (card.getBalance() >= CALL_OVER_PRICE)` 直接使用静态常量；`SupperPackage.java:44-48` 同样定义三个 static final 超额单价常量。
> **【举一反三】** static 方法与实例方法内存差异、静态代码块执行时机（类加载时）、static 的常见坑（静态方法内用 this、静态成员线程安全）。

---

### 选择题 1.6（难度：★）— 知识点：throw / throws

**场景**：`TalkPackage.call()` 中参数不合法时执行 `throw new BusinessException(ErrorCodeEnum.PARAM_ERROR);`。关于 `throw` 与 `throws` 的区别，正确的是？

A. `throw` 用于方法声明处，`throws` 用于方法内部主动抛出异常对象
B. `throw` 在方法体内主动抛出一个异常对象（`throw new xxx`）；`throws` 用在方法签名上声明该方法可能抛出的异常类型，由调用方处理
C. 二者完全等价，可以互换
D. `throw` 只能抛出运行时异常

> **【答案】** B
> **【解析】** 关键区别：`throw` 是动作（在方法体内创建并抛出异常对象，后面必须跟一个异常实例）；`throws` 是声明（写在方法签名后，列出可能抛出的异常类型，告诉调用方"我可能抛这些异常，你来处理"）。A 说反了；C 错误；D 错误——throw 既可以抛运行时异常也可以抛检查异常（检查异常需要方法用 throws 声明或 try-catch 处理）。
> **【思维链】** 看到"throw new BusinessException(...)" → 联想"throw 抛对象、throws 声明类型" → 答案是 B
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/packagebase/Impl/TalkPackage.java:52` `throw new BusinessException(ErrorCodeEnum.PARAM_ERROR);` 在方法体内主动抛异常；因 BusinessException 继承 RuntimeException（`BusinessException.java:10`），所以 call() 签名无需 throws 声明。
> **【举一反三】** throw 与 throws 搭配使用的场景、`throws Exception` 与具体异常的取舍（不建议一律抛顶层 Exception）、throw 抛异常后后续代码是否执行（不执行）。

---

### 选择题 1.7（难度：★）— 知识点：异常体系 Throwable / Error / Exception

**场景**：项目自定义了 `BusinessException extends RuntimeException`。Java 异常体系中，所有异常类的共同父类是？

A. Object
B. Throwable
C. Error
D. Exception

> **【答案】** B
> **【解析】** Throwable 是 Java 异常体系的根类，下分两大分支：**Error**（JVM 级严重错误，如 OutOfMemoryError、StackOverflowError，一般不应捕获处理）和 **Exception**（程序可处理的异常），Exception 又分检查异常（如 IOException）和运行时异常 RuntimeException（如 NullPointerException、BusinessException）。Object 是所有类的根，但不是"异常体系"的根。
> **【思维链】** 看到"异常体系/共同父类" → 联想 Throwable-Error-Exception 三层结构 → 答案是 B
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/common/enums/BusinessException.java:10` `public class BusinessException extends RuntimeException`，向上追溯：RuntimeException → Exception → Throwable。
> **【举一反三】** 画出完整异常树、Error 与 Exception 的处理策略差异、检查异常与运行时异常在编译期的区别。

---

### 选择题 1.8（难度：★）— 知识点：继承、is-a 关系

**场景**：源码中 `public class TalkPackage extends ServicePackage implements CallService, SendService`。下列关于继承（is-a）关系的理解，正确的是？

A. TalkPackage 是 ServicePackage 的子类，满足"话唠套餐是一种套餐"（is-a）关系，自动拥有父类的 name/price 属性
B. TalkPackage 拥有 ServicePackage 的所有 private 成员
C. 继承意味着 TalkPackage 可以把所有方法都重写成私有的
D. ServicePackage 的 protected 成员对子类不可见

> **【答案】** A
> **【解析】** 继承表达 is-a（"是一种"）关系：话唠套餐是套餐的一种，所以 TalkPackage 继承 ServicePackage 后获得父类的属性（protected 的 name/price）和行为。B 错误——private 成员不被继承；C 错误——重写不能降低访问权限（如父类 public 方法子类不能改成 private）；D 错误——protected 成员对子类可见（本包类和其他包的子类都能访问），这是 protected 的设计初衷。
> **【思维链】** 看到"extends" → 联想到"is-a 继承关系 + protected 对子类可见" → 答案是 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/packagebase/Impl/TalkPackage.java:21` 类声明；`ServicePackage.java:17-19` 定义 `protected String name; protected Integer price;`，TalkPackage.showInfo() 中 L41 直接使用 `price` 即为继承 protected 成员的体现。
> **【举一反三】** 组合与继承的选型（is-a vs has-a）、继承破坏封装的风险、Lombok @EqualsAndHashCode 与继承的关系。

---

### 选择题 1.9（难度：★）— 知识点：super 关键字

**场景**：`TalkPackage` 的无参构造 `public TalkPackage() { super("话唠套餐", 58); }` 调用父类 `ServicePackage` 的构造方法。关于 super 的说法，正确的是？

A. super 可以不写在第一行，只要在构造方法内就行
B. `super(参数)` 必须写在子类构造方法的第一行，因为父类必须先于子类完成初始化
C. 子类不写 super() 会编译报错
D. super 可以在静态方法中使用

> **【答案】** B
> **【解析】** 子类构造方法中调用父类构造的 `super(参数)` 必须位于第一行，保证"先初始化父类、再初始化子类"的继承初始化顺序（与 this() 互斥，不能同时出现）。C 错误——如果子类构造方法首行不写 super(...)，编译器会自动插入无参 `super()`；但父类 ServicePackage 只有带参构造（无默认无参构造），所以 TalkPackage 必须显式 `super("话唠套餐",58)`。D 错误——super 同 this 一样不能用于静态上下文。
> **【思维链】** 看到"super(参数)" → 联想"父类构造器必须在第一行调用" → 答案 B
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/packagebase/Impl/TalkPackage.java:33-35` `public TalkPackage() { super("话唠套餐",58); }`；`ServicePackage.java:26-30` 父类带参构造 `public ServicePackage(String name, Integer price)`（没有无参构造，所以子类必须显式调 super）。
> **【举一反三】** 初始化顺序（父类静态块→子类静态块→父类实例块→父类构造→子类实例块→子类构造）、super 与 this 的区别、为什么父类无参构造缺失会报错。

---

### 选择题 1.10（难度：★★）— 知识点：抽象类 abstract

**场景**：`ServicePackage` 被声明为 `public abstract class ServicePackage`，内部有抽象方法 `public abstract void showInfo();`。下列说法正确的是？

A. ServicePackage 可以被直接 new 出来作为默认套餐
B. 抽象类可以有构造方法、普通成员变量和具体方法；但含抽象方法的类必须是抽象类，且抽象类不能实例化
C. 子类可以不用实现 showInfo()
D. 抽象方法可以有方法体

> **【答案】** B
> **【解析】** 抽象类特点：可以包含构造方法（用于子类 super 调用）、成员变量、具体方法，也可以有抽象方法。只要类中有抽象方法，该类就必须声明为 abstract；抽象类不能被实例化（不能 new），只能被子类继承。C 错误——子类必须实现父类所有抽象方法（否则子类也得声明为抽象类）；D 错误——抽象方法只有声明没有方法体，以分号结尾。
> **【思维链】** 看到"abstract class + abstract 方法" → 联想"抽象类不能 new、抽象方法无方法体、子类必须实现" → 答案 B
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/packagebase/ServicePackage.java:15` `public abstract class ServicePackage`，L35 `public abstract void showInfo();` 无方法体；L26-30 有带参构造，TalkPackage L33-35 通过 super 调用。
> **【举一反三】** 抽象类里能否有构造方法？——能，供子类调用；抽象方法修饰符能否是 private？——不能（要被子类实现）；abstract 与 final 能否同时修饰类？——不能（矛盾）。

---

### 选择题 1.11（难度：★★）— 知识点：接口 can-do

**场景**：项目定义了 `CallService`、`SendService`、`NetService` 三个接口，话唠套餐 `implements CallService, SendService`、网虫套餐 `implements NetService`、超级套餐三个接口全部实现。接口在系统设计中的核心意义是？

A. 接口表示"能做什么"（can-do 能力契约），一份通话计费规范可以有多种实现，实现类解耦调用方
B. 接口是为了让类能继承多个父类的属性
C. 接口中的方法必须有方法体
D. 类只能实现一个接口

> **【答案】** A
> **【解析】** 接口定义"能力契约"（can-do）：CallService 声明"我能通话"，实现类各自提供不同的计费实现。MobileCard 只面向接口编程，不关心具体是话唠套餐还是超级套餐在通话，实现了"面向接口编程、依赖倒置"。B 错误——接口不是用来"继承属性"的，是声明行为的；C 错误——接口方法默认是抽象方法（Java8 前不能有方法体）；D 错误——一个类可以实现多个接口，TalkPackage 就实现了两个。
> **【思维链】** 看到"implements 多个接口" → 联想"can-do 能力契约 + 多实现 + 面向接口编程" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/packagebase/Impl/TalkPackage.java:21` `implements CallService, SendService`；`SupperPackage.java:41` `implements CallService, NetService, SendService`；接口定义见 `service/service/CallService.java:17` `void call(int time, MobileCard card);`。
> **【举一反三】** 接口与实现的解耦、多接口实现时的重名方法处理、Java8 接口 default/static 方法、接口继承接口。

---

### 选择题 1.12（难度：★★）— 知识点：多态、动态绑定（重写）

**场景**：`MobileCard` 的字段类型是 `ServicePackage servicePackage`（父类类型），实际存放的是 `TalkPackage`（子类）对象。调用 `showInfo()` 时实际执行的是谁的方法？

A. 永远执行父类 ServicePackage 的 showInfo()
B. 运行期动态绑定：实际执行堆中对象的真实类型（TalkPackage）重写的 showInfo()，输出"话唠套餐：月租58元..."
C. 编译报错，父类引用不能指向子类对象
D. 执行哪个由调用次数决定

> **【答案】** B
> **【解析】** 这是多态的核心——动态绑定（运行时多态）：编译期看引用类型（ServicePackage 有 showInfo），运行期 JVM 根据堆中对象的真实类型（TalkPackage）调用其重写的 showInfo()。MobileCard 只保存"套餐"引用，具体展示成话唠还是网虫完全由实际传入的子类对象决定，这正是多态的威力。
> **【思维链】** 看到"父类引用指向子类对象" → 联想到"编译看引用类型、运行看实际类型（动态绑定）" → 答案 B
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/MobileCard.java:24` `private ServicePackage servicePackage;` 保存父类类型引用；L51 构造方法中 `servicePackage.showInfo();` 动态调用实际套餐的 showInfo；`TalkPackage.java:40-42` 重写 showInfo 输出话唠套餐信息。
> **【举一反三】** 向上转型/向下转型、重写（override）与重载（overload）的区别、动态绑定与静态绑定（静态绑定如方法重载在编译期确定）。

---

### 选择题 1.13（难度：★★）— 知识点：instanceof

**场景**：`MobileCard.call()` 中先判断 `if (servicePackage instanceof CallService)` 再强转调用。当网虫套餐用户调用 call() 时（NetPackage 未实现 CallService），会发生什么？

A. `instanceof` 返回 false，进入 else 分支抛出 SERVICE_NOT_SUPPORT 业务异常，被 catch 记录日志，程序不崩溃
B. 直接 ClassCastException 程序崩溃
C. 编译错误
D. 静默跳过不执行任何逻辑

> **【答案】** A
> **【解析】** `instanceof` 用于判断对象引用"是否是某类型（或其实现类/实现接口）的实例"，是运行期安全检查。`servicePackage instanceof CallService` 返回 false 说明当前套餐不具备通话能力，抛 `SERVICE_NOT_SUPPORT`（4003）业务异常，被 `catch (BusinessException e)` 捕获并 `log.error`，异常被消化，程序继续执行。正是因为先 instanceof 判断，才避免了盲目强转导致的 ClassCastException。
> **【思维链】** 看到"instanceof 判断套餐能力" → 联想到"运行期类型检查 + 避免强转异常" → 答案是 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/MobileCard.java:88-95` `if(servicePackage instanceof CallService) { ... } else { throw new BusinessException(ErrorCodeEnum.SERVICE_NOT_SUPPORT); }`；`App.java:30` `talkCard.net(5); // 话唠套餐不支持上网` 真实触发该逻辑。
> **【举一反三】** instanceof 的编译期检查规则（引用类型必须与判断类型有继承关系否则编译报错）、instanceof 与 getClass() 的区别、JDK16 pattern matching for instanceof 新语法。

---

### 选择题 1.14（难度：★★）— 知识点：RuntimeException 检查异常

**场景**：`BusinessException extends RuntimeException`，`TalkPackage.call()` 中 `throw new BusinessException(...)`，方法签名没有写 `throws`，调用方 MobileCard 才用 try-catch 处理。原因是什么？

A. RuntimeException（及其子类）属于运行时异常，编译期不强制要求捕获或声明（unchecked），所以 throw 处无需 throws
B. 因为 BusinessException 不是 Exception 的子类
C. 因为 try-catch 可以处理任何异常，所以不需要 throws
D. 因为方法被 @Override 修饰

> **【答案】** A
> **【解析】** 检查异常（checked，如 IOException）编译期强制要求 catch 或 throws 声明；而 RuntimeException 及其子类（含自定义 BusinessException）是**非检查异常（unchecked）**，编译期不强制处理。项目把业务异常设计为继承 RuntimeException，好处是业务代码不必到处声明 throws，可由统一异常处理器（如 Spring 的 @ControllerAdvice）或调用方按需捕获。C 是结果不是原因；B 错误——RuntimeException 本身就是 Exception 的子类；D 与是否 throws 无关。
> **【思维链】** 看到"BusinessException extends RuntimeException" → 联想到"运行时异常不强制 catch/throws" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/common/enums/BusinessException.java:10` `public class BusinessException extends RuntimeException`；`TalkPackage.java:52` 直接 throw 无需 throws；`MobileCard.java:96-98` 调用方才按需 catch 记录日志。
> **【举一反三】** 检查异常 vs 非检查异常的取舍、何时自定义检查异常、Spring 事务对 RuntimeException 的自动回滚机制（这也是业务异常用 RuntimeException 的重要原因）。

---

### 选择题 1.15（难度：★★）— 知识点：try-catch-finally

**场景**：话唠套餐用户余额耗尽时，`TalkPackage.call()` 抛出 BALANCE_NOT_ENOUGH，`MobileCard.call()` 的 try-catch 捕获并 `log.error`。此时主程序中后续的 `talkCard.send(60)` 还会执行吗？

A. 会执行——异常已被 catch 捕获处理，程序流程不中断，继续往下走
B. 不会执行——异常一旦抛出程序立即终止
C. 程序崩溃退出 JVM
D. 取决于余额，与异常捕获无关

> **【答案】** A
> **【解析】** try-catch 的本质是"拦截并消化异常"：try 块中抛出异常后，控制流跳转到匹配的 catch 块，异常被处理（log.error）后，catch 之后（外层方法剩余部分）的代码照常执行。所以 main 中 `talkCard.call(650)` 抛出的余额不足异常被消化后，后续 `talkCard.send(60)` 仍会执行。只有未被捕获的异常才会一路抛到 JVM 导致程序终止。
> **【思维链】** 看到"catch 里 log.error" → 联想到"异常被捕获=处理完成，程序继续" → 答案是 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/MobileCard.java:96-98` `} catch (BusinessException e) { log.error("通话业务异常：{}", e.getMessage(), e); }` 捕获后仅记录日志；`App.java:28-29` 中 `talkCard.call(650);` 后再 `talkCard.send(60);` 仍能执行。
> **【举一反三】** try-catch-finally 的完整执行顺序、finally 中的 return 陷阱（会覆盖 try 的返回值）、finally 中关闭资源 vs try-with-resources、多个 catch 块子类异常必须在前。

---

### 选择题 1.16（难度：★★）— 知识点：自定义异常

**场景**：项目自定义了 `BusinessException`，持有 `code` 和 `msg` 两个字段，由 `ErrorCodeEnum` 枚举构造。相比直接 `throw new RuntimeException("余额不足")`，这样设计的好处是？

A. 统一错误码管理、错误信息集中定义，调用方/全局异常处理器可根据 code 精确区分错误类型并友好返回给用户
B. 能比直接抛 RuntimeException 运行得更快
C. 自定义异常可以继承 Error
D. 只有自定义异常才能被 try-catch

> **【答案】** A
> **【解析】** 自定义业务异常的核心价值：一是**统一错误码**（4002 余额不足、4003 不支持等），前端可精确判断错误类型；二是**错误信息集中管理**（枚举中定义，一处修改全局生效）；三是与运行时异常结合，配合 Spring 全局异常处理器（@ControllerAdvice + @ExceptionHandler）实现"业务代码抛异常、统一出口返回 JSON"的解耦。C 错误——自定义异常应继承 Exception/RuntimeException，不应继承 Error；D 错误——任何异常都能被 try-catch。
> **【思维链】** 看到"自定义异常 + 枚举构造" → 联想到"统一错误码 + 全局异常处理" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/common/enums/BusinessException.java:11-22` 持有 `private final int code; private final String msg;`，构造时 `super(errorCode.getMsg()); this.code = errorCode.getCode(); this.msg = errorCode.getMsg();`；`ErrorCodeEnum.java:11-15` 定义五个带 code/msg 的错误码枚举。
> **【举一反三】** 全局异常处理器（Spring @RestControllerAdvice + @ExceptionHandler）如何统一处理 BusinessException、业务异常与系统异常的区分、自定义异常是否要定义序列化版本号 serialVersionUID。

---

### 选择题 1.17（难度：★★）— 知识点：枚举 enum

**场景**：`ErrorCodeEnum` 定义了 `PARAM_ERROR(4001, "参数不合法")` 等枚举常量。关于枚举，下列说法正确的是？

A. 枚举常量本质上是该枚举类的实例，定义时隐式调用私有构造方法 `ErrorCodeEnum(4001, "参数不合法")`，因此每个枚举常量的 code/msg 都独立保存
B. 枚举常量是字符串
C. 枚举可以被 new 实例化
D. 枚举不能定义字段和构造方法

> **【答案】** A
> **【解析】** 枚举的本质：`enum` 定义完成后编译为 final 类并隐式继承 `java.lang.Enum`；每个枚举常量（PARAM_ERROR 等）是该枚举类的静态常量实例，在类加载时调用私有构造方法创建，所以可以拥有各自的 code/msg 字段。枚举构造器**隐式 private**，外部不能 new（C 错误）；枚举不仅有字段、构造方法，还能有普通方法和静态方法（如 getMsgByCode）。B 错误，枚举常量不是字符串。
> **【思维链】** 看到"enum 常量带参数" → 联想到"枚举=类，常量=实例，私有构造" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/common/enums/ErrorCodeEnum.java:11-15` `PARAM_ERROR(4001, "参数不合法"), ...`；L20-23 私有构造 `ErrorCodeEnum(int code, String msg) { this.code = code; this.msg = msg; }`；L30-37 静态方法 getMsgByCode。
> **【举一反三】** 枚举的 switch-case 支持、枚举实现接口（如定义 errorCode 行为）、枚举与常量的选择（类型安全 + 集中管理）、values()/valueOf()/ordinal()。

---

### 选择题 1.18（难度：★★）— 知识点：集合 List、ArrayList vs LinkedList

**场景**：`SceneTest` 中 `List<SceneTask> sceneTaskList = new ArrayList<>();` 用于按顺序存储三个生活场景任务，随后遍历执行。关于 ArrayList 与 LinkedList 的选择，正确的是？

A. ArrayList 底层是数组，随机访问（get(i)）效率 O(1)，适合"按序存储+遍历读取"；LinkedList 底层是双向链表，头尾插入删除效率高但随机访问 O(n)
B. ArrayList 适合频繁在中间插入删除，LinkedList 适合随机访问
C. 两者底层都是数组，没有区别
D. LinkedList 的内存连续，ArrayList 内存不连续

> **【答案】** A
> **【解析】** ArrayList 底层 Object[] 数组，按下标随机访问 O(1)，扩容按 1.5 倍；LinkedList 底层双向链表，头尾 add/remove O(1)，但按下标 get(i) 需遍历 O(n)。场景任务的诉求是"按顺序存、按顺序遍历读"，ArrayList 最合适。B 完全说反；C/D 错误（LinkedList 的节点在内存中零散分布，非连续）。
> **【思维链】** 看到"List + 顺序存储遍历" → 联想到"ArrayList 随机访问快" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/SceneTest.java:36` `List<SceneTask> sceneTaskList = new ArrayList<>();`，L39-41 add 三个场景，L54-57 用 Stream 顺序遍历执行——典型的"顺序存 + 顺序读"场景。
> **【举一反三】** ArrayList 扩容机制（初始 10、1.5 倍扩容、Arrays.copyOf）、LinkedList 同时实现 List 与 Deque、Vector 与 ArrayList 区别（Vector 线程安全但过时）、fail-fast 机制。

---

### 选择题 1.19（难度：★★）— 知识点：Map、HashMap vs ConcurrentHashMap

**场景**：`SceneTest` 中 `Map<String,SceneTask> sceneTaskMap = new HashMap<>();` 用场景名作 key 快速查找任务。关于 HashMap 与 ConcurrentHashMap，正确的是？

A. HashMap 线程不安全，多线程并发 put 可能导致数据覆盖或死循环（JDK7 头插法扩容）；ConcurrentHashMap 线程安全，适合并发场景
B. HashMap 线程安全，ConcurrentHashMap 线程不安全
C. ConcurrentHashMap 的 key/value 允许 null，HashMap 不允许
D. HashMap 底层只有数组，没有链表

> **【答案】** A
> **【解析】** HashMap 非线程安全（JDK8 前多线程扩容还可能产生循环链表）；ConcurrentHashMap 通过 CAS + synchronized 细粒度锁保证线程安全。C 说反了——**HashMap 允许 key/value 为 null**，ConcurrentHashMap 不允许 null（否则并发场景下 get 返回 null 无法区分"key 不存在"还是"value 就是 null"）。D 错误——HashMap 底层是"数组+链表+红黑树"。
> **【思维链】** 看到"HashMap vs ConcurrentHashMap" → 联想到"线程安全性对比 + null 约束" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/SceneTest.java:45` `Map<String,SceneTask> sceneTaskMap = new HashMap<>();`——单线程场景用 HashMap 即可；L62-63 `sceneTaskMap.get("NET")` 按 key 快速定位上网场景。
> **【举一反三】** HashMap 的 put 流程（hash 扰动→定位桶→链表/红黑树→扩容 0.75 加载因子）、ConcurrentHashMap JDK8 的 CAS+synchronized 实现、为什么 ConcurrentHashMap 不允许 null、LinkedHashMap/TreeMap。

---

### 选择题 1.20（难度：★★）— 知识点：泛型 Generic

**场景**：`SceneTest` 中 `List<SceneTask> sceneTaskList = new ArrayList<>();` 使用了泛型。若去掉泛型写成 `List sceneTaskList = new ArrayList()` 并误放入一个 String，运行期会发生什么？泛型的价值在于？

A. 泛型在编译期做类型检查并自动强转，若误放入 String，编译期即报错，避免运行期 ClassCastException；去泛型则把类型错误推迟到运行期
B. 泛型在运行期做类型检查
C. 泛型与普通集合没有任何区别
D. 泛型能提升运行期性能

> **【答案】** A
> **【解析】** 泛型（Generic）在**编译期**提供类型检查并自动插入强转，把"类型错误"提前暴露在编译阶段。去泛型后，`list.add("str")` 编译通过，取出来用 `(SceneTask) obj` 强转时运行期才抛 ClassCastException——错误推迟且难排查。B 错误，Java 泛型通过类型擦除在运行期不保留类型信息（与 C++ 模板不同）；D 错误，泛型不提升性能，主要价值是类型安全与代码可读性。
> **【思维链】** 看到"List<SceneTask>" → 联想到"编译期类型检查 + 类型擦除" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/SceneTest.java:36` `List<SceneTask> sceneTaskList = new ArrayList<>();`——泛型限定集合只能存 SceneTask；L45 `Map<String,SceneTask>` 同时限定 key 和 value 类型。
> **【举一反三】** 泛型方法/泛型类的定义、类型擦除（擦除后变成 Object/上界）、泛型不能用于基本类型（需包装类）、泛型与数组的兼容性问题。

---

### 选择题 1.21（难度：★★）— 知识点：四大函数式接口 Consumer / Supplier / Function / Predicate

**场景**：`SceneTask` 中声明 `private Consumer<MobileCard> sceneAction;` 用 Lambda 封装"场景要执行的操作"。关于 `Consumer<T>` 及其"四大天王"，正确的是？

A. Consumer 有参无返回值（`void accept(T t)`）；另外三个：Supplier 无参有返回值（`T get()`）、Function 有参有返回值（`R apply(T t)`）、Predicate 有参返回 boolean（`boolean test(T t)`）
B. Consumer 是抽象类，需要继承使用
C. 四大函数式接口方法必须有方法体
D. Consumer 的 accept 返回 boolean

> **【答案】** A
> **【解析】** 四大核心函数式接口（java.util.function 包）：
> - **Consumer\<T\>**：`void accept(T t)`——有参无返回，"消费一个数据"
> - **Supplier\<T\>**：`T get()`——无参有返回，"生产一个数据"
> - **Function\<T,R\>**：`R apply(T t)`——有参有返回，"转换"
> - **Predicate\<T\>**：`boolean test(T t)`——有参返回 boolean，"判断"
> 它们都是接口（B 错误），方法只有声明，由 Lambda 提供实现（C 错误），Consumer 的 accept 无返回值（D 错误）。
> **【思维链】** 看到"Consumer<MobileCard> sceneAction" → 联想到"四大函数式接口的签名" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/SceneTask.java:21` `private Consumer<MobileCard> sceneAction;`；`SceneTest.java:39` `new SceneTask("CALL","日常家人通话70分钟",c -> c.call(70))`——`c -> c.call(70)` 即 Consumer 的 accept 实现：接收一个 MobileCard 执行 call(70)。
> **【举一反三】** BiConsumer/BiFunction 等衍生接口、接口默认方法（andThen/compose/negate）如何链式组合、函数式接口 vs 匿名内部类。

---

### 选择题 1.22（难度：★★★）— 知识点：Lambda 表达式、行为参数化

**场景**：`SceneTest` 中 `sceneTaskList.add(new SceneTask("CALL","日常家人通话70分钟",c -> c.call(70)));`，其中 `c -> c.call(70)` 是 Lambda。下列说法正确的是？

A. Lambda 是函数式接口（只有一个抽象方法的接口，如 Consumer）的匿名实现，本质是把"行为/方法"作为参数传递（行为参数化）；等价于匿名内部类 `new Consumer<MobileCard>() { public void accept(MobileCard c) { c.call(70); } }`
B. Lambda 必须配合匿名内部类使用
C. Lambda 不能访问外部局部变量
D. 任何接口都可以用 Lambda 简写

> **【答案】** A
> **【解析】** Lambda 表达式的本质是"函数式接口的实例"：函数式接口（标注 @FunctionalInterface，如 Consumer）只有一个抽象方法，Lambda 即该方法的实现，可直接赋给接口引用。`c -> c.call(70)` 完全等价于手写匿名内部类，但更简洁。C 错误——Lambda 可以捕获外部"effectively final"（未被重新赋值）的局部变量，构成闭包；D 错误——接口有多个抽象方法时无法用 Lambda（需匿名内部类实现全部）。
> **【思维链】** 看到"c -> c.call(70)" → 联想到"函数式接口 + 行为参数化 + 闭包" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/SceneTest.java:39-41` 三个 Lambda 分别封装 call/send/net 行为；L51 `sceneTaskList.stream().forEach(sceneTask -> sceneTaskMap.put(sceneTask.getSceneName(), sceneTask));` 也是 Lambda 在 Stream 中的典型应用。
> **【举一反三】** Lambda 的语法简化（省略参数类型、单语句省略花括号 return）、方法引用 `System.out::println`、effectively final 规则与闭包、@FunctionalInterface 注解。

---

### 选择题 1.23（难度：★★★）— 知识点：Stream 流、中间操作与终端操作

**场景**：`SceneTest` 中 `sceneTaskList.stream().forEach(sceneTask -> { ... sceneTask.getSceneAction().accept(userCard); });` 用 Stream 批量执行场景。关于 Stream 流的特性，正确的是？

A. Stream 不修改原集合；中间操作（filter/map/sorted）是惰性求值，只有遇到终端操作（collect/forEach）才真正执行；且 Stream 是一次性消费，不能重复遍历
B. stream() 会复制一份新集合，原集合不受影响
C. forEach 是中间操作，可以继续链式调用
D. 同一个 Stream 可以多次 forEach

> **【答案】** A
> **【解析】** Stream 三大特性：**不修改数据源**（对元素做处理并产生新流，原 List 不变）；**惰性求值**（filter/map/sorted 等中间操作只是声明了处理流程，不真正执行，直到 collect/forEach 等终端操作触发）；**一次性**（Stream 用后即焚，不能复用）。C 错误——forEach 是终端操作，返回 void；D 错误——Stream 只能消费一次，第二次遍历会抛 IllegalStateException。
> **【思维链】** 看到"stream().forEach(...)" → 联想到"惰性求值 + 终端操作触发 + 一次性" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/SceneTest.java:54-57` `sceneTaskList.stream().forEach(sceneTask -> { ... });` 终端操作 forEach 触发执行；`BoxTest.java:20-30` 展示 `filter().sorted().map().collect()` 完整流水线。
> **【举一反三】** Stream 流水线执行流程（操作合并优化）、filter/map/sorted/limit/distinct 等中间操作、collect(Collectors.toList()) 与 toMap/groupingBy、parallelStream 并行流注意点。

---

### 选择题 1.24（难度：★★★）— 知识点：泛型通配符 ? extends / ? super（PECS）

**场景**：设计一个方法 `void showAll(List<? extends SceneTask> list)` 用于只读展示场景，另一个 `void addScene(List<? super SceneTask> list)` 用于向集合添加场景。关于 `? extends` 与 `? super`，正确的是？

A. `? extends T` 是上界通配符，只能"读"不能"写"（除 null 外无法 add 元素）；`? super T` 是下界通配符，可以"写"（add T 或其子类）；遵循 PECS 原则（Producer Extends, Consumer Super）
B. `? extends T` 可以 add 任意类型
C. `? super T` 只能读不能写
D. 两个通配符没有任何区别

> **【答案】** A
> **【解析】** PECS 原则：Producer 用 `? extends`（只取不存，因为编译期无法确定具体是哪个子类，add 不安全）；Consumer 用 `? super`（可存 SceneTask 及其子类，因为向上兼容 Object/SceneTask）。`List<? extends SceneTask>` 中编译器无法确定集合实际存的是 TalkPackage 还是 NetPackage，所以禁止 add（除了 null）；而 `List<? super SceneTask>` 可以 add SceneTask。B/C 说反，D 错误。
> **【思维链】** 看到"? extends / ? super" → 联想到"PECS：生产读、消费写" → 答案 A
> **【源码印证】** 本项目源码中 `List<SceneTask> sceneTaskList`（`SceneTest.java:36`）使用具体泛型；若设计通用展示方法即可用 `List<? extends SceneTask>` 保证只读安全——理解源码中的泛型约束后，通配符是其扩展场景。
> **【举一反三】** 无界通配符 `?`（只能读 Object）、通配符与泛型方法 `static <T> void foo(List<T> list)` 的区别、数组协变 vs 泛型不变（`List<Object>` 不能赋给 `List<String>`）。

---

### 选择题 1.25（难度：★★★）— 知识点：枚举进阶 values() 与 getMsgByCode

**场景**：`ErrorCodeEnum.getMsgByCode(4002)` 内部通过 `for (ErrorCodeEnum value : ErrorCodeEnum.values())` 遍历匹配 code 返回"余额不足"。关于 `values()`，正确的是？

A. `values()` 是编译器为枚举类自动生成的静态方法，返回枚举常量的数组（按定义顺序），forEach 可直接遍历
B. `values()` 定义在 java.lang.Enum 中
C. `values()` 返回 List 集合
D. `values()` 每次返回相同的常量（不新创建对象，直接返回已初始化的常量数组）

> **【答案】** A
> **【解析】** `values()` 与 `valueOf(String)` 都是**编译器为每个枚举类自动生成**的静态方法（并非来自父类 Enum，所以答案 B 错），`values()` 返回按声明顺序排列的枚举常量数组。C 错误——返回的是数组不是 List。D 看似对但题干问 values() 本身——values() 返回的数组在规范上每次调用会新建一个数组副本（虽然元素是同一批常量对象），"返回相同的常量"说法含混，A 是最准确最本质的表述。
> **【思维链】** 看到"ErrorCodeEnum.values() for 循环" → 联想到"values() 编译器生成、返回常量数组" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/common/enums/ErrorCodeEnum.java:30-37` `public static String getMsgByCode(int code) { for (ErrorCodeEnum value : ErrorCodeEnum.values()) { if (value.code == code) return value.msg; } return null; }`。
> **【举一反三】** valueOf(String name) 与 ordinal() 的下标陷阱（枚举顺序变化会导致数据库存储的 ordinal 错位）、枚举序列化、枚举 + switch 在错误码分发中的应用。

---

### 选择题 1.26（难度：★★★）— 知识点：抽象类 vs 接口、继承与接口的配合

**场景**：套餐体系"双轨并行"——`ServicePackage` 抽象类负责公共属性（name/price）与构造，`CallService/SendService/NetService` 接口负责能力声明。为什么要"继承抽象类 + 实现接口"并用，而不是只用接口或只用继承？

A. 抽象类体现 is-a（"话唠套餐是一种套餐"），可复用属性与构造；接口体现 can-do（"能通话/能发短信"），且一个类可多实现接口、但不能多继承类——用接口弥补 Java 单继承的局限，实现能力灵活组合
B. 接口无法定义方法，所以必须配合抽象类
C. 因为抽象类不能定义属性
D. 因为接口不能被类实现

> **【答案】** A
> **【解析】** 设计分层：**继承抽象类 = 复用结构**（name/price、带参构造、showInfo 模板），体现 is-a 共性；**实现接口 = 声明能力**，体现 can-do 差异。TalkPackage 继承 ServicePackage（拿到 name/price）同时实现 CallService+SendService（声明能通话发短信）；SupperPackage 实现全部三个接口成为"全能套餐"。Java 类只能单继承，但能多实现接口——接口弥补单继承的能力组合限制。B/C/D 均错误（接口能定义方法签名与 default 方法、抽象类能定义属性、接口正是被类实现的）。
> **【思维链】** 看到"extends 抽象类 + implements 多个接口" → 联想到"is-a 复用结构 + can-do 声明能力 + 单继承多实现" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/packagebase/Impl/TalkPackage.java:21` `extends ServicePackage implements CallService, SendService`；`SupperPackage.java:41` `extends ServicePackage implements CallService, NetService, SendService`；接口声明见 `service/service/CallService.java:11-18`。
> **【举一反三】** Java8 后接口的 default 方法如何避免接口演化破坏实现类、抽象类与接口何时选谁（有状态/模板方法用抽象类，纯契约/多组合用接口）、接口多实现的重名 default 方法冲突解决。

---

### 选择题 1.27（难度：★★★）— 知识点：多态深度、编译期类型 vs 运行期类型

**场景**：某同学写了 `ServicePackage p = new TalkPackage(); p.call(10, card);` 企图调用通话方法。这段代码编译能通过吗？

A. 不能通过编译——编译器只认引用类型 ServicePackage，而 ServicePackage 中并没有定义 call() 方法；编译期绑定到引用类型，运行期才动态绑定到实际对象
B. 能通过，运行期调用 TalkPackage 的 call()
C. 能通过，运行期报 NoSuchMethodError
D. 不能通过编译，因为 TalkPackage 不能 new

> **【答案】** A
> **【解析】** 多态的编译/运行双重视角：**编译期看引用类型**——p 的静态类型是 ServicePackage，编译器检查 ServicePackage 有无 call()，没有则直接编译错误；**运行期看实际类型**——方法若被调用则动态分发到 TalkPackage。因此要调用 call()，要么把引用声明为 TalkPackage，要么先 instanceof 再向下转型。这也正是 MobileCard 必须 `(CallService) servicePackage` 强转后才能调 call 的原因。B/C 都建立在"能编译"的错误前提上；D 错误，TalkPackage 有 public 无参构造可以被 new。
> **【思维链】** 看到"父类引用调子类独有方法" → 联想到"编译看引用类型（方法必须存在）" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/MobileCard.java:88-92` 先 `instanceof CallService` 判断能力，再 `CallService callService = (CallService) servicePackage;` 向下转型，最后 `callService.call(time, this);`——正因为 ServicePackage 没有 call()，才需要转型到接口类型调用。
> **【举一反三】** 向下转型的安全性（配合 instanceof）、动态绑定 vs 静态绑定（重载是静态绑定/编译期确定，重写是动态绑定/运行期确定）、虚方法表（vtable）的查找机制。

---

### 选择题 1.28（难度：★★★）— 知识点：异常体系进阶、Error vs Exception、异常处理策略

**场景**：`TalkPackage.call()` 开头对参数做防御性校验，`if (time < 0) throw new BusinessException(PARAM_ERROR)`——非法参数直接抛出。结合异常体系，下列说法正确的是？

A. Error（如 OutOfMemoryError）是 JVM 级严重错误，程序通常无法恢复，不应 catch 后当作业务错误处理；业务参数校验错误属于"可预期异常"，用运行时业务异常快速失败（fail-fast）最合适，无需在源头 try-catch
B. Error 也是可恢复的，应该全部捕获处理
C. 参数校验错误应该用 Error 类型
D. 校验失败应该 return null 而不是抛异常

> **【答案】** A
> **【解析】** 异常处理分层：**Error** 是 JVM 内部严重故障（内存耗尽、栈溢出），程序无从恢复，通常只记录日志不捕获；**检查异常**用于可恢复的外部异常（IO、网络）；**运行时异常**用于程序自身的缺陷（非法参数、空指针、余额不足）。参数非法的处理策略是**快速失败**：源头直接 throw 业务异常，由上层统一处理，而不在源头 try-catch 吞掉或 return null（掩盖错误、丢失语义）。D 错误——return null 会把错误延迟到下游 NPE。
> **【思维链】** 看到"if (time < 0) throw 业务异常" → 联想到"fail-fast + 分层异常策略（Error 不可恢复）" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/packagebase/Impl/TalkPackage.java:50-53` 参数防御 + `throw new BusinessException(ErrorCodeEnum.PARAM_ERROR)`；`MobileCard.java:96-98` 由调用方统一 catch 记录日志（而不是源头吞异常）。
> **【举一反三】** 什么场景适合捕获 Error（个别如 AssertionError）、检查异常 vs 运行时异常的选择（可恢复且调用方可处理→检查；编程错误/业务规则→运行时）、异常吞掉的危害（log.error 后无处置）。

---

### 选择题 1.29（难度：★★★）— 知识点：集合进阶、fail-fast、遍历中删除

**场景**：若在 for-each 循环中遍历 `sceneTaskList` 时执行 `sceneTaskList.remove(task)` 删除元素，会怎样？

A. 抛 ConcurrentModificationException（fail-fast 机制）——for-each 底层用迭代器，遍历中结构性修改集合会使迭代器检测到 modCount 变化而快速失败；应改用 Iterator.remove() 或 collect 收集后统一删除
B. 正常删除，不受影响
C. 会漏删最后一个元素但不会抛异常
D. 编译错误

> **【答案】** A
> **【解析】** for-each 的底层是 Iterator，ArrayList 内部维护 modCount（结构性修改次数）与迭代器的 expectedModCount；循环中 remove 使 modCount 变化，下次调用 hasNext/next 时校验不一致就抛 ConcurrentModificationException——即 **fail-fast** 机制，用于尽早暴露并发/误用问题。安全删除方式：`Iterator.remove()`（同步 expectedModCount）、或先用 stream 过滤收集新集合再整体替换。C 是某些场景（如普通 for 倒序删除）的现象，但不是 for-each 的行为；B/D 错误。
> **【思维链】** 看到"遍历中 remove" → 联想到"fail-fast + modCount 校验 + Iterator.remove()" → 答案 A
> **【源码印证】** 本项目 `SceneTest.java:36` 创建的 `List<SceneTask> sceneTaskList` 未在遍历中修改集合（遍历只读执行场景，安全）；若面试改造，即可引出现有 `ArrayList` 的 modCount/fail-fast 机制。
> **【举一反三】** HashMap 的 fail-fast 与线程不安全、ConcurrentHashMap 为什么迭代不抛 ConcurrentModificationException（弱一致性迭代器）、普通 for 循环倒序删除的 trick、removeIf 与 Collection.removeIf 方法。

---

### 选择题 1.30（难度：★★★）— 知识点：OOP 思想综合、面向接口编程、开闭原则（OCP）

**场景**：运营商要新增"家庭套餐"（含通话 300 分钟 + 短信 100 条，不含上网），按当前系统的设计，最符合 OOP 原则的扩展方式是？

A. 新增 `FamilyPackage extends ServicePackage implements CallService, SendService`，重写 showInfo，实现 call/send 计费逻辑；现有 MobileCard、三个服务接口、其他套餐代码完全不用改动——面向接口编程 + 开闭原则（对扩展开放、对修改关闭）
B. 修改 TalkPackage，给它加一个 boolean 判断是不是家庭套餐
C. 修改 MobileCard，增加 if-else 分支判断套餐类型
D. 修改 CallService 接口，增加一个参数

> **【答案】** A
> **【解析】** 现有架构面向接口编程：MobileCard 只依赖 ServicePackage（父类）和三个能力接口，通过 instanceof 判断能力、动态绑定调用实现——**新增套餐只需新增一个实现类**，零侵入零修改。这正是开闭原则（OCP）和依赖倒置（面向抽象不面向具体）的收益。B/C/D 都是"修改既有代码"的坏味道，破坏开闭原则，且套餐种类越多 if-else 越臃肿（违背开闭、可维护性差）。
> **【思维链】** 看到"新增套餐怎么改" → 联想到"开闭原则 + 面向接口/抽象编程" → 答案 A
> **【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/MobileCard.java:88` `if(servicePackage instanceof CallService)` 面向接口判断能力；`App.java:18-24` 用同一个 MobileCard 承载超级套餐并正常计费——充分证明"新增实现类即可接入"。
> **【举一反三】** 里氏替换原则（子类对象可替换父类对象而行为正确）、依赖倒置原则（细节依赖抽象）、策略模式（套餐即策略）在计费系统中的体现、模板方法模式（抽象类定义骨架）。

---

## 二、简答题（8 题）

### 简答题 1.1（难度：★★★）— 知识点：OOP 三大特性（封装、继承、多态）

**【STAR 场景】**
- **Situation**：cmcc-business-service 移动套餐计费系统中，需要为三种不同套餐（话唠/网虫/超级）统一管理手机卡属性、实现差异化计费，并要求未来可平滑扩展新套餐。
- **Task**：用 OOP 思想设计一个既复用公共结构、又能灵活扩展能力的套餐体系。
- **Action**：采用"封装 + 继承 + 接口 + 多态"的组合：MobileCard 用 private 封装字段 + getter/setter 暴露访问；抽象类 ServicePackage 抽取 name/price 公共属性；CallService/SendService/NetService 接口声明能力；三种套餐继承抽象类并选择性实现接口。
- **Result**：新增套餐只需新增实现类，MobileCard 通过 instanceof 判断能力、动态绑定调用计费，零修改即完成扩展。

**【参考答案】**
在计费系统中，三大特性各司其职：
1. **封装**：MobileCard 的所有字段（cardNumber、balance、consumAmount 等）都是 private，外部只能通过 getter/setter 访问，配合 recharge/changePackage/call 等方法把对数据的操作约束在类内部，防止余额被随意篡改，这是面向对象安全性的第一道防线。
2. **继承（is-a）**：ServicePackage 抽象类定义套餐公共属性 name/price 和抽象方法 showInfo()，三种套餐 extends 它，复用月租与名称属性、通过 super 调用父类构造，体现"话唠套餐是一种套餐"的共性抽取。
3. **多态**：MobileCard 的 servicePackage 字段声明为父类类型，实际指向子类对象。调用 showInfo() 时运行期动态绑定到具体套餐的重写方法；计费时通过 `servicePackage instanceof CallService` 判断能力后转型调用，父类引用一处、行为千变万化。
这套设计同时实践了开闭原则——新增"家庭套餐"只需新增一个 implements CallService/SendService 的类，既有代码一行不改。

**【思维链】**
1. **为什么用继承+接口而非一个类解决？** 继承抽取 is-a 共性（属性/构造复用），接口声明 can-do 差异（能力组合），二者互补，避免重复代码又保持灵活。
2. **核心原理**：多态的动态绑定——编译期看引用类型确定方法可调用性，运行期按堆中对象真实类型分发方法。
3. **踩过的坑**：若把套餐类型判断写成 `if (packageName.equals("话唠"))` 的硬编码，新增套餐必须改原类，违反开闭原则——所以必须面向接口/抽象编程，用 instanceof 判断能力而非名称。

**【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/MobileCard.java:20-34`（private 字段）、`:42-52`（构造）、`:88`（instanceof 多态判断）；`service/packagebase/ServicePackage.java:15-35`（抽象类）；`service/packagebase/Impl/TalkPackage.java:21`（继承+接口）。
**【延伸考点】** 三大特性的优缺点、如何用 UML 类图表达本系统结构、里氏替换原则在多态中的体现。

---

### 简答题 1.2（难度：★★★）— 知识点：抽象类 vs 接口

**【STAR 场景】**
- **Situation**：设计套餐体系时，面临一个选择：公共属性（name/price）和能力声明（能通话/能发短信/能上网）怎么组织？
- **Task**：确定 ServicePackage 与三个服务接口的职责边界，避免把接口当属性容器、把抽象类当纯契约。
- **Action**：抽象类负责"有状态的结构复用"（属性+构造+模板），接口负责"无状态的能力契约"（方法签名）；套餐既继承抽象类又实现多个接口。
- **Result**：TalkPackage 一行代码同时获得属性复用与双能力声明，SupperPackage 组合三能力，架构清晰。

**【参考答案】**
抽象类与接口的选型，我按四个维度判断：
1. **关系语义**：抽象类表达 is-a（话唠套餐**是**一种套餐），接口表达 can-do（该套餐**能**通话）。这是"继承共性与实现能力"的分工。
2. **成员能力**：抽象类可有实例字段（name/price）、构造方法、具体方法，适合承载"有状态"的公共代码；接口（Java8 前）只能有抽象方法，Java8 后可有 default/static 方法但**不能有实例字段**，适合纯行为契约。
3. **继承限制**：一个类只能 extends 一个抽象类，但可以 implements 多个接口。SupperPackage 实现全部三个接口正是利用"多实现"做能力组合；若都用抽象类则无法同时是"通话套餐"又"上网套餐"。
4. **演进方向**：JDK8 之后 default 方法削弱了两者的差距，但**语义**仍是决定性因素——有模板方法、有公共状态用抽象类；定义规范、强调组合用接口。
在本系统中，ServicePackage 抽象类定义套餐"骨架"（属性 + showInfo 抽象模板），接口定义"能力"（计费契约），是教科书式的分工。

**【思维链】**
1. **为什么不用接口实现公共属性？** 接口字段隐式 public static final，不能持有可变的套餐属性——公共状态必须放抽象类。
2. **核心原理**：抽象类"是什么"（有状态模板），接口"能做什么"（无状态契约），Java 单继承多实现决定了二者必须配合。
3. **踩过的坑**：曾试图用接口替代抽象类，发现 name/price 无法实例化存储，被迫改回抽象类——选型先看"要不要状态"。

**【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/packagebase/ServicePackage.java:15` `public abstract class ServicePackage`（含 protected 字段 L17-19、构造 L26-30、抽象方法 L35）；`service/service/CallService.java:11-18`（纯方法签名契约）；`service/packagebase/Impl/SupperPackage.java:41` `implements CallService, NetService, SendService` 多接口组合。
**【延伸考点】** Java8 接口 default 方法场景、抽象类模板方法模式与接口策略模式对比、接口与抽象类的历史演进（Java8/9/17）。

---

### 简答题 1.3（难度：★★★）— 知识点：多态、动态绑定原理

**【STAR 场景】**
- **Situation**：MobileCard 的 servicePackage 字段类型是父类 ServicePackage，实际存放 TalkPackage/NetPackage/SupperPackage 等子类对象。
- **Task**：解释为什么调用 showInfo() 或计费方法时，能精确执行到正确套餐的实现，而不是统一执行父类方法。
- **Action**：利用 Java 的动态绑定（运行时多态）机制，配合 instanceof 与向下转型调用接口方法。
- **Result**：用户办理什么套餐，showInfo() 就展示什么套餐信息；call() 就按对应套餐规则计费，逻辑零分支。

**【参考答案】**
多态指"同一个引用类型，指向不同实际对象，调用同一方法表现出不同行为"，其底层是**动态绑定**（运行时多态）：
1. **两个"类型"**：引用变量的**编译期类型**（静态类型）决定"能调用哪些方法"（编译器检查）；对象在堆中的**运行期实际类型**决定"方法执行谁的实现"。`MobileCard.servicePackage` 静态类型是 ServicePackage，所以能调用 showInfo()（父类有），但不能直接调用 call()（父类没有）——这解释了为什么代码里要先 instanceof 再转型到 CallService。
2. **重写 + 方法表查找**：子类（TalkPackage）重写了 showInfo()。运行期 JVM 依据堆中对象的实际类型，通过类的方法表（vtable）定位到 TalkPackage.showInfo() 执行——这就是"编译期不决定、运行期才决定"。
3. **动态绑定适用条件**：方法被重写且通过父类/接口引用调用。而重载（overload）属于静态绑定，编译期按参数列表确定调用哪个。
4. **转型**：向上转型（子类→父类）自动安全；向下转型（父类→子类/接口）必须先用 instanceof 判断，否则可能 ClassCastException。

**【思维链】**
1. **为什么编译期不直接绑定子类方法？** 编译期无法预知引用未来指向哪个子类，只能按静态类型校验；把决策推迟到运行期换取灵活性。
2. **核心原理**：重写 + 方法表查找 + 编译/运行双类型。
3. **踩过的坑**：直接 `((TalkPackage)servicePackage).call()` 没先判断 instanceof，对 NetPackage 强转直接 ClassCastException——所以源码用 `instanceof CallService` 做能力门禁。

**【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/MobileCard.java:24`（父类类型字段）、`:88-92`（instanceof + 转型 + 调用）、`:51`（showInfo 动态绑定）；`service/packagebase/Impl/TalkPackage.java:40-42`（重写 showInfo）。
**【延伸考点】** 虚方法表 vtable 的内存模型、动态绑定 vs 静态绑定判定题、向下转型安全规范、多态在策略模式中的应用。

---

### 简答题 1.4（难度：★★★）— 知识点：异常体系设计、BusinessException + ErrorCodeEnum

**【STAR 场景】**
- **Situation**：计费业务中"余额不足、套餐不支持、参数非法、充值金额错误"等错误频繁且形态各异，需要在业务代码中快速抛出、在统一出口友好处理。
- **Task**：设计一套统一、可扩展、对调用方友好的异常体系。
- **Action**：自定义 `BusinessException extends RuntimeException` 携带 code/msg；用 `ErrorCodeEnum` 枚举集中管理所有错误码；源头 fail-fast 抛出，调用方 catch 记录日志，后续可接 Spring 全局异常处理器。
- **Result**：五类业务错误全部用"枚举常量 + 一条 throw"表达，错误码与文案一处维护，全局可识别。

**【参考答案】**
我把异常体系从三个层面设计：
1. **错误码枚举（ErrorCodeEnum）**：枚举天然适合做错误码——编译期类型安全、常量集中管理、可携带结构化数据。本系统定义 PARAM_ERROR(4001)/BALANCE_NOT_ENOUGH(4002)/SERVICE_NOT_SUPPORT(4003)/RECHARGE_ERROR(4004)/PACKAGE_NOT_NULL(4005)，每个常量私有构造绑定 code/msg，并提供 `getMsgByCode` 静态遍历查询。
2. **自定义业务异常（BusinessException）**：继承 RuntimeException 使它是**非检查异常**——业务代码 throw 时无需到处声明 throws，交给统一出口处理；持有 final 的 code/msg 两个字段，构造时从枚举取值，`e.getCode()` 可精确识别错误类型，`e.getMessage()` 可直接展示给用户。
3. **处理策略**：源头（套餐计费、充值）校验失败直接 throw 快速失败；MobileCard 这层 catch 后 log.error 记录上下文（手机号、异常详情）；更完善的做法是接入 Spring `@RestControllerAdvice` + `@ExceptionHandler(BusinessException.class)`，把 code/msg 统一封装成 JSON 响应。
选择运行时异常而非检查异常，还因为 Spring 事务默认对 RuntimeException 回滚，业务异常能自动触发事务回滚，避免脏数据。

**【思维链】**
1. **为什么用枚举不用常量类？** 枚举类型安全（传参受限）、自带属性、values() 可遍历；常量类只能比对值。
2. **为什么继承 RuntimeException？** 非检查异常免去繁琐 throws；配合 Spring 事务回滚。
3. **踩过的坑**：最初 BusinessException 继承 Exception 导致每个调用处都要 try-catch/throws，代码污染严重；改为 RuntimeException 后整洁且可自动回滚。

**【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/common/enums/BusinessException.java:10-22`（继承 RuntimeException、code/msg、枚举构造）；`common/enums/ErrorCodeEnum.java:11-37`（五个错误码 + getMsgByCode）；`service/packagebase/Impl/TalkPackage.java:52`、`service/entity/MobileCard.java:63`（throw 使用）；`MobileCard.java:96-98`（catch 记录）。
**【延伸考点】** Spring 全局异常处理器写法、错误码表设计规范（分段划分业务模块）、异常 vs 返回值（Result<T> 包装）的取舍、try-catch 的性能影响。

---

### 简答题 1.5（难度：★★★）— 知识点：枚举 enum 详解与错误码管理

**【STAR 场景】**
- **Situation**：系统需要一套稳定、可扩展、便于前后端协作的错误码体系。
- **Task**：设计错误码的载体，要求类型安全、支持附带描述、支持按 code 反查。
- **Action**：使用 enum 定义 ErrorCodeEnum，每个常量携带 code 和 msg，构造私有化，提供静态反查方法与 Lombok getter。
- **Result**：错误码与描述集中一处，IDE 可提示补全，运行期按需反查文案。

**【参考答案】**
枚举在 Java 中远不止"常量列表"：它编译后是一个继承了 java.lang.Enum 的 final 类，每个枚举常量都是该类的静态实例。基于此我把它用于错误码管理：
1. **带状态的枚举**：`PARAM_ERROR(4001, "参数不合法")` 这种写法等价于定义时调用私有构造方法 new 出一个带 code/msg 的实例。所以枚举可以携带任意结构化数据，这是它优于常量类的关键。
2. **编译器生成的方法**：`values()` 返回按声明顺序排列的常量数组（for-each 遍历），`valueOf(String)` 按名字反查，`name()`/`ordinal()` 提供内置信息。`getMsgByCode` 就是遍历 values() 实现的。
3. **构造器私有**：枚举构造器隐式 private，外部无法 new，保证系统中只有这五个错误码实例——从语言层面杜绝"魔法数字"散落。
4. **可扩展行为**：枚举还能实现接口（如定义 `int getCode()`）、配合 switch-case 做错误分发；未来新增错误码只改枚举一处，所有引用处自动感知。
注意：不应把 ordinal() 存入数据库做持久化，枚举顺序调整会导致错位——应存 code 值。

**【思维链】**
1. **为什么枚举适合错误码？** 类型安全 + 编译期检查 + 自带属性 + 隐式单例。
2. **核心原理**：枚举常量 = 类的静态实例，构造器私有。
3. **踩过的坑**：数据库存 ordinal() 导致新增枚举后历史数据错位——改用显式 code 字段持久化。

**【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/common/enums/ErrorCodeEnum.java:10-23`（枚举常量 + 私有构造 + 字段）、`:30-37`（getMsgByCode 用 values() 遍历）；`common/enums/BusinessException.java:18-22`（`super(errorCode.getMsg()); this.code = errorCode.getCode();`）。
**【延伸考点】** 枚举实现接口、枚举的 switch-case、枚举单例模式、枚举与 JSON 序列化（@JsonValue 控制输出）。

---

### 简答题 1.6（难度：★★★）— 知识点：集合选型（List / Map，ArrayList / LinkedList / HashMap）

**【STAR 场景】**
- **Situation**：SceneTest 需要存储三个生活场景任务：既想按"顺序"执行全部场景，又想按"场景名"快速定位单个场景。
- **Task**：为两种不同的数据访问模式选择合适的数据结构。
- **Action**：顺序执行用 `List<SceneTask>`（ArrayList 实现）存储；按名查找用 `Map<String, SceneTask>`（HashMap 实现），key 为场景名，value 为任务对象。
- **Result**：一次创建、两种视角：List 保证顺序与遍历，Map 保证 O(1) 定位，配合 Stream 批量执行。

**【参考答案】**
选型本质是"匹配数据访问模式"，我的决策过程：
1. **List 语义——有序集合，允许重复**：三个场景要按"先通话、再短信、最后上网"的顺序执行，ArrayList 底层数组按下标访问 O(1)，顺序遍历高效；LinkedList 底层双向链表头尾操作快但随机访问 O(n)，本场景无频繁插入删除，选 ArrayList 最合适。
2. **Map 语义——key 快速定位**：`sceneTaskMap.get("NET")` 要 O(1) 拿到上网场景，HashMap 的数组+链表+红黑树结构支持。HashMap 允许 null、线程不安全；若多线程共享写入，需换 ConcurrentHashMap（CAS+synchronized 细粒度锁、不允许 null）。
3. **组合使用**：同一批任务既入 List 又入 Map（两视图复用同一对象引用），体现"集合是存储结构、选择取决于访问模式"。用 `sceneTaskList.stream().forEach(t -> sceneTaskMap.put(t.getSceneName(), t))` 一次性完成映射。
4. **额外考量**：若要按场景名有序遍历可用 TreeMap（红黑树）或 LinkedHashMap（维护插入序）；要控制顺序遍历可看 ListIterator。

**【思维链】**
1. **为什么同一个场景既存 List 又存 Map？** 两种查询模式需求并存——顺序执行与按键定位无法用单一结构同时最优。
2. **核心原理**：ArrayList 数组随机访问 O(1) vs LinkedList 链表 O(n)；HashMap 哈希寻址 O(1)。
3. **踩过的坑**：多线程环境误用 HashMap 导致数据丢失——并发写必须 ConcurrentHashMap；HashMap 的默认加载因子 0.75 触发的扩容会影响性能。

**【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/SceneTest.java:36`（`List<SceneTask> ... new ArrayList<>()`）、`:45`（`Map<String,SceneTask> ... new HashMap<>()`）、`:51`（Stream 转 Map）、`:62-63`（`sceneTaskMap.get("NET")` 按 key 定位）。
**【延伸考点】** HashMap 的 put/get 源码流程、扩容机制与加载因子、TreeMap/LinkedHashMap 使用场景、ArrayList 与 LinkedList 的实际性能对比。

---

### 简答题 1.7（难度：★★★）— 知识点：Lambda + Stream 流、行为参数化

**【STAR 场景】**
- **Situation**：SceneTest 中需要把"通话 70 分钟、群发短信 40 条、刷流量 15"三个动作封装成可独立执行的任务，并支持统一调度与按名调度。
- **Task**：把"业务动作"从"调度流程"中解耦，避免写大量 if-else 分发。
- **Action**：用函数式接口 Consumer<MobileCard> 把动作封装为"行为对象"存入 SceneTask；用 Lambda 简化写法；用 Stream 的 forEach 批量执行；用 Map 按名取任务。
- **Result**：三个场景任务一行一个 Lambda 定义完成，批量执行与单独执行共用同一段调度代码，新增场景零改动。

**【参考答案】**
核心是**行为参数化**——把"做什么"作为参数传给"怎么调度"：
1. **行为封装**：SceneTask 持有 `Consumer<MobileCard> sceneAction`（Consumer 有参无返回，正适合"拿卡去执行动作"）。`c -> c.call(70)` 是 Consumer 的匿名实现，等价于 `new Consumer<MobileCard>() { public void accept(MobileCard c) { c.call(70); } }`，但更简洁——Lambda 就是函数式接口（仅一个抽象方法）的简写。
2. **调度解耦**：调度方只做"取任务→执行 accept(userCard)"，完全不关心动作是什么；新增场景只需 new SceneTask 传入新 Lambda，调度代码零修改——这是对开闭原则的又一体现。
3. **Stream 流水线**：`sceneTaskList.stream().forEach(...)` 中 stream() 开启流，forEach 是终端操作触发执行。Stream 特性：不修改原集合、中间操作惰性求值、一次性消费。BoxTest 中 `filter(s -> s.getAge()>18).sorted(...).map(...).collect(...)` 展示了完整流水线——filter 过滤、map 转换、sorted 排序、collect 收集。
4. **闭包**：Lambda 可捕获外部 effectively final 局部变量，形成闭包，使行为携带上下文。

**【思维链】**
1. **为什么用 Consumer 而不用 Runnable/Callable？** Consumer 有参无返回匹配"操作一个 MobileCard"；Runnable 无参、Callable 有返回，语义不符。
2. **核心原理**：函数式接口 + Lambda 简写 + Stream 惰性求值/终端触发。
3. **踩过的坑**：Lambda 引用外部变量后尝试重新赋值导致编译错误——Java 要求捕获变量 effectively final；Stream 重复 forEach 抛 IllegalStateException（一次性）。

**【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/entity/SceneTask.java:21`（`Consumer<MobileCard> sceneAction`）、`SceneTest.java:39-41`（Lambda 封装行为）、`:54-57`（Stream forEach 批量执行）、`:62-63`（Map 按名取任务单独执行）；`collection/BoxTest.java:20-30`（filter/sorted/map/collect 流水线）。
**【延伸考点】** 四大函数式接口的组合方法（andThen/compose/negate）、方法引用、parallelStream 并行流性能与线程安全、Stream 与 for 循环的性能取舍。

---

### 简答题 1.8（难度：★★★）— 知识点：泛型 Generic、通配符、四大函数式接口综合

**【STAR 场景】**
- **Situation**：SceneTest 需要保证集合里只能存放场景任务、Map 的 key 只能是场景名，且场景动作的类型必须安全可执行。
- **Task**：让编译器在开发期就拦截类型错误，同时考虑复用 API 时如何兼容子类集合。
- **Action**：使用 `List<SceneTask>`、`Map<String, SceneTask>` 泛型约束；理解类型擦除；掌握 `? extends`/`? super` 通配符应对 API 复用；用 Consumer/Supplier/Function/Predicate 封装不同形态的行为。
- **Result**：把类型错误消灭在编译期，集合 API 既安全又可扩展。

**【参考答案】**
泛型与函数式接口配合，构成类型安全的"行为体系"：
1. **泛型=编译期类型安全**：`List<SceneTask>` 声明后，误放 String 会在编译期直接报错，`get()` 返回即 SceneTask 免强转。原理是**类型擦除**——编译期检查后，运行期类型参数被擦除为 Object/上界，因此泛型是编译期机制而非运行期机制（不能用 instanceof 判断泛型类型）。
2. **通配符=PECS**：设计复用 API 时，`List<? extends SceneTask>`（上界）只读不写——编译器不知集合实际是哪个子类，禁止 add；`List<? super SceneTask>`（下界）可写不可安全读——add SceneTask 安全，但 get 只能得到 Object。原则：Producer（提供数据）用 extends，Consumer（接收数据）用 super。
3. **泛型方法**：`static <T> void execute(T t)` 在方法级推导类型，比通配符更灵活；也可对泛型加边界 `<T extends ServicePackage>` 限制只能是套餐类型。
4. **四大函数式接口**：Consumer 有参无返（执行动作）、Supplier 无参有返（生成数据）、Function 有参有返（类型转换）、Predicate 有参返 boolean（过滤判断）。本系统用 Consumer 封装计费动作，BoxTest 用 Predicate（filter 条件）与 Function（map 转换）。
5. **约束**：泛型不能用于基本类型（用包装类）；不能 new `T[]`；静态上下文不能使用类的类型参数。

**【思维链】**
1. **为什么泛型是编译期而非运行期？** 类型擦除设计为兼容 JDK5 之前的旧字节码，换取向后兼容。
2. **核心原理**：编译期类型检查 + 擦除 + PECS 通配符读写规则。
3. **踩过的坑**：写 `List<Object> l = new ArrayList<String>()` 报错（泛型不变性）；用 `? extends` 的集合调用 add 编译失败时才真正理解 PECS。

**【源码印证】** `cmcc-business-service/src/main/java/com/cmcc/homework/service/SceneTest.java:36`（`List<SceneTask>`）、`:45`（`Map<String,SceneTask>`）；`service/entity/SceneTask.java:21`（`Consumer<MobileCard>`）；`collection/BoxTest.java:20-30`（Predicate/Function 在 Stream 中的应用）。
**【延伸考点】** 泛型擦除的桥方法、泛型方法类型推断、通配符的捕获转换、不可变集合与泛型协变（List<? extends T>）。

---

## 三、统计

| 题型 | 数量 | 难度分布 |
|------|------|----------|
| 选择题 | **30** | ★ 基础 9 题 / ★★ 进阶 12 题 / ★★★ 拔高 9 题 |
| 简答题 | **8** | ★★★ 8 题 |
| **合计** | **38** | |

> 本章覆盖知识点清单：OOP 思想、类与对象、封装 / private / getter-setter、继承 / is-a、抽象类 abstract、final、static、this、super、接口 can-do、多态动态绑定、instanceof、异常体系 Throwable-Error-Exception、RuntimeException 检查异常、try-catch-finally、throw-throws、自定义异常、枚举 enum、集合 List-ArrayList-LinkedList、Map-HashMap-ConcurrentHashMap、泛型 Generic、通配符 ? extends / ? super、Lambda 表达式、四大函数式接口 Consumer-Supplier-Function-Predicate、Stream 流 filter-map-sorted-collect。
