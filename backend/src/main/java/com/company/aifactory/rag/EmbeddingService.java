package com.company.aifactory.rag;

import com.company.aifactory.config.AppProperties;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Produces fixed-size embeddings. Gemini (through Spring AI) in normal mode; a deterministic
 * hashed bag-of-words vector in mock mode so that RAG works offline.
 */
@Service
public class EmbeddingService {

    private final ObjectProvider<EmbeddingModel> model;
    private final boolean mock;
    private final int dimensions;

    public EmbeddingService(ObjectProvider<EmbeddingModel> model, AppProperties properties) {
        this.model = model;
        this.mock = properties.llm().isMock() || properties.rag().localHash();
        this.dimensions = properties.rag().dimensions();
    }

    public float[] embed(String text) {
        float[] vector = mock ? hashed(text) : model.getObject().embed(text);
        return fit(vector);
    }

    public String model() {
        return mock ? "local-hash-embedding" : "provider-embedding";
    }

    /** Truncates (Matryoshka-style) or pads to the configured size, then L2-normalises. */
    private float[] fit(float[] v) {
        float[] out = new float[dimensions];
        System.arraycopy(v, 0, out, 0, Math.min(v.length, dimensions));
        double norm = 0;
        for (float x : out) norm += x * x;
        norm = Math.sqrt(norm);
        if (norm > 0) for (int i = 0; i < out.length; i++) out[i] = (float) (out[i] / norm);
        return out;
    }

    private float[] hashed(String text) {
        float[] v = new float[dimensions];
        String norm = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        String[] tokens = norm.split("[^a-z0-9]+");
        String previous = null;
        for (String t : tokens) {
            if (t.length() < 3) continue;
            add(v, t, 1.0f);
            if (t.length() > 5) add(v, t.substring(0, 5), 0.5f);
            if (previous != null) add(v, previous + "_" + t, 0.7f);
            previous = t;
        }
        return v;
    }

    private void add(float[] v, String token, float weight) {
        int h = token.hashCode();
        int index = Math.floorMod(h, dimensions);
        v[index] += ((h >>> 16) & 1) == 0 ? weight : -weight;
    }

    public static String toLiteral(float[] v) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }
}
