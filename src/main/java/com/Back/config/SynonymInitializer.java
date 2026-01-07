package com.Back.config;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 애플리케이션 시작 시 Elasticsearch synonym set을 초기화합니다.
 * Product 인덱스가 생성되기 전에 synonym set이 존재하는지 확인하고,
 * 없으면 기본 synonym set을 생성합니다.
 */
@Component
public class SynonymInitializer {

    private static final Logger log = LoggerFactory.getLogger(SynonymInitializer.class);
    private static final String PRODUCT_SYNONYM_SET_ID = "product_synonyms";

    private final ElasticsearchClient elasticsearchClient;

    public SynonymInitializer(ElasticsearchClient elasticsearchClient) {
        this.elasticsearchClient = elasticsearchClient;
    }

    @PostConstruct
    public void initializeSynonymSet() {
        try {
            if (!synonymSetExists()) {
                createDefaultSynonymSet();
                log.info("Default synonym set '{}' created successfully", PRODUCT_SYNONYM_SET_ID);
            } else {
                log.info("Synonym set '{}' already exists", PRODUCT_SYNONYM_SET_ID);
            }
        } catch (IOException e) {
            log.error("Failed to initialize synonym set: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to initialize synonym set", e);
        }
    }

    /**
     * synonym set이 존재하는지 확인합니다.
     */
    private boolean synonymSetExists() throws IOException {
        try {
            elasticsearchClient.synonyms().getSynonym(
                    builder -> builder.id(PRODUCT_SYNONYM_SET_ID)
            );
            return true;
        } catch (ElasticsearchException e) {
            if (e.status() == 404) {
                return false;
            }
            throw e;
        }
    }

    /**
     * 기본 synonym set을 생성합니다.
     * 제품 검색에 유용한 동의어들을 포함합니다.
     */
    private void createDefaultSynonymSet() throws IOException {
        elasticsearchClient.synonyms().putSynonym(builder -> builder
                .id(PRODUCT_SYNONYM_SET_ID)
                .synonymsSet(synonym -> synonym
                        .id("electronics-1")
                        .synonyms("laptop, notebook, 노트북, 랩탑"))
                .synonymsSet(synonym -> synonym
                        .id("electronics-2")
                        .synonyms("smartphone, mobile phone, cellphone, 스마트폰, 휴대폰"))
                .synonymsSet(synonym -> synonym
                        .id("electronics-3")
                        .synonyms("tv, television, 텔레비전, 티비"))
                .synonymsSet(synonym -> synonym
                        .id("size-1")
                        .synonyms("big, large, 큰, 대형"))
                .synonymsSet(synonym -> synonym
                        .id("size-2")
                        .synonyms("small, little, compact, 작은, 소형"))
                .synonymsSet(synonym -> synonym
                        .id("quality-1")
                        .synonyms("cheap, affordable, budget, 저렴한, 가성비"))
                .synonymsSet(synonym -> synonym
                        .id("quality-2")
                        .synonyms("premium, luxury, high-end, 프리미엄, 고급"))
        );
    }
}

