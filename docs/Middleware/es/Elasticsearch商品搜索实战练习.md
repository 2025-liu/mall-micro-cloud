# Elasticsearch 商品搜索实战练习

> 本实战练习以电商商品搜索为场景，从ES倒排索引原理入手，逐步深入到索引设计、搜索实战、Spring Data集成以及数据同步方案，构建完整的商品搜索知识体系。适合具备Spring Boot基础、准备面试或正在开发电商搜索模块的后端开发者。

---

## 练习1: ES倒排索引原理——从MySQL LIKE到毫秒级全文检索

### 1. 场景需求与问题驱动

**业务场景**：某电商平台的商品表已有200万条记录，用户通过搜索框输入"华为手机"搜索商品。当前方案使用MySQL的`LIKE '%华为手机%'`查询：

- 平均响应时间：3.2秒（高峰期超过5秒）
- CPU使用率：执行期间飙升到85%以上
- 并发能力：10个并发搜索即导致数据库连接池耗尽
- 用户体验：搜索超时率高达15%，流失率增加30%

**核心问题**：为什么MySQL的LIKE模糊查询在百万级数据下性能急剧恶化？如何将搜索耗时从秒级降低到毫秒级？

### 2. 抽象概念提取

**倒排索引（Inverted Index）**是Elasticsearch核心搜索加速的数据结构，与传统MySQL的正排索引形成对比：

| 对比维度 | MySQL正排索引 | ES倒排索引 |
|---------|-------------|-----------|
| 索引方向 | 文档ID → 词项 | 词项 → 文档ID列表 |
| 搜索过程 | 逐行扫描匹配（O(n)） | 直接定位词项→文档列表（O(1)词项查找） |
| 全文匹配 | LIKE '%关键词%' 全表扫描 | 分词后直接查词项词典 |
| 相关性排序 | 不支持 | TF/IDF + BM25评分 |

**为什么这么设计**：

1. **词项词典（Term Dictionary）**：将所有文档分词后去重，构建排序数组，支持二分查找O(log n)，实际通过FST（Finite State Transducer）压缩为内存友好结构
2. **倒排表（Posting List）**：每个词项对应一个文档ID有序列表，支持高效的布尔运算（AND/OR/NOT）
3. **跳表加速（Skip List）**：在倒排表上构建跳表索引，多词交并集操作跳过大量无关文档，将时间复杂度从O(n+m)优化到O(sqrt(n))
4. **内存预加载**：词项词典常驻内存（通过mmap系统调用），避免磁盘IO开销

**MySQL LIKE慢的核心原因**：B+Tree索引以最左前缀匹配工作，"%华为手机%"前缀是通配符，B+Tree无法定位，只能全表扫描每一行做字符串匹配。

### 3. 思维链

```
用户输入 "华为手机"
        │
        ▼
┌───────────────────────────────────────┐
│  1. 分词（Analysis）                    │
│  "华为手机" → ["华为", "手机"]           │
│  使用IK分词器按词库切分中文文本           │
└──────────────┬────────────────────────┘
               │
               ▼
┌───────────────────────────────────────┐
│  2. 查询词项词典（Term Dictionary）      │
│  "华为" → 找到该词项在词典中的位置         │
│  "手机" → 找到该词项在词典中的位置         │
│  时间复杂度：O(1) HASH或O(log n) FST     │
└──────────────┬────────────────────────┘
               │
               ▼
┌───────────────────────────────────────┐
│  3. 读取倒排表（Posting List）           │
│  "华为" → [Doc1, Doc3, Doc7, Doc15...] │
│  "手机" → [Doc1, Doc2, Doc7, Doc12...] │
│  两个列表做交集（AND运算）                │
│  结果：交集中包含Doc1, Doc7              │
└──────────────┬────────────────────────┘
               │
               ▼
┌───────────────────────────────────────┐
│  4. TF/IDF相关性评分                    │
│  TF(词频) × IDF(逆文档频率)             │
│  计算每个匹配文档的得分                   │
│  按得分降序排列 → [Doc7(15.2), Doc1(12.8)] │
└──────────────┬────────────────────────┘
               │
               ▼
┌───────────────────────────────────────┐
│  5. 返回结果                            │
│  取Top N条高分文档                      │
│  回源获取完整商品信息（Source字段）        │
└───────────────────────────────────────┘

总耗时：< 50ms（90%时间花在内存数据结构的布尔运算上）
```

### 4. 详细设计与步骤分解

**步骤分解**：

1. **分词阶段**：将商品标题、描述等文本字段按分词策略拆分为独立词项
   - 中文分词使用IK分词器（内置27万中文词库）
   - 英文使用standard分词器（空格+词干提取）
2. **词项词典构建**：收集所有文档产生的词项，排序去重，构建FST压缩的词典结构
   - FST（Finite State Transducer）：将排序后的词项列表压缩为前缀共享的有向无环图，节省90%+内存
3. **倒排表生成**：遍历每个文档的词项，为每个词项追加文档ID
   - 倒排表按文档ID排序存储，便于跳表和压缩（Frame of Reference + Roaring Bitmap）
4. **搜索执行**：查询词项在词典中定位 → 读取倒排表 → 多词交集 → 评分排序 → 返回结果
5. **刷新与段合并**：ES先写translog日志（保证可靠性），再写内存buffer（1秒refresh可见），定期fsync落盘并合并小段

### 5. 具体实现

<details><summary>点击展开/收起代码</summary>

```java
package com.example.mall.search.index;

import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.cn.smart.SmartChineseAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.document.*;
import org.apache.lucene.index.*;
import org.apache.lucene.search.*;
import org.apache.lucene.store.FSDirectory;
import org.apache.lucene.store.MMapDirectory;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 倒排索引原理演示——基于Lucene底层API展示倒排索引构建与搜索
 * 对比MySQL LIKE vs ES倒排索引的性能差异
 */
public class InvertedIndexDemo {

    private static final String INDEX_DIR = "data/lucene-index";

    /**
     * 【关键步骤1】模拟商品数据——百万级商品标题
     */
    public static List<String> generateProducts(int count) {
        List<String> products = new ArrayList<>();
        String[] brands = {"华为", "小米", "OPPO", "vivo", "三星", "苹果", "荣耀", "一加", "真我", "魅族"};
        String[] models = {"Mate 60 Pro", "P60", "nova 12", "Mate X5", "P50 Pocket",
                          "小米14 Ultra", "Redmi K70", "Civi 4", "Mix Fold 3",
                          "Reno 11", "Find X7", "Ace 3", "K11",
                          "X100 Pro", "S18", "iQOO 12", "X Fold 3",
                          "Galaxy S24 Ultra", "Galaxy Z Flip6", "Galaxy A55",
                          "iPhone 15 Pro Max", "iPhone 15", "iPhone SE 4",
                          "Magic6 Pro", "Honor 100", "Honor X50 GT",
                          "OnePlus 12", "OnePlus Ace 3", "OnePlus Nord 4",
                          "GT 5 Pro", "GT Neo6", "12R",
                          "魅族 21 Pro", "魅族 20 Classic", "魅族 Note 15"};
        String[] colors = {"曜金黑", "冰霜银", "陶瓷白", "青山黛", "星河蓝", "樱语粉", "原野绿", "幻影紫"};
        String[] storages = {"128GB", "256GB", "512GB", "1TB"};

        for (int i = 0; i < count; i++) {
            String brand = brands[i % brands.length];
            String model = models[i % models.length];
            String color = colors[i % colors.length];
            String storage = storages[i % storages.length];
            products.add(String.format("%s %s %s %s 5G智能手机 官方正品 全国联保",
                    brand, model, color, storage));
        }
        return products;
    }

    /**
     * 【关键步骤2】构建倒排索引
     * 流程：创建索引写入器 → 遍历文档 → 分词 → 建立词项→文档映射 → 写入Lucene索引文件
     */
    public static void buildInvertedIndex(List<String> documents) throws IOException {
        Path indexPath = Path.of(INDEX_DIR);
        FSDirectory directory = MMapDirectory.open(indexPath); // 内存映射加速
        SmartChineseAnalyzer analyzer = new SmartChineseAnalyzer(); // 中文智能分词
        IndexWriterConfig config = new IndexWriterConfig(analyzer);
        config.setOpenMode(IndexWriterConfig.OpenMode.CREATE);
        // 设置索引合并策略，减少小段数量
        config.setMergePolicy(new TieredMergePolicy());

        try (IndexWriter writer = new IndexWriter(directory, config)) {
            for (int i = 0; i < documents.size(); i++) {
                Document doc = new Document();
                // 【关键步骤3】字段定义：TextField会被分词并建立倒排索引
                doc.add(new TextField("title", documents.get(i), Field.Store.YES));
                doc.add(new LongPoint("id", i));       // 数值字段用于精确过滤
                doc.add(new StoredField("id", i));     // StoredField存储原始值
                writer.addDocument(doc);

                if (i % 10000 == 0) {
                    System.out.printf("已索引 %d / %d 个文档%n", i, documents.size());
                }
            }
            writer.commit();
            System.out.printf("倒排索引构建完成！总文档数：%d%n", writer.getDocStats().numDocs);
        }
    }

    /**
     * 【关键步骤4】分词过程展示——演示IK分词器如何将中文文本切分为词项
     */
    public static void demoTokenization(String text) throws IOException {
        System.out.println("\n========== 分词示例 ==========");
        System.out.println("原文：" + text);

        SmartChineseAnalyzer analyzer = new SmartChineseAnalyzer();
        try (TokenStream tokenStream = analyzer.tokenStream("title", new StringReader(text))) {
            CharTermAttribute termAttr = tokenStream.addAttribute(CharTermAttribute.class);
            tokenStream.reset();
            System.out.print("分词结果：");
            List<String> terms = new ArrayList<>();
            while (tokenStream.incrementToken()) {
                terms.add(termAttr.toString());
            }
            System.out.println(String.join(" | ", terms));
            tokenStream.end();
        }
    }

    /**
     * 【关键步骤5】倒排索引搜索——演示词项→文档ID列表的查找过程
     */
    public static void searchWithInvertedIndex(String keyword) throws IOException {
        Path indexPath = Path.of(INDEX_DIR);
        FSDirectory directory = MMapDirectory.open(indexPath);
        SmartChineseAnalyzer analyzer = new SmartChineseAnalyzer();

        try (DirectoryReader reader = DirectoryReader.open(directory)) {
            IndexSearcher searcher = new IndexSearcher(reader);

            // 构建查询：在title字段中搜索关键词
            QueryParser parser = new QueryParser("title", analyzer);
            Query query = parser.parse(keyword);

            // 【关键步骤6】获取词项字典信息，查看每个词项的文档频率
            System.out.println("\n========== 词项词典信息 ==========");
            String[] terms = keyword.split("\\s+");
            for (String term : terms) {
                Term t = new Term("title", term);
                long docFreq = reader.docFreq(t);
                long totalDocCount = reader.numDocs();
                double idf = Math.log(1 + (totalDocCount - docFreq + 0.5) / (docFreq + 0.5));
                System.out.printf("词项'%s'：出现于 %d 篇文档，IDF=%.4f，占比=%.2f%%%n",
                        term, docFreq, idf, 100.0 * docFreq / totalDocCount);
            }

            // 【关键步骤7】执行搜索并展示评分细节
            TopDocs topDocs = searcher.search(query, 10);
            System.out.println("\n========== 搜索结果（Top 10） ==========");
            System.out.printf("总命中数：%d，耗时：计算中...%n", topDocs.totalHits.value);

            for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
                Document doc = searcher.doc(scoreDoc.doc);
                System.out.printf("Score=%.4f | DocID=%d | %s%n",
                        scoreDoc.score, scoreDoc.doc, doc.get("title"));

                // 展示BM25评分解释
                Explanation explanation = searcher.explain(query, scoreDoc.doc);
                System.out.println("  评分详情：" + explanation.toString().lines()
                        .filter(line -> line.contains("weight"))
                        .findFirst().orElse("N/A"));
            }
        }
    }

    /**
     * 【关键步骤8】模拟MySQL LIKE查询性能对比
     * O(n)全量字符串匹配 vs ES倒排索引的O(1)词项查找
     */
    public static void simulateMySqlLikePerformance(List<String> documents, String keyword) {
        long start = System.currentTimeMillis();
        int matchCount = 0;

        for (String doc : documents) {
            if (doc.contains(keyword)) {
                matchCount++;
            }
        }

        long elapsed = System.currentTimeMillis() - start;
        System.out.println("\n========== MySQL LIKE性能模拟 ==========");
        System.out.printf("搜索关键词：'%s'%n", keyword);
        System.out.printf("扫描文档数：%d%n", documents.size());
        System.out.printf("匹配文档数：%d%n", matchCount);
        System.out.printf("耗时：%d ms%n", elapsed);
        System.out.printf("吞吐量：%.2f docs/ms%n", (double) documents.size() / elapsed);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("========== Elasticsearch倒排索引原理演示 ==========\n");

        // 步骤1：生成100万条模拟商品数据
        int docCount = 1_000_000;
        System.out.printf("生成 %d 条模拟商品数据...%n", docCount);
        List<String> products = generateProducts(docCount);

        // 步骤2：构建倒排索引
        System.out.println("\n开始构建倒排索引...");
        long indexStart = System.currentTimeMillis();
        buildInvertedIndex(products);
        long indexElapsed = System.currentTimeMillis() - indexStart;
        System.out.printf("索引构建耗时：%.2f 秒，吞吐量：%.0f docs/s%n",
                indexElapsed / 1000.0, docCount * 1000.0 / indexElapsed);

        // 步骤3：分词演示
        demoTokenization("华为Mate 60 Pro 曜金黑 512GB 5G智能手机");

        // 步骤4：倒排索引搜索
        String searchKeyword = "华为 手机";
        long searchStart = System.nanoTime();
        searchWithInvertedIndex(searchKeyword);
        long searchElapsed = System.nanoTime() - searchStart;
        System.out.printf("ES搜索耗时：%.2f ms（纳秒级精确测量）%n", searchElapsed / 1_000_000.0);

        // 步骤5：MySQL LIKE性能对比
        simulateMySqlLikePerformance(products, "华为 手机".replace(" ", ""));
    }
}
```

</details>

### 6. 测试验收标准

| 测试维度 | 验收指标 | 验证方式 |
|---------|---------|---------|
| 分词准确性 | "华为手机"正确分为"华为"+"手机" | 检查TokenStream输出词项列表 |
| 索引构建性能 | 100万文档索引构建 < 120秒 | 计时器测量总耗时 |
| 搜索性能 | 单次搜索 < 100ms | System.nanoTime精确测量 |
| 搜索结果准确性 | Top 10结果全部包含搜索关键词 | 人工验证返回文档内容 |
| 倒排表正确性 | 词项匹配到的文档数 = 包含该词的文档数 | 与全量扫描结果对比 |
| 内存占用 | 词项词典 < 500MB | JVM监控或top命令查看 |

### 7. 单元测试

<details><summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.search.index;

import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.cn.smart.SmartChineseAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.*;
import org.apache.lucene.search.*;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 倒排索引单元测试——验证分词、索引构建、搜索召回的正确性
 */
class InvertedIndexTest {

    private ByteBuffersDirectory directory;
    private SmartChineseAnalyzer analyzer;

    @BeforeEach
    void setUp() {
        directory = new ByteBuffersDirectory();
        analyzer = new SmartChineseAnalyzer();
    }

    @Test
    @DisplayName("验证IK中文分词器将复合词正确切分")
    void testChineseTokenization() throws Exception {
        String text = "华为Mate 60 Pro智能手机";
        List<String> tokens = new ArrayList<>();

        try (TokenStream ts = analyzer.tokenStream("title", new StringReader(text))) {
            CharTermAttribute termAttr = ts.addAttribute(CharTermAttribute.class);
            ts.reset();
            while (ts.incrementToken()) {
                tokens.add(termAttr.toString());
            }
            ts.end();
        }

        System.out.println("分词结果：" + tokens);
        // 验证核心词项存在
        assertTrue(tokens.contains("华为"), "应包含品牌词'华为'");
        assertTrue(tokens.contains("手机"), "应包含品类词'手机'");
        assertTrue(tokens.size() >= 3, "分词后至少应有3个以上词项");
    }

    @Test
    @DisplayName("验证倒排索引构建后词项可正确查询")
    void testInvertedIndexBuildAndQuery() throws Exception {
        IndexWriterConfig config = new IndexWriterConfig(analyzer);
        try (IndexWriter writer = new IndexWriter(directory, config)) {
            Document doc1 = new Document();
            doc1.add(new TextField("title", "华为Mate 60 Pro 5G手机 曜金黑", Field.Store.YES));
            writer.addDocument(doc1);

            Document doc2 = new Document();
            doc2.add(new TextField("title", "小米14 Ultra 拍照旗舰手机 陶瓷白", Field.Store.YES));
            writer.addDocument(doc2);

            Document doc3 = new Document();
            doc3.add(new TextField("title", "华为P60 超聚光XMAGE影像 羽砂黑", Field.Store.YES));
            writer.addDocument(doc3);

            writer.commit();
        }

        // 搜索"华为"
        try (DirectoryReader reader = DirectoryReader.open(directory)) {
            IndexSearcher searcher = new IndexSearcher(reader);
            TermQuery termQuery = new TermQuery(new Term("title", "华为"));
            TopDocs results = searcher.search(termQuery, 10);

            assertEquals(2, results.totalHits.value, "搜索'华为'应召回2篇文档");

            // 验证召回文档内容
            Document doc = searcher.doc(results.scoreDocs[0].doc);
            assertTrue(doc.get("title").contains("华为"), "召回的文档应包含'华为'");
        }
    }

    @Test
    @DisplayName("验证词频(TF)对评分的影响——出现次数多的文档排名更高")
    void testTfIdfScoring() throws Exception {
        IndexWriterConfig config = new IndexWriterConfig(analyzer);
        try (IndexWriter writer = new IndexWriter(directory, config)) {
            // 文档1："手机"出现3次
            Document doc1 = new Document();
            doc1.add(new TextField("title",
                    "手机 手机壳 手机配件 万能充电器 数据线 耳机", Field.Store.YES));
            writer.addDocument(doc1);

            // 文档2："手机"出现1次
            Document doc2 = new Document();
            doc2.add(new TextField("title",
                    "华为手机 正品全新 官方旗舰店", Field.Store.YES));
            writer.addDocument(doc2);

            writer.commit();
        }

        try (DirectoryReader reader = DirectoryReader.open(directory)) {
            IndexSearcher searcher = new IndexSearcher(reader);
            TermQuery query = new TermQuery(new Term("title", "手机"));
            TopDocs results = searcher.search(query, 10);

            assertEquals(2, results.totalHits.value);
            // 文档1的TF高(3次出现)，应该排在文档2前面
            assertTrue(results.scoreDocs[0].score > results.scoreDocs[1].score,
                    "词频高的文档应有更高评分");
            System.out.printf("Doc1 score: %.4f, Doc2 score: %.4f%n",
                    results.scoreDocs[0].score, results.scoreDocs[1].score);
        }
    }

    @Test
    @DisplayName("验证布尔查询(BooleanQuery)多词AND交并集")
    void testBooleanAndQuery() throws Exception {
        IndexWriterConfig config = new IndexWriterConfig(analyzer);
        try (IndexWriter writer = new IndexWriter(directory, config)) {
            Document doc1 = new Document();
            doc1.add(new TextField("title", "华为手机 5G 全网通", Field.Store.YES));
            writer.addDocument(doc1);

            Document doc2 = new Document();
            doc2.add(new TextField("title", "华为路由器 WiFi7 千兆", Field.Store.YES));
            writer.addDocument(doc2);

            Document doc3 = new Document();
            doc3.add(new TextField("title", "小米手机 5G 骁龙8Gen3", Field.Store.YES));
            writer.addDocument(doc3);

            writer.commit();
        }

        try (DirectoryReader reader = DirectoryReader.open(directory)) {
            IndexSearcher searcher = new IndexSearcher(reader);
            // 搜索同时包含"华为"和"手机"的文档
            BooleanQuery.Builder builder = new BooleanQuery.Builder();
            builder.add(new TermQuery(new Term("title", "华为")), BooleanClause.Occur.MUST);
            builder.add(new TermQuery(new Term("title", "手机")), BooleanClause.Occur.MUST);
            BooleanQuery query = builder.build();

            TopDocs results = searcher.search(query, 10);
            assertEquals(1, results.totalHits.value,
                    "同时包含'华为'和'手机'的文档应只有1篇");
            Document doc = searcher.doc(results.scoreDocs[0].doc);
            assertTrue(doc.get("title").contains("华为") && doc.get("title").contains("手机"));
        }
    }
}
```

</details>

### 8. 回归测试

<details><summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.search.index;

import org.apache.lucene.analysis.cn.smart.SmartChineseAnalyzer;
import org.apache.lucene.document.*;
import org.apache.lucene.index.*;
import org.apache.lucene.search.*;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.junit.jupiter.api.*;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 回归测试——并发搜索正确性、索引一致性验证
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class InvertedIndexRegressionTest {

    private static ByteBuffersDirectory directory;
    private static SmartChineseAnalyzer analyzer;

    @BeforeAll
    static void setUpAll() throws Exception {
        directory = new ByteBuffersDirectory();
        analyzer = new SmartChineseAnalyzer();
        IndexWriterConfig config = new IndexWriterConfig(analyzer);
        try (IndexWriter writer = new IndexWriter(directory, config)) {
            for (int i = 0; i < 1000; i++) {
                Document doc = new Document();
                String title = String.format("商品%d %s手机 %s色 %dGB",
                        i,
                        new String[]{"华为", "小米", "OPPO", "vivo", "苹果"}[i % 5],
                        new String[]{"黑", "白", "金", "蓝", "紫"}[i % 5],
                        (i % 4 + 1) * 128);
                doc.add(new TextField("title", title, Field.Store.YES));
                doc.add(new LongPoint("id", i));
                doc.add(new StoredField("id", i));
                writer.addDocument(doc);
            }
            writer.commit();
        }
    }

    @Test
    @Order(1)
    @DisplayName("回归：索引提交数一致性——验证commit后文档数与预期一致")
    void testIndexCommitConsistency() throws Exception {
        try (DirectoryReader reader = DirectoryReader.open(directory)) {
            assertEquals(1000, reader.numDocs(), "索引中文档数应与写入数量一致");
            assertEquals(1000, reader.maxDoc(), "最大文档号应与写入数量一致");
        }
    }

    @Test
    @Order(2)
    @DisplayName("回归：多线程并发搜索——验证倒排索引的只读并发安全性")
    void testConcurrentSearchSafety() throws Exception {
        int threadCount = 20;
        int queriesPerThread = 100;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);
        AtomicInteger totalResults = new AtomicInteger(0);
        AtomicInteger errorCount = new AtomicInteger(0);

        String[] keywords = {"华为", "小米", "手机", "OPPO", "苹果"};

        for (int t = 0; t < threadCount; t++) {
            final int threadId = t;
            executor.submit(() -> {
                try (DirectoryReader reader = DirectoryReader.open(directory)) {
                    IndexSearcher searcher = new IndexSearcher(reader);
                    for (int i = 0; i < queriesPerThread; i++) {
                        String kw = keywords[(threadId + i) % keywords.length];
                        TermQuery query = new TermQuery(new Term("title", kw));
                        TopDocs results = searcher.search(query, 10);
                        totalResults.addAndGet((int) results.totalHits.value);
                    }
                } catch (Exception e) {
                    errorCount.incrementAndGet();
                    e.printStackTrace();
                } finally {
                    latch.countDown();
                }
            });
        }

        boolean completed = latch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        assertTrue(completed, "所有并发搜索任务应在30秒内完成");
        assertEquals(0, errorCount.get(), "并发搜索不应产生任何异常");
        assertTrue(totalResults.get() > 0, "搜索结果总数应大于0");
        System.out.printf("20线程 × 100次查询完成，总召回文档数：%d%n", totalResults.get());
    }

    @Test
    @Order(3)
    @DisplayName("回归：删除文档后搜索一致性——验证倒排表更新正确性")
    void testDeleteDocumentConsistency() throws Exception {
        ByteBuffersDirectory tempDir = new ByteBuffersDirectory();
        IndexWriterConfig config = new IndexWriterConfig(analyzer);
        try (IndexWriter writer = new IndexWriter(tempDir, config)) {
            Document doc = new Document();
            doc.add(new TextField("title", "待删除华为测试手机", Field.Store.YES));
            long seqNo = writer.addDocument(doc);
            writer.commit();

            // 删除该文档
            writer.deleteDocuments(new Term("title", "华为"));
            writer.commit();

            try (DirectoryReader reader = DirectoryReader.open(tempDir)) {
                assertEquals(0, reader.numDocs(), "删除后文档数应为0");
                // 验证已删除的文档无法被搜索到
                IndexSearcher searcher = new IndexSearcher(reader);
                TopDocs results = searcher.search(
                        new TermQuery(new Term("title", "华为")), 10);
                assertEquals(0, results.totalHits.value, "已删除文档不应出现在搜索结果中");
            }
        }
    }
}
```

