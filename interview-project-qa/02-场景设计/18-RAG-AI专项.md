# 模块六：RAG / Text2SQL / AI 专项面试题（20题）

> 基于 mall-ai/text2sql 项目真实代码，考察 RAG 检索增强生成、Text2SQL 自然语言转 SQL、LLM 调用与校验、AI 数据清洗等前沿技术
> 项目代码位于：`mall-ai/text2sql/`（Text2SQL 核心）+ `mall-ai/mall-Ai/`（AI 练习）+ `mall-ai/text2sql/text2sql-ai/`（DeepSeek LLM 客户端）

---

## 第一部分：RAG 检索增强生成（6题）

### Q1. 什么是 RAG？你们的项目里 RAG 用来做什么？

**📝 参考回答**

**RAG = Retrieval Augmented Generation（检索增强生成）**

**项目中的 RAG 应用**：
1. **Text2SQL Schema 增强**：用户提问时，先从数据库 Schema 缓存中检索相关的表结构，拼接进 Prompt 给 LLM，让 LLM 知道有哪些表和字段可用
2. **业务指标口径知识库**：不同部门对"销售额"口径不一致，把《业务指标口径手册》向量化存入向量数据库，检索后拼入 Prompt

**RAG 四步流程**：
```
用户提问："近30天销售额TOP10商品"
  │
  ▼
① 向量化：把问题转成 Embedding 向量
  │
  ▼
② 检索：从向量数据库找 TopK 相关文档片段
  │  (如"销售额口径：按下单时间算，含退款前")
  │
  ▼
③ 增强：检索结果 + 用户问题 拼接成完整 Prompt
  │
  ▼
④ 生成：LLM 根据增强后的 Prompt 生成 SQL
```

**📍 溯源定位**
- 代码位置：`text2sql-web/.../service/IntelligentResponseService.java`（Schema 检索增强）
- 代码位置：`text2sql-web/.../service/DatabaseSchemaService.java`（Schema 缓存）
- 文档位置：`text2sql/docs/2026-06-10-backend-enhancement-design.md`（四层架构设计）

---

### Q2. 你们项目中的 Schema 增强是怎么实现的？为什么不把全部表结构给 LLM？

**📝 参考回答**

**Schema 增强实现**（`DatabaseSchemaService`）：
```java
// 1. 从 MySQL 读取所有表结构（带缓存）
@Cacheable(value = "databaseSchema", key = "'allTables'")
public List<TableSchemaInfo> getAllTables() {
    // 查询 information_schema 获取表名+字段名+类型+注释
}

// 2. 根据用户问题关键词检索相关表（IntentAnalysisService）
public List<String> retrieveRelevantTables(String query) {
    // 关键词匹配：用户问"员工" → 匹配到 employee/department 表
}

// 3. 只把命中的表结构拼接给 LLM
List<MSchema> schemas = relevantTables.stream()
    .map(table -> schemaEnhancer.generateMSchema(table))
    .collect(Collectors.toList());
```

**为什么不把全部表结构给 LLM**：
- **上下文窗口限制**：DeepSeek 上下文有限，全塞进去浪费 Token
- **注意力稀释**：无关表会干扰 LLM 的判断，增加幻觉概率
- **成本**：Token 越多，API 调用越贵

**最佳实践**：Schema 裁剪（只检索与问题相关的表），本项目用关键词匹配 + 业务领域映射

**📍 溯源定位**
- 代码位置：`text2sql-web/.../service/DatabaseSchemaService.java`（Schema 读取与缓存）
- 代码位置：`text2sql-web/.../service/IntentAnalysisService.java`（意图分析 + 表匹配）
- 代码位置：`text2sql-core/.../service/Text2SQLService.java`（Schema 增强流程编排）

---

### Q3. 你们项目用向量数据库了吗？Embedding 模型是什么？

**📝 参考回答**

