package code.java.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmailScanResponseDto {
    private List<BreachRecordDto> breaches;
    private List<SourceStatusDto> sourceStatuses;
}