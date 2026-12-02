package code.java.service.subservice;

import code.java.model.BreachRecord;
import code.java.model.SubServiceResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Service con chuyên gọi Hudson Rock Cavalier OSINT API (miễn phí)
 * để kiểm tra xem email có từng bị đánh cắp từ máy tính nhiễm mã độc Infostealer hay không.
 */
public class HudsonRockService {
    private static final String USER_AGENT = "BreachChecker/2.1";
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    public HudsonRockService(HttpClient httpClient, ObjectMapper mapper) {
        this.httpClient = httpClient;
        this.mapper = mapper;
    }

    /**
     * Gọi API search-by-email của Hudson Rock và map danh sách máy nhiễm (stealers) sang BreachRecord.
     */
    public SubServiceResult checkEmail(String email) {
        List<BreachRecord> list = new ArrayList<>();
        try {
            String url = "https://cavalier.hudsonrock.com/api/json/v2/osint-tools/search-by-email?email="
                    + URLEncoder.encode(email, StandardCharsets.UTF_8);
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("User-Agent", USER_AGENT)
                    .GET().build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return new SubServiceResult("Hudson Rock", false, "HTTP " + resp.statusCode(), list);
            }

            JsonNode stealers = mapper.readTree(resp.body()).path("stealers");
            if (stealers.isArray() && !stealers.isEmpty()) {
                for (JsonNode item : stealers) {
                    String rawDate = getText(item, "date_compromised", "Không rõ");
                    String breachDate = rawDate.length() >= 10 ? rawDate.substring(0, 10) : rawDate;
                    String computerName = getText(item, "computer_name", "Không rõ");
                    String os = getText(item, "operating_system", "Không rõ");
                    String ip = getText(item, "ip", "Không rõ");
                    String malwarePath = getText(item, "malware_path", "Không rõ");

                    long corpServices = item.path("total_corporate_services").asLong(0);
                    long userServices = item.path("total_user_services").asLong(0);
                    long totalServices = corpServices + userServices;

                    String desc = String.format(
                            "CẢNH BÁO INFOSTEALER: Email bị trích xuất từ thiết bị nhiễm mã độc đánh cắp thông tin.\n" +
                                    "• Tên máy: %s | Hệ điều hành: %s\n" +
                                    "• IP ghi nhận: %s\n" +
                                    "• Đường dẫn mã độc: %s\n" +
                                    "• Tổng dịch vụ bị ảnh hưởng trên máy: %d (Cá nhân: %d, Doanh nghiệp: %d)",
                            computerName, os, ip, malwarePath, totalServices, userServices, corpServices
                    );

                    list.add(BreachRecord.builder()
                            .targetEmail(email)
                            .breachName("Infostealer (" + computerName + ")")
                            .domain("Thiết bị nhiễm mã độc")
                            .breachDate(breachDate)
                            .exposedRecords(totalServices)
                            .passwordRisk(evaluatePasswordRisk(corpServices, userServices))
                            .industry("Mã độc đánh cắp dữ liệu")
                            .exposedData("Email, Mật khẩu trình duyệt, Cookie phiên đăng nhập")
                            .description(desc)
                            .apiSource("HudsonRock")
                            .build());
                }
            }
            return new SubServiceResult("Hudson Rock", true, null, list);
        } catch (Exception e) {
            return new SubServiceResult("Hudson Rock", false, "Lỗi kết nối", list);
        }
    }

    /**
     * Phân cấp mức độ rủi ro mật khẩu dựa trên loại dịch vụ bị đánh cắp trên máy nhiễm mã độc.
     */
    private String evaluatePasswordRisk(long corpServices, long userServices) {
        if (corpServices > 0) {
            return "Cực kỳ cao (Lộ tài khoản doanh nghiệp)";
        } else if (userServices > 0) {
            return "Rất cao (Infostealer - Chữ thô)";
        }
        return "Cao (Infostealer)";
    }

    private String getText(JsonNode node, String field, String fallback) {
        JsonNode val = node.get(field);
        return (val != null && !val.isNull() && !val.asText().isBlank()) ? val.asText() : fallback;
    }
}