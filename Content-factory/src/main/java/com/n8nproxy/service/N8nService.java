package com.n8nproxy.service;

import com.n8nproxy.dto.MessageRequest;
import com.n8nproxy.dto.N8nResponse;
import com.n8nproxy.model.Prompt;
import com.n8nproxy.model.PromptRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.net.ssl.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;

@Service
public class N8nService {

    private final String timewebApiUrl;
    private final String timewebApiKey;
    private final PromptRepository promptRepository;

    public N8nService(
            @Value("${timeweb.api.url}") String timewebApiUrl,
            @Value("${timeweb.api.key}") String timewebApiKey,
            PromptRepository promptRepository) {
        this.timewebApiUrl = timewebApiUrl;
        this.timewebApiKey = timewebApiKey;
        this.promptRepository = promptRepository;
        disableSSLVerification();
    }

    private void disableSSLVerification() {
        try {
            TrustManager[] trustAllCerts = new TrustManager[]{
                    new X509TrustManager() {
                        public X509Certificate[] getAcceptedIssuers() { return null; }
                        public void checkClientTrusted(X509Certificate[] certs, String authType) { }
                        public void checkServerTrusted(X509Certificate[] certs, String authType) { }
                    }
            };
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, trustAllCerts, new SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());
            HttpsURLConnection.setDefaultHostnameVerifier((hostname, session) -> true);
            System.out.println("=== SSL проверка отключена ===");
        } catch (Exception e) {
            System.err.println("Ошибка SSL: " + e.getMessage());
        }
    }

    public N8nResponse sendMessageToN8n(MessageRequest request) {
        System.out.println("=== ОТПРАВКА ЗАПРОСА В TIMEWEB CLOUD AI ===");
        System.out.println("URL: " + timewebApiUrl);
        System.out.println("Сообщение: " + request.getMessage());

        Prompt prompt = new Prompt(request.getMessage());
        prompt = promptRepository.save(prompt);
        HttpURLConnection conn = null;

        try {
            // Формируем JSON для API Timeweb Cloud (совместим с OpenAI форматом)
            String jsonInput = buildJsonRequest(request.getMessage());
            System.out.println("Отправляем JSON: " + jsonInput);

            URL url = new URL(timewebApiUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + timewebApiKey);
            conn.setDoOutput(true);
            conn.setConnectTimeout(60000);  // 60 секунд на подключение
            conn.setReadTimeout(180000);    // 180 секунд (3 минуты) на чтение ответа
            conn.setInstanceFollowRedirects(true);

            try (OutputStream os = conn.getOutputStream()) {
                byte[] input = jsonInput.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
                os.flush();
            }

            int responseCode = conn.getResponseCode();
            System.out.println("Код ответа: " + responseCode);

            InputStream inputStream = (responseCode >= 200 && responseCode < 300) ?
                    conn.getInputStream() : conn.getErrorStream();

            String responseBody = "";
            if (inputStream != null) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
                    StringBuilder response = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        response.append(line);
                    }
                    responseBody = response.toString();
                }
                System.out.println("Получено символов: " + responseBody.length());
                System.out.println("Текст ответа: " + responseBody);
            }

            // Извлекаем сообщение из ответа AI
            String aiMessage = extractAiMessage(responseBody);

            prompt.setResponse(aiMessage);
            promptRepository.save(prompt);

            N8nResponse response = new N8nResponse();
            response.setMessage(aiMessage);
            return response;

        } catch (java.net.SocketTimeoutException e) {
            System.err.println("ТАЙМАУТ: " + e.getMessage());
            prompt.setResponse("Таймаут: API отвечает слишком долго");
            promptRepository.save(prompt);
            N8nResponse errorResponse = new N8nResponse();
            errorResponse.setMessage("Извините, запрос слишком сложный. Пожалуйста, попробуйте задать более простой вопрос.");
            return errorResponse;
        } catch (Exception e) {
            e.printStackTrace();
            prompt.setResponse("Ошибка: " + e.getMessage());
            promptRepository.save(prompt);
            N8nResponse errorResponse = new N8nResponse();
            errorResponse.setMessage("Ошибка: " + e.getMessage());
            return errorResponse;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String buildJsonRequest(String message) {
        // Экранируем сообщение
        String escapedMessage = escapeJson(message);

        return String.format(
                "{" +
                        "\"model\": \"deepseek/deepseek-reasoner\"," +
                        "\"messages\": [" +
                        "{" +
                        "\"role\": \"user\"," +
                        "\"content\": \"%s\"" +
                        "}" +
                        "]," +
                        "\"temperature\": 0.7" +
                        "}",
                escapedMessage
        );
    }

    private String extractAiMessage(String responseBody) {
        if (responseBody == null || responseBody.isEmpty()) {
            return "Нет ответа от сервера";
        }

        try {
            // Парсим JSON ответ от Timeweb Cloud
            // Ищем поле "content" в message
            int contentIndex = responseBody.indexOf("\"content\"");
            if (contentIndex == -1) {
                // Если нет content, ищем reasoning_content
                contentIndex = responseBody.indexOf("\"reasoning_content\"");
            }

            if (contentIndex != -1) {
                int colonIndex = responseBody.indexOf(":", contentIndex);
                int quoteStart = responseBody.indexOf("\"", colonIndex);
                int quoteEnd = responseBody.indexOf("\"", quoteStart + 1);

                if (quoteStart != -1 && quoteEnd != -1) {
                    String content = responseBody.substring(quoteStart + 1, quoteEnd);
                    // Декодируем экранированные символы
                    return unescapeJson(content);
                }
            }

            // Если не нашли content, пробуем найти choices[0].message.content
            int choicesIndex = responseBody.indexOf("\"choices\"");
            if (choicesIndex != -1) {
                int messageIndex = responseBody.indexOf("\"message\"", choicesIndex);
                if (messageIndex != -1) {
                    int contentIndex2 = responseBody.indexOf("\"content\"", messageIndex);
                    if (contentIndex2 != -1) {
                        int colonIndex = responseBody.indexOf(":", contentIndex2);
                        int quoteStart = responseBody.indexOf("\"", colonIndex);
                        int quoteEnd = responseBody.indexOf("\"", quoteStart + 1);
                        if (quoteStart != -1 && quoteEnd != -1) {
                            return unescapeJson(responseBody.substring(quoteStart + 1, quoteEnd));
                        }
                    }
                }
            }

        } catch (Exception e) {
            System.err.println("Ошибка парсинга ответа: " + e.getMessage());
        }

        // Если не удалось распарсить, возвращаем часть ответа для отладки
        int maxLength = Math.min(500, responseBody.length());
        return "Не удалось извлечь ответ. Получено: " + responseBody.substring(0, maxLength);
    }

    private String escapeJson(String text) {
        if (text == null) return "";
        return text
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private String unescapeJson(String text) {
        if (text == null) return "";
        return text
                .replace("\\n", "\n")
                .replace("\\r", "\r")
                .replace("\\t", "\t")
                .replace("\\\"", "\"")
                .replace("\\\\", "\\");
    }
}