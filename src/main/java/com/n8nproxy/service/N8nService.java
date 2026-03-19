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

    private final String n8nWebhookUrl;
    private final PromptRepository promptRepository;

    public N8nService(
            @Value("${n8n.webhook.url}") String n8nWebhookUrl,
            PromptRepository promptRepository) {
        this.n8nWebhookUrl = n8nWebhookUrl;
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
        System.out.println("=== ОТПРАВКА В N8N ===");
        System.out.println("URL: " + n8nWebhookUrl);
        System.out.println("Сообщение: " + request.getMessage());

        Prompt prompt = new Prompt(request.getMessage());
        prompt = promptRepository.save(prompt);
        HttpURLConnection conn = null;

        try {
            String jsonInput = "{\"message\":\"" + request.getMessage() + "\"}";
            System.out.println("Отправляем JSON: " + jsonInput);

            URL url = new URL(n8nWebhookUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Accept", "application/json");
            conn.setDoOutput(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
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
                byte[] rawData = inputStream.readAllBytes();
                responseBody = new String(rawData, StandardCharsets.UTF_8);
                System.out.println("Получено байт: " + rawData.length);
                System.out.println("Текст ответа: " + responseBody);
            }

            prompt.setResponse(responseBody);
            promptRepository.save(prompt);

            N8nResponse response = new N8nResponse();
            response.setMessage(responseBody);
            return response;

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
}