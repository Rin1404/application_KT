package code.java.dto;

import code.java.model.PasswordCheckResult;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.text.NumberFormat;
import java.util.Locale;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PasswordCheckResultDto {
    private String passwordValue;
    private int leakCount;
    private String leakCountFormatted;
    private String statusText;
    private String recommendation;

    public static PasswordCheckResultDto from(PasswordCheckResult model) {
        int count = model.getLeakCount();
        return PasswordCheckResultDto.builder()
                .passwordValue(model.getPasswordValue())
                .leakCount(count)
                .leakCountFormatted(count > 0
                        ? NumberFormat.getNumberInstance(Locale.US).format(count)
                        : "0")
                .statusText(count > 0 ? "🚨 ĐÃ BỊ LỘ" : "✅ AN TOÀN")
                .recommendation(count > 0
                        ? "Nên đổi mật khẩu mới và bật 2FA."
                        : "Chưa thấy trong kho lộ, vẫn nên dùng riêng cho từng tài khoản.")
                .build();
    }
}