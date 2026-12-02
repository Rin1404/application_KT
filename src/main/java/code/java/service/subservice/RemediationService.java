package code.java.service.subservice;

import code.java.dto.BreachRecordDto;
import code.java.model.BreachRecord;

import java.util.Locale;

/**
 * Service tạo hướng dẫn xử lý sự cố (remediation) theo từng nền tảng
 * và định dạng văn bản chi tiết vụ rò rỉ để copy hoặc xuất file log.
 */
public class RemediationService {

    // tạo hướng dẫn khắc phục dựa trên tên dịch vụ/miền rò rỉ
    public String buildGuide(BreachRecord rec) {
        // Gộp tên vụ rò rỉ và domain về chữ thường để dễ nhận diện nền tảng quen thuộc
        String name = (rec.getBreachName() + " " + rec.getDomain()).toLowerCase(Locale.ROOT);

        if (name.contains("facebook") || name.contains("fb")) {
            return """
                    • Vào Cài đặt Facebook > Trung tâm tài khoản > Mật khẩu và bảo mật > Đổi mật khẩu.
                    • Vào mục 'Nơi bạn đã đăng nhập' và chọn Đăng xuất khỏi tất cả các thiết bị lạ.
                    • Bật Xác thực 2 yếu tố (2FA) bằng ứng dụng Google Authenticator.""";
        } else if (name.contains("google") || name.contains("gmail")) {
            return """
                    • Truy cập myaccount.google.com/security để đổi mật khẩu và bật Xác minh 2 bước.
                    • Kiểm tra mục 'Thiết bị của bạn' và đăng xuất các máy lạ.""";
        } else if (name.contains("shopee") || name.contains("lazada") || name.contains("tiki")) {
            return """
                    • Đổi ngay mật khẩu đăng nhập và mã PIN ví thanh toán liên kết.
                    • Cảnh giác cao độ với các cuộc gọi giả danh shipper hoặc nhân viên chăm sóc khách hàng đọc đúng thông tin cá nhân.""";
        } else if (name.contains("linkedin") || name.contains("canva") || name.contains("adobe") || name.contains("dropbox")) {
            return "• Truy cập trang cài đặt bảo mật của " + rec.getBreachName() + " để đổi mật khẩu mới và bật 2FA.\n"
                    + "• Nếu bạn dùng chung mật khẩu này cho Email hoặc Ngân hàng, hãy đổi ngay trên các tài khoản đó.";
        } else {
            // Hướng dẫn mặc định áp dụng cho các dịch vụ/website khác
            return "1. Đổi mật khẩu ngay tại '" + rec.getBreachName() + "' (nếu bạn vẫn còn sử dụng dịch vụ này).\n"
                    + "2. QUAN TRỌNG: Nếu bạn từng dùng chung mật khẩu đó cho Gmail, Facebook, Ngân hàng... hãy đổi mật khẩu ở TẤT CẢ các nơi đó ngay lập tức.\n"
                    + "3. Bật xác thực 2 bước (2FA) và chọn 'Đăng xuất khỏi tất cả thiết bị' trên các tài khoản quan trọng.\n"
                    + "4. Cảnh giác với email lừa đảo (phishing) hoặc tin nhắn tống tiền nhắc đến thông tin cũ của bạn.";
        }
    }

    // định dạng thông tin rò rỉ
    public String formatDetailText(BreachRecordDto r) {
        return "• Email: " + r.getTargetEmail() + "\n"
                + "• Nguồn lộ: " + r.getBreachName() + " (" + r.getDomain() + ")\n"
                + "• Thời điểm lộ: " + r.getBreachDate() + "\n"
                + "• Số bản ghi bị lộ: " + r.getExposedRecordsFormatted() + "\n"
                + "• Rủi ro mật khẩu: " + r.getPasswordRisk() + "\n"
                + "• Lĩnh vực: " + r.getIndustry() + "\n"
                + "• Dữ liệu bị lộ: " + r.getExposedData() + "\n"
                + "• Mô tả: " + r.getDescription() + "\n"
                + "• Nguồn kiểm tra: " + r.getApiSource();
    }
}