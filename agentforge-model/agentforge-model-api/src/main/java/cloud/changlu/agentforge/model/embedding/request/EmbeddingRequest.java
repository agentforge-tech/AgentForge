package cloud.changlu.agentforge.model.embedding.request;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Provider-neutral embedding request.
 *
 * @author changlu
 * @since 2026-12-27
 */
public final class EmbeddingRequest {

    private final List<String> texts;
    private final String modelName;
    private final Integer dimensions;

    private EmbeddingRequest(Builder builder) {
        this.texts =
                builder.texts == null
                        ? Collections.<String>emptyList()
                        : Collections.unmodifiableList(new ArrayList<String>(builder.texts));
        this.modelName = builder.modelName;
        this.dimensions = builder.dimensions;
    }

    public static Builder builder() {
        return new Builder();
    }

    public List<String> getTexts() {
        return texts;
    }

    public String getModelName() {
        return modelName;
    }

    public Integer getDimensions() {
        return dimensions;
    }

    public static final class Builder {
        private List<String> texts;
        private String modelName;
        private Integer dimensions;

        private Builder() {}

        public Builder texts(List<String> texts) {
            this.texts = texts;
            return this;
        }

        public Builder text(String text) {
            List<String> list = new ArrayList<String>();
            if (text != null) {
                list.add(text);
            }
            this.texts = list;
            return this;
        }

        public Builder modelName(String modelName) {
            this.modelName = modelName;
            return this;
        }

        public Builder dimensions(Integer dimensions) {
            this.dimensions = dimensions;
            return this;
        }

        public EmbeddingRequest build() {
            return new EmbeddingRequest(this);
        }
    }
}
