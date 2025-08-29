package com.bfh;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SpringBootApplication
public class Main implements CommandLineRunner {

    public static void main(String[] args) {
        SpringApplication.run(Main.class, args);
    }

    @Override
    public void run(String... args) {
        // ======== 1) Fill YOUR details here (required by PDF) ========
        // IMPORTANT: last two digits of regNo decide which question (odd/even).
        final String NAME   = "YOUR NAME";
        final String REG_NO = "REG12347";   // <-- put YOUR regNo
        final String EMAIL  = "youremail@example.com";

        // ======== 2) Hit generateWebhook API ========
        RestTemplate http = new RestTemplate();
        String registerUrl = "https://bfhldevapigw.healthrx.co.in/hiring/generateWebhook/JAVA";

        Map<String, String> body = new LinkedHashMap<>();
        body.put("name", NAME);
        body.put("regNo", REG_NO);
        body.put("email", EMAIL);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, String>> request = new HttpEntity<>(body, headers);

        String webhookUrl;
        String accessToken;

        try {
            ResponseEntity<String> resp = http.exchange(registerUrl, HttpMethod.POST, request, String.class);
            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                throw new IllegalStateException("Registration call failed: " + resp.getStatusCode());
            }
            ObjectMapper om = new ObjectMapper();
            JsonNode json = om.readTree(resp.getBody());
            webhookUrl = json.path("webhook").asText();
            accessToken = json.path("accessToken").asText();

            if (webhookUrl == null || webhookUrl.isBlank() || accessToken == null || accessToken.isBlank()) {
                throw new IllegalStateException("Missing webhook/accessToken in response: " + resp.getBody());
            }

            System.out.println("✅ Webhook URL: " + webhookUrl);
            System.out.println("✅ AccessToken received.");
        } catch (Exception e) {
            System.err.println("❌ Error calling generateWebhook: " + e.getMessage());
            e.printStackTrace();
            return;
        }

        // ======== 3) Decide which SQL you must submit ========
        int lastTwo = lastTwoDigits(REG_NO);
        boolean isOdd = (lastTwo % 2) == 1;

        // TODO: Replace the two SQL strings below with your actual answers
        // after reading the Google Drive question assigned by your regNo.
        // (Odd -> Question 1 link, Even -> Question 2 link; see PDF.) 
        String SQL_FOR_QUESTION_1 = "SELECT 1; -- TODO paste your real SQL for Question 1";
        String SQL_FOR_QUESTION_2 = "SELECT 1; -- TODO paste your real SQL for Question 2";

        String finalQuery = isOdd ? SQL_FOR_QUESTION_1 : SQL_FOR_QUESTION_2;

        // Store locally as “result saved” requirement
        try {
            Path out = Path.of("target", "finalQuery.sql");
            Files.createDirectories(out.getParent());
            Files.writeString(out, finalQuery, StandardCharsets.UTF_8);
            System.out.println("📝 Saved finalQuery to " + out.toAbsolutePath());
        } catch (Exception e) {
            System.err.println("⚠️ Could not save finalQuery locally: " + e.getMessage());
        }

        // ======== 4) POST finalQuery to the webhook with JWT header ========
        Map<String, String> answer = new LinkedHashMap<>();
        answer.put("finalQuery", finalQuery);

        HttpHeaders ansHeaders = new HttpHeaders();
        ansHeaders.setContentType(MediaType.APPLICATION_JSON);
        // NOTE: PDF says header is literally Authorization: <accessToken> (no "Bearer ").
        ansHeaders.set("Authorization", accessToken);

        HttpEntity<Map<String, String>> answerReq = new HttpEntity<>(answer, ansHeaders);

        try {
            ResponseEntity<String> submitResp = http.exchange(webhookUrl, HttpMethod.POST, answerReq, String.class);
            System.out.println("📨 Submission HTTP " + submitResp.getStatusCodeValue());
            System.out.println("🔎 Response body: " + submitResp.getBody());
        } catch (RestClientException e) {
            System.err.println("❌ Error submitting finalQuery: " + e.getMessage());
            e.printStackTrace();
        }

        // Optional: exit the app after run
        System.exit(0);
    }

    /** Extract the last two digits from regNo safely. If fewer than 2 digits found, uses the available digits. */
    private static int lastTwoDigits(String regNo) {
        String digitsOnly = regNo == null ? "" : regNo.replaceAll("\\D+", "");
        if (digitsOnly.isEmpty()) return 0;
        String last2 = digitsOnly.length() >= 2
                ? digitsOnly.substring(digitsOnly.length() - 2)
                : digitsOnly;
        try {
            return Integer.parseInt(last2);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