**本项目向量数据库选型**：Redis Stack（内置向量搜索模块 `RediSearch`）

**为什么选 Redis Stack**：
| 方案 | 优点 | 缺点 | 本项目选择 |
|------|------|------|-----------|
| Redis Stack | 部署简单，已有 Redis 基础设施 | 向量搜索性能有限（万级） | ✅ 数据量小，够用 |
| Milvus | 专业向量库，百亿级性能 | 部署复杂，运维成本高 | ❌ 杀鸡用牛刀 |
| Pinecone | SaaS 托管，零运维 | 收费，数据出站 | ❌ 本地部署要求 |

**Embedding 模型**：项目使用 `text-embedding-ada-002`（OpenAI）/ DeepSeek 的 Embedding API

**Redis 向量索引配置**：
```bash
FT.CREATE idx_docs ON HASH PREFIX 1 doc:
  SCHEMA content TEXT
  embedding VECTOR FLAT 6 TYPE FLOAT32 DIM 1536 DISTANCE_METRIC COSINE
```

**📍 溯源定位**
- 代码位置：`text2sql-web/.../config/CacheConfig.java`（缓存配置）
- 代码位置：`text2sql-core/.../cache/CacheManager.java`（缓存管理）

---

### Q4. RAG 和微调（Fine-tuning）有什么区别？什么场景选 RAG 什么场景选微调？

**📝 参考回答**

| 对比维度 | RAG | 微调（Fine-tuning） |
|---------|-----|-------------------|
| 原理 | 检索外部知识 + LLM 生成 | 更新模型参数 |
| 知识更新 | 改文档即可，秒级生效 | 重新训练，小时~天级 |
| 幻觉控制 | ✅ 强（检索结果约束） | ❌ 弱（模型仍可能编造） |
| 可解释性 | ✅ 可追溯来源文档 | ❌ 黑盒 |
| 成本 | 低（只付 API 调用费） | 高（训练 + 推理费用） |
| 长尾知识 | ✅ 擅长 | ❌ 不擅长 |

**选型建议**：
- **RAG**：知识频繁更新（业务口径）、需要可追溯（合规场景）、长尾知识（1000+ 文档）
- **微调**：模型风格/格式固定（如 SQL 输出格式）、模型能力提升（如让它更懂 SQL 语法）

**本项目**：Text2SQL 的 Schema 增强用 RAG（表结构变化快），SQL 生成格式用微调（固定输出 JSON）

**📍 溯源定位**
- 文档位置：`mall-micro-cloud/docs/interview/STAR-250道题目选择题+简答题/08-补充-AI与大数据.md`（RAG vs 微调对比）

---

### Q5. 你们项目中 RAG 的检索结果不准确怎么办？怎么优化召回率？

**📝 参考回答**

**检索不准确的常见原因及优化方案**：

| 问题 | 原因 | 优化方案 |
|------|------|---------|
| 检索不到相关文档 | Chunk 太大/太小 | 调整 Chunk 大小（256~512 tokens），重叠 10% |
| 语义不匹配 | Embedding 模型不够好 | 换领域专用 Embedding 模型 |
| 检索排序差 | 纯向量搜索不够 | 混合搜索（向量 + BM25 关键词） |
| 命中低质量文档 | 未过滤 | 加元数据过滤（时间、来源、置信度评分） |

**项目中的优化实践**：
```java
// 1. 多轮对话上下文压缩（CompressedContext）
// 保留最近5轮完整对话 + 历史摘要，不丢失上下文

// 2. 意图分析（IntentAnalysisService）
// 先识别用户意图，再匹配业务领域关键词，缩小检索范围

// 3. Schema 缓存（DatabaseSchemaService）
// 5分钟缓存，避免频繁查询 information_schema
```

**📍 溯源定位**
- 代码位置：`text2sql-web/.../service/CompressedContext.java`（上下文压缩）
- 代码位置：`text2sql-web/.../service/IntentAnalysisService.java`（意图分析）

