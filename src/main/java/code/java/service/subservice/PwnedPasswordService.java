package code.java.service.subservice;

import code.java.model.PasswordCheckResult;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

/**
 * Service kiểm tra mật khẩu bị lộ thông qua API Have I Been Pwned (HIBP)
 * sử dụng cơ chế k-Anonymity để bảo mật tuyệt đối mật khẩu gốc.
 */
public class PwnedPasswordService {
    // User-Agent gửi kèm trong header khi gọi API HIBP
    private static final String USER_AGENT = "KetxuTools-BreachChecker/2.1";

    private final HttpClient httpClient;

    public PwnedPasswordService(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /**
     * Kiểm tra số lần xuất hiện của mật khẩu trong kho dữ liệu rò rỉ của HIBP.
     * Quy trình k-Anonymity: chỉ gửi 5 ký tự đầu của mã băm SHA-1 lên server,
     * sau đó so khớp 35 ký tự còn lại ngay trên máy cục bộ.
     */
    public PasswordCheckResult checkPassword(String password) throws Exception {
        // Bước 1: Băm mật khẩu thành chuỗi SHA-1 viết hoa (dài 40 ký tự hex)
        String sha1 = computeSha1Hex(password);

        // Bước 2: Tách làm 2 phần: 5 ký tự đầu (gửi đi) và 35 ký tự sau (giữ lại máy để đối chiếu)
        String prefix = sha1.substring(0, 5);
        String suffix = sha1.substring(5);

        // Bước 3: Gửi 5 ký tự đầu lên HIBP Range API
        String url = "https://api.pwnedpasswords.com/range/" + prefix;
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();

        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());

        // Bước 4: Duyệt từng dòng trong kết quả trả về (định dạng mỗi dòng: <SUFFIX>:<SỐ_LẦN_LỘ>)
        int count = 0;
        if (resp.statusCode() == 200) {
            for (String line : resp.body().split("\\r?\\n")) {
                String[] parts = line.split(":");
                // So khớp không phân biệt hoa/thường với 35 ký tự đuôi của mật khẩu gốc
                if (parts.length == 2 && parts[0].equalsIgnoreCase(suffix)) {
                    count = Integer.parseInt(parts[1].trim());
                    break;
                }
            }
        }

        // Trả về model chứa mật khẩu và số lần bị lộ (0 nghĩa là chưa từng thấy bị lộ)
        return new PasswordCheckResult(password, count);
    }

    /**
     * Băm chuỗi đầu vào bằng thuật toán SHA-1 và chuyển sang chuỗi Hex
     */
    private String computeSha1Hex(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }
}