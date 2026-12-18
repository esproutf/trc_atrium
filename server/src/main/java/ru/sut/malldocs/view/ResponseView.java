package ru.sut.malldocs.view;

import ru.sut.malldocs.model.DocumentRecord;
import ru.sut.malldocs.model.DocumentVersion;
import ru.sut.malldocs.model.ModelException;
import ru.sut.malldocs.model.User;
import ru.sut.malldocs.service.FileStorageService;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ResponseView {

    public void sendRawTcp(OutputStream out, ApiResponse response) throws IOException {
        byte[] payload = (JsonView.toJson(response) + "\n").getBytes(StandardCharsets.UTF_8);
        out.write(payload);
        out.flush();
    }

    public void sendHttpResponse(OutputStream out, int statusCode, String contentType, byte[] bodyBytes) throws IOException {
        String statusText = switch (statusCode) {
            case 200 -> "OK";
            case 204 -> "No Content";
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 409 -> "Conflict";
            case 413 -> "Payload Too Large";
            default -> "Internal Server Error";
        };

        StringBuilder header = new StringBuilder();
        header.append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n");
        header.append("Content-Type: ").append(contentType).append("\r\n");
        header.append("Content-Length: ").append(bodyBytes != null ? bodyBytes.length : 0).append("\r\n");
        header.append("Access-Control-Allow-Origin: *\r\n");
        header.append("Access-Control-Allow-Methods: POST, GET, OPTIONS\r\n");
        header.append("Access-Control-Allow-Headers: Content-Type, Authorization\r\n");
        header.append("Access-Control-Allow-Private-Network: true\r\n");
        header.append("Connection: close\r\n\r\n");

        out.write(header.toString().getBytes(StandardCharsets.UTF_8));
        if (bodyBytes != null && bodyBytes.length > 0) {
            out.write(bodyBytes);
        }
        out.flush();
    }

    public void sendHttpJson(OutputStream out, ApiResponse response) throws IOException {
        byte[] body = JsonView.toJson(response).getBytes(StandardCharsets.UTF_8);
        sendHttpResponse(out, response.getCode(), "application/json; charset=UTF-8", body);
    }

    public void sendNoContent(OutputStream out) throws IOException {
        sendHttpResponse(out, 204, "text/plain; charset=UTF-8", new byte[0]);
    }

    public void sendStaticFile(OutputStream out, String contentType, byte[] content) throws IOException {
        sendHttpResponse(out, 200, contentType, content);
    }

    public void sendErrorResponse(OutputStream out, boolean isHttp, int code, String message) throws IOException {
        ApiResponse response = ApiResponse.error(code, message);
        if (isHttp) {
            sendHttpJson(out, response);
        } else {
            sendRawTcp(out, response);
        }
    }

    public void sendErrorResponse(OutputStream out, boolean isHttp, ModelException ex) throws IOException {
        ApiResponse response = sendError(ex);
        if (isHttp) {
            sendHttpJson(out, response);
        } else {
            sendRawTcp(out, response);
        }
    }

    public ApiResponse ok(Object data) {
        return ApiResponse.ok(data);
    }

    public ApiResponse ok(String message, Object data) {
        return ApiResponse.ok(message, data);
    }

    public ApiResponse sendPing(long maxUploadBytes) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("server", "MallDocs TCP/JSON Server");
        info.put("status", "READY");
        info.put("maxUploadBytes", maxUploadBytes);
        return ApiResponse.ok("Сервер доступен", info);
    }

    public ApiResponse sendLogin(String token, User user, long maxUploadBytes) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("token", token);
        payload.put("user", UserView.fromModel(user));
        payload.put("maxUploadBytes", maxUploadBytes);
        return ApiResponse.ok("Авторизация выполнена", payload);
    }

    public ApiResponse sendUser(User user) {
        return ApiResponse.ok(UserView.fromModel(user));
    }

    public ApiResponse sendUser(String message, User user) {
        return ApiResponse.ok(message, UserView.fromModel(user));
    }

    public ApiResponse sendUsers(List<User> users) {
        List<UserView> list = users.stream().map(UserView::fromModel).toList();
        return ApiResponse.ok(list);
    }

    public ApiResponse sendCsvFile(String message, String fileName, String csvContent) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("fileName", fileName);
        data.put("csvContent", csvContent);
        return ApiResponse.ok(message, data);
    }

    public ApiResponse sendUploadInit(String uploadId, int totalChunks) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("uploadId", uploadId);
        resp.put("totalChunks", totalChunks);
        return ApiResponse.ok("Сессия порционной загрузки открыта", resp);
    }

    public ApiResponse sendUploadChunk(String uploadId, int chunkIndex, int receivedChunks) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("uploadId", uploadId);
        resp.put("chunkIndex", chunkIndex);
        resp.put("receivedChunks", receivedChunks);
        return ApiResponse.ok("Блок файла принят", resp);
    }

    public ApiResponse sendDownloadChunk(DocumentRecord doc, DocumentVersion ver, FileStorageService.DownloadChunkResult chunk) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("documentId", doc.getId());
        resp.put("versionNumber", ver.getVersionNumber());
        resp.put("fileName", ver.getFileName());
        resp.put("mimeType", doc.getMimeType());
        resp.put("chunkBase64", chunk.chunkBase64);
        resp.put("chunkSize", chunk.chunkSize);
        resp.put("offset", chunk.offset);
        resp.put("totalSize", chunk.totalSize);
        resp.put("hasMore", chunk.hasMore);
        return ApiResponse.ok(resp);
    }

    public ApiResponse sendError(ModelException ex) {
        int code = switch (ex.getReason()) {
            case BAD_REQUEST -> 400;
            case UNAUTHORIZED -> 401;
            case FORBIDDEN -> 403;
            case NOT_FOUND -> 404;
            case CONFLICT, OPTIMISTIC_LOCK -> 409;
            case STORAGE_ERROR, DATABASE_ERROR -> 500;
        };
        return ApiResponse.error(code, ex.getDetail());
    }

    public ApiResponse sendError(int code, String message) {
        return ApiResponse.error(code, message);
    }
}