---

### Q6. RAG 的"多轮对话"上下文管理怎么实现的？上下文太长怎么压缩？

**📝 参考回答**

**项目中的多轮对话实现**（`ConversationService` + `CompressedContext`）：

```java
// 1. 会话管理：每个会话有独立 sessionId
public class ConversationSession {
    private String sessionId;
    private String userId;
    private LocalDateTime createTime;
    private LocalDateTime lastAccessTime;
    private String historicalSummary;  // AI 生成的摘要
}

// 2. 上下文压缩策略
public class CompressedContext {
    private String historicalSummary;     // 历史摘要（AI 压缩的早期对话）
    private List<ContextTurn> fullTurns;  // 最近 N 轮完整对话
    private List<String> activeTables;    // 当前活跃的表
}
```

**压缩策略**：
```
第1-5轮：完整保留（MAX_FULL_TURNS=5）
第6-20轮：历史摘要 + 最近5轮完整
第21+轮：丢弃最旧，保留摘要
```

**会话过期**：30 天未访问自动清理（`@Scheduled` 定时任务）

**📍 溯源定位**
- 代码位置：`text2sql-web/.../service/ConversationService.java`
- 代码位置：`text2sql-web/.../service/CompressedContext.java`
- 代码位置：`text2sql-web/.../domain/conversation/ConversationSession.java`

---

## 第二部分：Text2SQL 核心（8题）

### Q7. Text2SQL 的整体架构是什么？分几层？

**📝 参考回答**

**四层递进式架构**（项目设计文档）：

```
┌─────────────────────────────────────────┐
│  D. 历史体验层（用户感知）                │
│  会话管理 / 查询历史 / 成功率统计        │
├─────────────────────────────────────────┤
│  B. 数据分析层（结果增强）                │
│  数据洞察 / 自动图表 / 趋势预测          │
├─────────────────────────────────────────┤
│  C. Schema智能层（知识增强）              │
│  Schema学习 / 表关系推理 / 字段语义      │
├─────────────────────────────────────────┤
│  A. 查询智能层（核心能力）                │
│  多轮对话 / SQL生成 / 错误修复 / 优化     │
└─────────────────────────────────────────┘
```

**核心流程**（`Text2SQLService.convertToSQL()`）：
```
自然语言查询
  → ① 意图识别（SELECT/INSERT/UPDATE/DELETE）
  → ② 复杂度评估（简单/中等/复杂）
  → ③ 检索相关表（Schema 裁剪）
  → ④ 生成 M-Schema 结构
  → ⑤ 构建 Prompt + 调用 LLM 生成 SQL
  → ⑥ 多层验证（语法/语义/安全/性能）
  → ⑦ 若失败 → 自动修复（最多 3 次）
  → ⑧ 返回最终 SQL
```

**📍 溯源定位**
- 代码位置：`text2sql-core/.../service/Text2SQLService.java`（核心编排）
- 文档位置：`text2sql/docs/2026-06-10-backend-enhancement-design.md`（四层架构图）

---

### Q8. Text2SQL 怎么调用 DeepSeek 大模型的？API 调用怎么做的？

**📝 参考回答**

**DeepSeek LLM 客户端**（`DeepSeekLLMClient`）：
```java
@Component
public class DeepSeekLLMClient implements LLMClient {
    // 使用 WebClient 调用 DeepSeek API（兼容 OpenAI 格式）
    private final WebClient webClient;
    private static final String ENDPOINT = "/v1/chat/completions";

    public LLMResponse chat(LLMRequest request) {
        // 1. 构建 HTTP 请求（POST）
        // 2. 设置 Header：Authorization = Bearer {apiKey}
        // 3. 发送请求体（model, messages, temperature, maxTokens）
        // 4. 设置超时 60s（timeout(Duration.ofSeconds(60))）
        // 5. block() 同步等待响应
        // 6. 解析返回的 JSON 为 LLMResponse
    }
}
```

