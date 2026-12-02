package code.java.ui;

import code.java.dto.PasswordCheckResultDto;
import code.java.service.BreachCheckService;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Giao diện và logic xử lý của Tab Kiểm tra mật khẩu bị lộ
 */
public class PasswordScanTab {

    private final BreachCheckService service;
    private final Stage stage;

    // Các thành phần UI của Tab mật khẩu
    private TextArea txtPasswords;
    private Button btnCheckPasswords, btnExportPwdLog;
    private VBox borderPwdAlert;
    private Label lblPwdStatus, lblPwdAdvice;
    private TableView<PasswordCheckResultDto> dgPasswords;
    private final List<PasswordCheckResultDto> lastPasswordResults = new ArrayList<>();

    public PasswordScanTab(BreachCheckService service, Stage stage) {
        this.service = service;
        this.stage = stage;
    }

    public Tab createTab() {
        return new Tab("🔑  2. Kiểm tra Mật khẩu (Đơn lẻ / Hàng loạt)", buildView());
    }

    private VBox buildView() {
        VBox container = new VBox(10);
        container.setPadding(new Insets(10, 4, 4, 4));

        // 1. Khung nhập danh sách mật khẩu (mỗi dòng 1 mật khẩu) + cụm nút hành động
        txtPasswords = new TextArea();
        txtPasswords.setPromptText("Nhập 1 hoặc nhiều mật khẩu cần kiểm tra, mỗi dòng một mật khẩu");
        txtPasswords.setPrefHeight(74);
        txtPasswords.setWrapText(true);
        HBox.setHgrow(txtPasswords, Priority.ALWAYS);

        btnCheckPasswords = new Button("KIỂM TRA NGAY");
        btnCheckPasswords.getStyleClass().add("primary-btn");
        btnCheckPasswords.setMinWidth(155);
        btnCheckPasswords.setOnAction(e -> startPasswordScan());

        btnExportPwdLog = new Button("💾 Xuất Log (.TXT)");
        btnExportPwdLog.getStyleClass().add("export-btn");
        btnExportPwdLog.setMinWidth(155);
        btnExportPwdLog.setDisable(true);
        btnExportPwdLog.setOnAction(e -> exportPasswordTxt());

        VBox pwdBtns = new VBox(6, btnCheckPasswords, btnExportPwdLog);
        pwdBtns.setAlignment(Pos.CENTER);

        HBox inputBox = new HBox(10, txtPasswords, pwdBtns);
        inputBox.getStyleClass().add("card-dark");
        inputBox.setPadding(new Insets(10));

        // 2. Dòng giải thích cơ chế bảo mật k-Anonymity
        Label lblSecurityNote = new Label("🔒 Bảo mật tuyệt đối (k-Anonymity): Mỗi mật khẩu được băm SHA-1 ngay trên máy của bạn và chỉ gửi 5 ký tự đầu lên HIBP. Mật khẩu gốc không bao giờ gửi ra ngoài.");
        lblSecurityNote.setStyle("-fx-text-fill: #34D399; -fx-font-size: 12px;");
        lblSecurityNote.setWrapText(true);

        // 3. Banner hiển thị kết quả tổng quan
        lblPwdStatus = new Label("SẴN SÀNG KIỂM TRA MẬT KHẨU");
        lblPwdStatus.getStyleClass().add("alert-title");
        lblPwdAdvice = new Label("Nhập 1 hoặc nhiều mật khẩu (mỗi dòng 1 mật khẩu) rồi bấm Kiểm tra ngay.");
        lblPwdAdvice.getStyleClass().add("alert-sub");
        lblPwdAdvice.setWrapText(true);

        borderPwdAlert = new VBox(3, lblPwdStatus, lblPwdAdvice);
        borderPwdAlert.getStyleClass().addAll("alert-box", "alert-default");
        borderPwdAlert.setPadding(new Insets(10, 14, 10, 14));

        // 4. Bảng danh sách kết quả kiểm tra từng mật khẩu
        dgPasswords = new TableView<>();
        dgPasswords.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        dgPasswords.getColumns().addAll(
                createCol("Mật khẩu kiểm tra", "passwordValue"),
                createCol("Trạng thái", "statusText"),
                createCol("Số lần bị lộ", "leakCountFormatted"),
                createCol("Khuyến nghị", "recommendation")
        );
        VBox.setVgrow(dgPasswords, Priority.ALWAYS);

        container.getChildren().addAll(inputBox, lblSecurityNote, borderPwdAlert, dgPasswords);
        return container;
    }

