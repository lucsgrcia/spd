package br.ufg.inf.comum;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/** Configuração única de serialização JSON usada por todos os módulos. */
public final class Json {

    private static final ObjectMapper MAPPER = novoMapper();

    private Json() {
    }

    /** Cria um ObjectMapper novo (cada módulo pode registrar módulos extras, ex.: ObjectId). */
    public static ObjectMapper novoMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }

    public static String escrever(Object objeto) {
        try {
            return MAPPER.writeValueAsString(objeto);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Falha ao serializar " + objeto, e);
        }
    }

    public static <T> T ler(String json, Class<T> tipo) throws JsonProcessingException {
        return MAPPER.readValue(json, tipo);
    }
}
