package code.java.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BreachRecord {
    private String targetEmail;
    private String breachName;
    private String domain;
    private String breachDate;
    private long exposedRecords;
    private String passwordRisk;
    private String industry;
    private String exposedData;
    private String description;
    private String apiSource;
}