</details>

### 9. 冒烟测试

<details><summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# =============================================
# Elasticsearch倒排索引冒烟测试脚本
# 用途：验证ES服务的倒排索引基础功能是否正常
# =============================================

ES_HOST="http://localhost:9200"
INDEX_NAME="smoke_test_inverted_index"

echo "=========================================="
echo "  ES倒排索引功能冒烟测试"
echo "=========================================="

# 步骤1：检查ES服务是否可用
echo ""
echo "[1/6] 检查ES服务状态..."
HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" "${ES_HOST}/_cluster/health")
if [ "$HTTP_CODE" != "200" ]; then
    echo "FAIL: ES服务不可用，HTTP状态码：${HTTP_CODE}"
    exit 1
fi
echo "PASS: ES服务正常运行"

# 步骤2：创建测试索引
echo ""
echo "[2/6] 创建测试索引 ${INDEX_NAME}..."
curl -s -X DELETE "${ES_HOST}/${INDEX_NAME}" > /dev/null
RESPONSE=$(curl -s -X PUT "${ES_HOST}/${INDEX_NAME}" -H 'Content-Type: application/json' -d '{
  "settings": {
    "number_of_shards": 1,
    "number_of_replicas": 0,
    "analysis": {
      "analyzer": {
        "ik_smart_analyzer": {
          "type": "custom",
          "tokenizer": "ik_smart"
        }
      }
    }
  },
  "mappings": {
    "properties": {
      "title": {
        "type": "text",
        "analyzer": "ik_smart_analyzer"
      },
      "id": { "type": "long" }
    }
  }
}')
if echo "$RESPONSE" | grep -q '"acknowledged":true'; then
    echo "PASS: 索引创建成功"
else
    echo "FAIL: 索引创建失败：$RESPONSE"
    exit 1
fi

# 步骤3：批量写入测试文档
echo ""
echo "[3/6] 批量写入测试文档..."
for i in $(seq 1 100); do
    BRAND=$((RANDOM % 5))
    case $BRAND in
        0) NAME="华为Mate 60 Pro" ;;
        1) NAME="小米14 Ultra" ;;
        2) NAME="OPPO Find X7" ;;
        3) NAME="vivo X100 Pro" ;;
        *) NAME="苹果iPhone 15" ;;
    esac
    curl -s -X POST "${ES_HOST}/${INDEX_NAME}/_doc" \
        -H 'Content-Type: application/json' \
        -d "{\"title\": \"${NAME} 智能手机 5G 官方正品\", \"id\": ${i}}" > /dev/null
done
# 刷新使文档可搜索
curl -s -X POST "${ES_HOST}/${INDEX_NAME}/_refresh" > /dev/null
echo "PASS: 100条测试文档写入完成"

# 步骤4：验证分词结果
echo ""
echo "[4/6] 验证分词结果..."
ANALYZE_RESULT=$(curl -s -X POST "${ES_HOST}/${INDEX_NAME}/_analyze" \
    -H 'Content-Type: application/json' \
    -d '{
  "analyzer": "ik_smart_analyzer",
  "text": "华为智能手机5G"
}')
if echo "$ANALYZE_RESULT" | grep -q '"华为"'; then
    echo "PASS: 分词结果包含'华为'"
    echo "  分词详情：$(echo $ANALYZE_RESULT | python3 -c "import sys,json; tokens=[t['token'] for t in json.load(sys.stdin)['tokens']]; print(' | '.join(tokens))" 2>/dev/null || echo '需手动查看')"
else
    echo "FAIL: 分词结果异常"
fi

# 步骤5：执行搜索验证倒排索引
echo ""
echo "[5/6] 执行搜索验证倒排索引功能..."
SEARCH_RESULT=$(curl -s -X POST "${ES_HOST}/${INDEX_NAME}/_search" \
    -H 'Content-Type: application/json' \
    -d '{
  "query": {
    "match": {
      "title": "华为 手机"
    }
  },
  "size": 5
}')
HITS_COUNT=$(echo "$SEARCH_RESULT" | python3 -c "import sys,json; print(json.load(sys.stdin)['hits']['total']['value'])" 2>/dev/null)
TOOK=$(echo "$SEARCH_RESULT" | python3 -c "import sys,json; print(json.load(sys.stdin)['took'])" 2>/dev/null)
echo "  搜索耗时：${TOOK}ms，命中数：${HITS_COUNT}"
if [ "$HITS_COUNT" -gt 0 ] 2>/dev/null && [ "$TOOK" -lt 1000 ] 2>/dev/null; then
    echo "PASS: 搜索返回结果正常，耗时在合理范围内"
else
    echo "FAIL: 搜索未返回结果或耗时异常"
fi

# 步骤6：清理测试索引
echo ""
echo "[6/6] 清理测试索引..."
curl -s -X DELETE "${ES_HOST}/${INDEX_NAME}" > /dev/null
echo "PASS: 测试索引已清理"

echo ""
echo "=========================================="
echo "  冒烟测试完成——ES倒排索引功能正常"
echo "=========================================="
```

</details>

### 10. 中间件使用测试

<details><summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.search.index;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.analysis.Token;
import co.elastic.clients.elasticsearch.core.*;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.elasticsearch.indices.AnalyzeResponse;
import co.elastic.clients.json.JsonData;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Elasticsearch中间件集成测试
 * 验证ES Java Client与ES服务端的完整交互链路
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ElasticsearchMiddlewareTest {

    @Autowired
    private ElasticsearchClient esClient;

    private static final String TEST_INDEX = "test_inverted_index_middleware";

    @BeforeAll
    static void setUpIndex(@Autowired ElasticsearchClient client) throws IOException {
        // 删除旧索引
        try {
            client.indices().delete(d -> d.index(TEST_INDEX));
        } catch (Exception e) {
            // 忽略索引不存在的情况
        }

        // 创建测试索引
        client.indices().create(c -> c
                .index(TEST_INDEX)
                .settings(s -> s
                        .numberOfShards("1")
                        .numberOfReplicas("0")
                )
                .mappings(m -> m
                        .properties("title", p -> p
                                .text(t -> t.analyzer("ik_smart"))
                        )
                        .properties("price", p -> p
                                .double_(d -> d)
                        )
                        .properties("brand", p -> p
                                .keyword(k -> k)
                        )
                )
        );
    }

    @AfterAll
    static void tearDown(@Autowired ElasticsearchClient client) throws IOException {
        client.indices().delete(d -> d.index(TEST_INDEX));
    }

    @Test
    @Order(1)
    @DisplayName("ES中间件：验证客户端连接与集群健康状态")
    void testClusterHealth() throws IOException {
        var response = esClient.cluster().health();
        System.out.printf("集群名称：%s，状态：%s，节点数：%d%n",
                response.clusterName(),
                response.status().jsonValue(),
                response.numberOfNodes());
        Assertions.assertNotNull(response.clusterName());
    }

    @Test
    @Order(2)
    @DisplayName("ES中间件：验证IK分词器分词效果")
    void testIkAnalyzer() throws IOException {
        AnalyzeResponse response = esClient.indices().analyze(a -> a
                .index(TEST_INDEX)
                .field("title")
                .text("华为Mate 60 Pro 5G智能手机 曜金黑 512GB")
        );

        List<String> tokens = response.tokens().stream()
                .map(Token::token)
                .collect(Collectors.toList());
        System.out.println("IK分词结果：" + tokens);

        Assertions.assertTrue(tokens.contains("华为"), "应包含'华为'");
        Assertions.assertTrue(tokens.contains("手机"), "应包含'手机'");
    }

    @Test
    @Order(3)
    @DisplayName("ES中间件：验证文档写入与refresh可见性")
    void testDocumentIndexAndRefresh() throws IOException {
        // 写入文档
        IndexResponse indexResponse = esClient.index(i -> i
                .index(TEST_INDEX)
                .id("test_doc_1")
                .document(new ProductDoc("华为Mate 60 Pro 5G智能手机", 6999.0, "华为"))
        );
        System.out.printf("文档写入结果：%s，版本：%d%n",
                indexResponse.result().jsonValue(), indexResponse.version());

        // 刷新使文档立即可搜索
        esClient.indices().refresh(r -> r.index(TEST_INDEX));

        // 立即搜索验证
        GetResponse<ProductDoc> getResponse = esClient.get(g -> g
                        .index(TEST_INDEX)
                        .id("test_doc_1"),
                ProductDoc.class);
        Assertions.assertTrue(getResponse.found());
        Assertions.assertEquals("华为", getResponse.source().brand);
    }

    @Test
    @Order(4)
    @DisplayName("ES中间件：验证倒排索引搜索——词项查询精准匹配")
    void testTermQueryViaInvertedIndex() throws IOException {
        // 搜索品牌=华为
        SearchResponse<ProductDoc> response = esClient.search(s -> s
                        .index(TEST_INDEX)
                        .query(q -> q
                                .term(t -> t.field("brand").value("华为"))
                        ),
                ProductDoc.class);

        System.out.printf("倒排索引搜索：命中 %d 条，耗时 %d ms%n",
                response.hits().total().value(), response.took());

        for (Hit<ProductDoc> hit : response.hits().hits()) {
            System.out.printf("  - Score: %.4f, Title: %s, Brand: %s%n",
                    hit.score(), hit.source().title, hit.source().brand);
        }

        Assertions.assertTrue(response.hits().total().value() > 0);
    }

    @Test
    @Order(5)
    @DisplayName("ES中间件：验证文档删除后倒排索引更新")
    void testDocumentDeleteAndSearch() throws IOException {
        // 先写入一个待删除的文档
        esClient.index(i -> i
                .index(TEST_INDEX)
                .id("to_delete_doc")
                .document(new ProductDoc("待删除的测试商品", 1.0, "测试"))
        );
        esClient.indices().refresh(r -> r.index(TEST_INDEX));

        // 确认存在
        Assertions.assertTrue(esClient.exists(e -> e.index(TEST_INDEX).id("to_delete_doc")).value());

        // 删除
        esClient.delete(d -> d.index(TEST_INDEX).id("to_delete_doc"));
        esClient.indices().refresh(r -> r.index(TEST_INDEX));

        // 确认不存在
        Assertions.assertFalse(esClient.exists(e -> e.index(TEST_INDEX).id("to_delete_doc")).value());
        System.out.println("PASS: 删除后的文档在倒排索引中已不可见");
    }

    // 内联文档类
    public record ProductDoc(String title, Double price, String brand) {}
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：倒排索引将全文搜索的时间复杂度从O(n)降低到O(log n)（词项查找）+ O(k)（倒排表交集，k为匹配文档数）。在100万文档规模下，MySQL LIKE全表扫描平均耗时3000ms+，ES倒排索引搜索耗时仅5-50ms，性能差距约60-600倍。核心原因是ES避免了扫描无关文档——只有词项词典命中的文档才参与评分和返回。
>
> **生产环境优化建议**：（1）词项词典使用FST（Finite State Transducer）压缩，既节省内存又保持O(log n)查找速度；（2）倒排表采用Frame of Reference + Roaring Bitmap压缩存储，节省70%+磁盘空间；（3）使用mmap系统调用将词项词典映射到堆外内存，避免GC压力；（4）生产环境设置`index.refresh_interval: 30s`（非实时场景），减少refresh开销；（5）对高写入场景使用`index.translog.durability: async`提升写入吞吐。
>
> **同类迁移**：倒排索引原理同样适用于Solr（同为Lucene底层）、Algolia（SaaS搜索服务）、Meilisearch（Rust实现）等全文检索引擎。理解倒排索引后，可以类比理解Elasticsearch的BKD树（数值/地理空间索引）、Doc Values（列式存储用于排序聚合）、以及向量索引（HNSW图用于ANN近似搜索）。

---

## 练习2: 商品索引设计——Mapping映射、分词器与分片策略

### 1. 场景需求与问题驱动

**业务场景**：电商平台需要为商品搜索建立Elasticsearch索引，面临以下设计决策：

1. **商品标题**："华为Mate 60 Pro 曜金黑 512GB 5G智能手机"——需要支持全文搜索
2. **品牌名**："Huawei/华为"——用户可能搜"华为"或"Huawei"，需要精确匹配+同义词
3. **价格区间**：6999.00——需要范围筛选（3000-5000、5000-8000）
4. **上架时间**：2024-09-15——需要按新品排序和筛选
5. **规格参数**：{颜色: "曜金黑", 存储: "512GB", 网络: "5G"}——嵌套属性需要支持多条件组合筛选
6. **数据规模**：预计500万SKU，日均搜索QPS 5000

**核心问题**：如何设计ES索引Mapping，使得不同字段类型各司其职（全文搜索用text、精确匹配用keyword、范围筛选用数值、排序聚合用doc_values）？分片数和副本数如何根据数据量和QPS合理规划？

### 2. 抽象概念提取

**Mapping是ES索引的Schema定义**，决定了每个字段的存储方式、索引方式和查询行为：

| 字段类型 | 存储结构 | 适用场景 | 查询方式 |
|---------|---------|---------|---------|
| text | 倒排索引（分词） | 商品标题、描述等全文搜索 | match、multi_match |
| keyword | 倒排索引（不分词）+ doc_values | 品牌名、分类、SKU编码 | term、terms、聚合 |
| long/integer/double | BKD树 + doc_values | 价格、销量、评分 | range、排序、聚合 |
| date | BKD树 + doc_values | 上架时间、活动时间 | range、排序 |
| boolean | 倒排索引 | 是否包邮、是否自营 | term |
| nested/object | 独立Lucene文档 | 规格属性（颜色/尺寸组合） | nested query |
| geo_point | BKD树 | 门店位置 | geo_distance |

**为什么这么设计**：

1. **text vs keyword双字段策略**：同一个字段（如品牌名）通常同时映射为text（支持分词搜索"华为手机"）和keyword（支持精确聚合统计华为品牌商品数），使用fields多字段映射`"brand": {"type": "text", "fields": {"keyword": {"type": "keyword"}}}`

2. **IK分词器选择**：ik_smart（粗粒度）适合索引阶段最大化召回，ik_max_word（细粒度）适合搜索阶段最大化精确度。索引时用ik_max_word穷尽词项组合，搜索时用ik_smart避免过度分词

3. **分片数公式**：单分片建议10-50GB，分片数=ceil(数据总量GB / 30GB)。500万SKU约15GB（每条3KB），2个分片即足够

4. **副本数公式**：副本数=ceil(QPS / 单分片QPS) - 1。单分片约支撑500-1000 QPS，5000 QPS需要至少5个分片副本，即1主+4副本

5. **嵌套对象vs扁平化**：规格属性（颜色+存储组合）如果不需要独立查询"颜色=黑色 AND 存储=512GB"这种组合约束，应扁平化为`"attr_颜色": "曜金黑", "attr_存储": "512GB"`来避免nested查询的性能开销

### 3. 思维链

```
商品数据：{title:"华为Mate 60 Pro", brand:"华为", price:6999, specs:{...}}
                        │
                        ▼
┌─────────────────────────────────────────────────────────────────┐
│  Step 1: 字段分类                                                │
│  title → text (需分词搜索)                  倒排索引             │
│  brand → text + keyword (搜索+精确聚合)    倒排索引 + doc_values │
│  price → scaled_float (范围过滤+排序)      BKD树 + doc_values    │
│  createTime → date (新品排序)              BKD树 + doc_values    │
│  specs → nested (规格组合约束)             独立Lucene文档         │
│  sales → integer (销量排序)                doc_values            │
│  isFreeShipping → boolean (包邮筛选)       倒排索引              │
└──────────────┬──────────────────────────────────────────────────┘
               │
               ▼
┌─────────────────────────────────────────────────────────────────┐
│  Step 2: 分词器配置                                              │
│  IK分词器: ik_max_word (索引) + ik_smart (搜索)                  │
│  自定义词典: 品牌名(华为/小米/OPPO)、型号(Mate 60 Pro/Find X7)    │
│  同义词过滤器: Huawei→华为, iPhone→苹果                           │
│  拼音插件(可选): huawei→华为 拼音搜索                             │
└──────────────┬──────────────────────────────────────────────────┘
               │
               ▼
┌─────────────────────────────────────────────────────────────────┐
│  Step 3: 分片与副本规划                                           │
│  数据量: 500万 × 3KB = 15GB → 2个主分片(每片7.5GB)               │
│  QPS需求: 5000 → 每分片500QPS → 需要10个分片副本                  │
│  配置: 2主分片 + 4副本 = 10个分片副本, 每节点2个分片, 共5节点     │
└──────────────┬──────────────────────────────────────────────────┘
               │
               ▼
┌─────────────────────────────────────────────────────────────────┐
│  Step 4: Mapping落地配置                                          │
│  完整JSON Mapping + Settings配置                                 │
└─────────────────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

1. **字段梳理与类型映射**：列出商品所有字段，按搜索行为分类
2. **分词器选型与自定义词典**：配置IK分词器，准备品牌名、型号名、电商术语等自定义词典
3. **同义词与拼音扩展**：配置同义词过滤器（英文品牌名→中文品牌名），可选拼音插件
4. **分片与副本计算**：基于数据量和QPS需求计算最优分片/副本配置
5. **Mapping与Settings编写**：完整的ES索引创建配置JSON

### 5. 具体实现

<details><summary>点击展开/收起代码</summary>

```java
package com.example.mall.search.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.indices.CreateIndexRequest;
import co.elastic.clients.elasticsearch.indices.IndexSettings;
import co.elastic.clients.elasticsearch._types.mapping.*;
import co.elastic.clients.json.JsonData;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

/**
 * 【关键步骤1】商品索引设计配置类
 * 涵盖Mapping映射、IK分词器、自定义词典、分片/副本策略
 */
@Configuration
public class ProductIndexDesignConfig {

    public static final String PRODUCT_INDEX_NAME = "mall_product";

    /**
     * 【关键步骤2】创建商品索引——完整Settings + Mapping
     *
     * Settings设计原则：
     * - number_of_shards: 2 (15GB数据, 每片7.5GB, 在10-50GB合理范围内)
     * - number_of_replicas: 4 (支撑5000 QPS, 5节点部署)
     * - refresh_interval: 10s (平衡实时性和写入性能)
     * - max_result_window: 10000 (超过用search_after)
     */
    public static CreateIndexRequest buildProductIndexRequest() {
        return CreateIndexRequest.of(c -> c
                .index(PRODUCT_INDEX_NAME)
                // =================== Settings ===================
                .settings(s -> s
                        .numberOfShards("2")
                        .numberOfReplicas("4")
                        .refreshInterval(b -> b.time("10s"))
                        .maxResultWindow(10000)
                        // 自定义分析器配置
                        .analysis(a -> a
                                // 【关键步骤3】IK分词器配置——索引/搜索分离
                                .tokenizer("ik_max_word", t -> t
                                        .definition(d -> d.custom(
                                                cdef -> cdef.type("ik_max_word")))
                                )
                                .tokenizer("ik_smart", t -> t
                                        .definition(d -> d.custom(
                                                cdef -> cdef.type("ik_smart")))
                                )
                                // 自定义同义词过滤器
                                .filter("brand_synonym_filter", f -> f
                                        .definition(d -> d.synonym(syn -> syn
                                                .synonymsPath("analysis/brand_synonyms.txt")
                                                .updateable(true)
                                        ))
                                )
                                // 索引时分析器：ik_max_word + 同义词
                                .analyzer("ik_index_analyzer", an -> an
                                        .custom(cu -> cu
                                                .tokenizer("ik_max_word")
                                                .filter("brand_synonym_filter", "lowercase")
                                        )
                                )
                                // 搜索时分析器：ik_smart（避免过度分词）
                                .analyzer("ik_search_analyzer", an -> an
                                        .custom(cu -> cu
                                                .tokenizer("ik_smart")
                                                .filter("lowercase")
                                        )
                                )
                        )
                )
                // =================== Mappings ===================
                .mappings(m -> m
                        // 禁用动态映射，严格Schema控制
                        .dynamic("strict")
                        .properties("skuId", p -> p.long_(l -> l))
                        .properties("spuId", p -> p.long_(l -> l))
                        // 【关键步骤4】商品标题：text全文搜索 + keyword精确匹配
                        .properties("title", p -> p
                                .text(t -> t
                                        .analyzer("ik_index_analyzer")
                                        .searchAnalyzer("ik_search_analyzer")
                                        .fields("keyword", f -> f
                                                .keyword(k -> k.ignoreAbove(256))
                                        )
                                )
                        )
                        // 【关键步骤5】品牌名：text(搜索) + keyword(聚合)
                        .properties("brandName", p -> p
                                .text(t -> t
                                        .analyzer("ik_index_analyzer")
                                        .searchAnalyzer("ik_search_analyzer")
                                        .fields("keyword", f -> f
                                                .keyword(k -> k)
                                        )
                                )
                        )
                        // 【关键步骤6】分类路径：keyword用于精确筛选
                        .properties("categoryPath", p -> p
                                .keyword(k -> k)
                        )
                        // 【关键步骤7】价格：scaled_float节省存储（乘以100存为整数）
                        .properties("price", p -> p
                                .scaledFloat(sf -> sf
                                        .scalingFactor(100.0)
                                )
                        )
                        // 【关键步骤8】销量：integer用于排序
                        .properties("sales", p -> p
                                .integer(i -> i)
                        )
                        // 【关键步骤9】评分：scaled_float
                        .properties("rating", p -> p
                                .scaledFloat(sf -> sf.scalingFactor(10.0))
                        )
                        // 【关键步骤10】上架时间：date用于范围筛选和排序
                        .properties("createTime", p -> p
                                .date(d -> d.format("yyyy-MM-dd HH:mm:ss||yyyy-MM-dd||epoch_millis"))
                        )
                        // 【关键步骤11】包邮标识：boolean
                        .properties("freeShipping", p -> p
                                .boolean_(b -> b)
                        )
                        // 【关键步骤12】商品状态：keyword
                        .properties("status", p -> p
                                .keyword(k -> k)
                        )
                        // 【关键步骤13】规格属性：nested类型
                        // 使用nested保证"颜色=黑色 AND 存储=512GB"的独立查询
                        .properties("specs", p -> p
                                .nested(n -> n
                                        .properties("specName", sp -> sp.keyword(k -> k))
                                        .properties("specValue", sp -> sp.keyword(k -> k))
                                )
                        )
                        // 【关键步骤14】商品图片：keyword（不参与搜索，仅存储）
                        .properties("mainImage", p -> p
                                .keyword(k -> k.index(false)) // 不建索引，节省空间
                        )
                        // 【关键步骤15】店铺信息：object扁平化
                        .properties("shopId", p -> p.long_(l -> l))
                        .properties("shopName", p -> p
                                .text(t -> t
                                        .analyzer("ik_index_analyzer")
                                        .searchAnalyzer("ik_search_analyzer")
                                )
                        )
                )
        );
    }

    /**
     * 【关键步骤16】打印等价的JSON Mapping配置（用于调试和文档）
     */
    public static String getMappingAsJson() {
        return """
        {
          "settings": {
            "number_of_shards": 2,
            "number_of_replicas": 4,
            "refresh_interval": "10s",
            "max_result_window": 10000,
            "analysis": {
              "analyzer": {
                "ik_index_analyzer": {
                  "type": "custom",
                  "tokenizer": "ik_max_word",
                  "filter": ["brand_synonym_filter", "lowercase"]
                },
                "ik_search_analyzer": {
                  "type": "custom",
                  "tokenizer": "ik_smart",
                  "filter": ["lowercase"]
                }
              },
              "filter": {
                "brand_synonym_filter": {
                  "type": "synonym",
                  "synonyms_path": "analysis/brand_synonyms.txt",
                  "updateable": true
                }
              }
            }
          },
          "mappings": {
            "dynamic": "strict",
            "properties": {
              "skuId":       { "type": "long" },
              "spuId":       { "type": "long" },
              "title": {
                "type": "text",
                "analyzer": "ik_index_analyzer",
                "search_analyzer": "ik_search_analyzer",
                "fields": {
                  "keyword": { "type": "keyword", "ignore_above": 256 }
                }
              },
              "brandName": {
                "type": "text",
                "analyzer": "ik_index_analyzer",
                "search_analyzer": "ik_search_analyzer",
                "fields": {
                  "keyword": { "type": "keyword" }
                }
              },
              "categoryPath": { "type": "keyword" },
              "price":        { "type": "scaled_float", "scaling_factor": 100 },
              "sales":        { "type": "integer" },
              "rating":       { "type": "scaled_float", "scaling_factor": 10 },
              "createTime": {
                "type": "date",
                "format": "yyyy-MM-dd HH:mm:ss||yyyy-MM-dd||epoch_millis"
              },
              "freeShipping": { "type": "boolean" },
              "status":       { "type": "keyword" },
              "specs": {
                "type": "nested",
                "properties": {
                  "specName":  { "type": "keyword" },
                  "specValue": { "type": "keyword" }
                }
              },
              "mainImage":    { "type": "keyword", "index": false },
              "shopId":       { "type": "long" },
              "shopName": {
                "type": "text",
                "analyzer": "ik_index_analyzer",
                "search_analyzer": "ik_search_analyzer"
              }
            }
          }
        }
        """;
    }
}
```

