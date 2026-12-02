package code.java.ui;

import code.java.dto.BreachRecordDto;
import code.java.dto.EmailScanResponseDto;
import code.java.dto.SourceStatusDto;
import code.java.service.BreachCheckService;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.awt.Desktop;
import java.io.File;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Giao diện và toàn bộ logic xử lý của Tab 1: Kiểm tra rò rỉ Email (đơn lẻ & hàng loạt).
 */
public class EmailScanTab {

    private final BreachCheckService service;
    private final Stage stage;

    // Các thành phần UI chính của Tab 1
    private TextArea txtEmails;
    private Button btnCheckEmails, btnLoadEmailFile, btnStopEmailScan, btnExportEmailTxt, btnExportEmailCsv;
    private ProgressBar pbEmailProgress;
    private Label lblEmailProgress, lblEmailAlertTitle, lblEmailAlertSub;
    private HBox borderEmailAlert;
    private FlowPane statusBadgeBar;
    private TableView<BreachRecordDto> dgBreaches;
    private VBox panelDetail;
    private Label txtDetailEmail, txtDetailTitle, txtDetailDomain, txtDetailDate, txtDetailRecords,
            txtDetailPwdRisk, txtDetailIndustry, txtDetailExposedData, txtDetailDescription, txtDetailGuide;

    // Lưu trữ trạng thái phiên quét gần nhất để phục vụ xem chi tiết & xuất file
    private BreachRecordDto selectedBreach;
    private final List<BreachRecordDto> lastEmailResults = new ArrayList<>();
    private List<String> lastScannedEmails = new ArrayList<>();
    private Task<Void> emailScanTask; // Luồng chạy nền (background thread) để không làm đơ giao diện

    public EmailScanTab(BreachCheckService service, Stage stage) {
        this.service = service;
        this.stage = stage;
    }

    public Tab createTab() {
        return new Tab("🔍  1. Kiểm tra Email (Đơn lẻ / Hàng loạt)", buildView());
    }