**调用链**：
```
用户提问 → Controller → IntelligentResponseService
  → 构建 System Prompt（角色设定）
  → 构建 Schema Prompt（表结构）
  → 构建 User Prompt（用户问题 + Few-shot 示例）
  → LLMClient.chat(request) → DeepSeek API
  → 解析响应 → SQL 提取 → 验证 → 返回
```

**📍 溯源定位**
- 代码位置：`text2sql-ai/.../client/DeepSeekLLMClient.java`
- 代码位置：`text2sql-ai/.../client/LLMClient.java`（接口定义）
- 代码位置：`text2sql-ai/.../model/LLMRequest.java`、`LLMResponse.java`

---

### Q9. 你们项目怎么做的 SQL 安全校验？防止 LLM 生成 DROP/UPDATE/DELETE？

**📝 参考回答**

**多层安全校验机制**（`SQLValidatorService` + `SecurityValidator`）：

```java
// 1. 语法校验（SyntaxValidator）
// 使用 JSqlParser 解析 SQL，只允许 SELECT 语句
Statement statement = CCJSqlParserUtil.parse(sql);
if (!(statement instanceof Select)) {
    return SyntaxValidationResult.failure("只允许SELECT查询操作", "NOT_SELECT");
}

// 2. 安全校验（SecurityValidator）
// 检查 SQL 注入模式
private static final List<Pattern> SQL_INJECTION_PATTERNS = List.of(
    Pattern.compile("(?i)(drop|delete|truncate|alter|create|exec|execute)"),
    Pattern.compile("(?i)(union\\s+select)"),
    Pattern.compile("(?i)(insert\\s+into)")
);

// 3. 敏感字段保护（SecurityValidator）
// 禁止查询 password、id_card、phone 等敏感字段
private static final Set<String> SENSITIVE_COLUMNS = Set.of(
    "password", "pwd", "id_card", "phone", "email", "salary"
);

// 4. 性能校验（PerformanceEstimator）
// 使用 EXPLAIN 分析执行计划，避免慢查询
List<Map<String, Object>> explainResult = executeExplain(sql);
```

**四层校验结果**：
```java
public ValidationResult validate(String sql) {
    // 1. 语法验证（Syntax）
    // 2. 语义验证（表/列存在性）
    // 3. 安全验证（SQL注入/敏感字段）
    // 4. 性能验证（EXPLAIN 分析）
    return result;  // isValid=true/false
}
```

**📍 溯源定位**
- 代码位置：`text2sql-validator/.../service/SQLValidatorService.java`
- 代码位置：`text2sql-validator/.../security/SecurityValidator.java`
- 代码位置：`text2sql-validator/.../parser/SyntaxValidator.java`
- 代码位置：`text2sql-validator/.../performance/PerformanceEstimator.java`

---

### Q10. LLM 生成的 SQL 有语法错误怎么办？自动修复是怎么做的？

**📝 参考回答**

**SQL 自动修复闭环**（`SQLCorrectionService`）：

```java
@Service
public class SQLCorrectionService {
    private static final int MAX_CORRECTION_ATTEMPTS = 3;  // 最多修复 3 次

    public String correctSQL(String sql, ValidationResult validationResult) {
        String currentSQL = sql;

        for (int attempt = 1; attempt <= MAX_CORRECTION_ATTEMPTS; attempt++) {
            // 1. 构建修复 Prompt（原始 SQL + 错误信息 + 表结构）
            String correctionPrompt = buildCorrectionPrompt(currentSQL, validationResult);

            // 2. 调用 LLM 重写 SQL
            String correctedSQL = llmClient.generate(correctionPrompt);

            // 3. 重新验证
            ValidationResult reResult = validatorService.validate(correctedSQL);
            if (reResult.getIsValid()) {
                return correctedSQL;  // 修复成功
            }
            currentSQL = correctedSQL;
        }
        // 修复 3 次仍失败 → 返回错误信息给用户
        return currentSQL;
    }
}
```

