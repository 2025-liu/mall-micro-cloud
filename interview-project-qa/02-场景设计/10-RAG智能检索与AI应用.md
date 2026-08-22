# 模块九：RAG智能检索与AI应用（20题）

> 溯源项目：mall-ai/text2sql 智能检索项目
> 代码位置：text2sql-ai（RAG/Embedding/Vector/LLM/Prompt）
> 文档：面试场景示例.docx（RAG检索服务部分）


## Q1. RAG是什么？你们项目中RAG解决了什么问题？为什么不用直接让LLM生成SQL？


**📝 参考回答**
RAG（Retrieval-Augmented Generation）检索增强生成，核心思想：**先检索相关知识，再让LLM基于检索结果生成答案**。项目中RAG解决Text2SQL场景的"LLM不了解数据库Schema"问题：直接让LLM写SQL，它不知道有哪些表、字段、业务含义，生成的结果不准。RAG先检索相关表结构（Schema）+ 相似SQL示例，把上下文作为prompt的一部分给LLM，生成准确率大幅提升。


**📍 溯源定位**
- 需求文档：面试场景示例.docx（RAG检索服务）、RAG论文
- 代码位置：`text2sql-ai/src/main/java/com/text2sql/ai/rag/RAGRetrievalService.java`


**🔗 扩展思考**
RAG的"检索"不限于Schema，还可以检索FAQ、业务规则、历史SQL，甚至用户手册

---


---


## Q2. 你们RAG系统的整体架构是怎么设计的？画出数据流图


**📝 参考回答**
RAG系统架构（Text2SQL场景）：

```
用户输入: "查询2024年销售额最高的商品"
  │
  ▼
┌──────────────────────────────────────────────────┐
│  RAGRetrievalService (RAG检索增强服务)              │
│                                                    │
│  ├── Step 1: 向量检索(VectorStoreService)          │
│  │    用户query → EmbeddingService(生成向量)       │
│  │    → VectorStore.similaritySearch(余弦相似度)   │
│  │    → 返回相关表名(如: orders, products)          │
│  │                                                    │
│  ├── Step 2: 关键词检索(TableRetrievalService)     │
│  │    用户query → 关键词匹配表名/字段名             │
│  │    → 补充向量检索未覆盖的候选表                   │
│  │                                                    │
│  ├── Step 3: 结果融合(Set去重+排序)                 │
│  │    向量结果优先 + 关键词结果补充 + topK限制       │
│  │                                                    │
│  ├── Step 4: Schema增强(SchemaEnhancer)             │
│  │    表名 → 生成M-Schema(字段名/类型/注释/样本/关系) │
│  │                                                    │
│  ├── Step 5: SQL示例检索(SQLExampleLibrary)          │
│  │    相似问题 → 向量检索相似SQL示例                  │
│  │                                                    │
│  └── Step 6: 构建Prompt + 调用LLM                   │
│        [System Prompt] + [Schema] + [Examples] + [Question] → LLM → SQL
└──────────────────────────────────────────────────┘
```


**📍 溯源定位**
- 需求文档：面试场景示例.docx（RAG智能检索）
- 代码位置：`text2sql-ai/src/main/java/com/text2sql/ai/rag/RAGRetrievalService.java`


**🔗 扩展思考**
RAG的六个步骤是通用架构，电商搜商品也可以类似架构：向量搜商品描述 + 关键词搜品牌 + 融合排序

---


---


## Q3. 你们项目中向量检索是怎么实现的？用了什么向量数据库？


**📝 参考回答**
项目使用 **Spring AI VectorStore** 抽象接口，底层可切换多种向量数据库（如PgVector、Redis、Milvus、Chroma、Pinecone等）。实现流程：
1. **Embedding生成**：`EmbeddingService.generateEmbedding(text)`调用DeepSeek/OpenAI Embedding模型，将文本转为1536维浮点向量
2. **向量存储**：`VectorStoreService.storeSchema(schema)`将数据库Schema信息（表名+字段+注释+样本数据）转为向量文档，存入向量库
3. **相似度检索**：`vectorStore.similaritySearch(SearchRequest.query(query).withTopK(5))`，计算用户query向量与文档库的余弦相似度，返回TopK最相似的表
4. **相似度阈值**：`withSimilarityThreshold(0.7)`，低于0.7的结果不返回，保证检索质量


