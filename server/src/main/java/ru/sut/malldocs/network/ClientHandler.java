package ru.sut.malldocs.network;

import ru.sut.malldocs.controller.CommandRouter;
import ru.sut.malldocs.model.ModelException;
import ru.sut.malldocs.util.ServerEventListener;
import ru.sut.malldocs.view.ApiRequest;
import ru.sut.malldocs.view.ApiResponse;
import ru.sut.malldocs.view.JsonView;
import ru.sut.malldocs.view.ResponseView;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class ClientHandler implements Runnable {
    private static final int MAX_HEADER_LINE_BYTES = 64 * 1024;
    private static final Set<String> ALLOWED_STATIC_EXT = Set.of(".html", ".css", ".js", ".mjs", ".svg", ".png", ".ico");
    private static final String OVERSIZED_MARKER = new String("__OVERSIZED__");

    private final Socket socket;
    private final CommandRouter router;
    private final ResponseView responseView;
    private final Path frontendDir;
    private final int maxBodyBytes;
    private final ServerEventListener listener;

    public ClientHandler(Socket socket, CommandRouter router, ResponseView responseView, Path frontendDir, int maxBodyBytes, ServerEventListener listener) {
        this.socket = socket;
        this.router = router;
        this.responseView = responseView != null ? responseView : new ResponseView();
        this.frontendDir = frontendDir != null ? frontendDir.toAbsolutePath().normalize() : null;
        this.maxBodyBytes = Math.max(1024 * 1024, maxBodyBytes);
        this.listener = listener != null ? listener : ServerEventListener.NOOP;
    }

    @Override
    public void run() {
        String clientIp = socket.getInetAddress().getHostAddress();
        try (Socket s = socket;
             BufferedInputStream in = new BufferedInputStream(s.getInputStream());
             OutputStream out = s.getOutputStream()) {

            s.setSoTimeout(30000);
            String firstLine = readLine(in, maxBodyBytes);
            if (firstLine == null) {
                return;
            }
            if (firstLine == OVERSIZED_MARKER) {
                responseView.sendErrorResponse(out, true, 413, "Превышен максимальный размер строки запроса");
                return;
            }
            if (firstLine.isBlank()) {
                return;
            }

            if (firstLine.trim().startsWith("{")) {
                handleRawTcpJson(firstLine.trim(), out, clientIp);
            } else {
                handleHttpJson(firstLine, in, out, clientIp);
            }
        } catch (IOException ex) {
            listener.onWarn("ClientHandler", "Разрыв соединения с " + clientIp + ": " + ex.getMessage());
        }
    }

    private void handleRawTcpJson(String jsonLine, OutputStream out, String clientIp) throws IOException {
        ApiResponse response;
        try {
            ApiRequest req = JsonView.parseRequest(jsonLine);
            response = router.dispatch(req, clientIp);
        } catch (ModelException ex) {
            response = responseView.sendError(ex);
        } catch (Exception ex) {
            response = responseView.sendError(400, "Ошибка разбора запроса: " + ex.getMessage());
        }
        responseView.sendRawTcp(out, response);
    }

    private void handleHttpJson(String requestLine, BufferedInputStream in, OutputStream out, String clientIp) throws IOException {
        String[] parts = requestLine.split(" ");
        String method = parts.length > 0 ? parts[0].toUpperCase() : "GET";
        String path = parts.length > 1 ? parts[1] : "/";

        Map<String, String> headers = new HashMap<>();
        String line;
        while ((line = readLine(in, MAX_HEADER_LINE_BYTES)) != null && !line.isEmpty()) {
            if (line == OVERSIZED_MARKER) {
                responseView.sendErrorResponse(out, true, 413, "Превышен размер заголовка запроса");
                return;
            }
            int colon = line.indexOf(':');
            if (colon > 0) {
                headers.put(line.substring(0, colon).trim().toLowerCase(), line.substring(colon + 1).trim());
            }
        }

        if ("OPTIONS".equals(method)) {
            responseView.sendNoContent(out);
            return;
        }

        if ("GET".equals(method)) {
            String cleanPath = path.split("\\?")[0];
            if (cleanPath.startsWith("/health")) {
                ApiResponse pingResp = router.dispatch(createPingRequest(), clientIp);
                responseView.sendHttpJson(out, pingResp);
                return;
            }
            if (tryServeStaticFile(cleanPath, out)) {
                return;
            }
            responseView.sendHttpJson(out, responseView.sendError(404, "Ресурс не найден"));
            return;
        }

        if (!"POST".equals(method)) {
            responseView.sendHttpJson(out, responseView.sendError(405, "Метод " + method + " не поддерживается"));
            return;
        }

        int contentLength = 0;
        if (headers.containsKey("content-length")) {
            try {
                long parsed = Long.parseLong(headers.get("content-length"));
                if (parsed < 0) {
                    responseView.sendErrorResponse(out, true, 400, "Некорректный заголовок Content-Length");
                    return;
                }
                if (parsed > maxBodyBytes) {
                    responseView.sendErrorResponse(out, true, 413, "Превышен максимальный размер тела запроса");
                    return;
                }
                contentLength = (int) parsed;
            } catch (NumberFormatException ex) {
                responseView.sendErrorResponse(out, true, 400, "Некорректный заголовок Content-Length");
                return;
            }
        }

        String body = "";
        if (contentLength > 0) {
            byte[] bodyBytes = in.readNBytes(contentLength);
            if (bodyBytes.length < contentLength) {
                responseView.sendErrorResponse(out, true, 400, "Тело запроса передано не полностью");
                return;
            }
            body = new String(bodyBytes, StandardCharsets.UTF_8);
        }

        ApiResponse response;
        try {
            ApiRequest req = JsonView.parseRequest(body);
            response = router.dispatch(req, clientIp);
        } catch (ModelException ex) {
            response = responseView.sendError(ex);
        } catch (Exception ex) {
            response = responseView.sendError(400, "Некорректное JSON-сообщение: " + ex.getMessage());
        }

        responseView.sendHttpJson(out, response);
    }

    private boolean tryServeStaticFile(String cleanPath, OutputStream out) throws IOException {
        if (frontendDir == null || !Files.isDirectory(frontendDir)) {
            return false;
        }
        String rel = ("/".equals(cleanPath) || cleanPath.isBlank()) ? "index.html" : cleanPath.replaceFirst("^/+", "");
        String lower = rel.toLowerCase();
        if (rel.contains("..") || rel.startsWith(".") || lower.startsWith("storage/") || lower.startsWith("target/") || lower.startsWith("src/")) {
            return false;
        }
        boolean allowed = ALLOWED_STATIC_EXT.stream().anyMatch(lower::endsWith);
        if (!allowed) {
            return false;
        }
        Path target = frontendDir.resolve(rel).normalize();
        if (!target.startsWith(frontendDir) || !Files.isRegularFile(target)) {
            return false;
        }
        String contentType = detectContentType(lower);
        byte[] content = Files.readAllBytes(target);
        responseView.sendStaticFile(out, contentType, content);
        return true;
    }

    private String detectContentType(String lowerPath) {
        if (lowerPath.endsWith(".html")) return "text/html; charset=UTF-8";
        if (lowerPath.endsWith(".css")) return "text/css; charset=UTF-8";
        if (lowerPath.endsWith(".js") || lowerPath.endsWith(".mjs")) return "application/javascript; charset=UTF-8";
        if (lowerPath.endsWith(".svg")) return "image/svg+xml";
        if (lowerPath.endsWith(".png")) return "image/png";
        if (lowerPath.endsWith(".ico")) return "image/x-icon";
        return "application/octet-stream";
    }

    private String readLine(BufferedInputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') {
                break;
            }
            if (b != '\r') {
                if (buffer.size() >= maxBytes) {
                    return OVERSIZED_MARKER;
                }
                buffer.write(b);
            }
        }
        if (b == -1 && buffer.size() == 0) {
            return null;
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private ApiRequest createPingRequest() {
        ApiRequest req = new ApiRequest();
        req.setCommand("PING");
        return req;
    }
}