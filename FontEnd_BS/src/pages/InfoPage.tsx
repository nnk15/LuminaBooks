import { Link } from "react-router-dom";
import { ArrowLeft, Mail } from "lucide-react";

export type InfoTopic = "faq" | "shipping" | "returns" | "privacy" | "terms";

interface InfoSection {
  heading: string;
  body: string[];
}

const INFO_CONTENT: Record<
  InfoTopic,
  { badge: string; title: string; subtitle: string; sections: InfoSection[] }
> = {
  faq: {
    badge: "Hỗ trợ khách hàng",
    title: "Câu hỏi thường gặp",
    subtitle: "Giải đáp nhanh các thắc mắc phổ biến khi mua sách tại Lumina Books.",
    sections: [
      {
        heading: "1. Làm sao để áp dụng mã giảm giá?",
        body: [
          "Tại trang Giỏ hàng, bạn có thể chọn mã ưu đãi có sẵn từ danh sách hoặc nhập/dán mã (ví dụ lấy từ trợ lý Lumina AI) vào ô mã giảm giá rồi bấm Áp dụng.",
          "Hệ thống tự động kiểm tra giá trị đơn tối thiểu, thời hạn sử dụng và mức giảm tối đa theo đúng điều kiện của từng mã.",
        ],
      },
      {
        heading: "2. Lumina Books hỗ trợ những hình thức thanh toán nào?",
        body: [
          "Chúng tôi hỗ trợ Thanh toán khi nhận hàng (COD) và Thanh toán trực tuyến qua cổng VNPay (thẻ ATM nội địa, QR ngân hàng).",
        ],
      },
      {
        heading: "3. Tôi có thể theo dõi đơn hàng ở đâu?",
        body: [
          "Sau khi đăng nhập, bạn vào mục Tài khoản của tôi → Lịch sử đơn hàng để xem trạng thái xử lý, giao vận và chi tiết từng đơn.",
        ],
      },
    ],
  },
  shipping: {
    badge: "Giao hàng",
    title: "Chính sách vận chuyển",
    subtitle: "Đóng gói chống sốc cẩn thận, giao sách toàn quốc nhanh chóng và minh bạch.",
    sections: [
      {
        heading: "1. Phí vận chuyển tiêu chuẩn",
        body: [
          "Phí vận chuyển đồng giá toàn quốc là 30.000đ cho mỗi đơn hàng. Bạn có thể áp dụng mã ưu đãi vận chuyển (như FREESHIP30 khi còn hiệu lực) tại bước Giỏ hàng.",
        ],
      },
      {
        heading: "2. Thời gian giao hàng dự kiến",
        body: [
          "Nội thành Hà Nội & TP.HCM: 1 – 2 ngày làm việc.",
          "Các tỉnh thành khác: 3 – 5 ngày làm việc tùy khu vực.",
        ],
      },
      {
        heading: "3. Đóng gói & kiểm hàng",
        body: [
          "Sách được bọc màng co/chống sốc và hộp carton cứng để hạn chế cong góc. Quý khách được kiểm tra tình trạng ngoại quan trước khi thanh toán COD.",
        ],
      },
    ],
  },
  returns: {
    badge: "Đổi trả",
    title: "Chính sách đổi trả",
    subtitle: "Bảo vệ quyền lợi độc giả với quy trình đổi trả đơn giản trong 7 ngày.",
    sections: [
      {
        heading: "1. Điều kiện áp dụng đổi trả",
        body: [
          "Lumina Books hỗ trợ đổi mới miễn phí hoặc hoàn tiền trong vòng 7 ngày kể từ ngày nhận hàng nếu sách bị rách, in lỗi, thiếu trang, ẩm mốc hoặc giao sai tựa sách.",
        ],
      },
      {
        heading: "2. Quy trình yêu cầu hỗ trợ",
        body: [
          "Gửi mã đơn hàng kèm ảnh chụp tình trạng sách qua trang Liên hệ hoặc email hello@luminabooks.vn.",
          "Đội ngũ chăm sóc khách hàng sẽ phản hồi trong vòng 24 giờ làm việc.",
        ],
      },
    ],
  },
  privacy: {
    badge: "Pháp lý",
    title: "Chính sách bảo mật",
    subtitle: "Cam kết bảo vệ thông tin cá nhân và giao dịch của khách hàng.",
    sections: [
      {
        heading: "1. Thông tin chúng tôi thu thập",
        body: [
          "Chúng tôi chỉ thu thập các thông tin cần thiết để xử lý đơn hàng và hỗ trợ khách hàng gồm: họ tên, email, số điện thoại và địa chỉ giao nhận.",
        ],
      },
      {
        heading: "2. Bảo vệ dữ liệu & thanh toán",
        body: [
          "Mật khẩu tài khoản được băm an toàn trên máy chủ; giao dịch trực tuyến được chuyển tiếp và xác thực trực tiếp qua cổng VNPay với chữ ký mật mã.",
          "Lumina Books không chia sẻ hoặc bán thông tin cá nhân của khách hàng cho bên thứ ba ngoài đơn vị vận chuyển phục vụ đơn hàng.",
        ],
      },
    ],
  },
  terms: {
    badge: "Pháp lý",
    title: "Điều khoản sử dụng",
    subtitle: "Quy định chung khi truy cập và đặt mua sách tại Lumina Books.",
    sections: [
      {
        heading: "1. Tài khoản người dùng",
        body: [
          "Khách hàng chịu trách nhiệm bảo mật thông tin đăng nhập của mình và cung cấp thông tin giao nhận chính xác để tránh gián đoạn đơn hàng.",
        ],
      },
      {
        heading: "2. Giá bán, khuyến mãi và đơn hàng",
        body: [
          "Giá niêm yết trên website đã bao gồm VAT (nếu có). Số lượng tồn kho và hiệu lực mã giảm giá được xác thực nguyên tử tại thời điểm tạo đơn.",
        ],
      },
    ],
  },
};