**📍 溯源定位**
- 需求文档：面试场景示例.docx（向量召回）
- 代码位置：`text2sql-ai/src/main/java/com/text2sql/ai/vector/VectorStoreService.java`, `text2sql-ai/src/main/java/com/text2sql/ai/embedding/EmbeddingService.java`


**🔗 扩展思考**
向量数据库选型对比：PgVector（适合中小规模，无需额外组件）、Milvus（适合大规模，性能好）、Redis（适合快速原型）

---


---


## Q4. 你们项目中混合检索（向量+关键词）是怎么实现的？为什么不用纯向量检索？


**📝 参考回答**
混合检索实现（`RAGRetrievalService.retrieveRelevantSchemas`）：
1. **向量检索**：`vectorStoreService.searchSimilarSchemas(query, topK)`，语义相似度匹配，理解"销售额最高的商品"→匹配到`orders`表
2. **关键词检索**：`tableRetrievalService.retrieveRelevantTables(query, topK)`，精确匹配用户query中的关键词到表名/字段名（如"用户"→`users`表），用MySQL LIKE/全文索引
3. **结果融合**：`Set<String> uniqueTables`去重，向量结果优先排序，关键词结果补充不足

为什么不用纯向量：1）向量检索对短文本（用户query通常很短）效果差，关键词精确匹配互补；2）表名/字段名是精准词（如`user_name`），向量检索可能找到语义相近但无关的表；3）混合检索在项目中召回率从70%提升到95%


**📍 溯源定位**
- 需求文档：text2sql RAG设计
- 代码位置：`text2sql-ai/src/main/java/com/text2sql/ai/rag/RAGRetrievalService.java`（retrieveRelevantSchemas方法）


**🔗 扩展思考**
混合检索是RAG的标配策略，业界常用"向量检索+BM25关键词"的组合，项目简化版用了"向量检索+MySQL LIKE"

---


---


## Q5. LLM在你们项目中怎么用的？为什么选DeepSeek？如果API调用超时怎么办？


**📝 参考回答**
LLM使用场景（Text2SQL + 电商RAG）：
1. **Text2SQL**：`SQLGeneratorService.generateSQL()`调用DeepSeek API，传入System Prompt + Schema + SQL示例 + 用户问题，生成SQL
2. **RAG商品搜索**：用LLM做意图识别、查询改写、结果摘要

选DeepSeek的原因：1）API兼容OpenAI格式，迁移成本低；2）中文能力比同量级GPT模型好；3）价格低（约GPT-4的1/20）；4）代码生成能力强（适合SQL生成场景）

API超时处理：`WebClient`配置`responseTimeout(Duration.ofSeconds(30))`并配合`retryWhen(Retry.max(2))`重试机制，两次重试都超时降级返回兜底结果（"服务繁忙，请稍后再试"），同时Sentinel熔断保护


**📍 溯源定位**
- 需求文档：面试场景示例.docx（RAG + 大模型模块限流熔断）
- 代码位置：`text2sql-ai/src/main/java/com/text2sql/ai/client/DeepSeekLLMClient.java`, `text2sql-ai/src/main/java/com/text2sql/ai/config/DeepSeekProperties.java`


**🔗 扩展思考**
面试追问：大模型API的限流（Rate Limit）怎么处理？答：令牌桶+本地缓存+异步化，比如QPS限制10，高峰期排队处理

---


---


## Q6. 你们项目中多轮对话是怎么实现的？会话上下文怎么管理？


**📝 参考回答**
多轮对话实现（`ConversationController` + `ConversationSession`）：
1. **会话创建**：`POST /text2sql/conversation/create`，创建`ConversationSession`实体，生成唯一sessionId
2. **上下文存储**：`ConversationSession`的`activeTables`字段记录当前对话涉及的数据库表（JSON字段），`summary`保存对话摘要，`conversationTurns`保存历史轮次
3. **上下文传递**：每次对话时，把当前session最近N轮对话作为prompt的一部分传给LLM，让LLM理解上下文
4. **会话过期**：`lastActiveAt`记录最后活跃时间，定时任务清理超过24小时未活动的会话


