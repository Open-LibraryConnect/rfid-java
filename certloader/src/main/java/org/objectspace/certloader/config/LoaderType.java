package org.objectspace.certloader.config;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonValue;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import java.io.IOException;

/**
 * Supported certificate loader backend types.
 */
@JsonDeserialize(using = LoaderType.LoaderTypeDeserializer.class)
public enum LoaderType {
    @JsonProperty("minivault")
    MINIVAULT("minivault"),

    @JsonProperty("file")
    FILE("file"),

    @JsonProperty("env")
    ENV("env"),

    @JsonProperty("dev")
    DEV("dev");

    private final String value;

    LoaderType(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static LoaderType fromString(String text) {
        if (text == null || text.isBlank()) {
            return MINIVAULT;
        }
        String normalized = text.trim().toLowerCase();
        for (LoaderType type : values()) {
            if (type.value.equalsIgnoreCase(normalized) || type.name().equalsIgnoreCase(normalized)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown LoaderType: " + text);
    }

    public static class LoaderTypeDeserializer extends JsonDeserializer<LoaderType> {
        @Override
        public LoaderType deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            String text = p.getValueAsString();
            return LoaderType.fromString(text);
        }
    }
}