export default function InfoPage({ topic }: { topic: InfoTopic }) {
  const data = INFO_CONTENT[topic];

  return (
    <div className="max-w-[900px] mx-auto px-4 md:px-10 py-10 md:py-14">
      <Link
        to="/"
        className="inline-flex items-center gap-2 text-sm font-medium text-on-surface-variant hover:text-primary mb-6"
      >
        <ArrowLeft className="h-4 w-4" />
        Quay về trang chủ
      </Link>

      <div className="rounded-xl border border-outline-variant bg-surface p-6 sm:p-8 md:p-10 shadow-sm space-y-8">
        <div className="border-b border-outline-variant/40 pb-6 space-y-2">
          <p className="text-xs font-semibold uppercase tracking-[0.2em] text-primary">
            {data.badge}
          </p>
          <h1 className="font-serif text-2xl sm:text-3xl font-bold text-primary">
            {data.title}
          </h1>
          <p className="text-sm md:text-[15px] text-on-surface-variant">
            {data.subtitle}
          </p>
        </div>

        <div className="space-y-6">
          {data.sections.map((section) => (
            <section key={section.heading} className="space-y-2">
              <h2 className="font-serif text-lg sm:text-xl font-bold text-on-surface">
                {section.heading}
              </h2>
              {section.body.map((paragraph, idx) => (
                <p
                  key={idx}
                  className="text-sm md:text-[15px] leading-relaxed text-on-surface-variant"
                >
                  {paragraph}
                </p>
              ))}
            </section>
          ))}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl bg-surface-container-low p-5 border border-outline-variant/30">
          <div>
            <p className="text-sm font-semibold text-on-surface">
              Cần hỗ trợ thêm từ Lumina Books?
            </p>
            <p className="text-xs sm:text-sm text-on-surface-variant mt-0.5">
              Gửi tin nhắn cho chúng tôi hoặc trò chuyện trực tiếp với trợ lý Lumina AI.
            </p>
          </div>
          <Link
            to="/contact"
            className="inline-flex items-center gap-2 rounded-lg bg-primary px-5 py-2.5 text-sm font-semibold text-on-primary hover:bg-primary-container transition"
          >
            <Mail className="h-4 w-4" />
            Liên hệ hỗ trợ
          </Link>
        </div>
      </div>
    </div>
  );
}
