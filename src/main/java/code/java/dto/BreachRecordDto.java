package code.java.dto;

import code.java.model.BreachRecord;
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
public class BreachRecordDto {
    private String targetEmail;
    private String breachName;
    private String domain;
    private String breachDate;
    private String exposedRecordsFormatted;
    private String passwordRisk;
    private String industry;
    private String exposedData;
    private String description;
    private String apiSource;
    private String remediationGuide;

    public static BreachRecordDto from(BreachRecord model, String remediationGuide) {
        return BreachRecordDto.builder()
                .targetEmail(defaultIfBlank(model.getTargetEmail(), ""))
                .breachName(defaultIfBlank(model.getBreachName(), "Không rõ"))
                .domain(defaultIfBlank(model.getDomain(), "Không rõ"))
                .breachDate(defaultIfBlank(model.getBreachDate(), "Không rõ"))
                .exposedRecordsFormatted(model.getExposedRecords() > 0
                        ? NumberFormat.getNumberInstance(Locale.US).format(model.getExposedRecords())
                        : "Không rõ")
                .passwordRisk(defaultIfBlank(model.getPasswordRisk(), "Không rõ"))
                .industry(defaultIfBlank(model.getIndustry(), "Không rõ"))
                .exposedData(defaultIfBlank(model.getExposedData(), "Không rõ"))
                .description(defaultIfBlank(model.getDescription(), "Không có mô tả chi tiết từ nguồn API."))
                .apiSource(defaultIfBlank(model.getApiSource(), ""))
                .remediationGuide(remediationGuide)
                .build();
    }

    private static String defaultIfBlank(String val, String fallback) {
        return (val == null || val.isBlank()) ? fallback : val;
    }
}