    /**
     * Dựng toàn bộ bố cục giao diện của Tab 1:
     * Khung nhập -> Thanh tiến trình -> Banner cảnh báo -> Thanh badge trạng thái API -> Bảng Master-Detail.
     */
    private VBox buildView() {
        VBox container = new VBox(10);
        container.setPadding(new Insets(10, 4, 4, 4));

        // 1. Khung nhập danh sách Email + cụm nút điều khiển
        txtEmails = new TextArea();
        txtEmails.setPromptText("Nhập 1 email hoặc nhiều email (mỗi dòng 1 email, hoặc cách nhau bởi dấu phẩy / chấm phẩy)");
        txtEmails.setPrefHeight(68);
        txtEmails.setWrapText(true);
        HBox.setHgrow(txtEmails, Priority.ALWAYS);

        btnCheckEmails = new Button("QUÉT NGAY");
        btnCheckEmails.getStyleClass().add("primary-btn");
        btnCheckEmails.setMinWidth(145);
        btnCheckEmails.setOnAction(e -> startEmailScan());

        btnLoadEmailFile = new Button("📂 Nạp file");
        btnLoadEmailFile.getStyleClass().add("secondary-btn");
        btnLoadEmailFile.setOnAction(e -> loadEmailFile());

        btnStopEmailScan = new Button("⏹ Dừng");
        btnStopEmailScan.getStyleClass().add("stop-btn");
        btnStopEmailScan.setDisable(true);
        btnStopEmailScan.setOnAction(e -> {
            if (emailScanTask != null) emailScanTask.cancel();
            btnStopEmailScan.setDisable(true);
        });

        HBox subBtns = new HBox(6, btnLoadEmailFile, btnStopEmailScan);
        subBtns.setAlignment(Pos.CENTER);
        VBox rightBtns = new VBox(6, btnCheckEmails, subBtns);
        rightBtns.setAlignment(Pos.CENTER);

        HBox inputBox = new HBox(10, txtEmails, rightBtns);
        inputBox.getStyleClass().add("card-dark");
        inputBox.setPadding(new Insets(10));

        // 2. Thanh tiến trình (ProgressBar)
        pbEmailProgress = new ProgressBar(0);
        pbEmailProgress.setMaxWidth(Double.MAX_VALUE);
        pbEmailProgress.setPrefHeight(10);
        HBox.setHgrow(pbEmailProgress, Priority.ALWAYS);
        lblEmailProgress = new Label("0 / 0 email");
        lblEmailProgress.getStyleClass().add("muted-text");
        HBox progressBox = new HBox(12, pbEmailProgress, lblEmailProgress);
        progressBox.setAlignment(Pos.CENTER_LEFT);

        // 3. Banner hiển thị trạng thái tổng quan + nút xuất file
        lblEmailAlertTitle = new Label("SẴN SÀNG KIỂM TRA");
        lblEmailAlertTitle.getStyleClass().add("alert-title");
        lblEmailAlertSub = new Label("Nhập 1 hoặc nhiều địa chỉ Email (mỗi dòng 1 email) hoặc bấm Nạp file .txt/.csv rồi nhấn Quét ngay.");
        lblEmailAlertSub.getStyleClass().add("alert-sub");
        lblEmailAlertSub.setWrapText(true);
        VBox alertText = new VBox(3, lblEmailAlertTitle, lblEmailAlertSub);
        HBox.setHgrow(alertText, Priority.ALWAYS);

        btnExportEmailTxt = new Button("💾 Xuất Log (.TXT)");
        btnExportEmailTxt.getStyleClass().add("export-btn");
        btnExportEmailTxt.setDisable(true);
        btnExportEmailTxt.setOnAction(e -> exportEmailTxt());

        btnExportEmailCsv = new Button("📊 Xuất Excel (.CSV)");
        btnExportEmailCsv.getStyleClass().add("secondary-btn");
        btnExportEmailCsv.setDisable(true);
        btnExportEmailCsv.setOnAction(e -> exportEmailCsv());

        HBox exportBtns = new HBox(6, btnExportEmailTxt, btnExportEmailCsv);
        exportBtns.setAlignment(Pos.CENTER);

        borderEmailAlert = new HBox(12, alertText, exportBtns);
        borderEmailAlert.getStyleClass().addAll("alert-box", "alert-default");
        borderEmailAlert.setPadding(new Insets(10, 14, 10, 14));

        // 4. Thanh badge hiển thị trạng thái từng nguồn API (XposedOrNot, LeakCheck, Hudson Rock)
        statusBadgeBar = new FlowPane(8, 6);
        statusBadgeBar.setPadding(new Insets(2, 0, 2, 0));

        // 5. Bảng kết quả (trái) và Khung chi tiết vụ rò rỉ (phải)
        dgBreaches = new TableView<>();
        dgBreaches.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        dgBreaches.getColumns().addAll(
                createCol("Email bị lộ", "targetEmail"),
                createCol("Ứng dụng / Nguồn lộ", "breachName"),
                createCol("Thời điểm lộ", "breachDate"),
                createCol("Rủi ro Pass", "passwordRisk"),
                createCol("Bản ghi", "exposedRecordsFormatted"),
                createCol("Nguồn", "apiSource")
        );
        // Lắng nghe sự kiện chọn dòng trong bảng để cập nhật khung chi tiết bên phải
        dgBreaches.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> showBreachDetail(newV));

        ScrollPane detailScroll = new ScrollPane(buildDetailPanel());
        detailScroll.setFitToWidth(true);
        detailScroll.getStyleClass().add("card-dark");

        SplitPane splitPane = new SplitPane(dgBreaches, detailScroll);
        splitPane.setDividerPositions(0.58);
        VBox.setVgrow(splitPane, Priority.ALWAYS);