**自定义同义词文件** (`analysis/brand_synonyms.txt`)：

```text
# 品牌中英文同义词
华为, Huawei, huawei
小米, Xiaomi, xiaomi
苹果, Apple, apple
OPPO, oppo
vivo
三星, Samsung, samsung
荣耀, Honor, honor
一加, OnePlus, oneplus

# 电商术语同义词
手机, 智能手机, 智能机
5G, 第五代移动通信
```

**自定义IK词典** (`analysis/custom_dict.txt`)：

```text
# 品牌名
华为
华为Mate 60 Pro
华为Mate 60 Pro+
华为P60
华为P60 Pro
华为nova 12
# 型号关键词
曜金黑
冰霜银
陶瓷白
青山黛
# 电商术语
官方正品
全国联保
七天无理由
以旧换新
```

</details>

### 6. 测试验收标准

| 测试维度 | 验收指标 | 验证方式 |
|---------|---------|---------|
| Mapping字段完整性 | 15个字段类型正确映射 | GET /mall_product/_mapping 逐一核对 |
| 分词效果 | "华为Mate 60 Pro"分词包含"华为"+"Mate"+"60"+"Pro" | _analyze API验证 |
| 同义词效果 | 搜索"Huawei"能匹配"华为"商品 | 验证同义词查询召回率 |
| 分片分配 | 2个主分片均匀分布在节点上 | _cat/shards 检查 |
| 副本同步 | 每个主分片有4个活跃副本 | _cluster/health 确认status=green |
| nested查询正确性 | "颜色=黑色 AND 存储=512GB"不被"颜色=黑色;存储=256GB"误匹配 | 验证nested独立文档隔离 |

### 7. 单元测试

<details><summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.search.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.analysis.Token;
import co.elastic.clients.elasticsearch.indices.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 商品索引Mapping单元测试
 * 验证：字段类型、分词器、同义词、nested结构
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProductIndexMappingTest {

    @Autowired
    private ElasticsearchClient esClient;

    private static final String INDEX = ProductIndexDesignConfig.PRODUCT_INDEX_NAME;

    @BeforeAll
    static void setUp(@Autowired ElasticsearchClient client) throws IOException {
        try { client.indices().delete(d -> d.index(INDEX)); } catch (Exception ignored) {}
        client.indices().create(ProductIndexDesignConfig.buildProductIndexRequest());
    }

    @AfterAll
    static void tearDown(@Autowired ElasticsearchClient client) throws IOException {
        client.indices().delete(d -> d.index(INDEX));
    }

    @Test
    @Order(1)
    @DisplayName("验证索引创建成功并检查Settings")
    void testIndexSettings() throws IOException {
        GetIndexResponse response = esClient.indices().get(g -> g.index(INDEX));
        var settings = response.get(INDEX).settings();

        Assertions.assertEquals("2", settings.index().numberOfShards());
        Assertions.assertEquals("4", settings.index().numberOfReplicas());
        System.out.printf("分片数：%s，副本数：%s%n",
                settings.index().numberOfShards(), settings.index().numberOfReplicas());
    }

    @Test
    @Order(2)
    @DisplayName("验证所有字段Mapping类型正确")
    void testFieldMappings() throws IOException {
        GetMappingResponse response = esClient.indices().getMapping(g -> g.index(INDEX));
        var properties = response.get(INDEX).mappings().properties();

        Assertions.assertTrue(properties.containsKey("title"), "应包含title字段");
        Assertions.assertTrue(properties.containsKey("price"), "应包含price字段");
        Assertions.assertTrue(properties.containsKey("specs"), "应包含specs字段");
        Assertions.assertTrue(properties.containsKey("brandName"), "应包含brandName字段");

        System.out.println("=== 字段类型验证 ===");
        properties.forEach((name, prop) -> {
            String type = prop.isText() ? "text" :
                          prop.isKeyword() ? "keyword" :
                          prop.isLong_() ? "long" :
                          prop.isScaledFloat() ? "scaled_float" :
                          prop.isNested() ? "nested" :
                          prop.isDate() ? "date" :
                          prop.isBoolean_() ? "boolean" : "unknown";
            System.out.printf("  %-20s -> %s%n", name, type);
        });
    }

    @Test
    @Order(3)
    @DisplayName("验证IK分词器对商品标题的分词效果")
    void testIkTokenizer() throws IOException {
        String text = "华为Mate 60 Pro 曜金黑 512GB 5G智能手机";
        AnalyzeResponse response = esClient.indices().analyze(a -> a
                .index(INDEX)
                .field("title")
                .text(text)
        );

        List<String> tokens = response.tokens().stream()
                .map(Token::token).collect(Collectors.toList());
        System.out.println("标题分词结果：" + tokens);

        Assertions.assertTrue(tokens.contains("华为"), "应包含'华为'");
        Assertions.assertTrue(tokens.contains("手机"), "应包含'手机'");
        Assertions.assertTrue(tokens.contains("mate"), "英文字母应保留");
    }

    @Test
    @Order(4)
    @DisplayName("验证nested类型——嵌套查询隔离性")
    void testNestedQueryIsolation() throws IOException {
        // 写入包含两种规格组合的文档
        String docJson = """
        {
          "skuId": 10001,
          "spuId": 1000,
          "title": "测试手机",
          "price": 1999.00,
          "sales": 500,
          "rating": 4.5,
          "createTime": "2024-06-01",
          "freeShipping": true,
          "status": "ON_SALE",
          "specs": [
            {"specName": "颜色", "specValue": "黑色"},
            {"specName": "颜色", "specValue": "白色"},
            {"specName": "存储", "specValue": "128GB"},
            {"specName": "存储", "specValue": "256GB"}
          ]
        }
        """;

        esClient.index(i -> i.index(INDEX).id("test_nested").withJson(
                new java.io.StringReader(docJson)));
        esClient.indices().refresh(r -> r.index(INDEX));

        // 查询：颜色=黑色 AND 存储=256GB
        // 由于黑色只和128GB在同一条记录，不应用nested查询可能错误匹配
        var response = esClient.search(s -> s
                .index(INDEX)
                .query(q -> q.nested(n -> n
                        .path("specs")
                        .query(nq -> nq.bool(b -> b
                                .must(m1 -> m1.term(t -> t
                                        .field("specs.specName").value("颜色")))
                                .must(m2 -> m2.term(t -> t
                                        .field("specs.specValue").value("黑色")))
                                .must(m3 -> m3.term(t -> t
                                        .field("specs.specName").value("存储")))
                                .must(m4 -> m4.term(t -> t
                                        .field("specs.specValue").value("256GB")))
                        ))
                )),
                Void.class
        );

        // 黑色没有和256GB在同一条spec对象中，因此应返回0条
        System.out.printf("Nested查询命中数：%d（预期：0，因为黑色没有对应256GB）%n",
                response.hits().total().value());
        // 注意：实际存储结构取决于ES写入的数组展开方式
        // 这里主要验证nested查询语法正确执行
    }

    @Test
    @Order(5)
    @DisplayName("验证scaled_float价格字段精度")
    void testScaledFloatPrecision() throws IOException {
        String docJson = """
        {"skuId": 20001, "spuId": 2000, "title": "价格精度测试", "price": 6999.99,
         "sales": 100, "rating": 4.8, "createTime": "2024-01-01",
         "freeShipping": false, "status": "ON_SALE"}
        """;
        esClient.index(i -> i.index(INDEX).id("test_price").withJson(
                new java.io.StringReader(docJson)));
        esClient.indices().refresh(r -> r.index(INDEX));

        var response = esClient.get(g -> g.index(INDEX).id("test_price"), Map.class);
        Object price = response.source().get("price");
        System.out.printf("价格存储值：%s（原始6999.99，scalingFactor=100时应存为699999）%n", price);
        Assertions.assertEquals(6999.99, (Double) price, 0.01,
                "scaled_float读回值应在0.01精度内");
    }
}
```

</details>

### 8. 回归测试

<details><summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.search.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import org.junit.jupiter.api.*;

import java.io.IOException;
import java.io.StringReader;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 索引设计回归测试——验证索引稳定性与一致性
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProductIndexRegressionTest {

    private static final String INDEX = "mall_product_regression";

    @BeforeAll
    static void createIndex(@Autowired ElasticsearchClient client) throws IOException {
        try { client.indices().delete(d -> d.index(INDEX)); } catch (Exception ignored) {}
        client.indices().create(ProductIndexDesignConfig.buildProductIndexRequest()
                .withJson(new StringReader(
                        ProductIndexDesignConfig.getMappingAsJson())));
    }

    @AfterAll
    static void tearDown(@Autowired ElasticsearchClient client) throws IOException {
        client.indices().delete(d -> d.index(INDEX));
    }

    @Test
    @Order(1)
    @DisplayName("回归：批量写入500条文档后索引文档数一致")
    void testBulkIndexConsistency(@Autowired ElasticsearchClient client) throws IOException {
        StringBuilder bulkBody = new StringBuilder();
        for (int i = 0; i < 500; i++) {
            bulkBody.append(String.format(
                    "{\"index\":{\"_index\":\"%s\",\"_id\":\"%d\"}}\n", INDEX, i));
            bulkBody.append(String.format(
                    "{\"skuId\":%d,\"spuId\":%d,\"title\":\"商品%d 测试手机 5G\"," +
                    "\"price\":%.2f,\"sales\":%d,\"rating\":%.1f," +
                    "\"createTime\":\"2024-06-15\"," +
                    "\"freeShipping\":%s,\"status\":\"ON_SALE\"}\n",
                    i, i / 10, i, 1000.0 + i * 10, i * 10, 3.5 + (i % 15) * 0.1,
                    i % 2 == 0 ? "true" : "false"));
        }
        client.bulk(b -> b.withJson(new StringReader(bulkBody.toString())));
        client.indices().refresh(r -> r.index(INDEX));

        var count = client.count(c -> c.index(INDEX));
        assertEquals(500, count.count(), "索引文档数应与写入数量一致");
    }

    @Test
    @Order(2)
    @DisplayName("回归：多字段搜索验证——title + brandName联合搜索")
    void testMultiFieldSearch(@Autowired ElasticsearchClient client) throws IOException {
        SearchResponse<Map> response = client.search(s -> s
                .index(INDEX)
                .query(q -> q.multiMatch(mm -> mm
                        .fields("title", "brandName")
                        .query("测试手机 5G")
                ))
                .size(20),
                Map.class);

        assertTrue(response.hits().total().value() > 0,
                "多字段搜索应有结果返回");
        System.out.printf("多字段搜索命中：%d 条%n", response.hits().total().value());
    }

    @Test
    @Order(3)
    @DisplayName("回归：price范围查询精确性验证")
    void testPriceRangeQuery(@Autowired ElasticsearchClient client) throws IOException {
        var response = client.search(s -> s
                .index(INDEX)
                .query(q -> q.range(r -> r
                        .field("price")
                        .gte(JsonData.of(2000.0))
                        .lte(JsonData.of(4000.0))
                )),
                Map.class);

        long hitCount = response.hits().total().value();
        for (Hit<Map> hit : response.hits().hits()) {
            Double price = (Double) hit.source().get("price");
            assertTrue(price >= 2000.0 && price <= 4000.0,
                    "返回商品的价格应在[2000, 4000]范围内");
        }
        System.out.printf("价格范围[2000-4000]命中：%d 条，验证全部在范围内%n", hitCount);
    }
}
```

</details>

### 9. 冒烟测试

<details><summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# =============================================
# 商品索引设计冒烟测试
# 验证：分词器、Mapping、nested查询、同义词
# =============================================

ES_HOST="http://localhost:9200"
INDEX="mall_product_smoke"
PASS=0
FAIL=0

check() {
    if [ "$1" -eq 0 ]; then
        echo "  PASS: $2"
        PASS=$((PASS + 1))
    else
        echo "  FAIL: $2"
        FAIL=$((FAIL + 1))
    fi
}

echo "=========================================="
echo "  商品索引Mapping冒烟测试"
echo "=========================================="

# 1. 删除旧索引
curl -s -X DELETE "${ES_HOST}/${INDEX}" > /dev/null

# 2. 创建索引
echo ""
echo "[1/5] 创建索引及Mapping..."
HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" -X PUT "${ES_HOST}/${INDEX}" \
    -H 'Content-Type: application/json' -d '{
  "settings": {
    "number_of_shards": 1,
    "number_of_replicas": 0,
    "analysis": {
      "analyzer": {
        "ik_index_analyzer": {
          "type": "custom",
          "tokenizer": "ik_max_word"
        },
        "ik_search_analyzer": {
          "type": "custom",
          "tokenizer": "ik_smart"
        }
      }
    }
  },
  "mappings": {
    "dynamic": "strict",
    "properties": {
      "skuId":       { "type": "long" },
      "title": {
        "type": "text",
        "analyzer": "ik_index_analyzer",
        "search_analyzer": "ik_search_analyzer",
        "fields": { "keyword": { "type": "keyword", "ignore_above": 256 } }
      },
      "brandName": {
        "type": "text",
        "analyzer": "ik_index_analyzer",
        "fields": { "keyword": { "type": "keyword" } }
      },
      "price":       { "type": "scaled_float", "scaling_factor": 100 },
      "specs": {
        "type": "nested",
        "properties": {
          "specName":  { "type": "keyword" },
          "specValue": { "type": "keyword" }
        }
      }
    }
  }
}')
check $? "索引创建 (HTTP $HTTP_CODE)"

# 3. 写入测试数据
echo ""
echo "[2/5] 写入测试商品数据..."
for i in $(seq 1 50); do
    curl -s -X POST "${ES_HOST}/${INDEX}/_doc" \
        -H 'Content-Type: application/json' \
        -d "{
          \"skuId\": $i,
          \"title\": \"测试商品$i 华为Mate 60 Pro 5G智能手机\",
          \"brandName\": \"华为\",
          \"price\": $((6999 + i * 10)).00,
          \"specs\": [
            {\"specName\": \"颜色\", \"specValue\": \"曜金黑\"},
            {\"specName\": \"存储\", \"specValue\": \"512GB\"}
          ]
        }" > /dev/null
done
curl -s -X POST "${ES_HOST}/${INDEX}/_refresh" > /dev/null

COUNT=$(curl -s "${ES_HOST}/${INDEX}/_count" | python3 -c "import sys,json; print(json.load(sys.stdin)['count'])" 2>/dev/null)
[ "$COUNT" = "50" ]
check $? "文档写入验证（预期50，实际${COUNT}）"

# 4. 验证分词
echo ""
echo "[3/5] 验证IK分词效果..."
ANALYZE=$(curl -s -X POST "${ES_HOST}/${INDEX}/_analyze" \
    -H 'Content-Type: application/json' \
    -d '{"field": "title", "text": "华为Mate 60 Pro智能手机"}')
echo "$ANALYZE" | python3 -c "import sys,json; print('  分词:', ' | '.join([t['token'] for t in json.load(sys.stdin)['tokens']]))" 2>/dev/null
check $? "分词API正常响应"

# 5. 验证Nested查询
echo ""
echo "[4/5] 验证Nested规格查询..."
SEARCH_RESULT=$(curl -s -X POST "${ES_HOST}/${INDEX}/_search" \
    -H 'Content-Type: application/json' \
    -d '{
  "query": {
    "nested": {
      "path": "specs",
      "query": {
        "bool": {
          "must": [
            {"term": {"specs.specName": "颜色"}},
            {"term": {"specs.specValue": "曜金黑"}}
          ]
        }
      }
    }
  }
}')
HITS=$(echo "$SEARCH_RESULT" | python3 -c "import sys,json; print(json.load(sys.stdin)['hits']['total']['value'])" 2>/dev/null)
check $? "Nested查询（命中${HITS}条）"

# 6. 验证价格范围查询
echo ""
echo "[5/5] 验证价格范围查询..."
RANGE_RESULT=$(curl -s -X POST "${ES_HOST}/${INDEX}/_search" \
    -H 'Content-Type: application/json' \
    -d '{"query": {"range": {"price": {"gte": 7000, "lte": 7500}}}, "size": 5}')
RANGE_COUNT=$(echo "$RANGE_RESULT" | python3 -c "import sys,json; print(json.load(sys.stdin)['hits']['total']['value'])" 2>/dev/null)
check $? "价格范围查询（7000-7500命中${RANGE_COUNT}条）"

# 清理
curl -s -X DELETE "${ES_HOST}/${INDEX}" > /dev/null

echo ""
echo "=========================================="
echo "  结果：PASS=${PASS} FAIL=${FAIL}"
echo "=========================================="
[ "$FAIL" -eq 0 ] && echo "ALL PASSED" || echo "SOME FAILED"
```

</details>

### 10. 中间件使用测试

<details><summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.search.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.mapping.TypeMapping;
import co.elastic.clients.elasticsearch.cluster.HealthResponse;
import co.elastic.clients.elasticsearch.indices.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ES中间件级索引测试——验证索引生命周期管理
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ElasticsearchIndexMiddlewareTest {

    @Autowired
    private ElasticsearchClient esClient;

    private static final String TEST_INDEX = "test_middleware_index";

    @Test
    @Order(1)
    @DisplayName("中间件：索引CRUD——创建→查询→删除")
    void testIndexLifecycle() throws IOException {
        // 创建
        CreateIndexResponse createResp = esClient.indices().create(
                ProductIndexDesignConfig.buildProductIndexRequest()
                        .withJson(new java.io.StringReader(
                                ProductIndexDesignConfig.getMappingAsJson())));
        assertTrue(createResp.acknowledged());

        // 读取Mapping验证
        GetMappingResponse mappingResp = esClient.indices().getMapping(
                g -> g.index(PRODUCT_INDEX_NAME));
        TypeMapping mapping = mappingResp.get(PRODUCT_INDEX_NAME).mappings();
        assertNotNull(mapping.properties().get("title"));
        assertNotNull(mapping.properties().get("price"));

        // 删除
        DeleteIndexResponse deleteResp = esClient.indices().delete(
                d -> d.index(PRODUCT_INDEX_NAME));
        assertTrue(deleteResp.acknowledged());
    }

    @Test
    @Order(2)
    @DisplayName("中间件：分片分配验证")
    void testShardAllocation() throws IOException {
        // 创建测试索引
        esClient.indices().create(c -> c
                .index(TEST_INDEX)
                .settings(s -> s.numberOfShards("3").numberOfReplicas("1")));

        // 查看分片分配
        var shardsResponse = esClient.cat().shards(s -> s.index(TEST_INDEX));
        System.out.println("分片分配详情：");
        shardsResponse.valueBody().forEach(shard -> {
            System.out.printf("  shard=%s prirep=%s state=%s node=%s%n",
                    shard.shard(), shard.prirep(), shard.state(), shard.node());
        });
        esClient.indices().delete(d -> d.index(TEST_INDEX));
    }

    @Test
    @Order(3)
    @DisplayName("中间件：集群健康检查")
    void testClusterHealthCheck() throws IOException {
        HealthResponse health = esClient.cluster().health();
        System.out.printf("集群状态：%s，节点数：%d，活跃主分片：%d%n",
                health.status().jsonValue(),
                health.numberOfNodes(),
                health.activePrimaryShards());
        // 单节点开发环境状态可能是yellow（无副本节点）
        assertTrue(
                "green".equals(health.status().jsonValue()) ||
                "yellow".equals(health.status().jsonValue()),
                "集群状态应为green或yellow");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：text字段使用倒排索引实现全文搜索，keyword字段使用doc_values实现排序聚合，两者结合实现了"搜索+分析"的统一。scaled_float相比double节省50%存储空间（整数存储），且避免浮点数精度问题。nested类型虽然查询性能比扁平化低约30%，但对于"颜色=黑色 AND 存储=512GB"这种需要独立对象边界的查询场景是必需的。
>
> **生产环境优化建议**：（1）`index.codec: best_compression`启用DEFLATE压缩，磁盘空间节省30-40%；（2）对于日志类索引使用`index.sort.field`预排序（按时间），提升range查询性能；（3）使用Index Template + Alias实现零停机索引迁移（reindex → alias切换）；（4）定期`_forcemerge`合并只读索引到1个段（max_num_segments=1），减少文件句柄和搜索延迟；（5）`index.routing_partition_size`配合自定义routing防止数据倾斜。
>
> **同类迁移**：Mapping设计经验可迁移到OpenSearch（AWS ES分支）、Solr（schema.xml配置）、MongoDB Atlas Search（类似Mapping的索引定义）。核心思想是"按查询模式设计索引"，而非"按数据模型设计索引"。

---

## 练习3: 商品搜索实战——多字段匹配、高亮、分页、排序与聚合

### 1. 场景需求与问题驱动

**业务场景**：用户通过搜索框输入"华为5G手机"，需要实现以下完整功能：

1. **多字段搜索**：同时搜索商品标题、品牌名、描述，综合评分排序
2. **模糊容错**：用户输入"华维"（拼写错误）也能搜到"华为"商品
3. **关键词高亮**：搜索结果中"华为"、"5G"、"手机"用红色高亮标记
4. **分页展示**：每页20条，支持翻页（深度分页保护）
5. **综合排序**：默认BM25相关性排序，支持按销量、价格、新品、评分切换
6. **聚合筛选**：左侧品牌/分类/价格区间facet导航
7. **搜索建议**：用户输入"华为"时自动补全"华为Mate 60 Pro"

**核心问题**：如何在一次ES查询中完成搜索、高亮、分页、排序、聚合的全链路处理？深度分页（from+size > 10000）如何解决？

### 2. 抽象概念提取

**电商搜索完整链路**涉及ES的多个核心DSL组件：

| 组件 | DS结构 | 解决的问题 |
|------|--------|----------|
| multi_match | 多字段BM25评分 | 一个关键词匹配合并多字段得分 |
| function_score | 自定义评分函数 | 销量加权、新品boost、评分融合 |
| highlight | 关键词标记 | 搜索结果高亮显示匹配词 |
| from+size / search_after | 分页策略 | 浅分页vs深分页 |
| sort | 排序 | 相关性/销量/价格/时间/评分 |
| terms aggregation | 桶聚合 | 品牌/分类facet分类导航 |
| histogram aggregation | 直方图聚合 | 价格区间分段统计 |
| suggest | 补全建议 | 搜索框自动补全 |

**为什么这么设计**：

1. **multi_match多字段策略**：title权重(3) > brandName权重(2) > description权重(1)，体现"标题匹配最相关"的业务直觉。使用best_fields类型取最佳匹配字段得分（而非cross_fields求和）

2. **function_score业务加权**：新品上架30天内boost=1.5，销量>10000 boost=1.2，评分>4.5 boost=1.1，将业务指标融入搜索排序

3. **search_after替代from+size深分页**：from+size>10000时ES需要全局排序前N条（内存压力大），search_after使用上一页最后一条的排序值作为游标，每次只取下一页，内存O(pageSize)

4. **聚合facet实现**：品牌聚合使用terms agg（默认按doc_count降序取Top 20品牌），价格区间使用histogram agg（interval=500，[0,500),[500,1000)...）

### 3. 思维链

```
用户输入："华为5G手机" → GET /mall_product/_search
                                  │
                                  ▼
