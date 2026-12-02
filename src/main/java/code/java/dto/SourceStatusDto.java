package code.java.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SourceStatusDto {
    private String sourceName;   // XposedOrNot, LeakCheck, Hudson Rock
    private boolean success;     // true = xanh (✓), false = xám cảnh báo (⚠)
    private String errorMessage; // Lý do lỗi nếu success = false
}