**修复示例**：
```
用户问题："查询工资大于5000的员工"
LLM 生成："SELECT * FROM employee WHERE salary > 5000"
  → 校验失败：表名 employee 不存在，实际是 employees
  → 错误信息回喂 LLM
  → 重写："SELECT * FROM employees WHERE salary > 5000"
  → 校验通过 ✅
```

**📍 溯源定位**
- 代码位置：`text2sql-validator/.../service/SQLCorrectionService.java`
- 代码位置：`text2sql-validator/.../service/SQLValidatorService.java`

---

### Q11. 你们项目怎么分析用户意图的？怎么判断"查询"还是"修改"？

**📝 参考回答**

**意图分析**（`IntentAnalysisService` + `Text2SQLService.recognizeIntent()`）：

```java
// 关键词匹配分析
public QueryIntent recognizeIntent(String naturalLanguage) {
    String lowerQuery = naturalLanguage.toLowerCase();

    if (lowerQuery.contains("查询") || lowerQuery.contains("显示") ||
        lowerQuery.contains("获取") || lowerQuery.contains("统计") ||
        lowerQuery.contains("列出")) {
        return QueryIntent.SELECT;
    } else if (lowerQuery.contains("插入") || lowerQuery.contains("添加")) {
        return QueryIntent.INSERT;
    } else if (lowerQuery.contains("更新") || lowerQuery.contains("修改")) {
        return QueryIntent.UPDATE;
    } else if (lowerQuery.contains("删除")) {
        return QueryIntent.DELETE;
    }
    return QueryIntent.SELECT;  // 默认查询
}
```

**业务领域映射**：
```java
private static final Map<String, List<String>> BUSINESS_KEYWORDS = Map.of(
    "员工管理", Arrays.asList("员工", "职工", "工作人员", "雇员", "入职", "离职"),
    "订单管理", Arrays.asList("订单", "交易", "购买", "下单", "order", "transaction"),
    "销售分析", Arrays.asList("销售", "营收", "业绩", "sales", "revenue"),
    "库存管理", Arrays.asList("库存", "存货", "入库", "出库", "inventory", "stock")
);
```

**复杂度评估**（`assessComplexity()`）：
- 多表关联 +3 分
- 子查询 +2 分
- 聚合函数 +1 分
- 多条件 +1 分
- 总分 > 3 → 复杂查询

**📍 溯源定位**
- 代码位置：`text2sql-web/.../service/IntentAnalysisService.java`
- 代码位置：`text2sql-core/.../service/Text2SQLService.java`（recognizeIntent + assessComplexity）

---

### Q12. SQL 执行结果怎么返回前端的？分页和格式化怎么处理？

**📝 参考回答**

**SQL 执行流程**（`SQLExecutionService`）：

```java
@Service
public class SQLExecutionService {
    private final JdbcTemplate jdbcTemplate;

    public QueryResult executeQuery(String sql) {
        // 1. 安全检查：只允许 SELECT
        if (!upperSql.startsWith("SELECT")) {
            throw new IllegalArgumentException("只允许执行SELECT查询语句");
        }

        // 2. 执行查询
        long startTime = System.currentTimeMillis();
        List<Map<String, Object>> rows = jdbcTemplate.query(sql, new ColumnMapRowMapper());
        long duration = System.currentTimeMillis() - startTime;

        // 3. 自动限制结果集大小（防 OOM）
        int maxRows = 1000;
        if (rows.size() > maxRows) {
            rows = rows.subList(0, maxRows);
        }

        // 4. 返回结果（含列名、行数、耗时）
        return QueryResult.builder()
            .columns(extractColumns(sql))
            .rows(rows)
            .totalRows(rows.size())
            .executionTimeMs(duration)
            .build();
    }
}
```

