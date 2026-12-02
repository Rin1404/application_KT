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
import java.util.Locale;

/**
 * Service con gọi API của XposedOrNot để kiểm tra lịch sử rò rỉ dữ liệu của một địa chỉ email.
 */
public class XposedOrNotService {
    // User-Agent gửi kèm trong header để API nhận diện ứng dụng (tránh bị chặn bởi các bộ lọc bot mặc định)
    private static final String USER_AGENT = "KetxuTools-BreachChecker/2.1";

    // Dùng chung HttpClient và ObjectMapper được truyền từ Service tổng (BreachCheckService)
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    public XposedOrNotService(HttpClient httpClient, ObjectMapper mapper) {
        this.httpClient = httpClient;
        this.mapper = mapper;
    }

    /**
     * Gửi yêu cầu kiểm tra email lên XposedOrNot Breach Analytics API và trả về danh sách các vụ rò rỉ.
     */
    public SubServiceResult checkEmail(String email) {
        List<BreachRecord> list = new ArrayList<>();
        try {
            String url = "https://api.xposedornot.com/v1/breach-analytics?email="
                    + URLEncoder.encode(email, StandardCharsets.UTF_8);
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("User-Agent", USER_AGENT)
                    .GET().build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());

            // 404 ở XposedOrNot nghĩa là không có rò rỉ -> vẫn tính là gọi API thành công
            if (resp.statusCode() == 404) {
                return new SubServiceResult("XposedOrNot", true, null, list);
            }
            if (resp.statusCode() != 200) {
                return new SubServiceResult("XposedOrNot", false, "HTTP " + resp.statusCode(), list);
            }

            JsonNode details = mapper.readTree(resp.body())
                    .path("ExposedBreaches").path("breaches_details");

            if (details.isArray()) {
                for (JsonNode item : details) {
                    list.add(BreachRecord.builder()
                            .targetEmail(email)
                            .breachName(getText(item, "breach", "Không rõ"))
                            .domain(getText(item, "domain", "Không rõ"))
                            .breachDate(getText(item, "xposed_date", "Không rõ"))
                            .exposedRecords(getLong(item, "xposed_records"))
                            .passwordRisk(translatePasswordRisk(getText(item, "password_risk", "unknown")))
                            .industry(getText(item, "industry", "Không rõ"))
                            .exposedData(getText(item, "xposed_data", "Không rõ").replace(";", ", "))
                            .description(getText(item, "details", "Không có mô tả chi tiết."))
                            .apiSource("XposedOrNot")
                            .build());
                }
            }
            return new SubServiceResult("XposedOrNot", true, null, list);
        } catch (Exception e) {
            return new SubServiceResult("XposedOrNot", false, "Lỗi kết nối", list);
        }
    }

    private String translatePasswordRisk(String risk) {
        return switch (risk.toLowerCase(Locale.ROOT)) {
            case "plaintext" -> "Rất cao (Chữ thô)";
            case "easytocrack" -> "Cao (Dễ bẻ khóa)";
            case "hardtocrack" -> "Trung bình";
            case "unknown" -> "Không rõ";
            default -> risk;
        };
    }

    private String getText(JsonNode node, String field, String fallback) {
        JsonNode val = node.get(field);
        return (val != null && !val.isNull()) ? val.asText(fallback) : fallback;
    }

    private long getLong(JsonNode node, String field) {
        JsonNode val = node.get(field);
        if (val == null || val.isNull()) return 0;
        if (val.isNumber()) return val.asLong();
        try {
            return Long.parseLong(val.asText());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}