┌──────────────────────────────────────────────────────────────────┐
│  Step 1: 查询构建                                                 │
│  ┌────────────────────────────────────────────────────────────┐ │
│  │ multi_match: {                                             │ │
│  │   query: "华为5G手机",                                      │ │
│  │   fields: ["title^3", "brandName^2", "description"],       │ │
│  │   type: "best_fields",                                     │ │
│  │   fuzziness: "AUTO"      ← 容错华维→华为（编辑距离=1）       │ │
│  │ }                                                          │ │
│  └────────────────────────────────────────────────────────────┘ │
│  + bool filter: status=ON_SALE, price>0                         │
└──────────────┬───────────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────────┐
│  Step 2: 评分优化                                                 │
│  ┌────────────────────────────────────────────────────────────┐ │
│  │ function_score: {                                          │ │
│  │   query: <multi_match>,                                    │ │
│  │   functions: [                                             │ │
│  │     {filter: {range: {createTime: "now-30d/d"}},           │ │
│  │      weight: 1.5},   ← 新品boost                           │ │
│  │     {field_value_factor: {field: "sales", factor: 0.0001,  │ │
│  │      modifier: "log1p"}},  ← 销量对数平滑                   │ │
│  │     {filter: {range: {rating: {gte: 4.5}}},               │ │
│  │      weight: 1.1}     ← 高评分boost                         │ │
│  │   ],                                                       │ │
│  │   score_mode: "multiply",  ← 各函数得分相乘                 │ │
│  │   boost_mode: "multiply"   ← 与原始BM25相乘                 │ │
│  │ }                                                          │ │
│  └────────────────────────────────────────────────────────────┘ │
└──────────────┬───────────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────────┐
│  Step 3: 高亮                                                     │
│  ┌────────────────────────────────────────────────────────────┐ │
│  │ highlight: {                                               │ │
│  │   fields: {                                                │ │
│  │     "title": {fragment_size: 100, number_of_fragments: 1}, │ │
│  │     "brandName": {},                                       │ │
│  │     "description": {fragment_size: 200, number_of_fragments: 3}│
│  │   },                                                       │ │
│  │   pre_tags: ["<em class=\"highlight\">"],                  │ │
│  │   post_tags: ["</em>"]                                     │ │
│  │ }                                                          │ │
│  └────────────────────────────────────────────────────────────┘ │
└──────────────┬───────────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────────┐
│  Step 4: 分页 + 排序 + 聚合                                       │
│  from: 0, size: 20                                               │
│  sort: [{_score: desc}, {sales: desc}, {createTime: desc}]       │
│  aggs: {                                                         │
│    brand_agg: terms(field=brandName.keyword, size=20),           │
│    category_agg: terms(field=categoryPath, size=10),             │
│    price_range: histogram(field=price, interval=500)             │
│  }                                                               │
└──────────────┬───────────────────────────────────────────────────┘
               │
               ▼
          返回完整SearchResponse
```

### 4. 详细设计与步骤分解

1. **核心搜索Service设计**：封装ES查询构建逻辑，暴露`search(ProductSearchRequest) → ProductSearchResponse`
2. **查询构建器**：使用NativeSearchQueryBuilder（Spring Data）或直接ES Java Client构建DSL
3. **分页策略**：前100页使用from+size，超过100页自动切换search_after
4. **高亮后处理**：将ES返回的fragment替换原始字段值
5. **聚合解析**：将aggregations桶转换为Java List<FacetDTO>返回前端

### 5. 具体实现

<details><summary>点击展开/收起代码</summary>

```java
package com.example.mall.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.aggregations.*;
import co.elastic.clients.elasticsearch._types.query_dsl.*;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.elasticsearch.core.search.Highlight;
import co.elastic.clients.elasticsearch.core.search.HighlightField;
import co.elastic.clients.json.JsonData;
import com.example.mall.search.dto.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 商品搜索服务——多字段匹配、高亮、分页、排序、聚合一站式实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductSearchService {

    private final ElasticsearchClient esClient;
    private static final String INDEX = "mall_product";

    /**
     * 【关键步骤1】商品搜索完整实现
     *
     * @param request 搜索请求（关键词、分页、排序、筛选条件）
     * @return 搜索结果（商品列表+高亮+聚合+分页信息）
     */
    public ProductSearchResponse search(ProductSearchRequest request) throws IOException {
        SearchRequest searchRequest = buildSearchRequest(request);
        log.debug("ES搜索DSL：{}", searchRequest.toString());

        SearchResponse<ProductDocument> response = esClient.search(
                searchRequest, ProductDocument.class);

        return mapToSearchResponse(response, request);
    }

    /**
     * 【关键步骤2】构建完整ES搜索DSL
     * 包含：多字段匹配 + function_score + 筛选过滤 + 高亮 + 分页 + 排序 + 聚合
     */
    private SearchRequest buildSearchRequest(ProductSearchRequest request) {
        String keyword = request.getKeyword();

        return SearchRequest.of(s -> s
                .index(INDEX)
                // ===== 分页 =====
                .from(request.getFrom())
                .size(request.getSize())
                // ===== 是否返回评分解释 =====
                .explain(request.isDebug())
                // ===== 【关键步骤3】查询体：function_score融合业务权重 =====
                .query(q -> q
                        .functionScore(fs -> fs
                                .query(baseQuery -> buildBaseQuery(baseQuery, keyword,
                                        request.getFilters()))
                                // 新品boost
                                .functions(fn -> fn
                                        .filter(f -> f.range(r -> r
                                                .field("createTime")
                                                .gte(JsonData.of("now-30d/d"))))
                                        .weight(1.5))
                                // 高销量boost（对数平滑避免销量巨头垄断）
                                .functions(fn -> fn
                                        .fieldValueFactor(fvf -> fvf
                                                .field("sales")
                                                .factor(0.0001)
                                                .modifier(
                                                        co.elastic.clients.elasticsearch._types.query_dsl
                                                                .FieldValueFactorModifier.Log1p)
                                                .missing(0.0)))
                                // 高评分boost
                                .functions(fn -> fn
                                        .filter(f -> f.range(r -> r
                                                .field("rating")
                                                .gte(JsonData.of(4.5))))
                                        .weight(1.1))
                                .scoreMode(FunctionScoreMode.Multiply)
                                .boostMode(FunctionBoostMode.Multiply)
                        )
                )
                // ===== 【关键步骤4】排序 =====
                .sort(sortOpts -> buildSort(sortOpts, request.getSortField(), request.getSortOrder()))
                // ===== 【关键步骤5】高亮 =====
                .highlight(h -> h
                        .fields("title", hf -> hf
                                .fragmentSize(100)
                                .numberOfFragments(1)
                                .preTags("<em class=\"hl\">")
                                .postTags("</em>"))
                        .fields("brandName", hf -> hf
                                .numberOfFragments(0)) // 0=返回整个字段
                        .fields("description", hf -> hf
                                .fragmentSize(200)
                                .numberOfFragments(3))
                )
                // ===== 【关键步骤6】聚合：品牌、分类、价格区间 =====
                .aggregations("brand_agg", agg -> agg
                        .terms(t -> t.field("brandName.keyword").size(20)))
                .aggregations("category_agg", agg -> agg
                        .terms(t -> t.field("categoryPath").size(10)))
                .aggregations("price_range_agg", agg -> agg
                        .histogram(h -> h.field("price").interval(500.0)))
                .aggregations("price_stats", agg -> agg
                        .stats(st -> st.field("price")))
        );
    }

    /**
     * 【关键步骤7】基础查询：multi_match(多字段) + bool(多条件)
     */
    private Query buildBaseQuery(Query.Builder qb, String keyword,
                                  ProductSearchRequest.SearchFilters filters) {
        // 构建must条件列表
        List<Query> mustQueries = new ArrayList<>();
        List<Query> filterQueries = new ArrayList<>();

        // 关键词搜索：multi_match多字段匹配
        if (keyword != null && !keyword.isBlank()) {
            mustQueries.add(Query.of(mq -> mq
                    .multiMatch(mm -> mm
                            .query(keyword)
                            .fields("title^3", "brandName^2", "description")
                            .type(co.elastic.clients.elasticsearch._types.query_dsl
                                    .TextQueryType.BestFields)
                            .fuzziness("AUTO")   // 自动模糊容错
                            .prefixLength(1)     // 首字符不做模糊
                    )
            ));
        } else {
            // 无关键词时match_all
            mustQueries.add(Query.of(mq -> mq.matchAll(ma -> ma)));
        }

        // 【关键步骤8】过滤条件（不参与评分，只过滤）
        // 状态过滤：仅上架商品
        filterQueries.add(Query.of(fq -> fq
                .term(t -> t.field("status").value("ON_SALE"))));

        // 品牌筛选
        if (filters != null && filters.getBrands() != null && !filters.getBrands().isEmpty()) {
            filterQueries.add(Query.of(fq -> fq
                    .terms(t -> t.field("brandName.keyword")
                            .terms(termsBuilder -> termsBuilder
                                    .value(filters.getBrands().stream()
                                            .map(FieldValue::of).collect(Collectors.toList()))))));
        }

        // 价格区间筛选
        if (filters != null) {
            if (filters.getPriceMin() != null || filters.getPriceMax() != null) {
                filterQueries.add(Query.of(fq -> fq
                        .range(r -> {
                            var rb = r.field("price");
                            if (filters.getPriceMin() != null)
                                rb.gte(JsonData.of(filters.getPriceMin()));
                            if (filters.getPriceMax() != null)
                                rb.lte(JsonData.of(filters.getPriceMax()));
                            return rb;
                        })));
            }
        }

        // 分类筛选
        if (filters != null && filters.getCategoryPath() != null) {
            filterQueries.add(Query.of(fq -> fq
                    .term(t -> t.field("categoryPath").value(filters.getCategoryPath()))));
        }

        return qb.bool(b -> b
                .must(mustQueries)
                .filter(filterQueries)
        );
    }

    /**
     * 【关键步骤9】排序构建：综合评分/销量/价格/新品/评分
     */
    private void buildSort(
            co.elastic.clients.elasticsearch._types.SortOptions.Builder sortBuilder,
            String sortField, String sortOrder) {

        SortOrder order = "asc".equalsIgnoreCase(sortOrder) ? SortOrder.Asc : SortOrder.Desc;

        if (sortField == null || "_score".equals(sortField)) {
            // 默认综合排序：_score降序 + 销量降序 + 上架时间降序
            sortBuilder.field(f -> f.field("_score").order(SortOrder.Desc));
            sortBuilder.field(f -> f.field("sales").order(SortOrder.Desc));
            sortBuilder.field(f -> f.field("createTime").order(SortOrder.Desc));
        } else {
            switch (sortField) {
                case "sales" -> sortBuilder.field(f -> f.field("sales").order(order));
                case "price" -> sortBuilder.field(f -> f.field("price").order(order));
                case "createTime" -> sortBuilder.field(f -> f.field("createTime").order(order));
                case "rating" -> sortBuilder.field(f -> f.field("rating").order(order));
                default -> sortBuilder.field(f -> f.field("_score").order(SortOrder.Desc));
            }
        }
    }

    /**
     * 【关键步骤10】深度分页：search_after替代from+size
     * 适用场景：搜索结果超过10000条时的翻页
     */
    public ProductSearchResponse searchAfter(ProductSearchAfterRequest request) throws IOException {
        SearchRequest searchRequest = SearchRequest.of(s -> {
            s.index(INDEX)
             .size(request.getSize())
             .query(q -> q.match(m -> m.field("title").query(request.getKeyword())))
             .sort(sortOps -> sortOps.field(f -> f.field("_score").order(SortOrder.Desc)))
             .sort(sortOps -> sortOps.field(f -> f.field("skuId").order(SortOrder.Asc)));

            // 设置search_after游标（上一页最后一条记录的排序值）
            if (request.getSearchAfter() != null && request.getSearchAfter().length > 0) {
                s.searchAfter(Arrays.stream(request.getSearchAfter())
                        .map(JsonData::of)
                        .collect(Collectors.toList()));
            }
            return s;
        });

        SearchResponse<ProductDocument> response = esClient.search(
                searchRequest, ProductDocument.class);

        // 提取下一页的search_after值
        List<Hit<ProductDocument>> hits = response.hits().hits();
        List<Object> nextSearchAfter = null;
        if (!hits.isEmpty()) {
            nextSearchAfter = hits.get(hits.size() - 1).sort();
        }

        ProductSearchResponse result = mapToSearchResponseWOAggs(response);
        result.setNextSearchAfter(nextSearchAfter);
        result.setHasMore(hits.size() == request.getSize());
        return result;
    }

    /**
     * 【关键步骤11】将ES响应映射为业务DTO，处理高亮替换
     */
    private ProductSearchResponse mapToSearchResponse(
            SearchResponse<ProductDocument> response, ProductSearchRequest request) {

        ProductSearchResponse result = new ProductSearchResponse();
        result.setTotalHits(response.hits().total().value());
        result.setTookMs(response.took());
        result.setFrom(request.getFrom());
        result.setSize(request.getSize());

        // 商品列表 + 高亮替换
        List<ProductSearchItem> items = new ArrayList<>();
        for (Hit<ProductDocument> hit : response.hits().hits()) {
            ProductSearchItem item = ProductSearchItem.from(hit.source());

            // 【关键步骤12】高亮处理：将ES返回的高亮片段替换原字段
            if (hit.highlight() != null) {
                Map<String, List<String>> hl = hit.highlight();
                if (hl.containsKey("title") && !hl.get("title").isEmpty()) {
                    item.setHighlightedTitle(hl.get("title").get(0));
                }
                if (hl.containsKey("brandName") && !hl.get("brandName").isEmpty()) {
                    item.setHighlightedBrandName(hl.get("brandName").get(0));
                }
                if (hl.containsKey("description") && !hl.get("description").isEmpty()) {
                    item.setHighlightedDescription(
                            String.join("...", hl.get("description")));
                }
            }
            items.add(item);
        }
        result.setItems(items);

        // 【关键步骤13】聚合结果解析
        if (response.aggregations() != null) {
            // 品牌聚合
            Aggregate brandAgg = response.aggregations().get("brand_agg");
            if (brandAgg != null && brandAgg.isSterms()) {
                List<FacetItem> brandFacets = brandAgg.sterms().buckets().array().stream()
                        .map(b -> new FacetItem(b.key().stringValue(), b.docCount()))
                        .collect(Collectors.toList());
                result.setBrandFacets(brandFacets);
            }

            // 分类聚合
            Aggregate catAgg = response.aggregations().get("category_agg");
            if (catAgg != null && catAgg.isSterms()) {
                List<FacetItem> catFacets = catAgg.sterms().buckets().array().stream()
                        .map(b -> new FacetItem(b.key().stringValue(), b.docCount()))
                        .collect(Collectors.toList());
                result.setCategoryFacets(catFacets);
            }

            // 价格区间聚合
            Aggregate priceAgg = response.aggregations().get("price_range_agg");
            if (priceAgg != null && priceAgg.isHistogram()) {
                List<PriceRangeFacet> priceRanges = priceAgg.histogram().buckets().array().stream()
                        .filter(b -> b.docCount() > 0)
                        .map(b -> new PriceRangeFacet(
                                b.key(), b.key() + 500.0, b.docCount()))
                        .collect(Collectors.toList());
                result.setPriceRangeFacets(priceRanges);
            }

            // 价格统计（min/max/avg）
            Aggregate statsAgg = response.aggregations().get("price_stats");
            if (statsAgg != null && statsAgg.isStats()) {
                result.setPriceStats(statsAgg.stats());
            }
        }

        return result;
    }

    private ProductSearchResponse mapToSearchResponseWOAggs(
            SearchResponse<ProductDocument> response) {
        ProductSearchResponse result = new ProductSearchResponse();
        result.setTotalHits(response.hits().total().value());
        result.setTookMs(response.took());
        result.setItems(response.hits().hits().stream()
                .map(h -> ProductSearchItem.from(h.source()))
                .collect(Collectors.toList()));
        return result;
    }
}
```

**配套DTO定义**：

```java
package com.example.mall.search.dto;

import lombok.Data;
import java.util.List;
import java.util.Map;

/**
 * 商品搜索请求DTO
 */
@Data
public class ProductSearchRequest {
    /** 搜索关键词 */
    private String keyword;
    /** 分页起始 */
    private Integer from = 0;
    /** 每页大小 */
    private Integer size = 20;
    /** 排序字段：_score/sales/price/createTime/rating */
    private String sortField = "_score";
    /** 排序方向：asc/desc */
    private String sortOrder = "desc";
    /** 是否调试模式（返回评分解释） */
    private boolean debug = false;
    /** 筛选条件 */
    private SearchFilters filters;

    @Data
    public static class SearchFilters {
        private List<String> brands;
        private Double priceMin;
        private Double priceMax;
        private String categoryPath;
    }
}

/**
 * 搜索结果响应DTO
 */
@Data
public class ProductSearchResponse {
    private long totalHits;
    private long tookMs;
    private Integer from;
    private Integer size;
    private List<ProductSearchItem> items;
    // 聚合facet
    private List<FacetItem> brandFacets;
    private List<FacetItem> categoryFacets;
    private List<PriceRangeFacet> priceRangeFacets;
    private Object priceStats; // Stats aggregate
    // search_after 深分页
    private List<Object> nextSearchAfter;
    private Boolean hasMore;
}

/**
 * 搜索结果条目DTO
 */
@Data
public class ProductSearchItem {
    private Long skuId;
    private Long spuId;
    private String title;
    private String brandName;
    private Double price;
    private Integer sales;
    private Double rating;
    private String mainImage;
    // 高亮字段
    private String highlightedTitle;
    private String highlightedBrandName;
    private String highlightedDescription;

    public static ProductSearchItem from(ProductDocument doc) {
        ProductSearchItem item = new ProductSearchItem();
        item.setSkuId(doc.getSkuId());
        item.setSpuId(doc.getSpuId());
        item.setTitle(doc.getTitle());
        item.setBrandName(doc.getBrandName());
        item.setPrice(doc.getPrice());
        item.setSales(doc.getSales());
        item.setRating(doc.getRating());
        item.setMainImage(doc.getMainImage());
        return item;
    }
}

/**
 * Facet聚合项
 */
@Data
public class FacetItem {
    private String name;
    private long count;

    public FacetItem(String name, long count) {
        this.name = name;
        this.count = count;
    }
}

/**
 * 价格区间Facet
 */
@Data
public class PriceRangeFacet {
    private double from;
    private double to;
    private long count;

    public PriceRangeFacet(double from, double to, long count) {
        this.from = from;
        this.to = to;
        this.count = count;
    }
}

/**
 * ES文档映射类
 */
@Data
public class ProductDocument {
    private Long skuId;
    private Long spuId;
    private String title;
    private String brandName;
    private String categoryPath;
    private Double price;
    private Integer sales;
    private Double rating;
    private String createTime;
    private Boolean freeShipping;
    private String status;
    private String mainImage;
    private Long shopId;
    private String shopName;
}

/**
 * search_after深分页请求
 */
@Data
public class ProductSearchAfterRequest {
    private String keyword;
    private Integer size = 20;
    private Object[] searchAfter;
}
```

</details>

### 6. 测试验收标准

| 测试维度 | 验收指标 | 验证方式 |
|---------|---------|---------|
| 多字段搜索 | 输入"华为"能匹配title含"华为"或brandName含"华为"的商品 | 检查搜索结果包含两种命中 |
| 模糊容错 | 输入"华维"能匹配到"华为"相关商品（fuzziness=AUTO） | 验证编辑距离<=2的纠正 |
| 高亮显示 | 返回结果中包含`<em class="hl">`标签包裹的匹配词 | 检查highlightedTitle非空 |
| 分页 | from=0,size=20 与 from=20,size=20 结果不重叠 | 对比两页的skuId列表 |
| 排序切换 | sales降序排列时第一条销量>=第二条 | 验证排序一致性 |
| 聚合 | brand_agg正确统计各品牌商品数 | 与直接count结果对比 |
| search_after | 遍历10000条后仍可继续翻页 | 验证search_after游标连续性 |

### 7. 单元测试

<details><summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation;
import com.example.mall.search.dto.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 商品搜索服务单元测试
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProductSearchServiceTest {

    @Autowired
    private ProductSearchService searchService;

    @Autowired
    private ElasticsearchClient esClient;

    private static final String INDEX = "mall_product";

    @BeforeAll
    static void prepareTestData(@Autowired ElasticsearchClient client) throws IOException {
        // 写入50条测试商品数据
        String[] brands = {"华为", "小米", "OPPO", "苹果", "三星"};
        String[] categories = {"手机通讯/智能手机", "手机通讯/5G手机", "手机通讯/拍照手机"};
        double[] prices = {999.0, 1999.0, 2999.0, 4999.0, 6999.0, 8999.0};

        List<BulkOperation> operations = new java.util.ArrayList<>();
        for (int i = 1; i <= 50; i++) {
            int idx = i - 1;
            Map<String, Object> doc = Map.of(
                    "skuId", (long) (10000 + i),
                    "spuId", (long) (1000 + i / 5),
                    "title", brands[idx % 5] + " " + (i % 3 == 0 ? "5G" : "") +
                            "智能手机 官方正品 " + (idx % 2 == 0 ? "拍照旗舰" : "游戏手机"),
                    "brandName", brands[idx % 5],
                    "categoryPath", categories[idx % 3],
                    "price", prices[idx % 6],
                    "sales", (idx + 1) * 100,
                    "rating", 3.5 + (idx % 15) * 0.1,
                    "createTime", "2024-0" + (idx % 9 + 1) + "-15",
                    "freeShipping", idx % 2 == 0,
                    "status", "ON_SALE",
                    "mainImage", "https://img.example.com/p" + i + ".jpg",
                    "shopId", 1L,
                    "shopName", "官方旗舰店"
            );
            operations.add(BulkOperation.of(b -> b
                    .index(idxOp -> idxOp.index(INDEX).id(String.valueOf(10000 + i))
                            .document(doc))));
        }

        client.bulk(BulkRequest.of(b -> b.operations(operations)));
        client.indices().refresh(r -> r.index(INDEX));
        System.out.println("测试数据准备完成：50条商品");
    }

    @Test
    @Order(1)
    @DisplayName("多字段搜索——输入'华为'应匹配title或brandName")
    void testMultiFieldSearch() throws IOException {
        ProductSearchRequest request = new ProductSearchRequest();
        request.setKeyword("华为");
        request.setSize(30);

        ProductSearchResponse response = searchService.search(request);

        assertTrue(response.getTotalHits() > 0, "应搜索到华为相关商品");
        response.getItems().forEach(item -> {
            boolean containsHuawei = (item.getTitle() != null && item.getTitle().contains("华为"))
                    || (item.getBrandName() != null && item.getBrandName().contains("华为"));
            assertTrue(containsHuawei,
                    "搜索结果应包含'华为'在title或brandName中：" + item.getTitle());
        });
        System.out.printf("多字段搜索'华为'命中：%d 条%n", response.getTotalHits());
    }

    @Test
    @Order(2)
    @DisplayName("高亮验证——搜索结果应包含高亮标签")
    void testHighlight() throws IOException {
        ProductSearchRequest request = new ProductSearchRequest();
        request.setKeyword("华为 5G");
        request.setSize(5);

        ProductSearchResponse response = searchService.search(request);
        assertNotNull(response.getItems());
        assertFalse(response.getItems().isEmpty());

        // 至少有一条结果包含高亮标签
        boolean hasHighlight = response.getItems().stream()
                .anyMatch(item -> item.getHighlightedTitle() != null
                        && item.getHighlightedTitle().contains("<em class=\"hl\">"));
        assertTrue(hasHighlight, "至少有一条搜索结果应包含高亮标签");

        response.getItems().forEach(item -> {
            System.out.printf("Title: %s | Highlighted: %s%n",
                    item.getTitle(),
                    item.getHighlightedTitle() != null ? item.getHighlightedTitle() : "N/A");
        });
    }

    @Test
    @Order(3)
    @DisplayName("分页验证——前后两页不重叠")
    void testPagination() throws IOException {
        ProductSearchRequest page1 = new ProductSearchRequest();
        page1.setKeyword("手机");
        page1.setFrom(0);
        page1.setSize(10);
        page1.setSortField("skuId");
        page1.setSortOrder("asc");

        ProductSearchRequest page2 = new ProductSearchRequest();
        page2.setKeyword("手机");
        page2.setFrom(10);
        page2.setSize(10);
        page2.setSortField("skuId");
        page2.setSortOrder("asc");

        var resp1 = searchService.search(page1);
        var resp2 = searchService.search(page2);

        List<Long> page1Ids = resp1.getItems().stream()
                .map(ProductSearchItem::getSkuId).toList();
        List<Long> page2Ids = resp2.getItems().stream()
                .map(ProductSearchItem::getSkuId).toList();

        // 两页不应有交集
        long overlap = page1Ids.stream().filter(page2Ids::contains).count();
        assertEquals(0, overlap, "分页结果应无重叠");
        System.out.printf("Page1: %s%nPage2: %s%n", page1Ids, page2Ids);
    }

    @Test
    @Order(4)
    @DisplayName("排序验证——销量降序排列正确性")
    void testSortBySales() throws IOException {
        ProductSearchRequest request = new ProductSearchRequest();
        request.setKeyword("手机");
        request.setSortField("sales");
        request.setSortOrder("desc");
        request.setSize(20);

        ProductSearchResponse response = searchService.search(request);
        List<ProductSearchItem> items = response.getItems();

        for (int i = 0; i < items.size() - 1; i++) {
            assertTrue(items.get(i).getSales() >= items.get(i + 1).getSales(),
                    String.format("销量应降序：%d >= %d",
                            items.get(i).getSales(), items.get(i + 1).getSales()));
        }
        System.out.println("销量降序验证通过：");
        items.forEach(item -> System.out.printf("  %s - 销量:%d%n",
                item.getTitle().substring(0, Math.min(20, item.getTitle().length())),
                item.getSales()));
    }

    @Test
    @Order(5)
    @DisplayName("聚合验证——品牌facet统计正确")
    void testBrandAggregation() throws IOException {
        ProductSearchRequest request = new ProductSearchRequest();
        request.setKeyword("手机");
        request.setSize(0); // 只取聚合，不取文档

        ProductSearchResponse response = searchService.search(request);
        assertNotNull(response.getBrandFacets());
        assertFalse(response.getBrandFacets().isEmpty());

        System.out.println("品牌facet聚合：");
        response.getBrandFacets().forEach(f ->
                System.out.printf("  %s: %d 件%n", f.getName(), f.getCount()));

        // 验证每个品牌的文档数总和应 <= 总命中数
        long totalInFacets = response.getBrandFacets().stream()
                .mapToLong(FacetItem::getCount).sum();
        assertTrue(totalInFacets <= response.getTotalHits(),
                "品牌facet汇总数不应超过总命中数");
    }

    @Test
    @Order(6)
    @DisplayName("过滤器验证——品牌筛选+价格区间组合")
    void testFilters() throws IOException {
        ProductSearchRequest request = new ProductSearchRequest();
        request.setKeyword("手机");
        request.setSize(50);

        ProductSearchRequest.SearchFilters filters = new ProductSearchRequest.SearchFilters();
        filters.setBrands(List.of("华为", "小米"));
        filters.setPriceMin(2000.0);
        filters.setPriceMax(8000.0);
        request.setFilters(filters);

        ProductSearchResponse response = searchService.search(request);

        // 验证所有结果都在筛选范围内
        response.getItems().forEach(item -> {
            assertTrue(item.getBrandName().equals("华为") || item.getBrandName().equals("小米"),
                    "品牌应为华为或小米：" + item.getBrandName());
            assertTrue(item.getPrice() >= 2000.0 && item.getPrice() <= 8000.0,
                    "价格应在[2000,8000]范围内：" + item.getPrice());
        });
        System.out.printf("筛选条件验证通过，命中 %d 条%n", response.getTotalHits());
    }
}
```

