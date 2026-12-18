package com.newstrust.infrastructure.adapter.out.ai;

import com.newstrust.domain.model.Embedding;
import com.newstrust.domain.port.out.EmbeddingGeneratorPort;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

@Component
public class LangChainEmbeddingAdapter implements EmbeddingGeneratorPort {

    private final EmbeddingModel embeddingModel;

    public LangChainEmbeddingAdapter(EmbeddingModel embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    @Override
    public Embedding generate(String text) {
        float[] vector = embeddingModel.embed(text).content().vector();
        return new Embedding(vector);
    }
}