    /**
     * Tách từng dòng mật khẩu và chạy kiểm tra trên luồng nền (Background Thread).
     */
    private void startPasswordScan() {
        List<String> passwords = Arrays.stream(txtPasswords.getText().split("\\r?\\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .collect(Collectors.toList());

        if (passwords.isEmpty()) {
            showWarn("Vui lòng nhập ít nhất 1 mật khẩu cần kiểm tra.");
            return;
        }

        btnCheckPasswords.setDisable(true);
        btnExportPwdLog.setDisable(true);
        btnCheckPasswords.setText("ĐANG KIỂM TRA...");
        dgPasswords.getItems().clear();
        lastPasswordResults.clear();

        setAlertStyle("alert-default");
        lblPwdStatus.setText("⏳ Đang kiểm tra " + passwords.size() + " mật khẩu qua HIBP k-Anonymity...");
        lblPwdAdvice.setText("");

        // Chạy kiểm tra song song trên luồng nền để giao diện không bị đơ
        Task<List<PasswordCheckResultDto>> task = new Task<>() {
            @Override
            protected List<PasswordCheckResultDto> call() throws Exception {
                List<PasswordCheckResultDto> results = new ArrayList<>();
                for (String pwd : passwords) {
                    results.add(service.checkSinglePassword(pwd));
                }
                return results;
            }
        };

        // Cập nhật bảng và banner cảnh báo khi hoàn tất
        task.setOnSucceeded(e -> {
            lastPasswordResults.addAll(task.getValue());
            dgPasswords.setItems(FXCollections.observableArrayList(lastPasswordResults));
            btnExportPwdLog.setDisable(false);

            long leaked = lastPasswordResults.stream().filter(x -> x.getLeakCount() > 0).count();
            if (leaked > 0) {
                setAlertStyle("alert-danger");
                lblPwdStatus.setText("🚨 CẢNH BÁO! PHÁT HIỆN " + leaked + "/" + passwords.size() + " MẬT KHẨU ĐÃ TỪNG BỊ LỘ!");
                lblPwdAdvice.setText("Các mật khẩu có trạng thái [🚨 ĐÃ BỊ LỘ] ở bảng dưới cần được thay thế ngay lập tức.");
            } else {
                setAlertStyle("alert-safe");
                lblPwdStatus.setText("✅ AN TOÀN: CẢ " + passwords.size() + " MẬT KHẨU ĐỀU CHƯA THẤY TRONG KHO LỘ CỦA HIBP.");
                lblPwdAdvice.setText("Dù chưa từng bị lộ, bạn vẫn nên dùng mật khẩu khác nhau cho từng tài khoản và bật 2FA.");
            }
            btnCheckPasswords.setDisable(false);
            btnCheckPasswords.setText("KIỂM TRA NGAY");
        });

        task.setOnFailed(e -> {
            setAlertStyle("alert-warning");
            lblPwdStatus.setText("⚠️ Lỗi kết nối khi kiểm tra mật khẩu.");
            lblPwdAdvice.setText(task.getException().getMessage());
            btnCheckPasswords.setDisable(false);
            btnCheckPasswords.setText("KIỂM TRA NGAY");
        });

        new Thread(task, "PasswordScanThread").start();
    }

    /**
     * Xuất kết quả kiểm tra mật khẩu ra file báo cáo .TXT.
     */
    private void exportPasswordTxt() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Lưu báo cáo kiểm tra Mật khẩu (.TXT)");
        fc.setInitialFileName("KetxuTools_PasswordLog_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".txt");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text file", "*.txt"));
        File file = fc.showSaveDialog(stage);
        if (file == null) return;

        try {
            StringBuilder sb = new StringBuilder("\uFEFF"); // UTF-8 BOM
            sb.append("============================================================\n");
            sb.append("BÁO CÁO KIỂM TRA MẬT KHẨU (HIBP k-Anonymity)\n");
            sb.append("Thời điểm xuất: ").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"))).append("\n");
            sb.append("============================================================\n\n");
            for (PasswordCheckResultDto p : lastPasswordResults) {
                sb.append("• Mật khẩu: ").append(p.getPasswordValue())
                        .append(" | Trạng thái: ").append(p.getStatusText())
                        .append(" | Số lần lộ: ").append(p.getLeakCountFormatted()).append("\n");
                sb.append("  Khuyến nghị: ").append(p.getRecommendation()).append("\n");
            }
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8);
            showInfo("Đã xuất file log mật khẩu (.TXT) thành công!");
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    private <T> TableColumn<PasswordCheckResultDto, T> createCol(String title, String prop) {
        TableColumn<PasswordCheckResultDto, T> col = new TableColumn<>(title);
        col.setCellValueFactory(new PropertyValueFactory<>(prop));
        return col;
    }

    private void setAlertStyle(String styleClass) {
        borderPwdAlert.getStyleClass().removeAll("alert-default", "alert-danger", "alert-safe", "alert-warning");
        borderPwdAlert.getStyleClass().add(styleClass);
    }

    private void showInfo(String msg) { new Alert(Alert.AlertType.INFORMATION, msg).showAndWait(); }
    private void showWarn(String msg) { new Alert(Alert.AlertType.WARNING, msg).showAndWait(); }
    private void showError(String msg) { new Alert(Alert.AlertType.ERROR, msg).showAndWait(); }
}