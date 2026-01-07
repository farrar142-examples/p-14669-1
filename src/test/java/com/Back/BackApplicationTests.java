package com.Back;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.synonyms.GetSynonymResponse;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class BackApplicationTests {
    @Autowired
    ElasticsearchClient elasticsearchClient;
    final String SYNONYM_SET_ID = "custom_synonyms";

    @AfterEach
    void setup() throws IOException {
        // Clean up any existing synonym set before each test
        try {
            elasticsearchClient.synonyms().deleteSynonym(
                    builder -> builder.id(SYNONYM_SET_ID)
            );
        } catch (ElasticsearchException e) {
            if (e.status() != 404) {
                throw e; // rethrow if it's not a "not found" error
            }
        }
    }

    @Test
    @DisplayName("동의어 API 테스트 - 규칙 추가, 수정, 삭제")
    void t1() throws IOException {

        // 1. Create Synonym Set (replace if exists)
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

        // 3. Add a new synonym rule using putSynonymRule (adds one rule)
        elasticsearchClient.synonyms().putSynonymRule(
                builder -> builder.setId(SYNONYM_SET_ID).ruleId("default-3").synonyms("slow, sluggish")
        );

        // 4. Verify count == 3 after adding rule
        getResp = elasticsearchClient.synonyms().getSynonym(
                builder -> builder.id(SYNONYM_SET_ID)
        );
        assertEquals(3, getResp.count(), "Synonym set should have 3 rules after adding one");

        // 5. Update existing rule (default-1) by calling putSynonymRule with same rule id
        elasticsearchClient.synonyms().putSynonymRule(
                builder -> builder.setId(SYNONYM_SET_ID).ruleId("default-1").synonyms("quick, rapid")
        );

        // 6. Retrieve and validate that default-1 synonyms were updated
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
        assertTrue(foundUpdated, "Updated rule 'default-1' should be present in the synonym set");

        // 7. Delete the synonym set
        elasticsearchClient.synonyms().deleteSynonym(
                builder -> builder.id(SYNONYM_SET_ID)
        );

        // 8. Verify deletion - getSynonym should throw exception for non-existent set
        ElasticsearchException ex = assertThrows(ElasticsearchException.class, () -> {
            elasticsearchClient.synonyms().getSynonym(
                    builder -> builder.id(SYNONYM_SET_ID)
            );
        });
        assertEquals(404, ex.status(), "Deleted synonym set should return 404");
    }
}