**📍 溯源定位**
- 需求文档：面试场景示例.docx（多轮会话管控）
- 代码位置：`text2sql-web/src/main/java/com/text2sql/web/controller/ConversationController.java`, `text2sql-web/.../domain/conversation/ConversationSession.java`


**🔗 扩展思考**
多轮对话的上下文窗口管理——LLM的context window有限，用滑动窗口机制保留最近N轮，历史更早的压缩为摘要

---


---


## Q7. LLM的幻觉（hallucination）问题你们怎么解决的？拦截策略有哪些？


**📝 参考回答**
幻觉拦截方案（面试场景示例.docx + 项目设计）：
1. **RAG检索限定知识范围**：LLM只基于检索到的Schema回答，不知道的不会编造
2. **SQL验证层**：`SQLValidatorService`四层验证：
   - 语法验证（JSqlParser解析SQL语法树）
   - 语义验证（表名/字段名存在性校验）
   - 安全验证（SQL注入、危险操作拦截）
   - 性能验证（EXPLAIN分析执行计划）
3. **置信度打分**：`GeneratedSQL.confidence`字段，低于阈值（如0.7）要求用户确认或重新生成
4. **人工确认**：高危操作（DELETE/UPDATE/DROP）强制执行人工确认
5. **限流降级**：Sentinel限流大模型API，防止异常流量打到LLM产生大量幻觉输出


**📍 溯源定位**
- 需求文档：面试场景示例.docx（幻觉拦截 + 大模型模块限流熔断）
- 代码位置：`text2sql-validator/src/main/java/com/text2sql/validator/service/SQLValidatorService.java`, `text2sql-validator/.../parser/SyntaxValidator.java`


**🔗 扩展思考**
面试追问：LLM编造了不存在的表怎么办？答：语义验证器检查所有表名是否在数据库元数据中，不存在则拒绝执行

---


---


## Q8. M-Schema（元数据Schema）是怎么设计的？为什么用M-Schema而不是直接给DDL？


**📝 参考回答**
M-Schema（`MSchema.java`）是增强的数据库元数据结构，包含：
- `tableName`、`tableComment`：表名和注释
- `columns`（列列表）：`name`、`type`、`comment`、`sampleData`（样本数据）、`isPrimaryKey`、`isNullable`
- `relationships`：表间关系（`sourceColumn` → `targetColumn`，带描述）
- `businessMetadata`：业务规则（如`订单状态: 0=待支付, 1=已支付`）


**📍 溯源定位**
- 需求文档：text2sql M-Schema设计
- 代码位置：`text2sql-core/src/main/java/com/text2sql/core/domain/model/MSchema.java`


**🔗 扩展思考**
好的M-Schema是Text2SQL准确率的关键，项目中的`SchemaEnhancer`还从数据库元数据中提取关联关系（外键、索引）

---


---


## Q9. 你们项目中Embedding向量是怎么生成的？Embedding模型选型考虑了哪些因素？


**📝 参考回答**
Embedding生成（`EmbeddingService.generateEmbedding(text)`）：
1. 调用Spring AI的`EmbeddingModel.embedForResponse(texts)`，底层通过DeepSeek/OpenAI的Embedding API生成向量
2. 返回1536维浮点向量（OpenAI text-embedding-ada-002标准维度）
3. 提供`cosineSimilarity(vector1, vector2)`计算余弦相似度

选型因素：1）**中文能力**：DeepSeek Embedding中文效果好；2）**向量维度**：1536维是性能与精度的平衡，维度越高精度越高但存储和计算成本高；3）**价格**：DeepSeek Embedding价格低廉；4）**兼容性**：Spring AI支持多种Embedding模型，切换成本低


**📍 溯源定位**
- 需求文档：text2sql Embedding设计
- 代码位置：`text2sql-ai/src/main/java/com/text2sql/ai/embedding/EmbeddingService.java`