**前端展示**：自动渲染为表格，支持排序、筛选、导出 CSV

**📍 溯源定位**
- 代码位置：`text2sql-web/.../service/SQLExecutionService.java`
- 代码位置：`text2sql-web/.../controller/Text2SQLController.java`

---

### Q13. Text2SQL 怎么处理"表名和字段名不存在"的幻觉问题？

**📝 参考回答**

**三层防护**：

**第一层：Schema 注入（防幻觉）**
```java
// 把真实表结构注入 Prompt
System.out.println(schemaPrompt);
// 输出：
// 表名: employees
// 字段: id(INT), name(VARCHAR), salary(DECIMAL), department_id(INT)
// 表名: departments
// 字段: id(INT), name(VARCHAR), manager_id(INT)
```

**第二层：语义验证（检幻觉）**
```java
// 验证 SQL 中引用的表和列是否真实存在
public SemanticValidationResult validate(Statement statement, SchemaMetadata schemaMetadata) {
    List<String> errors = new ArrayList<>();
    // 遍历 SQL 中的表引用 → 检查是否在 Schema 中
    // 遍历 SQL 中的列引用 → 检查是否在对应表中
    // 检查 JOIN 条件字段是否同一类型
}
```

**第三层：自动修复（修幻觉）**
```java
// 如果检测到表名错误 → 自动修正
// 错误：SELECT * FROM employee → 实际表名是 employees
// 修复：SELECT * FROM employees
```

**📍 溯源定位**
- 代码位置：`text2sql-validator/.../semantic/SemanticValidator.java`
- 代码位置：`text2sql-validator/.../service/SQLCorrectionService.java`

---

### Q14. 查询历史（QueryHistoryService）记录了什么？有什么用？

**📝 参考回答**

**查询历史记录字段**：
```java
public Long saveQueryHistory(String userId, String naturalLanguage,
                              String generatedSql, String finalSql,
                              Integer executionStatus, Long executionTimeMs,
                              Integer resultRows, Boolean validationPassed,
                              Integer feedbackStatus) {
    // userId: 谁查的
    // naturalLanguage: 自然语言问题
    // generatedSql: LLM 生成的 SQL
    // finalSql: 最终执行的 SQL（可能被修正过）
    // executionStatus: 0失败 1成功
    // executionTimeMs: 执行耗时
    // resultRows: 结果行数
    // validationPassed: 验证是否通过
    // feedbackStatus: 用户反馈（点赞/点踩）
}
```

**用途**：
1. **分析成功率**：统计 LLM 一次生成通过率，定位薄弱环节
2. **用户反馈**：点赞/点踩帮助改进 Prompt
3. **热门查询**：统计 Top N 高频查询，做缓存
4. **慢查询监控**：发现执行时间异常的 SQL

**📍 溯源定位**
- 代码位置：`text2sql-web/.../service/QueryHistoryService.java`

---

## 第三部分：AI 工程化与校验（6题）

### Q15. 大模型 API 调用超时怎么办？你们项目怎么兜底的？

**📝 参考回答**

**三层兜底策略**：

```java
// 1. 超时控制（60s 超时）
String responseJson = webClient.post()
    .uri(CHAT_COMPLETIONS_ENDPOINT)
    .bodyValue(request)
    .retrieve()
    .bodyToMono(String.class)
    .timeout(Duration.ofSeconds(60))  // 60s 超时
    .block();

// 2. 重试机制（3次重试）
@Retryable(
    value = {Text2SQLException.class},
    maxAttempts = 3,
    backoff = @Backoff(delay = 1000, multiplier = 2)
)
public LLMResponse chat(LLMRequest request) { ... }

// 3. 降级兜底（返回提示）
@Recover
public LLMResponse recover(Text2SQLException e) {
    log.error("LLM 调用失败，走降级: {}", e.getMessage());
    return LLMResponse.builder()
        .content("AI 服务暂时不可用，请稍后重试，或直接编写 SQL 查询")
        .build();
}
```

