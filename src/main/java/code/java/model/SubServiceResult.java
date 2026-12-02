package code.java.model;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class SubServiceResult {
    private String sourceName;
    private boolean success;
    private String errorMessage;
    private List<BreachRecord> records;
}