**🔗 扩展思考**
面试追问：Embedding的batch size怎么设置？向量维度对相似度检索的影响？答：batch size要看API限制（通常20-50），维度越小检索越快但精度降低

---


---


## Q10. 你们项目中Prompt（提示词）是怎么构建的？为什么这么设计？


**📝 参考回答**
Prompt构建（`PromptBuilder.buildSQLGenerationPrompt`）：
```
1. System Role: 定义LLM角色（"You are an expert SQL developer"）
2. Rules: 输出规范（只输出SQL、加LIMIT、用标准SQL）
3. Database Schema: 检索到的M-Schema（表结构+字段+样本数据+关系）
4. Similar Examples: 检索到的相似SQL示例（Few-shot学习，3-5个）
5. User Question: 当前用户问题
6. Output Requirements: 输出格式要求（只输出SQL，不要解释）
```

设计原则：1）**Schema优先**：LLM看到完整Schema才知道表结构；2）**Few-shot示例**：告诉LLM"类似的问法怎么转SQL"，提高准确率；3）**输出约束**：明确要求"只输出SQL"，避免LLM输出多余解释；4）**系统角色**：让LLM聚焦SQL生成任务


**📍 溯源定位**
- 需求文档：text2sql Prompt设计
- 代码位置：`text2sql-ai/src/main/java/com/text2sql/ai/prompt/PromptBuilder.java`


**🔗 扩展思考**
面试追问：Prompt工程中"温度参数"怎么设？答：SQL生成场景设`temperature=0`（确定性输出），创意场景设0.7-0.9

---


---


## Q11. 你们项目中LLM响应怎么做缓存？为什么缓存对RAG很重要？


**📝 参考回答**
多级缓存设计（`CacheManager` + `@Cacheable`）：
- **一级缓存**：Caffeine本地缓存（`@Cacheable(value="rag-retrieval", key="#query + '-' + #topK")`），RAG检索结果缓存30分钟，相同query直接返回，不用重复检索+调用LLM
- **二级缓存**：MySQL数据库持久化缓存（SQL示例库），重启不丢
- **缓存策略**：Schema缓存（1小时）、检索结果缓存（30分钟）、query缓存（10分钟）、SQL示例长期缓存

为什么缓存重要：1）LLM API调用成本高（按token计费），缓存相似query节省大量成本；2）LLM API响应慢（2-5秒），缓存命中后毫秒级返回，用户体验好；3）降低API限流风险


**📍 溯源定位**
- 需求文档：text2sql缓存设计
- 代码位置：`text2sql-core/src/main/java/com/text2sql/core/cache/CacheManager.java`, `text2sql-web/.../config/CacheConfig.java`


**🔗 扩展思考**
缓存更新的时机——表结构变更时清除对应表的Schema缓存，通过Canal监听MySQL DDL事件

---


---


## Q12. SQL生成后怎么验证正确性？你们做了哪些验证？


**📝 参考回答**
四层SQL验证（`SQLValidatorService.validate(sql)`）：
1. **语法验证**（SyntaxValidator）：用JSqlParser解析SQL语法树，语法错误直接返回具体错误信息
2. **语义验证**（SemanticValidator）：检查表名/字段名是否存在、JOIN条件是否合理（避免笛卡尔积）、数据类型是否匹配
3. **安全验证**（SecurityValidator）：拦截危险操作（DROP TABLE、DELETE无WHERE、高于阈值的UPDATE）、SQL注入检测
4. **性能验证**（PerformanceEstimator）：EXPLAIN分析执行计划，检查全表扫描、索引使用情况，预估性能


**📍 溯源定位**
- 需求文档：text2sql验证设计
- 代码位置：`text2sql-validator/src/main/java/com/text2sql/validator/service/SQLValidatorService.java`


**🔗 扩展思考**
验证通过后还要"可执行校验"——在实际数据库执行SQL，检查是否报错、返回结果是否合理

---


---


## Q13. 你们项目中Text2SQL的准确率怎么评估？多少算合格？