**📍 溯源定位**
- 代码位置：`text2sql-ai/.../client/DeepSeekLLMClient.java`（超时 + 重试）
- 代码位置：`text2sql-web/.../exception/GlobalExceptionHandler.java`（异常兜底）

---

### Q16. 调用 LLM 时 Token 用完了怎么办？怎么控制成本？

**📝 参考回答**

**Token 控制策略**：

```java
// 1. 限制输出长度
LLMRequest request = LLMRequest.builder()
    .model(getModelName())
    .messages(messages)
    .maxTokens(2048)  // 最大输出 2048 tokens
    .temperature(0.1)  // 低温度，更精确
    .build();

// 2. Schema 裁剪（只给相关表，不给全量）
// 用户问"员工" → 只给 employee/department 表结构

// 3. 上下文压缩（CompressedContext）
// 早期对话压缩为摘要，不保留完整对话

// 4. 缓存命中（CacheManager）
// 相同问题直接返回缓存结果，不调 LLM
```

**成本估算**：
- 输入：Schema（500 tokens）+ 问题（100 tokens）+ 示例（300 tokens）= 900 tokens
- 输出：SQL（100 tokens）= 100 tokens
- 每次调用 ≈ 1000 tokens
- 日调用 1000 次 × 1000 tokens = 100 万 tokens/天
- DeepSeek 价格 ≈ 0.5 元/百万 tokens → 日成本 ≈ 0.5 元

**📍 溯源定位**
- 代码位置：`text2sql-ai/.../model/LLMRequest.java`（maxTokens 配置）
- 代码位置：`text2sql-core/.../cache/CacheManager.java`（缓存）

---

### Q17. 你们项目怎么防止 LLM 编造不存在的 SQL 函数或语法？

**📝 参考回答**

**三防策略**：

**语法防（SyntaxValidator）**：JSqlParser 解析 SQL，不合法直接拒绝
```java
try {
    Statement statement = CCJSqlParserUtil.parse(sql);
} catch (JSQLParserException e) {
    return SyntaxValidationResult.failure("SQL 语法错误: " + e.getMessage());
}
```

**执行防（SQLExecutionService）**：试跑 SQL，报错则捕获
```java
try {
    List<Map<String, Object>> rows = jdbcTemplate.query(sql, new ColumnMapRowMapper());
} catch (Exception e) {
    // 执行异常 → 交给 ErrorFixService 修复
}
```

**语义防（SemanticValidator）**：检查函数和表列是否真实存在
```java
// 检查 SELECT 中的列是否在对应表中
for (SelectItem item : selectItems) {
    if (!columnExists(item, tableName)) {
        errors.add("列不存在: " + item);
    }
}
```

**📍 溯源定位**
- 代码位置：`text2sql-validator/.../parser/SyntaxValidator.java`
- 代码位置：`text2sql-validator/.../semantic/SemanticValidator.java`
- 代码位置：`text2sql-web/.../service/SQLExecutionService.java`

---

### Q18. 用户说"查一下上个月广东的订单"，LLM 怎么理解"上个月"和"广东"？

**📝 参考回答**

**时间理解**（项目中通过 Prompt 工程解决）：

```java
// System Prompt 中注入时间上下文
String systemPrompt = """
    当前时间：2026年8月20日
    你是一个数据分析师，根据用户的问题生成 SQL。
    - "上个月" → 2026年7月
    - "昨天" → 2026年8月19日
    - "这个月" → 2026年8月
    日期字段格式：create_time (DATETIME)
    """;
```

**地区理解**（通过 Schema 中的字段注释 + 业务知识）：
```java
// Schema 中字段注释
// 表 orders 字段：province VARCHAR(50) COMMENT '省份'
// LLM 通过字段注释知道"广东"= province = '广东省'
```

