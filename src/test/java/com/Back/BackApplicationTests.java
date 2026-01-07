package com.Back;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.synonyms.GetSynonymResponse;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.Back.product.Product;
import com.Back.product.ProductRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.Criteria;
import org.springframework.data.elasticsearch.core.query.CriteriaQuery;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class BackApplicationTests {
    @Autowired
    ElasticsearchClient elasticsearchClient;

    @Autowired
    ProductRepository productRepository;

    @Autowired
    ElasticsearchOperations elasticsearchOperations;

    final String SYNONYM_SET_ID = "custom_synonyms";
    final String PRODUCT_SYNONYM_SET_ID = "product_synonyms";

    @AfterEach
    void cleanup() throws IOException {
        // Clean up test synonym set
        try {
            elasticsearchClient.synonyms().deleteSynonym(
                    builder -> builder.id(SYNONYM_SET_ID)
            );
        } catch (ElasticsearchException e) {
            if (e.status() != 404) {
                throw e;
            }
        }
        // Clean up products
        productRepository.deleteAll();
    }

    @Test
    @DisplayName("동의어 API 테스트 - 규칙 추가, 수정, 삭제")
    void t1() throws IOException {
        // 1. Create Synonym Set
        elasticsearchClient.synonyms().putSynonym(
                builder -> builder.id(SYNONYM_SET_ID).synonymsSet(
                        synonym -> synonym.id("default-1").synonyms("quick, fast")
                ).synonymsSet(
                        synonym -> synonym.id("default-2").synonyms("jumps, leaps")
                )
        );

        // 2. Verify initial count == 2
        GetSynonymResponse getResp = elasticsearchClient.synonyms().getSynonym(
                builder -> builder.id(SYNONYM_SET_ID)
        );
        assertEquals(2, getResp.count(), "Initial synonym set should have 2 rules");

        // 3. Add a new synonym rule
        elasticsearchClient.synonyms().putSynonymRule(
                builder -> builder.setId(SYNONYM_SET_ID).ruleId("default-3").synonyms("slow, sluggish")
        );

        // 4. Verify count == 3
        getResp = elasticsearchClient.synonyms().getSynonym(
                builder -> builder.id(SYNONYM_SET_ID)
        );
        assertEquals(3, getResp.count(), "Synonym set should have 3 rules after adding one");

        // 5. Update existing rule
        elasticsearchClient.synonyms().putSynonymRule(
                builder -> builder.setId(SYNONYM_SET_ID).ruleId("default-1").synonyms("quick, rapid")
        );

        // 6. Validate update
        getResp = elasticsearchClient.synonyms().getSynonym(
                builder -> builder.id(SYNONYM_SET_ID)
        );

        boolean foundUpdated = false;
        if (getResp.synonymsSet() != null) {
            for (var s : getResp.synonymsSet()) {
                if ("default-1".equals(s.id())) {
                    String synonymsText = s.synonyms();
                    assertTrue(synonymsText.contains("quick"), "Updated rule should contain 'quick'");
                    assertTrue(synonymsText.contains("rapid"), "Updated rule should contain 'rapid'");
                    assertFalse(synonymsText.contains("fast"), "Updated rule should not contain 'fast'");
                    foundUpdated = true;
                }
            }
        }
        assertTrue(foundUpdated, "Updated rule 'default-1' should be present");

        // 7. Delete synonym set
        elasticsearchClient.synonyms().deleteSynonym(
                builder -> builder.id(SYNONYM_SET_ID)
        );

        // 8. Verify deletion
        ElasticsearchException ex = assertThrows(ElasticsearchException.class, () ->
                elasticsearchClient.synonyms().getSynonym(
                        builder -> builder.id(SYNONYM_SET_ID)
                )
        );
        assertEquals(404, ex.status(), "Deleted synonym set should return 404");
    }

    @Test
    @DisplayName("SynonymInitializer가 product_synonyms set을 자동 생성하는지 확인")
    void t2() throws IOException {
        // SynonymInitializer가 @PostConstruct로 실행되므로
        // 애플리케이션 시작 시 synonym set이 이미 생성되어 있어야 함
        GetSynonymResponse response = elasticsearchClient.synonyms().getSynonym(
                builder -> builder.id(PRODUCT_SYNONYM_SET_ID)
        );

        assertNotNull(response, "Synonym set should exist");
        assertTrue(response.count() > 0, "Synonym set should have rules");

        // 기본 동의어 규칙이 포함되어 있는지 확인
        boolean hasElectronicsRule = false;
        if (response.synonymsSet() != null) {
            for (var s : response.synonymsSet()) {
                if (s.id().startsWith("electronics")) {
                    hasElectronicsRule = true;
                    break;
                }
            }
        }
        assertTrue(hasElectronicsRule, "Should have electronics synonym rules");
    }

    @Test
    @DisplayName("동의어 검색 테스트 - laptop으로 notebook 제품 검색")
    void t3() {
        // Given: notebook 제품 저장
        Product product = Product.builder()
                .id("1")
                .name("Samsung Notebook Pro")
                .description("High performance notebook for professionals")
                .build();
        productRepository.save(product);

        // 인덱스 리프레시
        elasticsearchOperations.indexOps(Product.class).refresh();

        // When: laptop으로 검색 (동의어: laptop = notebook)
        CriteriaQuery query = new CriteriaQuery(
                new Criteria("name").matches("laptop")
        );
        SearchHits<Product> searchHits = elasticsearchOperations.search(query, Product.class);

        // Then: notebook 제품이 검색되어야 함
        assertTrue(searchHits.getTotalHits() > 0, "Should find notebook product when searching for 'laptop'");
        assertEquals("Samsung Notebook Pro", searchHits.getSearchHit(0).getContent().getName());
    }
}