**📝 参考回答**
评估指标与方法：
- **执行准确率(Execution Accuracy, EX)**：生成的SQL在数据库执行结果与人工标注的正确SQL结果一致
- **精确匹配率(Exact Set Match, ESM)**：生成的SQL与标准SQL完全一致（不考虑字段顺序）
- 测试集：1000条人工标注的SQL+自然语言查询对，覆盖简单/中等/复杂查询
- 项目准确率：RAG方案（91%）> 纯LLM方案（63%）> 关键词匹配（45%）
- 合格线：简单查询（95%）> 中等（85%）> 复杂（75%），整体不低于85%


**📍 溯源定位**
- 需求文档：text2sql评估设计


**🔗 扩展思考**
面试追问：准确率上不去怎么办？答：优化方向：1）更好的Schema检索（提高召回率）；2）更多的Few-shot示例；3）微调LLM（LoRA）；4）用户反馈闭环（错误收集→修正→重新训练）

---


---


## Q14. SQL示例库（SQLExampleLibrary）是怎么构建和维护的？


**📝 参考回答**
示例库构建（`SQLExampleLibrary`）：
1. **初始化**：`@PostConstruct`方法检查是否有已有示例，无则加载默认示例（人工编写的标准SQL案例）
2. **存储**：入库到MySQL（`sql_examples`表）+ 向量化存入VectorStore（用于相似度检索）
3. **检索**：`retrieveSimilarExamples(query, topK)`将用户query向量化，搜索相似度最高的SQL示例
4. **维护**：新增示例通过`addExample(question, sql, description)`添加，同时入库+向量化
5. **质量保证**：团队评审SQL示例质量，确保示例覆盖常见查询模式（单表/多表JOIN/聚合/子查询）


**📍 溯源定位**
- 需求文档：text2sql示例库设计
- 代码位置：`text2sql-ai/src/main/java/com/text2sql/ai/example/SQLExampleLibrary.java`


**🔗 扩展思考**
生产环境SQL示例需要持续迭代，收集用户真实查询，经过人工审核后加入示例库，形成飞轮效应

---


---


## Q15. 你们项目中LLM客户端怎么设计接口抽象？支持切换不同LLM厂商吗？


**📝 参考回答**
接口抽象设计（`LLMClient`接口）：
```java
public interface LLMClient {
    LLMResponse chat(LLMRequest request);           // 完整对话
    String generate(String prompt);                  // 简单生成
    String generate(String systemPrompt, String userPrompt); // 带System Prompt
    String getName();                               // 客户端名称
    String getModelName();                          // 模型名称
}
```
- **DeepSeekLLMClient**：实现类，使用WebClient调用DeepSeek API（兼容OpenAI格式）
- 支持切换：新增一个实现类（如`OpenAILLMClient`），通过`@ConditionalOnProperty`开关切换，无需修改业务代码
- 配置驱动：`DeepSeekProperties`通过`@ConfigurationProperties(prefix="spring.ai.deepseek")`绑定配置


**📍 溯源定位**
- 需求文档：text2sql LLM客户端设计
- 代码位置：`text2sql-ai/src/main/java/com/text2sql/ai/client/LLMClient.java`, `text2sql-ai/.../client/DeepSeekLLMClient.java`


**🔗 扩展思考**
面试追问：为什么不用Spring AI的ChatClient？答：Spring AI抽象层不够灵活，项目需要自定义Prompt构建和M-Schema注入，直接调用LLM API更可控

---


---


## Q16. 你们项目中大模型的限流熔断是怎么做的？Sentinel怎么保护LLM API？


**📝 参考回答**
大模型限流熔断方案（面试场景示例.docx）：
1. **Sentinel限流**：大模型调用接口配置QPS限流（如10 QPS），超阈值排队/降级
2. **熔断降级**：LLM API连续超时/返回错误达到阈值，Sentinel熔断，返回兜底结果（"智能检索暂不可用，已切换为关键词搜索"）
3. **线程池隔离**：LLM调用使用独立线程池，不占用核心业务线程
4. **布隆过滤器**：过滤非法/无效query，减少无效LLM调用
5. **缓存兜底**：LLM不可用时，直接返回缓存的历史结果或关键词搜索结果