        container.getChildren().addAll(inputBox, progressBox, borderEmailAlert, statusBadgeBar, splitPane);
        return container;
    }

    /**
     * Dựng khung hiển thị thông tin chi tiết của 1 vụ rò rỉ khi người dùng bấm vào 1 dòng trong bảng.
     */
    private VBox buildDetailPanel() {
        panelDetail = new VBox(6);
        panelDetail.setPadding(new Insets(14));
        panelDetail.setVisible(false); // Ẩn cho đến khi có dòng được chọn

        txtDetailEmail = new Label();
        txtDetailEmail.setStyle("-fx-text-fill: #FBBF24; -fx-font-weight: bold; -fx-font-size: 12.5px;");
        txtDetailTitle = new Label();
        txtDetailTitle.setStyle("-fx-text-fill: #F87171; -fx-font-weight: bold; -fx-font-size: 18px;");
        txtDetailTitle.setWrapText(true);
        txtDetailDomain = new Label();
        txtDetailDomain.setStyle("-fx-text-fill: #38BDF8; -fx-font-size: 13px;");

        // Nút copy thông tin vụ rò rỉ vào Clipboard
        Button btnCopy = new Button("📋 Copy thông tin");
        btnCopy.getStyleClass().add("secondary-btn");
        btnCopy.setOnAction(e -> {
            if (selectedBreach == null) return;
            ClipboardContent content = new ClipboardContent();
            content.putString(service.formatBreachDetailText(selectedBreach));
            Clipboard.getSystemClipboard().setContent(content);
            showInfo("Đã copy đầy đủ thông tin vụ rò rỉ vào bộ nhớ tạm!");
        });

        // Nút mở trình duyệt mặc định để tìm kiếm thêm thông tin vụ rò rỉ trên Google
        Button btnGoogle = new Button("🌐 Tra cứu thêm (Google)");
        btnGoogle.getStyleClass().add("secondary-btn");
        btnGoogle.setOnAction(e -> {
            if (selectedBreach == null) return;
            try {
                String q = URLEncoder.encode("\"" + selectedBreach.getBreachName() + "\" data breach", StandardCharsets.UTF_8);
                Desktop.getDesktop().browse(URI.create("https://www.google.com/search?q=" + q));
            } catch (Exception ex) {
                showError(ex.getMessage());
            }
        });
        HBox actionBtns = new HBox(8, btnCopy, btnGoogle);
        actionBtns.setPadding(new Insets(6, 0, 6, 0));

        // Bảng thông số tóm tắt (Ngày lộ, Số bản ghi, Rủi ro pass, Lĩnh vực, Dữ liệu bị lộ)
        GridPane infoGrid = new GridPane();
        infoGrid.setHgap(10);
        infoGrid.setVgap(6);
        infoGrid.setPadding(new Insets(10));
        infoGrid.setStyle("-fx-background-color: #1E293B; -fx-background-radius: 6;");

        txtDetailDate = createDetailVal("#FBBF24", true);
        txtDetailRecords = createDetailVal("white", true);
        txtDetailPwdRisk = createDetailVal("#F87171", true);
        txtDetailIndustry = createDetailVal("white", false);
        txtDetailExposedData = createDetailVal("#FDE047", false);

        addGridRow(infoGrid, 0, "Thời điểm lộ:", txtDetailDate);
        addGridRow(infoGrid, 1, "Số bản ghi lộ:", txtDetailRecords);
        addGridRow(infoGrid, 2, "Rủi ro mật khẩu:", txtDetailPwdRisk);
        addGridRow(infoGrid, 3, "Lĩnh vực:", txtDetailIndustry);
        addGridRow(infoGrid, 4, "Dữ liệu bị lộ:", txtDetailExposedData);

        Label lblDescHeader = new Label("MÔ TẢ CHI TIẾT VỤ RÒ RỈ");
        lblDescHeader.setStyle("-fx-text-fill: #94A3B8; -fx-font-weight: bold; -fx-font-size: 12px;");
        lblDescHeader.setPadding(new Insets(8, 0, 0, 0));

        txtDetailDescription = new Label();
        txtDetailDescription.setStyle("-fx-text-fill: #E2E8F0; -fx-font-size: 12.5px;");
        txtDetailDescription.setWrapText(true);

        // Khung hướng dẫn xử lý khẩn cấp
        Label lblGuideTitle = new Label("🛡️ HƯỚNG DẪN XỬ LÝ KHẨN CẤP");
        lblGuideTitle.setStyle("-fx-text-fill: #60A5FA; -fx-font-weight: bold; -fx-font-size: 12.5px;");
        txtDetailGuide = new Label();
        txtDetailGuide.setStyle("-fx-text-fill: #DBEAFE; -fx-font-size: 12.5px;");
        txtDetailGuide.setWrapText(true);

        VBox guideBox = new VBox(6, lblGuideTitle, txtDetailGuide);
        guideBox.setPadding(new Insets(10));
        guideBox.setStyle("-fx-background-color: #172554; -fx-border-color: #3B82F6; -fx-border-radius: 6; -fx-background-radius: 6;");

        panelDetail.getChildren().addAll(txtDetailEmail, txtDetailTitle, txtDetailDomain, actionBtns, infoGrid, lblDescHeader, txtDetailDescription, guideBox);
        return panelDetail;
    }

    /**
     * Bắt đầu luồng quét nền cho danh sách email đã nhập.
     */
    private void startEmailScan() {
        List<String> emails = service.extractEmails(txtEmails.getText());
        if (emails.isEmpty()) {
            showWarn("Vui lòng nhập ít nhất 1 địa chỉ Email hợp lệ (ví dụ: tenban@gmail.com).");
            return;
        }

        // Khóa các nút không liên quan và reset dữ liệu cũ
        btnCheckEmails.setDisable(true);
        btnLoadEmailFile.setDisable(true);
        btnStopEmailScan.setDisable(false);
        btnExportEmailTxt.setDisable(true);
        btnExportEmailCsv.setDisable(true);

        dgBreaches.getItems().clear();
        statusBadgeBar.getChildren().clear();
        panelDetail.setVisible(false);
        lastEmailResults.clear();
        lastScannedEmails = emails;

        pbEmailProgress.setProgress(0);
        lblEmailProgress.setText("0 / " + emails.size() + " email");
        setAlertStyle("alert-default");
        lblEmailAlertTitle.setText("⏳ ĐANG QUÉT " + emails.size() + " EMAIL...");
        lblEmailAlertSub.setText("Đang đối chiếu trực tiếp trên hệ thống XposedOrNot, LeakCheck và Hudson Rock...");

        // Tạo Task chạy trên luồng nền (Background Thread) để gọi API không bị treo UI
        emailScanTask = new Task<>() {
            @Override
            protected Void call() throws Exception {
                int done = 0;
                for (String email : emails) {
                    if (isCancelled()) break; // Dừng ngay nếu người dùng bấm nút "Dừng"

                    final String current = email;
                    // Mọi thao tác cập nhật UI từ luồng nền phải bọc trong Platform.runLater
                    Platform.runLater(() -> lblEmailAlertSub.setText("Đang kiểm tra: " + current + "..."));

                    EmailScanResponseDto response = service.scanSingleEmail(email);
                    synchronized (lastEmailResults) {
                        lastEmailResults.addAll(response.getBreaches());
                    }

                    done++;
                    final int finalDone = done;
                    Platform.runLater(() -> {
                        renderStatusBadges(response.getSourceStatuses());
                        pbEmailProgress.setProgress((double) finalDone / emails.size());
                        lblEmailProgress.setText(finalDone + " / " + emails.size() + " email");
                    });

                    // Nghỉ nhẹ 180ms giữa các email để tránh bị API giới hạn tần suất (rate limit)
                    if (done < emails.size() && !isCancelled()) {
                        Thread.sleep(180);
                    }
                }
                return null;
            }
        };

        // Hàm xử lý chung khi quét xong hoặc bị người dùng bấm Dừng
        Runnable finishHandler = () -> {
            btnCheckEmails.setDisable(false);
            btnLoadEmailFile.setDisable(false);
            btnStopEmailScan.setDisable(true);

            int doneCount = Integer.parseInt(lblEmailProgress.getText().split("/")[0].trim());
            if (emailScanTask.isCancelled()) {
                setAlertStyle("alert-warning");
                lblEmailAlertTitle.setText("⏹ ĐÃ DỪNG QUÉT (" + doneCount + "/" + emails.size() + " EMAIL)");
                lblEmailAlertSub.setText("Đã phát hiện " + lastEmailResults.size() + " vụ rò rỉ trước khi dừng.");
            } else if (lastEmailResults.isEmpty()) {
                setAlertStyle("alert-safe");
                lblEmailAlertTitle.setText("✅ AN TOÀN: CHƯA PHÁT HIỆN RÒ RỈ (" + doneCount + " EMAIL ĐÃ QUÉT)");
                lblEmailAlertSub.setText("Không email nào trong danh sách xuất hiện trong các vụ rò rỉ công khai.");
            } else {
                long affected = lastEmailResults.stream().map(BreachRecordDto::getTargetEmail).distinct().count();
                setAlertStyle("alert-danger");
                lblEmailAlertTitle.setText("🚨 NGUY HIỂM! PHÁT HIỆN " + lastEmailResults.size() + " VỤ RÒ RỈ TRÊN " + affected + "/" + doneCount + " EMAIL!");
                lblEmailAlertSub.setText("Bấm vào từng dòng trong bảng bên dưới để xem thời điểm lộ và hướng dẫn khắc phục.");
            }

            if (!lastEmailResults.isEmpty()) {
                dgBreaches.setItems(FXCollections.observableArrayList(lastEmailResults));
                dgBreaches.getSelectionModel().selectFirst();
                btnExportEmailTxt.setDisable(false);
                btnExportEmailCsv.setDisable(false);
            }
        };

        emailScanTask.setOnSucceeded(e -> finishHandler.run());
        emailScanTask.setOnCancelled(e -> finishHandler.run());
        emailScanTask.setOnFailed(e -> {
            setAlertStyle("alert-warning");
            lblEmailAlertTitle.setText("⚠️ LỖI TRONG QUÁ TRÌNH QUÉT");
            lblEmailAlertSub.setText(emailScanTask.getException().getMessage());
            btnCheckEmails.setDisable(false);
            btnLoadEmailFile.setDisable(false);
            btnStopEmailScan.setDisable(true);
        });

        new Thread(emailScanTask, "EmailScanThread").start();
    }

    /**
     * Vẽ các badge trạng thái phản hồi của từng nguồn API (XposedOrNot, LeakCheck, Hudson Rock).
     */
    private void renderStatusBadges(List<SourceStatusDto> statuses) {
        statusBadgeBar.getChildren().clear();
        for (SourceStatusDto st : statuses) {
            Label badge = new Label();
            if (st.isSuccess()) {
                badge.setText("✓  " + st.getSourceName());
                badge.getStyleClass().addAll("status-badge", "status-badge-ok");
            } else {
                String detail = (st.getErrorMessage() != null && !st.getErrorMessage().isBlank())
                        ? " (" + st.getErrorMessage() + ")" : "";
                badge.setText("⚠  " + st.getSourceName() + detail);
                badge.getStyleClass().addAll("status-badge", "status-badge-warn");
            }
            statusBadgeBar.getChildren().add(badge);
        }
    }

    /**
     * Mở hộp thoại chọn file .txt/.csv, lọc các địa chỉ email hợp lệ và điền vào ô nhập.
     */
    private void loadEmailFile() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Chọn file chứa danh sách Email");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text / CSV", "*.txt", "*.csv"));
        File file = fc.showOpenDialog(stage);
        if (file != null) {
            try {
                String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
                List<String> emails = service.extractEmails(content);
                if (emails.isEmpty()) {
                    showInfo("Không tìm thấy địa chỉ email hợp lệ nào trong file đã chọn.");
                } else {
                    txtEmails.setText(String.join("\n", emails));
                }
            } catch (Exception ex) {
                showError(ex.getMessage());
            }
        }
    }

    /**
     * Xuất toàn bộ kết quả quét Email ra file báo cáo .TXT (có UTF-8 BOM để hiển thị đúng tiếng Việt).
     */
    private void exportEmailTxt() {
        File file = chooseSaveFile("Lưu báo cáo rò rỉ Email (.TXT)",
                "BreachLog_" + nowStamp() + ".txt", "Text file", "*.txt");
        if (file == null) return;
        try {
            StringBuilder sb = new StringBuilder("\uFEFF"); // Thêm UTF-8 BOM
            sb.append("============================================================\n");
            sb.append("BÁO CÁO KIỂM TRA RÒ RỈ EMAIL\n");
            sb.append("Thời điểm xuất: ").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"))).append("\n");
            sb.append("Tổng email đã quét: ").append(lastScannedEmails.size())
                    .append(" | Tổng vụ rò rỉ phát hiện: ").append(lastEmailResults.size()).append("\n");
            sb.append("============================================================\n\n");

            int idx = 1;
            for (BreachRecordDto item : lastEmailResults) {
                sb.append("--- #").append(idx++).append(" ---\n");
                sb.append(service.formatBreachDetailText(item)).append("\n");
                sb.append("Hướng dẫn xử lý:\n").append(item.getRemediationGuide()).append("\n\n");
            }
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8);
            showInfo("Đã xuất file log (.TXT) thành công!");
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    /**
     * Xuất kết quả quét Email ra file bảng .CSV (có UTF-8 BOM để mở bằng Excel không bị lỗi font).
     */
    private void exportEmailCsv() {
        File file = chooseSaveFile("Lưu bảng kết quả rò rỉ Email (.CSV)",
                "BreachLog_" + nowStamp() + ".csv", "CSV file", "*.csv");
        if (file == null) return;
        try {
            StringBuilder sb = new StringBuilder("\uFEFF"); // UTF-8 BOM cho Excel
            sb.append("Email,NguonLo,TenMien,ThoiDiemLo,SoBanGhi,RuiRoMatKhau,LinhVuc,DuLieuBiLo,NguonCheck,MoTa\n");
            for (BreachRecordDto r : lastEmailResults) {
                sb.append(String.join(",",
                        csv(r.getTargetEmail()), csv(r.getBreachName()), csv(r.getDomain()),
                        csv(r.getBreachDate()), csv(r.getExposedRecordsFormatted()), csv(r.getPasswordRisk()),
                        csv(r.getIndustry()), csv(r.getExposedData()), csv(r.getApiSource()), csv(r.getDescription())
                )).append("\n");
            }
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8);
            showInfo("Đã xuất file bảng (.CSV) thành công!");
        } catch (Exception ex) {
            showError(ex.getMessage());
        }
    }

    /**
     * Đổ dữ liệu của dòng đang chọn lên khung chi tiết bên phải.
     */
    private void showBreachDetail(BreachRecordDto r) {
        selectedBreach = r;
        if (r == null) {
            panelDetail.setVisible(false);
            return;
        }
        panelDetail.setVisible(true);
        txtDetailEmail.setText("Email bị ảnh hưởng: " + r.getTargetEmail());
        txtDetailTitle.setText(r.getBreachName());
        txtDetailDomain.setText("Tên miền / Ứng dụng: " + r.getDomain());
        txtDetailDate.setText(r.getBreachDate());
        txtDetailRecords.setText(r.getExposedRecordsFormatted());
        txtDetailPwdRisk.setText(r.getPasswordRisk());
        txtDetailIndustry.setText(r.getIndustry());
        txtDetailExposedData.setText(r.getExposedData());
        txtDetailDescription.setText(r.getDescription());
        txtDetailGuide.setText(r.getRemediationGuide());
    }

    // --- CÁC HÀM TIỆN ÍCH NỘI BỘ ---
    private <T> TableColumn<BreachRecordDto, T> createCol(String title, String prop) {
        TableColumn<BreachRecordDto, T> col = new TableColumn<>(title);
        col.setCellValueFactory(new PropertyValueFactory<>(prop));
        return col;
    }

    private Label createDetailVal(String color, boolean bold) {
        Label l = new Label();
        l.setStyle("-fx-text-fill: " + color + ";" + (bold ? " -fx-font-weight: bold;" : ""));
        l.setWrapText(true);
        return l;
    }

    private void addGridRow(GridPane g, int row, String key, Label val) {
        Label k = new Label(key);
        k.setStyle("-fx-text-fill: #94A3B8;");
        k.setMinWidth(115);
        g.add(k, 0, row);
        g.add(val, 1, row);
    }

    private void setAlertStyle(String styleClass) {
        borderEmailAlert.getStyleClass().removeAll("alert-default", "alert-danger", "alert-safe", "alert-warning");
        borderEmailAlert.getStyleClass().add(styleClass);
    }

    private File chooseSaveFile(String title, String initName, String desc, String ext) {
        FileChooser fc = new FileChooser();
        fc.setTitle(title);
        fc.setInitialFileName(initName);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(desc, ext));
        return fc.showSaveDialog(stage);
    }

    private String csv(String val) { return "\"" + (val == null ? "" : val.replace("\"", "\"\"")) + "\""; }
    private String nowStamp() { return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")); }
    private void showInfo(String msg) { new Alert(Alert.AlertType.INFORMATION, msg).showAndWait(); }
    private void showWarn(String msg) { new Alert(Alert.AlertType.WARNING, msg).showAndWait(); }
    private void showError(String msg) { new Alert(Alert.AlertType.ERROR, msg).showAndWait(); }
}