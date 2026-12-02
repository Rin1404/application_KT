package code.java;

import code.java.service.BreachCheckService;
import code.java.ui.EmailScanTab;
import code.java.ui.PasswordScanTab;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.util.Objects;

/**
 * Điểm khởi chạy chính của ứng dụng JavaFX.
 * Chỉ chịu trách nhiệm dựng khung cửa sổ chính (Header, TabPane, Footer) và gắn file CSS.
 */
public class Main extends Application {

    // Khởi tạo 1 Service tổng dùng chung cho cả 2 Tab
    private final BreachCheckService service = new BreachCheckService();

    @Override
    public void start(Stage stage) {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(16));
        root.getStyleClass().add("root-pane");

        // 1. HEADER: Tiêu đề và mô tả ngắn của ứng dụng
        VBox header = new VBox(2);
        header.setPadding(new Insets(0, 0, 12, 0));
        Label title = new Label("KIỂM TRA AN TOÀN DỮ LIỆU CÁ NHÂN");
        title.getStyleClass().add("header-title");
        Label sub = new Label("Quét đơn lẻ hoặc hàng loạt Email & Mật khẩu, xem chi tiết thời điểm lộ và xuất báo cáo log.");
        sub.getStyleClass().add("header-sub");
        header.getChildren().addAll(title, sub);
        root.setTop(header);

        // 2. MAIN TABS: Lắp ráp 2 Tab đã tách riêng trong package ui
        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabPane.getTabs().addAll(
                new EmailScanTab(service, stage).createTab(),
                new PasswordScanTab(service, stage).createTab()
        );
        root.setCenter(tabPane);

        // 3. FOOTER: Ghi chú nguồn dữ liệu miễn phí
        Label footer = new Label("Nguồn dữ liệu miễn phí: XposedOrNot (Breach Analytics API) • LeakCheck Public API • Hudson Rock (Cavalier OSINT API) • Have I Been Pwned (Pwned Passwords k-Anonymity). Công cụ phi thương mại, không lưu trữ dữ liệu người dùng.");
        footer.getStyleClass().add("footer-text");
        footer.setWrapText(true);
        footer.setMaxWidth(Double.MAX_VALUE);
        footer.setAlignment(Pos.CENTER);
        BorderPane.setMargin(footer, new Insets(10, 0, 0, 0));
        root.setBottom(footer);

        // Nạp file style.css từ thư mục src/main/resources/style.css
        Scene scene = new Scene(root, 1180, 760);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());

        // Cấu hình cửa sổ chính và hiển thị
        stage.setTitle("Kiểm Tra Rò Rỉ Tài Khoản & Mật Khẩu");
        stage.setMinWidth(960);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}