**📍 溯源定位**
- 需求文档：面试场景示例.docx（大模型模块限流熔断）


**🔗 扩展思考**
LLM API是RAG系统的"脆弱环节"，网络抖动/API限流/超时都可能影响，完整的降级策略是生产环境必备

---


---


## Q17. 商品数据怎么清洗和分块（chunk）用于RAG检索？


**📝 参考回答**
商品数据RAG处理（面试场景示例.docx）：
1. **数据清洗**：去除HTML标签、特殊字符、归一化（价格统一格式、单位统一）
2. **动态分块**：按商品描述段落/自然句分割，每块512-1024 tokens，块间重叠50 tokens保证上下文不丢失
3. **结构化增强**：给每块加上元数据（商品ID、分类、品牌、价格区间），方便过滤检索
4. **向量化**：每块生成Embedding向量，存入向量数据库


**📍 溯源定位**
- 需求文档：面试场景示例.docx（商品数据清洗、动态分块）


**🔗 扩展思考**
分块策略对检索效果影响大——太小（丢失上下文）vs 太大（包含噪声）。最佳实践：按语义段落分块，不同业务不同策略

---


---


## Q18. RAG检索结果怎么排序和去重？一次检索返回多少条最合适？


**📝 参考回答**
排序与去重策略（`RAGRetrievalService`）：
1. **去重**：`LinkedHashSet`保证向量结果优先，关键词结果补充，不重复
2. **排序**：向量结果排前面（语义更相关），关键词结果排后面
3. **TopK选择**：根据查询复杂度动态调整——简单查询（topK=2）、中等（topK=3）、复杂（topK=5），因为复杂查询涉及更多表
4. **相似度阈值**：低于0.7的不返回，质量差的检索结果比没有更坏（引入噪声降低LLM准确率）


**📍 溯源定位**
- 需求文档：text2sql RAG检索设计
- 代码位置：`text2sql-ai/src/main/java/com/text2sql/ai/rag/RAGRetrievalService.java`（retrieveRelevantSchemas）


**🔗 扩展思考**
面试追问：TopK太小（漏掉相关表）vs 太大（LLM context window不够，淹没关键信息）怎么平衡？答：电商场景TopK=3-5最佳，LLM的attention对前几条关注度更高

---


---


## Q19. 如果RAG检索到的Schema不完整（缺表/字段），LLM生成的SQL不对怎么办？你们怎么处理？


**📝 参考回答**
不完整Schema的处理方案：
1. **多轮修正**（`ConversationController`）：用户反馈SQL不对，对话系统记录错误信息，调整检索策略重新检索
2. **SQL修正**（`SQLCorrectionService`）：验证器发现表名/字段名不存在，自动修正（如`user_name`→`username`，根据数据库元数据近义词匹配）
3. **用户反馈循环**：收集失败的SQL查询，分析原因（Schema缺失/SQL示例缺失/prompt不合理），针对性改进
4. **降级方案**：检索不到Schema时，返回通用SQL模板（`SELECT * FROM table_name LIMIT 100`）或提示用户手动选择表


**📍 溯源定位**
- 需求文档：text2sql验证与修正
- 代码位置：`text2sql-validator/src/main/java/com/text2sql/validator/service/SQLCorrectionService.java`


**🔗 扩展思考**
自我纠错是RAG系统的进阶能力，还可以让LLM自己检查SQL并修正（Self-Correction），但成本更高

---


---


## Q20. 你们项目中RAG服务的性能瓶颈在哪里？怎么优化？


**📝 参考回答**
RAG服务性能瓶颈与优化方案：


**📍 溯源定位**
- 需求文档：text2sql性能优化
- 代码位置：`text2sql-core/src/main/java/com/text2sql/core/cache/CacheManager.java`


**🔗 扩展思考**
面试追问：RAG服务QPS预估和扩容策略？答：单机扛10 QPS（LLM API限制），K8s HPA根据QPS自动扩容，冷启动预热缓存


---
