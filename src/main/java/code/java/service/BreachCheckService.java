package code.java.service;

import code.java.dto.BreachRecordDto;
import code.java.dto.EmailScanResponseDto;
import code.java.dto.PasswordCheckResultDto;
import code.java.dto.SourceStatusDto;
import code.java.model.BreachRecord;
import code.java.model.PasswordCheckResult;
import code.java.model.SubServiceResult;
import code.java.service.subservice.HudsonRockService;
import code.java.service.subservice.LeakCheckService;
import code.java.service.subservice.PwnedPasswordService;
import code.java.service.subservice.RemediationService;
import code.java.service.subservice.XposedOrNotService;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Service tổng (Facade) điều phối toàn bộ các service con:
 * - Gọi song song 3 nguồn API kiểm tra email (XposedOrNot, LeakCheck, Hudson Rock) và gộp kết quả trùng lặp.
 * - Gọi kiểm tra mật khẩu qua HIBP.
 * - Chuyển đổi dữ liệu từ Model sang DTO trước khi trả về cho tầng giao diện (UI).
 */
public class BreachCheckService {
    // Biểu thức chính quy (Regex) cơ bản để kiểm tra định dạng email hợp lệ
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final XposedOrNotService xposedOrNotService;
    private final LeakCheckService leakCheckService;
    private final HudsonRockService hudsonRockService;
    private final PwnedPasswordService pwnedPasswordService;
    private final RemediationService remediationService;

    public BreachCheckService() {
        // Khởi tạo 1 HttpClient và 1 ObjectMapper dùng chung cho tất cả các service con để tối ưu bộ nhớ & connection pool
        HttpClient sharedClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .build();
        ObjectMapper sharedMapper = new ObjectMapper();

        // Truyền (inject) các tài nguyên dùng chung vào từng service con
        this.xposedOrNotService = new XposedOrNotService(sharedClient, sharedMapper);
        this.leakCheckService = new LeakCheckService(sharedClient, sharedMapper);
        this.hudsonRockService = new HudsonRockService(sharedClient, sharedMapper);
        this.pwnedPasswordService = new PwnedPasswordService(sharedClient);
        this.remediationService = new RemediationService();
    }

    /**
     * Tách chuỗi văn bản thô (từ ô nhập hoặc file .txt/.csv) thành danh sách email hợp lệ,
     * chuẩn hóa về chữ thường và loại bỏ các email trùng lặp.
     */
    public List<String> extractEmails(String rawText) {
        if (rawText == null || rawText.isBlank()) return Collections.emptyList();
        return Arrays.stream(rawText.split("[\\r\\n,;\\s]+"))
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .filter(s -> EMAIL_PATTERN.matcher(s).matches())
                .distinct()
                .collect(Collectors.toList());
    }

    /**
     * Quét 1 email song song trên cả XposedOrNot, LeakCheck và Hudson Rock,
     * sau đó gộp kết quả trùng lặp, sắp xếp mới nhất lên đầu và chuyển sang DTO để hiển thị.
     */
    public EmailScanResponseDto scanSingleEmail(String email) {
        CompletableFuture<SubServiceResult> xonFuture =
                CompletableFuture.supplyAsync(() -> xposedOrNotService.checkEmail(email));
        CompletableFuture<SubServiceResult> lcFuture =
                CompletableFuture.supplyAsync(() -> leakCheckService.checkEmail(email));
        CompletableFuture<SubServiceResult> hrFuture =
                CompletableFuture.supplyAsync(() -> hudsonRockService.checkEmail(email));

        SubServiceResult xonRes = xonFuture.join();
        SubServiceResult lcRes = lcFuture.join();
        SubServiceResult hrRes = hrFuture.join();

        List<BreachRecord> combined = new ArrayList<>(xonRes.getRecords());
        mergeBreaches(combined, lcRes.getRecords(), "LeakCheck");
        mergeBreaches(combined, hrRes.getRecords(), "HudsonRock");

        combined.sort(Comparator.comparing(BreachRecord::getBreachDate).reversed());

        List<BreachRecordDto> breachDtos = combined.stream()
                .map(model -> BreachRecordDto.from(model, remediationService.buildGuide(model)))
                .collect(Collectors.toList());

        List<SourceStatusDto> statuses = List.of(
                new SourceStatusDto(xonRes.getSourceName(), xonRes.isSuccess(), xonRes.getErrorMessage()),
                new SourceStatusDto(lcRes.getSourceName(), lcRes.isSuccess(), lcRes.getErrorMessage()),
                new SourceStatusDto(hrRes.getSourceName(), hrRes.isSuccess(), hrRes.getErrorMessage())
        );

        return new EmailScanResponseDto(breachDtos, statuses);
    }
    /**
     * Hàm dùng chung để gộp kết quả từ các nguồn phụ (LeakCheck, HudsonRock) vào danh sách gốc.
     * Nếu đã tồn tại bản ghi trùng tên vụ rò rỉ hoặc trùng domain thì gộp nhãn nguồn và bổ sung ngày lộ (nếu thiếu).
     */
    private void mergeBreaches(List<BreachRecord> combined, List<BreachRecord> incomingList, String sourceLabel) {
        for (BreachRecord incoming : incomingList) {
            Optional<BreachRecord> existing = combined.stream()
                    .filter(x -> x.getBreachName().equalsIgnoreCase(incoming.getBreachName()) ||
                            (x.getDomain() != null && x.getDomain().equalsIgnoreCase(incoming.getBreachName())))
                    .findFirst();

            if (existing.isPresent()) {
                BreachRecord ex = existing.get();
                if (!ex.getApiSource().contains(sourceLabel)) {
                    ex.setApiSource(ex.getApiSource() + " + " + sourceLabel);
                }
                if ("Không rõ".equals(ex.getBreachDate()) && !"Không rõ".equals(incoming.getBreachDate())) {
                    ex.setBreachDate(incoming.getBreachDate());
                }
            } else {
                combined.add(incoming);
            }
        }
    }

    /**
     * Kiểm tra 1 mật khẩu qua HIBP k-Anonymity và trả về DTO đã định dạng sẵn cho bảng kết quả.
     */
    public PasswordCheckResultDto checkSinglePassword(String password) throws Exception {
        PasswordCheckResult model = pwnedPasswordService.checkPassword(password);
        return PasswordCheckResultDto.from(model);
    }

    /**
     * Định dạng thông tin chi tiết 1 vụ rò rỉ thành chuỗi text để copy hoặc xuất file .TXT.
     */
    public String formatBreachDetailText(BreachRecordDto dto) {
        return remediationService.formatDetailText(dto);
    }
}