**多轮对话中的上下文**：
```
用户："查一下上个月广东的订单"
LLM 生成 SQL：SELECT * FROM orders WHERE province='广东省'
  AND create_time BETWEEN '2026-07-01' AND '2026-07-31'

用户："再按城市分组"
LLM 理解"再"= 在上次基础上
生成 SQL：SELECT city, COUNT(*) FROM orders WHERE province='广东省'
  AND create_time BETWEEN '2026-07-01' AND '2026-07-31'
  GROUP BY city
```

**📍 溯源定位**
- 代码位置：`text2sql-web/.../service/ConversationService.java`（多轮对话）
- 代码位置：`text2sql-web/.../service/IntelligentResponseService.java`（Prompt 构建）

---

### Q19. 如果 DeepSeek API 服务挂了，整个 Text2SQL 还能用吗？降级方案是什么？

**📝 参考回答**

**降级方案**：

| 级别 | 状态 | 处理方式 |
|------|------|---------|
| L0 正常 | API 正常 | 完整 Text2SQL 流程 |
| L1 降级 | API 超时/限流 | 返回提示"AI 服务繁忙"，展示 SQL 模板库供用户选择 |
| L2 降级 | API 完全不可用 | 直接返回"服务维护中"，提供传统搜索界面 |
| L3 本地 | 无网络 | 关键词匹配 + 预设 SQL 模板（离线模式） |

**降级代码**：
```java
@Recover
public Text2SQLResponse recover(Text2SQLException e) {
    log.warn("Text2SQL 降级: {}", e.getMessage());
    // 兜底：返回 SQL 模板库匹配结果
    return Text2SQLResponse.builder()
        .success(false)
        .message("AI 服务暂时不可用，已为您匹配到相似模板")
        .sqlTemplate(findSimilarTemplate(userQuery))
        .build();
}
```

**📍 溯源定位**
- 代码位置：`text2sql-web/.../controller/Text2SQLController.java`
- 代码位置：`text2sql-web/.../exception/GlobalExceptionHandler.java`

---

### Q20. 你们项目做了 AI 测试吗？LLM 返回的 SQL 质量怎么验证？

**📝 参考回答**

**AI 测试四层验证**：

**1. 单元测试**：测试 LLM 客户端调用
```java
@Test
void testDeepSeekClient() {
    LLMRequest request = LLMRequest.builder()
        .messages(List.of(Message.builder().role("user").content("查询所有员工").build()))
        .build();
    LLMResponse response = deepSeekLLMClient.chat(request);
    assertNotNull(response.getContent());
    assertTrue(response.getContent().contains("SELECT"));
}
```

**2. 集成测试**：验证完整 Text2SQL 链路
```java
@Test
void testText2SQLFullFlow() {
    NaturalLanguageQuery query = new NaturalLanguageQuery("查询工资大于5000的员工");
    GeneratedSQL result = text2SQLService.convertToSQL(query);
    assertTrue(result.getValidationPassed());  // 验证通过
    assertFalse(result.getNeedsCorrection());  // 无需修复
}
```

**3. 质量指标**：
| 指标 | 目标 | 说明 |
|------|------|------|
| 一次生成成功率 | > 80% | 无需修复直接可用 |
| 最终成功率 | > 95% | 最多 3 次修复后可用 |
| 平均修复次数 | < 0.5 | 每次查询平均修复次数 |
| 执行成功率 | > 98% | 实际执行不报错 |
| 用户满意度 | > 90% | 用户点赞率 |

**4. 人工评估**：定期抽取 100 条用户查询，人工评估 SQL 正确性，发现系统性问题（如某类查询总是失败）→ 优化 Prompt 或 Schema

**📍 溯源定位**
- 代码位置：`text2sql-web/.../service/QueryHistoryService.java`（记录成功率）
- 代码位置：`text2sql-validator/.../service/SQLValidatorService.java`（验证逻辑）