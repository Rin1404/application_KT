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
 * Service gọi LeakCheck Public API để kiểm tra lịch sử rò rỉ dữ liệu của một địa chỉ email.
 */
public class LeakCheckService {
    // User-Agent gửi kèm trong header để API nhận diện ứng dụng hợp lệ
    private static final String USER_AGENT = "KetxuTools-BreachChecker/2.1";

    // Dùng chung HttpClient và ObjectMapper từ Service tổng (BreachCheckService)
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    public LeakCheckService(HttpClient httpClient, ObjectMapper mapper) {
        this.httpClient = httpClient;
        this.mapper = mapper;
    }

    /**
     * Gửi yêu cầu kiểm tra email lên LeakCheck Public API và trả về danh sách các nguồn bị rò rỉ.
     */
    public SubServiceResult checkEmail(String email) {
        List<BreachRecord> list = new ArrayList<>();
        try {
            String url = "https://leakcheck.io/api/public?check="
                    + URLEncoder.encode(email, StandardCharsets.UTF_8);
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("User-Agent", USER_AGENT)
                    .GET().build();

            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return new SubServiceResult("LeakCheck", false, "HTTP " + resp.statusCode(), list);
            }

            JsonNode root = mapper.readTree(resp.body());

            // Bắt lỗi từ JSON (ví dụ: "Searching for government domains is disabled", "Too many requests"...)
            if (!root.path("success").asBoolean(false)) {
                String err = root.path("error").asText("Không thể truy vấn");
                return new SubServiceResult("LeakCheck", false, err, list);
            }

            if (root.path("found").asInt(0) > 0) {
                JsonNode sources = root.path("sources");
                if (sources.isArray()) {
                    String fieldsStr = extractFields(root.path("fields"));
                    for (JsonNode src : sources) {
                        String name = getText(src, "name", "Không rõ");
                        String date = getText(src, "date", "Không rõ");
                        list.add(BreachRecord.builder()
                                .targetEmail(email)
                                .breachName(name)
                                .domain(name.contains(".") ? name : "Không rõ")
                                .breachDate(date.isBlank() ? "Không rõ" : date)
                                .exposedRecords(0)
                                .passwordRisk("Cần kiểm tra")
                                .industry("Không rõ")
                                .exposedData(fieldsStr)
                                .description("Ghi nhận rò rỉ từ nguồn '" + name + "' thông qua hệ thống đối chiếu LeakCheck Public API.")
                                .apiSource("LeakCheck")
                                .build());
                    }
                }
            }
            return new SubServiceResult("LeakCheck", true, null, list);
        } catch (Exception e) {
            return new SubServiceResult("LeakCheck", false, "Lỗi kết nối", list);
        }
    }

    // đọc mảng "fields" từ JSON response và ghép chuỗi
    private String extractFields(JsonNode fieldsNode) {
        if (fieldsNode.isArray() && !fieldsNode.isEmpty()) {
            List<String> fList = new ArrayList<>();
            fieldsNode.forEach(n -> {
                if (n.isTextual() && !n.asText().isEmpty()) {
                    fList.add(n.asText());
                }
            });
            if (!fList.isEmpty()) return String.join(", ", fList);
        }
        return "Email, Mật khẩu (có thể)";
    }

    private String getText(JsonNode node, String field, String fallback) {
        JsonNode val = node.get(field);
        return (val != null && !val.isNull()) ? val.asText(fallback) : fallback;
    }
}