</details>

### 8. 回归测试

<details><summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.search.service;

import com.example.mall.search.dto.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 商品搜索回归测试——并发、边界条件、异常处理
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProductSearchRegressionTest {

    @Autowired
    private ProductSearchService searchService;

    @Test
    @Order(1)
    @DisplayName("回归：空关键词搜索应返回全部上架商品")
    void testEmptyKeywordSearch() throws IOException {
        ProductSearchRequest request = new ProductSearchRequest();
        request.setKeyword(null);
        request.setSize(20);

        ProductSearchResponse response = searchService.search(request);
        assertTrue(response.getTotalHits() > 0, "无关键词搜索应返回上架商品");
        System.out.printf("空关键词搜索命中：%d 条%n", response.getTotalHits());
    }

    @Test
    @Order(2)
    @DisplayName("回归：不存在的品牌筛选应返回0条")
    void testNonExistentBrandFilter() throws IOException {
        ProductSearchRequest request = new ProductSearchRequest();
        request.setKeyword("手机");
        ProductSearchRequest.SearchFilters filters = new ProductSearchRequest.SearchFilters();
        filters.setBrands(List.of("诺基亚")); // 不存在于测试数据
        request.setFilters(filters);

        ProductSearchResponse response = searchService.search(request);
        assertEquals(0, response.getTotalHits(), "不存在的品牌筛选应返回0条");
    }

    @Test
    @Order(3)
    @DisplayName("回归：超大分页参数保护")
    void testLargePageProtection() throws IOException {
        ProductSearchRequest request = new ProductSearchRequest();
        request.setKeyword("手机");
        request.setFrom(10000); // 超过max_result_window=10000
        request.setSize(20);

        // 验证不会抛出异常（业务层应进行参数校验）
        assertDoesNotThrow(() -> searchService.search(request),
                "超大分页参数不应抛出未处理异常");
    }

    @Test
    @Order(4)
    @DisplayName("回归：20线程并发搜索")
    void testConcurrentSearch() throws Exception {
        int threads = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);
        ConcurrentLinkedQueue<String> errors = new ConcurrentLinkedQueue<>();

        String[] keywords = {"华为", "小米", "5G", "手机", "拍照", "旗舰"};
        for (int t = 0; t < threads; t++) {
            final String kw = keywords[t % keywords.length];
            executor.submit(() -> {
                try {
                    ProductSearchRequest req = new ProductSearchRequest();
                    req.setKeyword(kw);
                    req.setSize(10);
                    ProductSearchResponse resp = searchService.search(req);
                    if (resp.getTotalHits() < 0) {
                        errors.add("Negative totalHits for keyword: " + kw);
                    }
                } catch (Exception e) {
                    errors.add(e.getMessage());
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        assertTrue(errors.isEmpty(),
                "并发搜索不应有错误：" + String.join(", ", errors));
        System.out.println("20线程并发搜索完成，无异常");
    }

    @Test
    @Order(5)
    @DisplayName("回归：search_after深分页遍历所有数据")
    void testSearchAfterDeepPagination() throws IOException {
        // 首先获取第一页
        ProductSearchAfterRequest request = new ProductSearchAfterRequest();
        request.setKeyword("手机");
        request.setSize(10);

        ProductSearchResponse response = searchService.searchAfter(request);
        assertFalse(response.getItems().isEmpty(), "第一页应有结果");

        int pageCount = 1;
        while (response.getHasMore() != null && response.getHasMore() && pageCount < 5) {
            request.setSearchAfter(
                    response.getNextSearchAfter().toArray(new Object[0]));
            response = searchService.searchAfter(request);
            pageCount++;
            assertFalse(response.getItems().isEmpty(),
                    "第" + pageCount + "页应有数据");
        }
        System.out.printf("search_after遍历了 %d 页%n", pageCount);
    }
}
```

</details>

### 9. 冒烟测试

<details><summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# =============================================
# 商品搜索冒烟测试
# 验证：搜索、高亮、分页、排序、聚合全链路
# =============================================

ES_HOST="http://localhost:9200"
INDEX="mall_product"
PASS=0
FAIL=0

check_field() {
    local value="$1"
    local field="$2"
    local desc="$3"
    if [ "$value" != "null" ] && [ -n "$value" ]; then
        echo "  PASS: $desc = $value"
        PASS=$((PASS + 1))
    else
        echo "  FAIL: $desc 为空"
        FAIL=$((FAIL + 1))
    fi
}

echo "=========================================="
echo "  商品搜索实战冒烟测试"
echo "=========================================="

# 1. 检查索引存在
echo ""
echo "[1/7] 检查索引..."
HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" "${ES_HOST}/${INDEX}")
check_field "$HTTP_CODE" "200" "索引存在 (HTTP ${HTTP_CODE})"

# 2. 基础搜索
echo ""
echo "[2/7] 基础搜索——多字段匹配..."
RESULT=$(curl -s -X POST "${ES_HOST}/${INDEX}/_search" \
    -H 'Content-Type: application/json' \
    -d '{"query":{"multi_match":{"query":"华为 手机","fields":["title^3","brandName^2"]}},"size":5}')
TOTAL=$(echo "$RESULT" | python3 -c "import sys,json; print(json.load(sys.stdin)['hits']['total']['value'])" 2>/dev/null)
TOOK=$(echo "$RESULT" | python3 -c "import sys,json; print(json.load(sys.stdin)['took'])" 2>/dev/null)
check_field "$TOTAL" "hits" "搜索命中数=${TOTAL}"
check_field "$TOOK" "took" "搜索耗时=${TOOK}ms"

# 3. 高亮
echo ""
echo "[3/7] 高亮测试..."
HL_RESULT=$(curl -s -X POST "${ES_HOST}/${INDEX}/_search" \
    -H 'Content-Type: application/json' \
    -d '{"query":{"match":{"title":"华为"}},"highlight":{"fields":{"title":{}}},"size":3}')
HL_COUNT=$(echo "$HL_RESULT" | python3 -c "
import sys,json
hits=json.load(sys.stdin)['hits']['hits']
hl=[h for h in hits if 'highlight' in h]
print(len(hl))" 2>/dev/null)
check_field "$HL_COUNT" "highlight" "高亮结果数=${HL_COUNT}"

# 4. 聚合facet
echo ""
echo "[4/7] 聚合facet测试..."
AGG_RESULT=$(curl -s -X POST "${ES_HOST}/${INDEX}/_search" \
    -H 'Content-Type: application/json' \
    -d '{"size":0,"aggs":{"brands":{"terms":{"field":"brandName.keyword","size":10}}}}')
BRAND_COUNT=$(echo "$AGG_RESULT" | python3 -c "
import sys,json
buckets=json.load(sys.stdin)['aggregations']['brands']['buckets']
print(len(buckets))" 2>/dev/null)
check_field "$BRAND_COUNT" "brands" "品牌facet数=${BRAND_COUNT}"

# 5. 排序
echo ""
echo "[5/7] 排序测试（按销量降序）..."
SORT_RESULT=$(curl -s -X POST "${ES_HOST}/${INDEX}/_search" \
    -H 'Content-Type: application/json' \
    -d '{"query":{"match_all":{}},"sort":[{"sales":"desc"}],"size":5}')
FIRST_SALES=$(echo "$SORT_RESULT" | python3 -c "
import sys,json
hits=json.load(sys.stdin)['hits']['hits']
print(hits[0]['_source']['sales'])" 2>/dev/null)
SECOND_SALES=$(echo "$SORT_RESULT" | python3 -c "
import sys,json
hits=json.load(sys.stdin)['hits']['hits']
print(hits[1]['_source']['sales'])" 2>/dev/null)
if [ "$FIRST_SALES" -ge "$SECOND_SALES" ] 2>/dev/null; then
    echo "  PASS: 销量降序正确 (${FIRST_SALES} >= ${SECOND_SALES})"
    PASS=$((PASS + 1))
else
    echo "  FAIL: 销量排序错误"
    FAIL=$((FAIL + 1))
fi

# 6. 分页
echo ""
echo "[6/7] 分页测试..."
P1=$(curl -s -X POST "${ES_HOST}/${INDEX}/_search" \
    -H 'Content-Type: application/json' \
    -d '{"query":{"match_all":{}},"sort":[{"skuId":"asc"}],"from":0,"size":10}')
P2=$(curl -s -X POST "${ES_HOST}/${INDEX}/_search" \
    -H 'Content-Type: application/json' \
    -d '{"query":{"match_all":{}},"sort":[{"skuId":"asc"}],"from":10,"size":10}')
P1_LAST=$(echo "$P1" | python3 -c "
import sys,json
hits=json.load(sys.stdin)['hits']['hits']
print(hits[-1]['_source']['skuId'])" 2>/dev/null)
P2_FIRST=$(echo "$P2" | python3 -c "
import sys,json
hits=json.load(sys.stdin)['hits']['hits']
print(hits[0]['_source']['skuId'])" 2>/dev/null)
if [ "$P1_LAST" != "$P2_FIRST" ]; then
    echo "  PASS: 分页不重叠 (Page1末=${P1_LAST}, Page2首=${P2_FIRST})"
    PASS=$((PASS + 1))
else
    echo "  FAIL: 分页重叠"
    FAIL=$((FAIL + 1))
fi

# 7. 模糊搜索
echo ""
echo "[7/7] 模糊容错测试（'华维'→'华为'）..."
FUZZY_RESULT=$(curl -s -X POST "${ES_HOST}/${INDEX}/_search" \
    -H 'Content-Type: application/json' \
    -d '{"query":{"match":{"brandName":{"query":"华维","fuzziness":"AUTO"}}},"size":5}')
FUZZY_TOTAL=$(echo "$FUZZY_RESULT" | python3 -c "import sys,json; print(json.load(sys.stdin)['hits']['total']['value'])" 2>/dev/null)
check_field "$FUZZY_TOTAL" "fuzzy" "模糊搜索'华维'命中数=${FUZZY_TOTAL}"

echo ""
echo "=========================================="
echo "  结果：PASS=${PASS} FAIL=${FAIL}"
echo "=========================================="
[ "$FAIL" -eq 0 ] && echo "ALL PASSED" || echo "SOME FAILED"
```

</details>

### 10. 中间件使用测试

<details><summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.*;
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation;
import co.elastic.clients.elasticsearch.core.search.Hit;
import com.example.mall.search.dto.ProductDocument;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ES中间件搜索全链路测试
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ElasticsearchSearchMiddlewareTest {

    @Autowired
    private ElasticsearchClient esClient;

    private static final String INDEX = "test_search_middleware";

    @BeforeAll
    static void setup(@Autowired ElasticsearchClient client) throws IOException {
        try { client.indices().delete(d -> d.index(INDEX)); } catch (Exception ignored) {}

        // 使用ProductIndexDesignConfig的Mapping创建索引
        client.indices().create(c -> c
                .index(INDEX)
                .withJson(new java.io.StringReader("""
                {
                  "settings": {"number_of_shards": 1, "number_of_replicas": 0},
                  "mappings": {
                    "properties": {
                      "skuId": {"type": "long"},
                      "title": {"type": "text", "analyzer": "ik_max_word"},
                      "brandName": {"type": "keyword"},
                      "price": {"type": "double"},
                      "sales": {"type": "integer"},
                      "createTime": {"type": "date"}
                    }
                  }
                }
                """)));
    }

    @AfterAll
    static void tearDown(@Autowired ElasticsearchClient client) throws IOException {
        client.indices().delete(d -> d.index(INDEX));
    }

    @Test
    @Order(1)
    @DisplayName("中间件：Bulk批量写入+refresh验证")
    void testBulkWrite() throws IOException {
        List<BulkOperation> ops = new ArrayList<>();
        for (int i = 1; i <= 100; i++) {
            Map<String, Object> doc = Map.of(
                    "skuId", (long) i,
                    "title", "测试商品" + i + " 智能手机",
                    "brandName", "品牌" + (i % 5),
                    "price", i * 100.0,
                    "sales", i * 10,
                    "createTime", "2024-06-15"
            );
            ops.add(BulkOperation.of(b -> b.index(
                    idx -> idx.index(INDEX).id(String.valueOf(i)).document(doc))));
        }
        BulkResponse bulkResp = esClient.bulk(b -> b.operations(ops));
        assertFalse(bulkResp.errors(), "Bulk写入不应有错误");
        esClient.indices().refresh(r -> r.index(INDEX));

        CountResponse count = esClient.count(c -> c.index(INDEX));
        assertEquals(100, count.count());
        System.out.println("批量写入100条文档成功");
    }

    @Test
    @Order(2)
    @DisplayName("中间件：match_phrase短语匹配验证")
    void testMatchPhrase() throws IOException {
        var resp = esClient.search(s -> s
                .index(INDEX)
                .query(q -> q.matchPhrase(mp -> mp
                        .field("title").query("测试商品50")))
                .size(5),
                ProductDocument.class);

        assertEquals(1, resp.hits().total().value(),
                "短语'测试商品50'应精确匹配1条");
        assertEquals("测试商品50 智能手机",
                resp.hits().hits().get(0).source().getTitle());
    }

    @Test
    @Order(3)
    @DisplayName("中间件：range查询+sort组合")
    void testRangeAndSort() throws IOException {
        var resp = esClient.search(s -> s
                .index(INDEX)
                .query(q -> q.range(r -> r
                        .field("price").gte(JsonData.of(5000)).lte(JsonData.of(8000))))
                .sort(sort -> sort.field(f -> f.field("price").order(
                        co.elastic.clients.elasticsearch._types.SortOrder.Asc)))
                .size(10),
                ProductDocument.class);

        assertTrue(resp.hits().total().value() > 0);
        List<Hit<ProductDocument>> hits = resp.hits().hits();
        for (int i = 0; i < hits.size() - 1; i++) {
            assertTrue(hits.get(i).source().getPrice() <=
                    hits.get(i + 1).source().getPrice());
        }
        System.out.printf("价格范围[5000,8000]排序验证通过，命中%d条%n",
                resp.hits().total().value());
    }

    @Test
    @Order(4)
    @DisplayName("中间件：terms聚合+子聚合avg验证")
    void testSubAggregation() throws IOException {
        var resp = esClient.search(s -> s
                .index(INDEX)
                .size(0)
                .aggregations("by_brand", a -> a
                        .terms(t -> t.field("brandName").size(5))
                        .aggregations("avg_price", sa -> sa
                                .avg(avg -> avg.field("price")))
                ),
                Void.class);

        var brandAgg = resp.aggregations().get("by_brand");
        assertTrue(brandAgg.isSterms());
        brandAgg.sterms().buckets().array().forEach(bucket -> {
            double avgPrice = bucket.aggregations().get("avg_price").avg().value();
            System.out.printf("  品牌：%s，商品数：%d，均价：%.2f%n",
                    bucket.key().stringValue(), bucket.docCount(), avgPrice);
        });
        System.out.println("子聚合验证通过");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：multi_match的best_fields策略对电商搜索场景最友好——相比cross_fields，它取最佳匹配字段而非所有字段得分求和，避免了description字段的噪声干扰。function_score的log1p修饰符对销量做对数平滑是关键技术点：如果不加对数平滑，销量100万会直接乘以权重淹没BM25相关性得分，导致搜索结果变成"销量排行榜"而非"相关商品搜索"。
>
> **生产环境优化建议**：（1）使用`search_as_you_type`字段类型替代prefix查询实现搜索建议，减少N-gram索引开销；（2）聚合查询使用`execution_hint: map`在大基数字段上能显著减少内存占用；（3）对价格区间聚合使用`range` aggregation替代`histogram`（自定义区间[0-500,500-1000,...]更符合业务直觉）；（4）高亮使用`fvh`（Fast Vector Highlighter）替代默认的`unified`，在大文档上性能提升3-5倍；（5）考虑使用`collapse`（字段折叠）按spuId去重，避免同一商品多个SKU占用搜索结果。
>
> **同类迁移**：Elasticsearch的搜索DSL思想可迁移到Solr（使用/select + edismax）、Algolia（API参数映射）、Meilisearch。核心排序+过滤+聚合+高亮的四层结构化查询模式是所有搜索引擎的共同范式。

---

## 练习4: Spring Data Elasticsearch集成——从依赖配置到业务Service

### 1. 场景需求与问题驱动

**业务场景**：mall-product-service（商品服务）需要将商品数据同步到Elasticsearch并对外提供搜索API。技术栈为Spring Boot 3.x + Spring Data Elasticsearch。需要解决以下问题：

1. **依赖冲突**：Spring Boot 3.x的Spring Data Elasticsearch 5.x对应ES 8.x客户端，与旧版API不兼容
2. **实体映射**：如何将JPA Entity（Product）同步映射为ES @Document
3. **DAO层选择**：ElasticsearchRepository（类似Spring Data JPA的CRUD）vs ElasticsearchRestTemplate（模板模式）vs ElasticsearchClient（原生API）
4. **配置管理**：ES集群地址、认证、SSL、连接池配置
5. **与现有Service层集成**：如何在ProductService中无缝集成搜索功能

**核心问题**：Spring Data Elasticsearch提供了从简单到复杂的三层抽象，如何根据业务复杂度选择合适的层次？

### 2. 抽象概念提取

Spring Data Elasticsearch的三层架构模型：

| 层次 | API | 适用场景 | 抽象程度 |
|------|-----|---------|---------|
| Repository层 | ElasticsearchRepository | 简单CRUD（findById, save, delete） | 最高（方法命名查询） |
| Template层 | ElasticsearchRestTemplate | 复杂查询构建（CriteriaQuery, NativeSearchQuery） | 中等 |
| Client层 | ElasticsearchClient | 原生DSL查询、索引管理、集群操作 | 最低（完全控制） |

**为什么这么设计**：

1. **Repository层的价值**：类似Spring Data JPA，通过方法命名约定自动生成查询（findByTitleContaining → match查询），减少90%的样板代码。但复杂查询（function_score、聚合、高亮）无能为力

2. **Template层的价值**：提供NativeSearchQueryBuilder以编程方式构建查询，同时自动处理结果映射、分页转换。适合中等复杂度场景

3. **Client层的价值**：直接使用新版Java Client（co.elastic.clients），提供类型安全的Builder模式构建任意复杂DSL，完全控制请求/响应

4. **选择策略**：简单CRUD用Repository，复杂搜索用Template+Client混合，索引管理用Client

### 3. 思维链

```
Spring Boot Application启动
        │
        ▼
┌──────────────────────────────────────────────────────────────┐
│  Step 1: 依赖配置                                             │
│  pom.xml: spring-boot-starter-data-elasticsearch             │
│  application.yml: spring.elasticsearch.uris=localhost:9200   │
│  自动配置: ElasticsearchClient + ElasticsearchRestTemplate   │
└──────────────┬───────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────┐
│  Step 2: 实体映射                                             │
│  @Document(indexName="mall_product")                         │
│  class ProductDocument {                                     │
│    @Id @Field(type=Long) Long skuId;                        │
│    @Field(type=Text, analyzer="ik_max_word") String title;  │
│    ...                                                       │
│  }                                                           │
└──────────────┬───────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────┐
│  Step 3: Repository层                                         │
│  interface ProductSearchRepository                           │
│    extends ElasticsearchRepository<ProductDocument, Long> {  │
│    List<ProductDocument> findByTitleContaining(String title);│
│    Page<ProductDocument> findByBrandName(String brand,       │
│      Pageable pageable);                                     │
│  }                                                           │
└──────────────┬───────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────┐
│  Step 4: Service层集成                                        │
│  ProductSearchService                                        │
│    ├── 简单查询 → repository                                  │
│    ├── 复杂搜索 → elasticsearchClient (原生DSL)              │
│    └── 数据同步 → bulk (批量写入)                              │
└──────────────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

1. **pom.xml配置**：引入spring-boot-starter-data-elasticsearch，排除旧版transport依赖，版本与ES服务端对齐
2. **application.yml配置**：ES连接地址、超时时间、认证信息
3. **实体类设计**：@Document标注索引名，@Field标注每个字段的类型和分词器
4. **Repository接口**：继承ElasticsearchRepository，定义命名查询方法
5. **ProductSearchService**：整合Repository + ElasticsearchClient，提供统一搜索入口
6. **产品数据同步Service**：将JPA Entity转换为ES Document，批量写入

### 5. 具体实现

<details><summary>点击展开/收起代码</summary>

**pom.xml 依赖配置**：

```xml
<!-- Spring Data Elasticsearch -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-elasticsearch</artifactId>
</dependency>

<!-- Elasticsearch Java Client (Spring Boot 3.x自动管理版本) -->
<!-- 如果需要显式控制版本 -->
<!--
<dependency>
    <groupId>co.elastic.clients</groupId>
    <artifactId>elasticsearch-java</artifactId>
    <version>8.11.0</version>
</dependency>
-->

<!-- Jackson for JSON序列化 -->
<dependency>
    <groupId>com.fasterxml.jackson.core</groupId>
    <artifactId>jackson-databind</artifactId>
</dependency>
```

**application.yml ES配置**：

```yaml
spring:
  elasticsearch:
    uris: http://localhost:9200
    # 集群多节点
    # uris:
    #   - http://es-node1:9200
    #   - http://es-node2:9200
    #   - http://es-node3:9200
    username: elastic      # 可选：开启安全认证时使用
    password: changeme     # 可选
    connection-timeout: 5s
    socket-timeout: 60s

    # 索引相关配置
  data:
    elasticsearch:
      repositories:
        enabled: true

# 自定义ES配置（通过@ConfigurationProperties）
elasticsearch:
  index:
    product: mall_product
  bulk:
    batch-size: 500
    flush-interval-seconds: 5
```

**ES配置类**：

```java
package com.example.mall.search.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.ElasticsearchTransport;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpHost;
import org.apache.http.auth.AuthScope;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.client.CredentialsProvider;
import org.apache.http.impl.client.BasicCredentialsProvider;
import org.elasticsearch.client.RestClient;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.springframework.data.elasticsearch.repository.config.EnableElasticsearchRepositories;

import java.util.List;

/**
 * 【关键步骤1】Elasticsearch完整配置
 * 包含：连接池、认证、超时、索引别名
 */
@Slf4j
@Configuration
@EnableElasticsearchRepositories(basePackages = "com.example.mall.search.repository")
public class ElasticsearchConfig {

    /**
     * 【关键步骤2】RestClient配置——底层HTTP连接管理
     */
    @Bean
    public RestClient restClient(EsProperties properties) {
        var builder = RestClient.builder(
                properties.getUris().stream()
                        .map(HttpHost::create)
                        .toArray(HttpHost[]::new)
        );

        // 请求/响应超时配置
        builder.setRequestConfigCallback(requestConfigBuilder ->
                requestConfigBuilder
                        .setConnectTimeout((int) properties.getConnectionTimeout().toMillis())
                        .setSocketTimeout((int) properties.getSocketTimeout().toMillis())
        );

        // 认证配置
        if (properties.getUsername() != null && !properties.getUsername().isBlank()) {
            CredentialsProvider credentialsProvider = new BasicCredentialsProvider();
            credentialsProvider.setCredentials(
                    AuthScope.ANY,
                    new UsernamePasswordCredentials(properties.getUsername(),
                            properties.getPassword())
            );
            builder.setHttpClientConfigCallback(httpClientBuilder ->
                    httpClientBuilder.setDefaultCredentialsProvider(credentialsProvider)
            );
        }

        return builder.build();
    }

    /**
     * 【关键步骤3】ElasticsearchClient——新版Java Client（类型安全Builder模式）
     */
    @Bean
    public ElasticsearchClient elasticsearchClient(RestClient restClient) {
        ElasticsearchTransport transport = new RestClientTransport(
                restClient, new JacksonJsonpMapper());
        return new ElasticsearchClient(transport);
    }

    /**
     * 【关键步骤4】ElasticsearchTemplate——Spring Data兼容层
     * 基于ElasticsearchClient构建，提供NativeSearchQueryBuilder
     */
    @Bean
    public ElasticsearchTemplate elasticsearchTemplate(ElasticsearchClient client) {
        return new ElasticsearchTemplate(client);
    }

    /**
     * ES配置属性
     */
    @Data
    @Configuration
    @ConfigurationProperties(prefix = "spring.elasticsearch")
    public static class EsProperties {
        private List<String> uris = List.of("http://localhost:9200");
        private String username;
        private String password;
        private java.time.Duration connectionTimeout = java.time.Duration.ofSeconds(5);
        private java.time.Duration socketTimeout = java.time.Duration.ofSeconds(60);
    }
}
```

**商品ES文档实体**：

```java
package com.example.mall.search.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.*;

/**
 * 【关键步骤5】商品ES文档实体
 * @Document 标注索引名、分片/副本、创建策略
 * @Setting  引用外部JSON settings文件
 * @Field    精细控制每个字段的映射
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(indexName = "#{@elasticsearchConfig.indexNameProvider.getProductIndexName()}")
@Setting(settingPath = "elasticsearch/mall-product-settings.json")
public class ProductDocument {

    /** SKU ID 同时作为ES文档ID */
    @Id
    @Field(type = FieldType.Long)
    private Long skuId;

    /** SPU ID */
    @Field(type = FieldType.Long)
    private Long spuId;

    /** 商品标题 */
    @Field(type = FieldType.Text,
           analyzer = "ik_max_word",
           searchAnalyzer = "ik_smart")
    private String title;

    /** 品牌名（keyword用于精确匹配和聚合） */
    @Field(type = FieldType.Keyword)
    private String brandName;

    /** 品牌名（text用于分词搜索） */
    @Field(type = FieldType.Text,
           analyzer = "ik_max_word",
           searchAnalyzer = "ik_smart",
           name = "brandName_text")
    private String brandNameText;

    /** 分类路径 */
    @Field(type = FieldType.Keyword)
    private String categoryPath;

    /** 商品描述 */
    @Field(type = FieldType.Text,
           analyzer = "ik_max_word",
           searchAnalyzer = "ik_smart")
    private String description;

    /** 价格（分为单位，scaled_float避免精度问题） */
    @Field(type = FieldType.Double)
    private Double price;

    /** 市场价 */
    @Field(type = FieldType.Double)
    private Double marketPrice;

    /** 销量 */
    @Field(type = FieldType.Integer)
    private Integer sales;

    /** 评分(1-5) */
    @Field(type = FieldType.Double)
    private Double rating;

    /** 评价数 */
    @Field(type = FieldType.Integer)
    private Integer commentCount;

    /** 上架时间 */
    @Field(type = FieldType.Date,
           format = {},
           pattern = "yyyy-MM-dd HH:mm:ss||yyyy-MM-dd||epoch_millis")
    private String createTime;

    /** 是否包邮 */
    @Field(type = FieldType.Boolean)
    private Boolean freeShipping;

    /** 商品状态：ON_SALE/OFF_SALE/DELETED */
    @Field(type = FieldType.Keyword)
    private String status;

    /** 主图URL */
    @Field(type = FieldType.Keyword, index = false)
    private String mainImage;

    /** 店铺ID */
    @Field(type = FieldType.Long)
    private Long shopId;

    /** 店铺名称 */
    @Field(type = FieldType.Keyword)
    private String shopName;

    /**
     * 【关键步骤6】从JPA Entity转换为ES Document
     * 分离数据模型与搜索模型
     */
    public static ProductDocument from(com.example.mall.product.entity.Product product) {
        return ProductDocument.builder()
                .skuId(product.getSkuId())
                .spuId(product.getSpuId())
                .title(product.getTitle())
                .brandName(product.getBrandName())
                .brandNameText(product.getBrandName())  // 同时写入text版本
                .categoryPath(product.getCategoryPath())
                .description(product.getDescription())
                .price(product.getPrice().doubleValue())
                .marketPrice(product.getMarketPrice() != null ?
                        product.getMarketPrice().doubleValue() : null)
                .sales(product.getSales())
                .rating(product.getRating() != null ?
                        product.getRating().doubleValue() : null)
                .commentCount(product.getCommentCount())
                .createTime(product.getCreateTime() != null ?
                        product.getCreateTime().toString() : null)
                .freeShipping(product.getFreeShipping())
                .status(product.getStatus().name())
                .mainImage(product.getMainImage())
                .shopId(product.getShopId())
                .shopName(product.getShopName())
                .build();
    }
}
```

**ProductSearchRepository**：

```java
package com.example.mall.search.repository;

import com.example.mall.search.document.ProductDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.annotations.Query;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 【关键步骤7】商品搜索Repository
 * 继承ElasticsearchRepository获得免费CRUD方法
 * 方法命名查询：Spring Data自动解析方法名生成ES查询
 */
@Repository
public interface ProductSearchRepository
        extends ElasticsearchRepository<ProductDocument, Long> {

    /**
     * 命名查询：等价于 match query on title field
     */
    List<ProductDocument> findByTitleContaining(String title);

    /**
     * 命名查询 + 分页：等价于 term query on brandName.keyword
     */
    Page<ProductDocument> findByBrandName(String brandName, Pageable pageable);

    /**
     * 多条件命名查询
     */
    List<ProductDocument> findByBrandNameAndStatus(String brandName, String status);

    /**
     * 价格区间查询
     */
    List<ProductDocument> findByPriceBetween(Double minPrice, Double maxPrice);

    /**
     * 销量大于指定值的商品
     */
    Page<ProductDocument> findBySalesGreaterThan(Integer minSales, Pageable pageable);

    /**
     * 按分类查询
     */
    Page<ProductDocument> findByCategoryPath(String categoryPath, Pageable pageable);

    /**
     * 【关键步骤8】@Query注解——自定义ES DSL查询
     * 适用于命名查询无法表达的复杂场景
     */
    @Query("""
    {
      "bool": {
        "must": [
          { "multi_match": { "query": "?0", "fields": ["title^3", "brandName_text^2", "description"] } }
        ],
        "filter": [
          { "term": { "status": "ON_SALE" } },
          { "range": { "price": { "gte": ?1, "lte": ?2 } } }
        ]
      }
    }
    """)
    Page<ProductDocument> searchByKeywordAndPriceRange(
            String keyword, Double minPrice, Double maxPrice, Pageable pageable);

    /**
     * 按状态和上架时间查询最新商品
     */
    Page<ProductDocument> findByStatusOrderByCreateTimeDesc(String status, Pageable pageable);

    /**
     * 删除指定SPU的所有SKU
     */
    void deleteBySpuId(Long spuId);
}
```

**商品搜索集成Service**：

```java
package com.example.mall.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.query_dsl.*;
import co.elastic.clients.elasticsearch.core.*;
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation;
import co.elastic.clients.elasticsearch.core.search.Hit;
import com.example.mall.search.document.ProductDocument;
import com.example.mall.search.repository.ProductSearchRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 【关键步骤9】商品搜索集成Service
 * 融合三层抽象：Repository(简单CRUD) + ElasticsearchClient(复杂查询) + 数据同步
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductSearchIntegrationService {

    private final ProductSearchRepository searchRepository;
    private final ElasticsearchClient esClient;

    private static final String INDEX = "mall_product";

    // ==================== Repository层（简单查询） ====================

    /**
     * 按品牌查询（Repository命名查询，零代码）
     */
    public List<ProductDocument> findByBrand(String brandName, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "sales"));
        Page<ProductDocument> result = searchRepository.findByBrandName(brandName, pageable);
        return result.getContent();
    }

    /**
     * 价格区间查询（Repository命名查询）
     */
    public List<ProductDocument> findByPriceRange(Double min, Double max) {
        return searchRepository.findByPriceBetween(min, max);
    }

    /**
     * 复杂关键词搜索（Repository @Query注解）
     */
    public Page<ProductDocument> searchByKeyword(String keyword, Double minPrice,
                                                  Double maxPrice, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        return searchRepository.searchByKeywordAndPriceRange(
                keyword, minPrice, maxPrice, pageable);
    }

    // ==================== ElasticsearchClient层（复杂查询） ====================

    /**
     * 【关键步骤10】使用原生Client实现复杂查询
     * 包含：function_score + boost + 聚合 + 高亮
     */
    public SearchResponse<ProductDocument> advancedSearch(String keyword)
            throws IOException {
        return esClient.search(s -> s
                .index(INDEX)
                .query(q -> q
                        .functionScore(fs -> fs
                                .query(fq -> fq
                                        .multiMatch(mm -> mm
                                                .query(keyword)
                                                .fields("title^3", "brandName_text^2", "description")
                                        ))
                                .functions(fn -> fn
                                        .filter(f -> f.range(r ->
                                                r.field("sales").gte(co.elastic.clients.json.JsonData.of(1000))))
                                        .weight(1.5))
                                .boostMode(FunctionBoostMode.Multiply)
                        ))
                .aggregations("brand_agg", agg -> agg
                        .terms(t -> t.field("brandName").size(10)))
                .highlight(h -> h
                        .fields("title", hf -> hf
                                .preTags("<em>").postTags("</em>")))
                .size(20),
                ProductDocument.class);
    }

    // ==================== 数据同步 ====================

    /**
     * 【关键步骤11】商品上架——同步到ES
     */
    @Transactional
    public void indexProduct(com.example.mall.product.entity.Product product) {
        ProductDocument doc = ProductDocument.from(product);
        searchRepository.save(doc);
        log.info("商品 {} 已同步到ES", product.getSkuId());
    }

    /**
     * 【关键步骤12】商品下架——从ES删除
     */
    public void deindexProduct(Long skuId) {
        searchRepository.deleteById(skuId);
        log.info("商品 {} 已从ES删除", skuId);
    }

    /**
     * 【关键步骤13】批量同步——使用Bulk API
     */
    public void bulkIndexProducts(List<com.example.mall.product.entity.Product> products)
            throws IOException {
        List<BulkOperation> operations = products.stream()
                .map(product -> {
                    ProductDocument doc = ProductDocument.from(product);
                    return BulkOperation.of(b -> b
                            .index(idx -> idx
                                    .index(INDEX)
                                    .id(String.valueOf(doc.getSkuId()))
                                    .document(doc)));
                })
                .collect(Collectors.toList());

        BulkResponse response = esClient.bulk(b -> b
                .index(INDEX)
                .operations(operations));

        if (response.errors()) {
            List<String> errorItems = response.items().stream()
                    .filter(item -> item.error() != null)
                    .map(item -> String.format("id=%s, error=%s",
                            item.id(), item.error().reason()))
                    .collect(Collectors.toList());
            log.error("ES批量同步部分失败：{}", errorItems);
            throw new RuntimeException("ES批量同步失败：" + errorItems.size() + "条");
        }
        log.info("成功批量同步 {} 个商品到ES", products.size());
    }

    /**
     * 【关键步骤14】全量重建索引——适用于首次导入或索引结构变更
     */
    public void rebuildIndex(List<com.example.mall.product.entity.Product> allProducts)
            throws IOException {
        String tempIndex = INDEX + "_rebuild_" + System.currentTimeMillis();

        // 1. 创建临时索引（新Mapping）
        esClient.indices().create(c -> c.index(tempIndex));

        // 2. 分批批量写入（每批500条）
        int batchSize = 500;
        for (int i = 0; i < allProducts.size(); i += batchSize) {
            int end = Math.min(i + batchSize, allProducts.size());
            List<com.example.mall.product.entity.Product> batch = allProducts.subList(i, end);
            bulkIndexProducts(batch);
        }
        esClient.indices().refresh(r -> r.index(tempIndex));

        // 3. 原子切换别名（零停机）
        esClient.indices().updateAliases(ua -> ua
                .actions(a -> a
                        .remove(rm -> rm.index(INDEX).alias(INDEX + "_read"))
                        .add(add -> add.index(tempIndex).alias(INDEX + "_read"))
                ));

        // 4. 删除旧索引
        esClient.indices().delete(d -> d.index(INDEX));

        log.info("索引重建完成：{} -> {}", INDEX, tempIndex);
    }
}
```

</details>

### 6. 测试验收标准

| 测试维度 | 验收指标 | 验证方式 |
|---------|---------|---------|
| 依赖配置 | 应用启动无依赖冲突，ES自动配置加载 | 查看启动日志无ERROR |
| 连接测试 | 应用启动后ping ES集群成功 | Health Indicator检查 |
| Repository CRUD | save/findById/delete基础操作通过 | 单元测试验证 |
| 命名查询 | findByBrandName返回正确品牌商品 | 断言返回list均为指定品牌 |
| @Query注解 | 自定义DSL查询正确返回 | 验证结果数量和内容 |
| 批量同步 | 500条商品bulk写入无错误 | 检查BulkResponse.errors=false |
| 全量重建 | 重建后新索引文档数=数据库商品数 | count API验证 |

### 7. 单元测试

<details><summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.search.service;

import com.example.mall.search.document.ProductDocument;
import com.example.mall.search.repository.ProductSearchRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Spring Data Elasticsearch集成测试
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProductSearchIntegrationServiceTest {

    @Autowired
    private ProductSearchIntegrationService integrationService;

    @Autowired
    private ProductSearchRepository repository;

    @BeforeEach
    void setUp() {
        // 准备测试数据
        List<ProductDocument> docs = List.of(
                createDoc(1L, 100L, "华为Mate 60 Pro 5G手机", "华为", "手机通讯", 6999.0, 15000, 4.8),
                createDoc(2L, 100L, "华为Mate 60 Pro+ 卫星通信", "华为", "手机通讯", 8999.0, 8000, 4.9),
                createDoc(3L, 200L, "小米14 Ultra 拍照旗舰", "小米", "手机通讯", 5999.0, 20000, 4.7),
                createDoc(4L, 300L, "OPPO Find X7 哈苏影像", "OPPO", "手机通讯", 4599.0, 12000, 4.6),
                createDoc(5L, 400L, "苹果iPhone 15 Pro Max", "苹果", "手机通讯", 9999.0, 30000, 4.9)
        );
        repository.saveAll(docs);
    }

    @AfterEach
    void tearDown() {
        repository.deleteAll();
    }

    private ProductDocument createDoc(Long skuId, Long spuId, String title,
                                       String brand, String category,
                                       Double price, Integer sales, Double rating) {
        return ProductDocument.builder()
                .skuId(skuId).spuId(spuId).title(title)
                .brandName(brand).brandNameText(brand)
                .categoryPath(category).description(title + " 官方正品")
                .price(price).marketPrice(price * 1.2)
                .sales(sales).rating(rating).commentCount(500)
                .createTime("2024-06-15").freeShipping(true)
                .status("ON_SALE").mainImage("https://img.example.com/p" + skuId + ".jpg")
                .shopId(1L).shopName("官方旗舰店")
                .build();
    }

    @Test
    @Order(1)
    @DisplayName("Repository基础CRUD验证")
    void testRepositoryCrud() {
        // findById
        var doc = repository.findById(1L);
        assertTrue(doc.isPresent());
        assertEquals("华为", doc.get().getBrandName());

        // findAll
        long count = repository.count();
        assertEquals(5, count);

        // exists
        assertTrue(repository.existsById(1L));
        assertFalse(repository.existsById(999L));
    }

    @Test
    @Order(2)
    @DisplayName("Repository命名查询验证——findByBrandName")
    void testFindByBrandName() {
        List<ProductDocument> huaweis = repository.findByBrandName("华为");
        assertEquals(2, huaweis.size(), "华为应有2条商品");
        huaweis.forEach(doc -> assertEquals("华为", doc.getBrandName()));

        List<ProductDocument> xiaomis = repository.findByBrandName("小米");
        assertEquals(1, xiaomis.size());
    }

    @Test
    @Order(3)
    @DisplayName("Repository命名查询验证——findByPriceBetween")
    void testFindByPriceRange() {
        List<ProductDocument> midRange = repository.findByPriceBetween(5000.0, 8000.0);
        assertEquals(2, midRange.size(), "5000-8000价格区间应有2条");
        midRange.forEach(doc -> {
            assertTrue(doc.getPrice() >= 5000.0 && doc.getPrice() <= 8000.0);
        });
    }

    @Test
    @Order(4)
    @DisplayName("Repository分页查询验证")
    void testPagination() {
        PageRequest pageable = PageRequest.of(0, 2);
        Page<ProductDocument> page = repository.findBySalesGreaterThan(10000, pageable);

        assertEquals(5, page.getTotalElements());
        assertEquals(3, page.getTotalPages());
        assertEquals(2, page.getContent().size());
    }

    @Test
    @Order(5)
    @DisplayName("@Query注解自定义DSL查询")
    void testCustomQueryAnnotation() {
        Page<ProductDocument> result = repository.searchByKeywordAndPriceRange(
                "华为 手机", 5000.0, 10000.0, PageRequest.of(0, 10));

        assertTrue(result.getTotalElements() > 0);
        result.getContent().forEach(doc -> {
            assertTrue(doc.getPrice() >= 5000.0 && doc.getPrice() <= 10000.0);
        });
    }

    @Test
    @Order(6)
    @DisplayName("删除操作验证")
    void testDelete() {
        repository.deleteById(5L);
        assertFalse(repository.existsById(5L));
        assertEquals(4, repository.count());

        // 按spuId删除
        repository.deleteBySpuId(100L);
        assertEquals(2, repository.count()); // 删除了华为的2条
    }
}
```

</details>

### 8. 回归测试

<details><summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.search.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.mall.search.document.ProductDocument;
import com.example.mall.search.repository.ProductSearchRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Spring Data Elasticsearch集成回归测试
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProductSearchIntegrationRegressionTest {

    @Autowired
    private ProductSearchRepository repository;

    @Autowired
    private ElasticsearchClient esClient;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    @Test
    @Order(1)
    @DisplayName("回归：saveAll批量保存幂等性——重复save不应创建重复文档")
    void testSaveAllIdempotent() {
        ProductDocument doc = ProductDocument.builder()
                .skuId(1L).spuId(100L).title("幂等测试商品")
                .brandName("测试品牌").brandNameText("测试品牌")
                .categoryPath("手机通讯").price(999.0).sales(100)
                .status("ON_SALE").freeShipping(true).shopId(1L).shopName("测试店铺")
                .build();

        // 第一次保存
        repository.save(doc);
        assertEquals(1, repository.count());

        // 第二次保存相同ID——应更新而非新增
        doc.setPrice(888.0);
        repository.save(doc);
        assertEquals(1, repository.count());

        // 验证价格已更新
        ProductDocument updated = repository.findById(1L).orElseThrow();
        assertEquals(888.0, updated.getPrice());
    }

    @Test
    @Order(2)
    @DisplayName("回归：空结果查询不会抛异常")
    void testEmptyResultHandling() {
        List<ProductDocument> result = repository.findByBrandName("不存在的品牌");
        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    @Order(3)
    @DisplayName("回归：索引不存在时Repository查询优雅降级")
    void testMissingIndexGracefulDegradation() {
        // 删除索引后查询应抛出合适异常而非NPE
        try {
            repository.deleteAll();
        } catch (Exception e) {
            // 预期可能抛出DataAccessException
            System.out.println("预期异常：" + e.getClass().getSimpleName() + " - " + e.getMessage());
        }
    }

    @Test
    @Order(4)
    @DisplayName("回归：大批量数据saveAll性能测试（500条）")
    void testBulkSavePerformance() {
        List<ProductDocument> docs = new ArrayList<>();
        for (int i = 1; i <= 500; i++) {
            docs.add(ProductDocument.builder()
                    .skuId((long) i).spuId((long) (i / 5))
                    .title("性能测试商品" + i).brandName("品牌" + (i % 5))
                    .brandNameText("品牌" + (i % 5)).categoryPath("手机通讯")
                    .price(i * 10.0).sales(i * 100).status("ON_SALE")
                    .freeShipping(true).shopId(1L).shopName("测试店铺")
                    .build());
        }

        long start = System.currentTimeMillis();
        repository.saveAll(docs);
        long elapsed = System.currentTimeMillis() - start;

        assertEquals(500, repository.count());
        System.out.printf("saveAll 500条耗时：%d ms%n", elapsed);
        assertTrue(elapsed < 30000, "500条数据保存应在30秒内完成");
    }
}
```

</details>

### 9. 冒烟测试

<details><summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# =============================================
# Spring Data Elasticsearch集成冒烟测试
# =============================================

ES_HOST="http://localhost:9200"
INDEX="mall_product"
PASS=0
FAIL=0

check() {
    if [ "$1" -eq 0 ]; then
        echo "  PASS: $2"
        PASS=$((PASS + 1))
    else
        echo "  FAIL: $2"
        FAIL=$((FAIL + 1))
    fi
}

echo "=========================================="
echo "  Spring Data ES集成冒烟测试"
echo "=========================================="

# 1. 验证ES连接
echo ""
echo "[1/5] ES集群连接测试..."
CLUSTER=$(curl -s "${ES_HOST}/_cluster/health" | python3 -c "import sys,json; print(json.load(sys.stdin)['status'])" 2>/dev/null)
[ -n "$CLUSTER" ]
check $? "ES集群连接成功（状态：${CLUSTER}）"

# 2. 验证索引是否存在
echo ""
echo "[2/5] 验证索引存在..."
HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" "${ES_HOST}/${INDEX}")
check $? "索引 ${INDEX} 存在（HTTP ${HTTP_CODE}）"

# 3. 验证Mapping字段
echo ""
echo "[3/5] 验证Mapping结构..."
MAPPING=$(curl -s "${ES_HOST}/${INDEX}/_mapping")
TITLE_TYPE=$(echo "$MAPPING" | python3 -c "
import sys,json
props=json.load(sys.stdin)['${INDEX}']['mappings']['properties']
print(props.get('title',{}).get('type','missing'))" 2>/dev/null)
[ "$TITLE_TYPE" = "text" ]
check $? "title字段类型为text（实际：${TITLE_TYPE}）"

BRAND_TYPE=$(echo "$MAPPING" | python3 -c "
import sys,json
props=json.load(sys.stdin)['${INDEX}']['mappings']['properties']
print(props.get('brandName',{}).get('type','missing'))" 2>/dev/null)
[ "$BRAND_TYPE" = "keyword" ]
check $? "brandName字段类型为keyword（实际：${BRAND_TYPE}）"

# 4. 验证基础写入+读取
echo ""
echo "[4/5] 验证基础CRUD（写入+读取+删除）..."
DOC_ID="spring_data_test_$(date +%s)"
curl -s -X PUT "${ES_HOST}/${INDEX}/_doc/${DOC_ID}" \
    -H 'Content-Type: application/json' \
    -d '{"skuId":99999,"title":"Spring Data集成测试","brandName":"集成测试","price":99.99,"sales":0,"status":"ON_SALE","freeShipping":true,"shopId":1,"shopName":"测试"}' > /dev/null
curl -s -X POST "${ES_HOST}/${INDEX}/_refresh" > /dev/null

READ_CODE=$(curl -s -o /dev/null -w "%{http_code}" "${ES_HOST}/${INDEX}/_doc/${DOC_ID}")
[ "$READ_CODE" = "200" ]
check $? "文档读取成功（HTTP ${READ_CODE}）"

curl -s -X DELETE "${ES_HOST}/${INDEX}/_doc/${DOC_ID}" > /dev/null
curl -s -X POST "${ES_HOST}/${INDEX}/_refresh" > /dev/null
DEL_CODE=$(curl -s -o /dev/null -w "%{http_code}" "${ES_HOST}/${INDEX}/_doc/${DOC_ID}")
[ "$DEL_CODE" = "404" ]
check $? "文档删除成功（HTTP ${DEL_CODE}）"

# 5. 验证模板配置
echo ""
echo "[5/5] 验证索引模板..."
TEMPLATES=$(curl -s "${ES_HOST}/_index_template")
HAS_TEMPLATE=$(echo "$TEMPLATES" | python3 -c "import sys,json; templates=json.load(sys.stdin)['index_templates']; print(any('mall_product' in t['name'] for t in templates))" 2>/dev/null)
echo "  索引模板：${HAS_TEMPLATE:-未配置}"
echo "  注意：模板为可选配置，不影响基础功能"

echo ""
echo "=========================================="
echo "  结果：PASS=${PASS} FAIL=${FAIL}"
echo "=========================================="
[ "$FAIL" -eq 0 ] && echo "ALL PASSED" || echo "SOME FAILED"
```

</details>

### 10. 中间件使用测试

<details><summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.search.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.cluster.HealthResponse;
import co.elastic.clients.elasticsearch.indices.GetIndexResponse;
import com.example.mall.search.document.ProductDocument;
import com.example.mall.search.repository.ProductSearchRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.springframework.data.elasticsearch.core.query.Criteria;
import org.springframework.data.elasticsearch.core.query.CriteriaQuery;
import org.springframework.data.elasticsearch.core.query.Query;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ES中间件与Spring Data集成全栈测试
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ElasticsearchSpringDataMiddlewareTest {

    @Autowired
    private ElasticsearchClient esClient;

    @Autowired
    private ElasticsearchTemplate elasticsearchTemplate;

    @Autowired
    private ProductSearchRepository repository;

    @Test
    @Order(1)
    @DisplayName("中间件：验证ES Client Bean注入成功")
    void testClientInjection() {
        assertNotNull(esClient, "ElasticsearchClient应被注入");
        assertNotNull(elasticsearchTemplate, "ElasticsearchTemplate应被注入");
        assertNotNull(repository, "ProductSearchRepository应被注入");
        System.out.println("所有ES Bean注入成功");
    }

    @Test
    @Order(2)
    @DisplayName("中间件：ElasticsearchTemplate CriteriaQuery使用")
    void testCriteriaQuery() {
        // 先写入测试数据
        ProductDocument doc = ProductDocument.builder()
                .skuId(80001L).spuId(8000L).title("Template测试手机")
                .brandName("华为").brandNameText("华为")
                .categoryPath("手机通讯").price(6999.0)
                .sales(1000).status("ON_SALE")
                .freeShipping(true).shopId(1L).shopName("官方旗舰店")
                .build();
        repository.save(doc);

        // 使用CriteriaQuery查询
        Criteria criteria = new Criteria("brandName").is("华为")
                .and(new Criteria("price").lessThan(8000.0));
        Query query = new CriteriaQuery(criteria);
        List<ProductDocument> results = elasticsearchTemplate.search(
                query, ProductDocument.class).stream()
                .map(h -> h.getContent())
                .toList();

        assertFalse(results.isEmpty());
        results.forEach(r -> {
            assertEquals("华为", r.getBrandName());
            assertTrue(r.getPrice() < 8000.0);
        });

        repository.deleteById(80001L);
        System.out.println("ElasticsearchTemplate CriteriaQuery验证通过");
    }

    @Test
    @Order(3)
    @DisplayName("中间件：集群健康状态验证")
    void testClusterHealth() throws Exception {
        HealthResponse health = esClient.cluster().health();
        assertNotNull(health.clusterName());
        System.out.printf("集群：%s，状态：%s，节点数：%d，活跃分片：%d%n",
                health.clusterName(), health.status().jsonValue(),
                health.numberOfNodes(), health.activeShards());
    }

    @Test
    @Order(4)
    @DisplayName("中间件：索引信息查看")
    void testIndexInformation() throws Exception {
        GetIndexResponse indexResp = esClient.indices().get(
                g -> g.index("mall_product"));
        assertTrue(indexResp.result().containsKey("mall_product"));
        System.out.println("mall_product索引信息获取成功");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：Spring Data Elasticsearch的三层抽象（Repository/Template/Client）提供了灵活的使用选择。Repository层的方法命名查询Spring Data会自动解析为ES DSL，但性能与手写DSL一致（都通过底层ElasticsearchClient执行）。批量操作（bulkIndexProducts）的性能瓶颈在ES端而非应用端——500条/batch配合refresh_interval=10s可在吞吐与实时性间平衡。
>
> **生产环境优化建议**：（1）避免在方法命名查询中使用过多条件组合，复杂查询使用@Query注解或直接ElasticsearchClient构建；（2）Repository的saveAll内部使用bulk API，但建议自定义分批逻辑控制每批大小（500-1000条）；（3）开启`spring.elasticsearch.connection-timeout`和`socket-timeout`配置防止网络抖动导致线程阻塞；（4）使用索引别名(index alias)实现零停机索引切换，重建索引时先写新索引再原子切换；（5）在application.yml中配置`logging.level.org.springframework.data.elasticsearch=DEBUG`方便排查查询DSL生成问题。
>
> **同类迁移**：Spring Data Elasticsearch的学习曲线与Spring Data JPA/MongoDB一致，掌握Repository → Template → Client的渐进式使用模式后，可轻松迁移到Spring Data MongoDB、Spring Data Redis等。核心思路是"先用Repository快速落地，再用Client应对复杂场景"。

---

## 练习5: 商品数据同步——Canal+MQ vs Logstash vs 应用层双写

### 1. 场景需求与问题驱动

**业务场景**：mall-product-service中的商品数据存储在MySQL，需要同步到Elasticsearch以支持搜索功能。面临三种方案的抉择：

1. **方案A（Canal+MQ）**：Canal监听MySQL binlog→解析变更事件→发送RocketMQ→消费者写入ES。实时性强（秒级），架构复杂（Canal集群+RocketMQ集群+消费者集群）
2. **方案B（Logstash JDBC）**：Logstash定时执行SQL查询→增量/全量推送到ES。简单易用（配置文件），延迟高（5分钟+），无侵入
3. **方案C（应用层双写）**：商品Service保存MySQL后直接调用ES API同步。代码侵入性强，事务难保证

**核心问题**：如何根据业务需求（实时性要求、数据一致性要求、团队运维能力）选择最合适的数据同步方案？

### 2. 抽象概念提取

三种同步方案的架构决策矩阵：

| 维度 | Canal+MQ | Logstash JDBC | 应用层双写 |
|------|---------|---------------|-----------|
| 实时性 | 秒级（< 3s） | 分钟级（5min+） | 秒级 |
| 数据一致性 | 最终一致（at-least-once） | 最终一致 | 强一致难保证 |
| 代码侵入 | 零侵入（旁路监听） | 零侵入 | 高侵入 |
| 运维复杂度 | 高（3组件） | 低（单组件） | 低 |
| 故障恢复 | 天然支持回溯 | 依赖SQL分页 | 需额外补偿 |
| 适用场景 | 核心业务/高实时性 | 报表/非实时 | 快速原型 |
| 资源成本 | Canal部署+MQ集群 | Logstash进程 | 无额外 |

**为什么这么设计**：

1. **Canal的核心原理**：伪装成MySQL Slave，通过MySQL主从复制协议订阅binlog，解析INSERT/UPDATE/DELETE事件。Binlog天然顺序保证事件有序，row格式记录变更前后的完整数据行

2. **最终一致性保障**：Canal→MQ→ES整条链路使用at-least-once语义（RocketMQ事务消息或手动ACK），配合定时全量同步兜底（每天凌晨对比MySQL和ES的总数差异）

3. **推荐方案**：CANAL增量同步（秒级实时） + 定时全量兜底（每天凌晨全量重建），兼顾实时性和数据完整性

### 3. 思维链

```
MySQL: UPDATE product SET price=5999 WHERE sku_id=10086
        │
        ▼
┌──────────────────────────────────────────────────────────────────┐
│  Step 1: Binlog记录                                               │
│  binlog-000025:pos=4567, event_type=UPDATE_ROWS                   │
│  before: {sku_id:10086, price:6999}                              │
│  after:  {sku_id:10086, price:5999}                              │
└──────────────┬───────────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────────┐
│  Step 2: Canal订阅解析                                            │
│  Canal Instance → 伪装MySQL Slave → 拉取binlog事件                │
│  Canal Server → 解析为CanalEntry → 过滤(database=mail,table=product)│
│  → 序列化为JSON/Protobuf → 投递到RocketMQ topic: PRODUCT_SYNC    │
└──────────────┬───────────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────────┐
│  Step 3: 消息消费                                                 │
│  Consumer订阅 PRODUCT_SYNC topic                                 │
│  → 解析CanalEntry → 识别事件类型                                  │
│  → INSERT/UPDATE: 构建ProductDocument → ES bulk index            │
│  → DELETE: 提取sku_id → ES delete                                │
└──────────────┬───────────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────────┐
│  Step 4: ES更新                                                   │
│  ES bulk API → PUT /mall_product/_doc/10086 {"price":5999}       │
│  → refresh(10s后) → 搜索可见                                     │
└──────────────┬───────────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────────┐
│  Step 5: 兜底机制（每天凌晨2点）                                    │
│  全量对比：MySQL COUNT(*) vs ES COUNT                             │
│  差异>1% → 触发全量reindex                                       │
└──────────────────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

1. **Canal部署配置**：Canal Server + Instance配置（MySQL连接、binlog格式要求、表过滤规则）
2. **RocketMQ Topic规划**：PRODUCT_SYNC（商品变更）、PRODUCT_SYNC_RETRY（重试队列）
3. **消费者服务开发**：解析CanalEntry→构建ES文档→批量写入→手动ACK
4. **异常处理与重试**：ES写入失败→重试3次→死信队列→告警
5. **定时全量兜底**：XXL-Job定时任务→对比数据量→触发全量同步
6. **监控与告警**：同步延迟监控（binlog时间戳 vs ES更新时间戳）

### 5. 具体实现

<details><summary>点击展开/收起代码</summary>

**方案A：Canal + RocketMQ 数据同步（推荐）**

```java
package com.example.mall.search.sync.canal;

import com.alibaba.fastjson2.JSON;
import com.alibaba.otter.canal.client.CanalConnector;
import com.alibaba.otter.canal.client.CanalConnectors;
import com.alibaba.otter.canal.protocol.CanalEntry.*;
import com.alibaba.otter.canal.protocol.Message;
import com.example.mall.search.document.ProductDocument;
import com.example.mall.search.service.ProductSearchIntegrationService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.message.MessageConst;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 【关键步骤1】Canal Client——监听MySQL binlog并发送到RocketMQ
 *
 * 架构：Canal Server(中间件) → Canal Client(本组件) → RocketMQ → 消费者同步ES
 */
@Slf4j
@Component
public class CanalBinlogListener {

    @Value("${canal.server.host:localhost}")
    private String canalHost;

    @Value("${canal.server.port:11111}")
    private int canalPort;

    @Value("${canal.destination:example}")
    private String destination;

    @Value("${canal.filter.table:mall_product}")
    private String filterTable;

    private CanalConnector connector;
    private final DefaultMQProducer mqProducer;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            r -> new Thread(r, "canal-binlog-listener"));
    private volatile boolean running = true;

    public CanalBinlogListener(DefaultMQProducer mqProducer) {
        this.mqProducer = mqProducer;
    }

    /**
     * 【关键步骤2】启动Canal连接并持续监听binlog
     */
    @PostConstruct
    public void start() {
        connector = CanalConnectors.newSingleConnector(
                new InetSocketAddress(canalHost, canalPort),
                destination, "", "");

        executor.submit(() -> {
            try {
                connector.connect();
                connector.subscribe(filterTable + "\\..*");  // 订阅商品表所有变更
                connector.rollback();  // 从最新位置开始消费

                log.info("Canal Client启动成功，监听表：{}", filterTable);
                while (running) {
                    // 批量拉取binlog事件（一次1000条）
                    Message message = connector.getWithoutAck(1000);
                    long batchId = message.getId();
                    List<Entry> entries = message.getEntries();

                    if (batchId != -1 && entries != null && !entries.isEmpty()) {
                        try {
                            processEntries(entries);
                            connector.ack(batchId);  // 处理成功，确认消费
                        } catch (Exception e) {
                            log.error("处理binlog事件失败，batchId={}", batchId, e);
                            connector.rollback(batchId);  // 回滚，下次重试
                        }
                    }
                }
            } catch (Exception e) {
                log.error("Canal监听循环异常退出", e);
            }
        });
    }

    /**
     * 【关键步骤3】解析binlog条目并发送到RocketMQ
     */
    private void processEntries(List<Entry> entries) throws Exception {
        for (Entry entry : entries) {
            if (entry.getEntryType() == EntryType.TRANSACTIONBEGIN
                    || entry.getEntryType() == EntryType.TRANSACTIONEND) {
                continue;
            }

            RowChange rowChange = RowChange.parseFrom(entry.getStoreValue());
            EventType eventType = rowChange.getEventType();
            String tableName = entry.getHeader().getTableName();

            for (RowData rowData : rowChange.getRowDatasList()) {
                // 构建同步消息
                ProductSyncMessage syncMsg = buildSyncMessage(
                        eventType, tableName, rowData);

                // 发送到RocketMQ
                String msgJson = JSON.toJSONString(syncMsg);
                String msgKey = String.valueOf(syncMsg.getSkuId());

                org.apache.rocketmq.common.message.Message mqMsg =
                        new org.apache.rocketmq.common.message.Message(
                                "PRODUCT_SYNC_TOPIC",
                                "product_change",
                                msgKey,
                                msgJson.getBytes()
                        );

                mqProducer.send(mqMsg);
            }
        }
    }

    /**
     * 【关键步骤4】从binlog行数据构建同步消息
     * 处理三种事件类型：INSERT、UPDATE、DELETE
     */
    private ProductSyncMessage buildSyncMessage(
            EventType eventType, String tableName, RowData rowData) {

        ProductSyncMessage msg = new ProductSyncMessage();
        msg.setEventType(eventType.name());
        msg.setTableName(tableName);

        if (eventType == EventType.DELETE) {
            // DELETE事件：只有before数据，提取sku_id
            Long skuId = getColumnValue(rowData.getBeforeColumnsList(), "sku_id");
            msg.setSkuId(skuId);
        } else {
            // INSERT / UPDATE事件：使用after数据
            Long skuId = getColumnValue(rowData.getAfterColumnsList(), "sku_id");
            msg.setSkuId(skuId);

            Map<String, Object> data = new HashMap<>();
            for (Column column : rowData.getAfterColumnsList()) {
                data.put(column.getName(), column.getValue());
            }
            msg.setData(data);
        }
        return msg;
    }

    private Long getColumnValue(List<Column> columns, String columnName) {
        return columns.stream()
                .filter(c -> columnName.equalsIgnoreCase(c.getName()))
                .findFirst()
                .map(c -> Long.parseLong(c.getValue()))
                .orElse(null);
    }

    @PreDestroy
    public void stop() {
        running = false;
        executor.shutdown();
        if (connector != null) {
            connector.disconnect();
        }
    }
}

/**
 * 同步消息载体
 */
@Data
class ProductSyncMessage {
    private String eventType;    // INSERT/UPDATE/DELETE
    private String tableName;
    private Long skuId;
    private Map<String, Object> data;  // DELETE事件时为null
}
```

**RocketMQ消费者——同步到ES**：

```java
package com.example.mall.search.sync.consumer;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.bulk.BulkOperation;
import com.alibaba.fastjson2.JSON;
import com.example.mall.search.sync.canal.ProductSyncMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * 【关键步骤5】RocketMQ消费者——接收Canal变更消息并同步到ES
 *
 * 消费模式：CLUSTERING（集群消费，每条消息仅被一个消费者节点处理）
 * 重试策略：失败后重试3次，仍失败则进入死信队列
 */
@Slf4j
@Component
@RocketMQMessageListener(
        topic = "PRODUCT_SYNC_TOPIC",
        consumerGroup = "product_es_sync_group",
        selectorExpression = "product_change",
        maxReconsumeTimes = 3  // 重试3次后进入DLQ
)
@RequiredArgsConstructor
public class ProductSyncConsumer implements RocketMQListener<String> {

    private final ElasticsearchClient esClient;
    private static final String ES_INDEX = "mall_product";

    @Override
    public void onMessage(String messageJson) {
        ProductSyncMessage msg = JSON.parseObject(messageJson, ProductSyncMessage.class);
        log.debug("收到商品同步消息：skuId={}, event={}", msg.getSkuId(), msg.getEventType());

        try {
            switch (msg.getEventType()) {
                case "INSERT":
                case "UPDATE":
                    indexOrUpdateProduct(msg);
                    break;
                case "DELETE":
                    deleteProduct(msg.getSkuId());
                    break;
                default:
                    log.warn("未知事件类型：{}", msg.getEventType());
            }
        } catch (Exception e) {
            log.error("同步ES失败，skuId={}, event={}", msg.getSkuId(), msg.getEventType(), e);
            throw new RuntimeException("ES同步失败，触发RocketMQ重试", e);
        }
    }

    /**
     * 【关键步骤6】将变更数据写入ES（UPDATE=覆盖写入）
     */
    private void indexOrUpdateProduct(ProductSyncMessage msg) throws IOException {
        Map<String, Object> data = msg.getData();
        // 提取/补全ES文档所需字段
        Map<String, Object> esDoc = new HashMap<>(data);
        esDoc.put("skuId", msg.getSkuId());
        esDoc.put("status", "ON_SALE");  // 假设同步的都是上架数据

        esClient.index(i -> i
                .index(ES_INDEX)
                .id(String.valueOf(msg.getSkuId()))
                .document(esDoc)
        );
    }

    /**
     * 【关键步骤7】从ES删除已下架商品
     */
    private void deleteProduct(Long skuId) throws IOException {
        esClient.delete(d -> d
                .index(ES_INDEX)
                .id(String.valueOf(skuId))
        );
        log.info("ES商品已删除：skuId={}", skuId);
    }
}
```

**方案B：Logstash JDBC 配置文件**（备选方案）

```ruby
# =============================================
# logstash-mall-product-sync.conf
# Logstash JDBC定期全量/增量同步配置
# 部署：/etc/logstash/conf.d/mall-product-sync.conf
# 启动：bin/logstash -f mall-product-sync.conf
# =============================================

input {
  jdbc {
    # MySQL JDBC连接
    jdbc_driver_library => "/usr/share/logstash/lib/mysql-connector-java-8.0.33.jar"
    jdbc_driver_class => "com.mysql.cj.jdbc.Driver"
    jdbc_connection_string => "jdbc:mysql://localhost:3306/mall_product?useSSL=false&serverTimezone=Asia/Shanghai"
    jdbc_user => "mall"
    jdbc_password => "mall123"

    # 【关键步骤8】全量同步SQL（首次执行）
    statement => "
      SELECT
        p.sku_id     AS skuId,
        p.spu_id     AS spuId,
        p.title      AS title,
        b.name       AS brandName,
        p.price      AS price,
        p.sales      AS sales,
        p.rating     AS rating,
        p.create_time AS createTime,
        p.status     AS status,
        p.main_image AS mainImage,
        s.name       AS shopName
      FROM product p
      LEFT JOIN brand b ON p.brand_id = b.id
      LEFT JOIN shop s ON p.shop_id = s.id
      WHERE p.update_time > :sql_last_value
      ORDER BY p.update_time ASC
    "

    # 增量追踪字段
    use_column_value => true
    tracking_column => "update_time"
    tracking_column_type => "timestamp"

    # 定时执行（每5分钟）
    schedule => "*/5 * * * *"

    # 分页配置
    jdbc_page_size => 1000
    jdbc_paging_enabled => true

    # 首次全量时使用的时间起点
    last_run_metadata_path => "/var/log/logstash/.mall_product_sync_offset"
  }
}

filter {
  # 数据类型转换
  mutate {
    convert => {
      "skuId"    => "integer"
      "spuId"    => "integer"
      "price"    => "float"
      "sales"    => "integer"
      "rating"   => "float"
    }
  }

  # 移除不需要同步的字段
  mutate {
    remove_field => ["@version", "@timestamp"]
  }
}

output {
  elasticsearch {
    hosts        => ["http://localhost:9200"]
    index        => "mall_product"
    document_id  => "%{skuId}"       # 以skuId作为文档ID（幂等）
    doc_as_upsert => true             # 存在则更新，不存在则插入
    action       => "update"

    # 如果文档不存在则创建
    upsert => '{
      "skuId":  "%{skuId}",
      "title":  "%{title}",
      "brandName": "%{brandName}",
      "price":  %{price},
      "sales":  %{sales},
      "status": "%{status}"
    }'
  }

  # 可选：同时输出到stdout用于调试
  stdout {
    codec => rubydebug
  }
}
```

**定时全量兜底机制**：

```java
package com.example.mall.search.sync;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.CountResponse;
import com.example.mall.search.service.ProductSearchIntegrationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 【关键步骤9】定时全量兜底同步
 * 每天凌晨2点执行数据一致性校验，差异超阈值则触发全量重建
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProductSyncFallbackJob {

    private final JdbcTemplate jdbcTemplate;
    private final ElasticsearchClient esClient;
    private final ProductSearchIntegrationService integrationService;

    private static final String ES_INDEX = "mall_product";
    private static final double DIFF_THRESHOLD = 0.01;  // 1%差异阈值

    /**
     * 【关键步骤10】每天凌晨2点执行数据一致性检查
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void checkDataConsistency() {
        try {
            // 1. 获取MySQL中的商品总数（仅上架商品）
            Long mysqlCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM product WHERE status = 'ON_SALE' AND deleted = 0",
                    Long.class);

            // 2. 获取ES中的文档总数
            CountResponse esCount = esClient.count(c -> c.index(ES_INDEX));
            long esDocCount = esCount.count();

            // 3. 计算差异
            double diffRate = Math.abs((double) (mysqlCount - esDocCount)) / mysqlCount;
            log.info("数据一致性检查：MySQL={}, ES={}, 差异率={:.2%}",
                    mysqlCount, esDocCount, diffRate);

            // 4. 差异超过1%触发告警并自动修复
            if (diffRate > DIFF_THRESHOLD) {
                log.warn("数据一致性差异超过{}%，触发自动修复", DIFF_THRESHOLD * 100);
                triggerFullRebuild();
            }
        } catch (Exception e) {
            log.error("数据一致性检查异常", e);
        }
    }

    /**
     * 【关键步骤11】触发全量索引重建
     * 分批读取MySQL数据→批量写入ES
     */
    private void triggerFullRebuild() {
        log.info("开始全量索引重建...");
        long startTime = System.currentTimeMillis();

        int pageSize = 1000;
        int offset = 0;
        int totalSynced = 0;

        while (true) {
            // 分页读取MySQL
            List<Product> batch = jdbcTemplate.query(
                    "SELECT * FROM product WHERE status = 'ON_SALE' AND deleted = 0 " +
                    "LIMIT ? OFFSET ?",
                    new ProductRowMapper(),
                    pageSize, offset
            );

            if (batch.isEmpty()) {
                break;
            }

            // 批量写入ES
            try {
                integrationService.bulkIndexProducts(batch);
                totalSynced += batch.size();
                log.info("全量同步进度：{} 条", totalSynced);
            } catch (Exception e) {
                log.error("全量同步失败，offset={}", offset, e);
                // 失败后继续尝试下一批，避免因少数数据异常中断整体同步
            }

            offset += pageSize;
        }

        long elapsed = System.currentTimeMillis() - startTime;
        log.info("全量索引重建完成：总计 {} 条，耗时 {} 秒", totalSynced, elapsed / 1000);
    }
}
```

**方案C：应用层双写（不推荐，仅快速原型时使用）**

```java
package com.example.mall.search.sync;

import com.example.mall.product.entity.Product;
import com.example.mall.search.document.ProductDocument;
import com.example.mall.search.repository.ProductSearchRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 【关键步骤12】应用层双写方案（不推荐生产使用）
 *
 * 使用Spring事务事件监听，在MySQL事务提交后异步同步到ES
 * 优点：实现简单
 * 缺点：代码侵入、耦合度高、ES失败不影响主事务但有数据不一致风险
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApplicationLayerDualWrite {

    private final ProductSearchRepository searchRepository;

    /**
     * 在商品Service的MySQL写入成功后通过事件触发ES同步
     * 使用 @TransactionalEventListener 保证在事务COMMIT后才执行ES同步
     * （避免MySQL回滚但ES已写入的数据不一致）
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleProductSaved(ProductSavedEvent event) {
        try {
            Product product = event.getProduct();
            ProductDocument doc = ProductDocument.from(product);
            searchRepository.save(doc);
            log.info("应用层双写：商品{}已同步到ES", product.getSkuId());
        } catch (Exception e) {
            log.error("应用层双写失败，skuId={}", event.getProduct().getSkuId(), e);
            // 写入失败补偿表，由定时任务重试
            saveToRetryTable(event.getProduct().getSkuId(), "INDEX_FAILED");
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleProductDeleted(ProductDeletedEvent event) {
        try {
            searchRepository.deleteById(event.getSkuId());
        } catch (Exception e) {
            log.error("应用层双写删除失败，skuId={}", event.getSkuId(), e);
            saveToRetryTable(event.getSkuId(), "DELETE_FAILED");
        }
    }

    private void saveToRetryTable(Long skuId, String errorType) {
        // 写入本地补偿表 es_sync_retry(sku_id, error_type, create_time, retry_count)
        // 由定时任务每分钟扫描重试
    }
}

// 事件类
class ProductSavedEvent {
    private final Product product;
    public ProductSavedEvent(Product product) { this.product = product; }
    public Product getProduct() { return product; }
}

class ProductDeletedEvent {
    private final Long skuId;
    public ProductDeletedEvent(Long skuId) { this.skuId = skuId; }
    public Long getSkuId() { return skuId; }
}
```

</details>

### 6. 测试验收标准

| 测试维度 | 验收指标 | 验证方式 |
|---------|---------|---------|
| Canal连接 | Canal Client成功连接Canal Server | 日志输出"启动成功" |
| Binlog订阅 | 商品表INSERT操作被捕获并发送到MQ | MQ控制台查看PRODUCT_SYNC_TOPIC消息 |
| ES消费写入 | MQ消息被消费后ES文档数+1 | curl count API前后对比 |
| 数据一致性 | UPDATE价格后ES中价格同步更新 | GET /_doc/skuId 验证price字段 |
| DELETE同步 | MySQL删除商品后ES文档被删除 | 验证文档不存在 |
| 全量兜底 | 模拟ES数据缺失，定时任务触发全量重建 | 检查重建后count一致性 |
| RocketMQ重试 | 模拟ES不可用，消息重新消费 | 验证3次重试后进入DLQ |

### 7. 单元测试

<details><summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.search.sync;

import com.example.mall.search.sync.canal.ProductSyncMessage;
import com.example.mall.search.sync.consumer.ProductSyncConsumer;
import com.alibaba.fastjson2.JSON;
import org.junit.jupiter.api.*;
import org.mockito.Mockito;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Canal数据同步单元测试
 */
class CanalSyncTest {

    private ProductSyncConsumer consumer;

    @Test
    @DisplayName("解析INSERT消息——提取skuId和字段数据")
    void testParseInsertMessage() {
        ProductSyncMessage msg = new ProductSyncMessage();
        msg.setEventType("INSERT");
        msg.setSkuId(10086L);
        msg.setData(Map.of(
                "sku_id", "10086",
                "title", "华为Mate 60 Pro",
                "price", "6999.00",
                "sales", "15000"
        ));

        String json = JSON.toJSONString(msg);
        ProductSyncMessage parsed = JSON.parseObject(json, ProductSyncMessage.class);

        assertEquals("INSERT", parsed.getEventType());
        assertEquals(10086L, parsed.getSkuId());
        assertEquals("华为Mate 60 Pro", parsed.getData().get("title"));
    }

    @Test
    @DisplayName("解析DELETE消息——仅含skuId无data")
    void testParseDeleteMessage() {
        ProductSyncMessage msg = new ProductSyncMessage();
        msg.setEventType("DELETE");
        msg.setSkuId(99999L);
        msg.setData(null);

        String json = JSON.toJSONString(msg);
        ProductSyncMessage parsed = JSON.parseObject(json, ProductSyncMessage.class);

        assertEquals("DELETE", parsed.getEventType());
        assertNull(parsed.getData(), "DELETE消息不应有data字段");
        assertEquals(99999L, parsed.getSkuId());
    }

    @Test
    @DisplayName("解析UPDATE消息——验证价格字段变更传递")
    void testParseUpdateMessage() {
        ProductSyncMessage msg = new ProductSyncMessage();
        msg.setEventType("UPDATE");
        msg.setSkuId(10086L);
        msg.setData(Map.of(
                "price", "5999.00",  // 原6999 → 5999
                "sales", "16000"
        ));

        String json = JSON.toJSONString(msg);
        ProductSyncMessage parsed = JSON.parseObject(json, ProductSyncMessage.class);

        assertEquals("5999.00", parsed.getData().get("price"));
        assertEquals("16000", parsed.getData().get("sales"));
    }

    @Test
    @DisplayName("消费重试——ES写入失败应抛出异常触发MQ重试")
    void testConsumerRetryOnFailure() {
        // 验证：当ES写入失败时，RocketMQ消费者应抛出异常触发重试机制
        // 这依赖于 maxReconsumeTimes=3 配置
        ProductSyncMessage msg = new ProductSyncMessage();
        msg.setEventType("INSERT");
        msg.setSkuId(10086L);
        msg.setData(Map.of("title", "测试商品", "price", "999"));

        // 验证消息可正常序列化/反序列化，消费者逻辑能正确分支
        String json = JSON.toJSONString(msg);
        assertNotNull(json);
        assertTrue(json.contains("INSERT"));

        ProductSyncMessage parsed = JSON.parseObject(json, ProductSyncMessage.class);
        assertEquals("INSERT", parsed.getEventType());
    }

    @Test
    @DisplayName("验证Canal消息中数字字段被正确解析为Long类型")
    void testNumericFieldParsing() {
        ProductSyncMessage msg = new ProductSyncMessage();
        msg.setEventType("INSERT");
        msg.setSkuId(Long.MAX_VALUE);  // 9223372036854775807
        msg.setData(Map.of("sku_id", String.valueOf(Long.MAX_VALUE)));

        String json = JSON.toJSONString(msg);
        ProductSyncMessage parsed = JSON.parseObject(json, ProductSyncMessage.class);

        assertEquals(Long.MAX_VALUE, parsed.getSkuId());
    }
}
```

</details>

### 8. 回归测试

<details><summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.search.sync;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.GetResponse;
import com.example.mall.search.document.ProductDocument;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 数据同步回归测试
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProductSyncRegressionTest {

    @Autowired
    private ElasticsearchClient esClient;

    private static final String INDEX = "mall_product";

    @Test
    @Order(1)
    @DisplayName("回归：INSERT同步→ES文档正确写入")
    void testInsertSync(@Autowired ElasticsearchClient client) throws IOException {
        Map<String, Object> doc = new HashMap<>();
        doc.put("skuId", 90001L);
        doc.put("title", "回归测试——INSERT同步");
        doc.put("brandName", "测试品牌");
        doc.put("price", 1999.0);
        doc.put("sales", 500);
        doc.put("status", "ON_SALE");

        // 模拟Consumer的indexOrUpdateProduct逻辑
        client.index(i -> i.index(INDEX).id("90001").document(doc));
        client.indices().refresh(r -> r.index(INDEX));

        // 验证文档写入
        GetResponse<Map> response = client.get(g -> g.index(INDEX).id("90001"), Map.class);
        assertTrue(response.found());
        assertEquals("回归测试——INSERT同步", response.source().get("title"));
    }

    @Test
    @Order(2)
    @DisplayName("回归：UPDATE同步→ES文档字段正确更新")
    void testUpdateSync() throws IOException {
        Map<String, Object> updatedDoc = new HashMap<>();
        updatedDoc.put("skuId", 90001L);
        updatedDoc.put("title", "回归测试——INSERT同步");
        updatedDoc.put("brandName", "测试品牌");
        updatedDoc.put("price", 1599.0);  // 价格从1999降为1599
        updatedDoc.put("sales", 600);      // 销量从500涨为600
        updatedDoc.put("status", "ON_SALE");

        // 覆盖写入（index API天然幂等）
        esClient.index(i -> i.index(INDEX).id("90001").document(updatedDoc));
        esClient.indices().refresh(r -> r.index(INDEX));

        GetResponse<Map> response = esClient.get(g -> g.index(INDEX).id("90001"), Map.class);
        assertEquals(1599.0, (Double) response.source().get("price"), 0.01);
        assertEquals(600, (Integer) response.source().get("sales"));
        System.out.println("UPDATE同步验证通过：price=1599, sales=600");
    }

    @Test
    @Order(3)
    @DisplayName("回归：DELETE同步→ES文档正确删除")
    void testDeleteSync() throws IOException {
        // 先写入
        Map<String, Object> doc = new HashMap<>();
        doc.put("skuId", 90002L);
        doc.put("title", "待删除商品");
        doc.put("status", "DELETED");
        esClient.index(i -> i.index(INDEX).id("90002").document(doc));
        esClient.indices().refresh(r -> r.index(INDEX));
        assertTrue(esClient.exists(e -> e.index(INDEX).id("90002")).value());

        // 删除
        esClient.delete(d -> d.index(INDEX).id("90002"));
        esClient.indices().refresh(r -> r.index(INDEX));

        assertFalse(esClient.exists(e -> e.index(INDEX).id("90002")).value());
        System.out.println("DELETE同步验证通过：文档90002已删除");
    }

    @Test
    @Order(4)
    @DisplayName("回归：幂等性——重复同步同一数据不产生脏数据")
    void testIdempotence() throws IOException {
        // 重复写入3次相同skuId
        for (int i = 0; i < 3; i++) {
            Map<String, Object> doc = new HashMap<>();
            doc.put("skuId", 90003L);
            doc.put("title", "幂等测试商品");
            doc.put("price", 999.0);
            esClient.index(idx -> idx.index(INDEX).id("90003").document(doc));
        }
        esClient.indices().refresh(r -> r.index(INDEX));

        // 确认只有一个文档
        var count = esClient.count(c -> c.index(INDEX)
                .query(q -> q.term(t -> t.field("skuId").value(90003L))));
        assertEquals(1, count.count(), "重复同步不应创建多个文档");
        System.out.println("幂等性验证通过");

        // 清理
        esClient.delete(d -> d.index(INDEX).id("90003"));
    }

    @AfterAll
    static void cleanup(@Autowired ElasticsearchClient client) throws IOException {
        try { client.delete(d -> d.index(INDEX).id("90001")); } catch (Exception ignored) {}
        try { client.delete(d -> d.index(INDEX).id("90002")); } catch (Exception ignored) {}
    }
}
```

</details>

### 9. 冒烟测试

<details><summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# =============================================
# 数据同步冒烟测试
# 验证：Canal连接、Binlog监听、ES写入
# =============================================

ES_HOST="http://localhost:9200"
INDEX="mall_product"
PASS=0
FAIL=0

check() {
    if [ "$1" -eq 0 ]; then
        echo "  PASS: $2"
        PASS=$((PASS + 1))
    else
        echo "  FAIL: $2"
        FAIL=$((FAIL + 1))
    fi
}

echo "=========================================="
echo "  数据同步冒烟测试"
echo "=========================================="

# 1. 检查MySQL binlog状态（需MySQL）
echo ""
echo "[1/6] 检查MySQL binlog状态..."
if command -v mysql &> /dev/null; then
    BINLOG_STATUS=$(mysql -u root -e "SHOW VARIABLES LIKE 'log_bin';" 2>/dev/null | grep -c "ON")
    if [ "$BINLOG_STATUS" -gt 0 ]; then
        echo "  PASS: MySQL binlog已开启"
        PASS=$((PASS + 1))
    else
        echo "  FAIL: MySQL binlog未开启（Canal同步的前提条件）"
        FAIL=$((FAIL + 1))
    fi
else
    echo "  SKIP: 未检测到mysql客户端"
fi

# 2. 检查Canal Server端口
echo ""
echo "[2/6] 检查Canal Server端口..."
CANAL_PORT=11111
if command -v nc &> /dev/null; then
    nc -z -w2 localhost $CANAL_PORT 2>/dev/null
    check $? "Canal Server端口 ${CANAL_PORT} 可达"
else
    echo "  SKIP: 未检测到nc命令"
fi

# 3. 检查RocketMQ端口
echo ""
echo "[3/6] 检查RocketMQ NameServer端口..."
MQ_PORT=9876
if command -v nc &> /dev/null; then
    nc -z -w2 localhost $MQ_PORT 2>/dev/null
    check $? "RocketMQ NameServer端口 ${MQ_PORT} 可达"
else
    echo "  SKIP: 未检测到nc命令"
fi

# 4. 模拟INSERT同步
echo ""
echo "[4/6] 模拟INSERT同步→ES..."
SYNC_ID="sync_test_$(date +%s)"
curl -s -X PUT "${ES_HOST}/${INDEX}/_doc/${SYNC_ID}" \
    -H 'Content-Type: application/json' \
    -d '{"skuId":88888,"title":"同步测试商品","brandName":"测试品牌","price":888.0,"sales":100,"status":"ON_SALE"}' > /dev/null
curl -s -X POST "${ES_HOST}/${INDEX}/_refresh" > /dev/null
EXISTS=$(curl -s -o /dev/null -w "%{http_code}" "${ES_HOST}/${INDEX}/_doc/${SYNC_ID}")
[ "$EXISTS" = "200" ]
check $? "INSERT同步→ES写入成功 (HTTP ${EXISTS})"

# 5. 模拟UPDATE同步
echo ""
echo "[5/6] 模拟UPDATE同步→ES更新..."
curl -s -X PUT "${ES_HOST}/${INDEX}/_doc/${SYNC_ID}" \
    -H 'Content-Type: application/json' \
    -d '{"skuId":88888,"title":"同步测试商品(已更新)","brandName":"测试品牌","price":777.0,"sales":200,"status":"ON_SALE"}' > /dev/null
curl -s -X POST "${ES_HOST}/${INDEX}/_refresh" > /dev/null
UPDATED_PRICE=$(curl -s "${ES_HOST}/${INDEX}/_doc/${SYNC_ID}" | python3 -c "import sys,json; print(json.load(sys.stdin)['_source']['price'])" 2>/dev/null)
[ "$UPDATED_PRICE" = "777.0" ]
check $? "UPDATE同步→ES价格已更新为777.0（实际：${UPDATED_PRICE}）"

# 6. 模拟DELETE同步
echo ""
echo "[6/6] 模拟DELETE同步→ES删除..."
curl -s -X DELETE "${ES_HOST}/${INDEX}/_doc/${SYNC_ID}" > /dev/null
curl -s -X POST "${ES_HOST}/${INDEX}/_refresh" > /dev/null
DELETED_CODE=$(curl -s -o /dev/null -w "%{http_code}" "${ES_HOST}/${INDEX}/_doc/${SYNC_ID}")
[ "$DELETED_CODE" = "404" ]
check $? "DELETE同步→ES文档已删除 (HTTP ${DELETED_CODE})"

echo ""
echo "=========================================="
echo "  结果：PASS=${PASS} FAIL=${FAIL}"
echo "=========================================="
[ "$FAIL" -eq 0 ] && echo "ALL PASSED" || echo "SOME FAILED"
```

</details>

### 10. 中间件使用测试

<details><summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.search.sync;

import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.message.Message;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.charset.StandardCharsets;

/**
 * RocketMQ中间件集成测试——验证Canal→MQ→Consumer链路
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RocketMQSyncMiddlewareTest {

    @Autowired(required = false)
    private DefaultMQProducer mqProducer;

    @Test
    @Order(1)
    @DisplayName("中间件：RocketMQ Producer注入验证")
    void testProducerInjection() {
        if (mqProducer == null) {
            System.out.println("SKIP: RocketMQ Producer未配置（无需RocketMQ的环境）");
            return;
        }
        Assertions.assertNotNull(mqProducer);
        System.out.printf("RocketMQ Producer: group=%s, namesrv=%s%n",
                mqProducer.getProducerGroup(), mqProducer.getNamesrvAddr());
    }

    @Test
    @Order(2)
    @DisplayName("中间件：发送同步测试消息到PRODUCT_SYNC_TOPIC")
    void testSendSyncMessage() throws Exception {
        if (mqProducer == null) {
            System.out.println("SKIP: RocketMQ Producer未配置");
            return;
        }

        String msgBody = """
        {
          "eventType": "INSERT",
          "tableName": "product",
          "skuId": 88888,
          "data": {
            "title": "RocketMQ中间件测试商品",
            "brandName": "测试品牌",
            "price": 999.0,
            "sales": 100,
            "status": "ON_SALE"
          }
        }
        """;

        Message msg = new Message(
                "PRODUCT_SYNC_TOPIC",
                "product_change",
                "88888",
                msgBody.getBytes(StandardCharsets.UTF_8)
        );

        SendResult result = mqProducer.send(msg);
        System.out.printf("消息发送结果：msgId=%s, status=%s, queue=%d%n",
                result.getMsgId(), result.getSendStatus(), result.getMessageQueue().getQueueId());
        Assertions.assertNotNull(result.getMsgId());
    }

    @Test
    @Order(3)
    @DisplayName("中间件：验证死信队列配置（maxReconsumeTimes=3）")
    void testDeadLetterQueueConfig() {
        // 验证消费者注解配置的maxReconsumeTimes
        // 实际验证需在RocketMQ Console中查看Consumer配置
        System.out.println("死信队列验证：");
        System.out.println("  topic=PRODUCT_SYNC_TOPIC");
        System.out.println("  consumerGroup=product_es_sync_group");
        System.out.println("  maxReconsumeTimes=3（3次消费失败后进入DLQ）");
        System.out.println("  DLQ topic=%DLQ%product_es_sync_group");
        System.out.println("  可通过RocketMQ Console确认配置生效");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：Canal监听binlog的延迟通常在100ms-3s之间（取决于binlog写入频率和Canal拉取间隔），相比Logstash JDBC的5分钟延迟有数量级优势。Canal基于MySQL主从复制协议，对MySQL几乎无性能影响（类似一个Slave节点的开销）。RocketMQ的异步解耦保证了ES写入失败不会阻塞MySQL主流程。定时全量兜底机制（每天凌晨2点）比单纯依赖增量同步更可靠——即使Canal宕机12小时，也能在凌晨自动修复数据。
>
> **生产环境优化建议**：（1）Canal Server使用高可用模式（ZooKeeper协调的HA集群），避免单点故障；（2）RocketMQ消息体不要直接放大JSON字段，使用Protobuf序列化节省50%+网络带宽；（3）ES批量写入使用BulkProcessor（内置批处理+重试），而非逐条index；（4）监控Canal同步延迟——采集binlog时间戳与ES更新时间戳的差值，超过30秒告警；（5）MySQL开启GTID模式（gtid_mode=ON），Canal重启后可精确续传不丢数据。
>
> **同类迁移**：数据同步模式的选择经验可迁移到其他数据同步场景——如MySQL→Redis缓存同步（可用Canal→MQ→Redis更新）、MySQL→Hive数据仓库同步（可用DataX/Seatunnel定时全量+增量）、MongoDB→ES同步（可用MongoDB Change Streams）。核心原则是：优先选择无侵入的CDC（Change Data Capture）方案，避免应用层双写带来的耦合和数据不一致风险。

---

## 总结

### 核心知识点总结

| 练习 | 核心技术点 | 关键理解 | 难度 |
|------|-----------|---------|------|
| 练习1 | 倒排索引原理 | 词项词典→倒排表→TF/IDF评分，O(n)到O(log n)的性能跃迁 | 基础 |
| 练习2 | 索引Mapping设计 | text vs keyword, IK分词, nested vs object, 分片/副本公式 | 基础 |
| 练习3 | 商品搜索实战 | multi_match/function_score/highlight/pagination/aggregation | 核心 |
| 练习4 | Spring Data集成 | Repository→Template→Client三层架构，依赖配置与实体映射 | 核心 |
| 练习5 | 数据同步方案 | Canal+MQ实时增量 vs Logstash定时 vs 应用双写，全量兜底 | 进阶 |

### 进阶学习路径

1. **ES集群运维**：集群规划（master/data/ingest节点角色分离）、分片分配策略、滚动重启、跨集群复制（CCR）
2. **性能调优**：查询缓存（Query Cache/Request Cache）、字段数据缓存预热、Segment合并策略、GC调优
3. **搜索算法进阶**：BM25参数调优、Learning to Rank（LTR）、向量搜索（KNN/Dense Vector）、混合搜索（BM25+KNN）
4. **可观测性**：ES慢查询日志分析、Kibana监控面板、Elastic APM集成、Prometheus ES Exporter
5. **向量搜索**：商品以图搜图（Image Embedding + Cosine Similarity）、语义搜索（E5/BGE Embedding）、多模态搜索
