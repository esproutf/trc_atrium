package ru.sut.malldocs.view;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import ru.sut.malldocs.model.ModelException;

public final class JsonView {
    private static final Gson GSON = new GsonBuilder()
            .serializeNulls()
            .create();

    private static final Gson PRETTY_GSON = new GsonBuilder()
            .serializeNulls()
            .setPrettyPrinting()
            .create();

    private JsonView() {
    }

    public static ApiRequest parseRequest(String json) throws ModelException {
        if (json == null || json.isBlank()) {
            throw new ModelException(ModelException.Reason.BAD_REQUEST, "Пустое тело запроса");
        }
        try {
            ApiRequest request = GSON.fromJson(json, ApiRequest.class);
            if (request == null || request.getCommand() == null || request.getCommand().isBlank()) {
                throw new ModelException(ModelException.Reason.BAD_REQUEST, "В запросе отсутствует обязательное поле command");
            }
            return request;
        } catch (JsonSyntaxException ex) {
            throw new ModelException(ModelException.Reason.BAD_REQUEST, "Некорректный формат JSON: " + ex.getMessage());
        }
    }

    public static String toJson(Object value) {
        return GSON.toJson(value);
    }

    public static String toPrettyJson(Object value) {
        return PRETTY_GSON.toJson(value);
    }

    public static Gson gson() {
        return GSON;
    }
}