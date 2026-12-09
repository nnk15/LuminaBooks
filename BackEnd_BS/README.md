# LuminaBooks

LuminaBooks dùng React và hai microservice Quarkus Java 21. Nginx phục vụ giao diện, chuyển tiếp toàn bộ API và phục vụ ảnh tải lên trên cùng địa chỉ. Các bước kiến trúc, kiểm thử, triển khai và vận hành dưới đây áp dụng cho phạm vi nâng cấp từ SOP của dự án.

| Dịch vụ | Phạm vi | Dữ liệu |
| --- | --- | --- |
| Commerce | Tài khoản, sách, danh mục, tác giả, nhà xuất bản, địa chỉ, giỏ hàng, yêu thích, đánh giá, voucher, đơn hàng, VNPay và báo cáo | MySQL riêng và volume ảnh sách, danh mục, ảnh đại diện |
| Content | Banner và liên hệ | MySQL riêng và volume ảnh banner |

Commerce phát JWT RS256. Content xác thực chữ ký bằng khóa công khai và gọi Commerce để kiểm tra quyền quản trị hiện tại. Các bảng cần tham gia giao dịch đặt hàng nằm trong cơ sở dữ liệu Commerce. Mỗi dịch vụ chạy Flyway lúc khởi động và kiểm tra schema trước khi báo sẵn sàng.

```mermaid
flowchart LR
    Browser[Trình duyệt] --> Gateway[Nginx và React]
    Gateway -->|Banner và liên hệ| Content[Content]
    Gateway -->|API thương mại| Commerce[Commerce]
    Content -->|Kiểm tra quyền quản trị| Commerce
    Commerce --> CommerceDB[(MySQL Commerce)]
    Content --> ContentDB[(MySQL Content)]
    Prometheus -->|Thu thập metrics| Commerce
    Prometheus -->|Thu thập metrics| Content
    Grafana --> Prometheus
    Prometheus --> Alertmanager
```

## Cài đặt cục bộ

Đặt hai repo `BackEnd_BS` và `FontEnd_BS` cạnh nhau. Khởi động Docker Desktop với Linux containers. Mở Git Bash trên Windows hoặc Bash trên Linux. Chạy lệnh sau từ thư mục backend.

```bash
bash ops/start-local.sh
```

Script sinh khóa và mật khẩu trong `.runtime/.env`, build ba image, cài MySQL và hệ giám sát, rồi kiểm tra các route qua Nginx. Chạy lại lệnh để cập nhật từ mã nguồn. Dữ liệu lưu trong các volume của Compose.

| Địa chỉ | Mục đích |
| --- | --- |
| http://localhost:8080 | Cửa hàng và quản trị |
| http://localhost:3001 | Grafana, tài khoản `admin`, mật khẩu ở `GRAFANA_ADMIN_PASSWORD` |
| http://localhost:8080/healthz | Kiểm tra Nginx |

Tài khoản cửa hàng ban đầu lấy từ `ADMIN_USERNAME` và `ADMIN_PASSWORD`. Bootstrap chỉ tạo tài khoản nếu username chưa tồn tại. Tài khoản đã có giữ nguyên mật khẩu. JWT đã phát từ backend Spring cần đăng nhập lại sau khi chuyển hệ thống.

Maven dùng JDK 21. `./mvnw verify` hoặc `mvnw.cmd verify` chạy kiểm thử backend. `python3 ops/integration-smoke.py http://127.0.0.1:8080 .runtime/.env` tạo dữ liệu thử trong môi trường dùng để kiểm thử. Workflow chạy kịch bản này trên stack riêng, kiểm tra đăng ký, phân quyền, nội dung, ảnh và kết nối API.

## Chuyển dữ liệu từ MySQL cũ

Dựng staging để Flyway tạo hai schema mới. Sao lưu toàn bộ schema cũ và thư mục uploads. Điền máy chủ và tài khoản nguồn qua tham số hoặc file cấu hình của client MySQL, sau đó xuất dữ liệu bằng hai lệnh dưới đây.

```bash
mysqldump --no-create-info --single-transaction --skip-triggers --no-tablespaces bookstore_db \
  users addresses authors categories publishers vouchers books carts cart_items orders order_details \
  payments reviews wishlists book_author book_category > commerce-data.sql

mysqldump --no-create-info --single-transaction --skip-triggers --no-tablespaces bookstore_db \
  banners contacts > content-data.sql
```

Import mỗi bản dump vào đúng schema đích sau khi schema đã được tạo và trước khi mở truy cập ghi. Kiểm tra bảng đích chưa chứa dữ liệu nghiệp vụ để tránh trùng ID. Nếu chuyển toàn bộ người dùng, để trống cả hai biến bootstrap quản trị từ lần khởi tạo để giữ ID nguồn. Mật khẩu BCrypt được giữ khi sao chép bảng `users`. Kiểm tra số bản ghi, tổng đơn hàng, đăng nhập của một tài khoản thử và một đợt diễn tập phục hồi ở staging.

Chép thư mục `banners/` trong kho uploads cũ vào `/data/uploads/` của service `content`. Chép các thư mục ảnh còn lại vào `/data/uploads/` của service `commerce`. Bảo đảm UID 10001 có quyền ghi vào volume. Giữ URL ảnh tương đối đang lưu trong DB. Dừng ghi dữ liệu vào hệ thống nguồn trong lần đồng bộ cuối và xác nhận đường dẫn trình duyệt trả về ảnh trước khi chuyển địa chỉ truy cập.

## Cài đặt và cập nhật tự động

GitHub Actions chạy Maven trên push và pull request. Trên nhánh mặc định, workflow checkout repo frontend theo cấu hình, dựng stack, chạy smoke test và phát hành ba image đã kiểm tra vào GHCR. Bản phát hành ghi digest của từng image. Workflow triển khai staging trước và production sau khi staging thành công.

- Đặt biến repo backend `FRONTEND_REPOSITORY` thành `boychaypho1204/FontEnd_BS`. Có thể đặt `FRONTEND_REF` để chọn nhánh hoặc SHA. Repo frontend riêng tư cần secret `FRONTEND_READ_TOKEN` có quyền đọc nội dung.
- Tạo GitHub environments `staging` và `production`. Mỗi environment cần biến `LUMINA_DEPLOY_ROOT` là đường dẫn tuyệt đối trên máy Linux, cùng runner tương ứng có nhãn `lumina-staging` hoặc `lumina-production`. Runner cần Docker Compose, Bash, OpenSSL, curl và quyền Docker cho stack của môi trường đó. Nếu hai stack cùng host, đặt `WEB_PORT` và `GRAFANA_PORT` khác nhau.
- Lần đầu, chạy `bash ops/init-env.sh /duong-dan-moi-truong` trên host để sinh cấu hình. Sửa file `.env` ở thư mục này để đặt port, bootstrap, URL và bí mật VNPay. Đặt reverse proxy HTTPS cho website, cấu hình DNS và kiểm tra callback VNPay bằng sandbox trước khi Go-live. Với proxy trên cùng host, giữ `WEB_BIND=127.0.0.1`. Có thể yêu cầu duyệt môi trường production trong GitHub theo quy trình UAT.
- Bật biến repo `DEPLOY_ENABLED=true` sau khi chuẩn bị hai environment. Khi frontend có bản phát hành mới, chạy workflow backend để build frontend tại `FRONTEND_REF` hoặc nhánh mặc định hiện tại của frontend. Các lần push backend đủ điều kiện tự phát hành và triển khai.

Trước mỗi cập nhật, script sao lưu hai DB và hai volume ảnh, sau đó đợi container khỏe và kiểm tra website. Nếu lỗi, script kích hoạt bundle trước đó. Dữ liệu vẫn nằm trong volume. Migration mới cần giữ tương thích với bản ứng dụng trước để rollback bằng image có thể chạy được. Khi migration thay đổi schema không tương thích, phục hồi bản sao vào môi trường riêng, kiểm tra, rồi chuyển lưu lượng theo kế hoạch UAT.

Đặt biến repo `LUMINA_PRODUCTION_ROOT` bằng đường dẫn `LUMINA_DEPLOY_ROOT` của production để bật backup hằng ngày lúc 03:00 giờ Việt Nam. Backup nằm trong `backups/` của thư mục môi trường. Việc lưu bản sao ngoài host phụ thuộc vào hạ tầng đích.

## Giám sát và xử lý sự cố

Prometheus lấy metrics từ hai dịch vụ và tự kiểm tra trang chủ, API sách, API banner và readiness của mỗi DB qua dịch vụ sở hữu. Grafana tự nạp dashboard **LuminaBooks** về uptime, phản hồi, lưu lượng, lỗi 5xx và heap JVM. Alertmanager nhận cảnh báo mất kết nối, tỷ lệ 5xx và độ trễ. Để gửi cảnh báo ra ngoài, tạo cấu hình từ `ops/monitoring/alertmanager-webhook.example.yml`, đặt đường dẫn tuyệt đối tại `ALERTMANAGER_CONFIG` rồi cập nhật stack.

Các cổng quản trị và DB ở mạng Compose riêng. Có thể xem Grafana từ xa qua SSH tunnel vào port 3001. Docker giữ log có xoay vòng. Dùng `docker compose --env-file .runtime/.env logs --tail 100 commerce content web` để xem sự cố cục bộ. Trên host triển khai, bundle và digest đang hoạt động nằm tại `current`; thư mục `backups/` chứa SQL và ảnh theo từng dịch vụ phục vụ khôi phục.

## Diễn tập khôi phục

Trên một stack cục bộ dành riêng cho diễn tập, dừng `web`, `commerce` và `content` trước khi khôi phục. Chọn đường dẫn tuyệt đối đến snapshot và chạy các lệnh sau trong Git Bash hoặc Bash. Mỗi file SQL thay thế bảng ở schema đích.

```bash
snapshot=/duong-dan/den/snapshot
compose=(docker compose --env-file .runtime/.env)
"${compose[@]}" stop web commerce content
for domain in commerce content; do
  gzip -dc "$snapshot/$domain.sql.gz" | "${compose[@]}" exec -T "$domain-db" sh -ec \
    'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot "$MYSQL_DATABASE"'
  gzip -dc "$snapshot/$domain-uploads.tar.gz" | "${compose[@]}" cp - "$domain:/data/uploads/"
done
"${compose[@]}" up -d --wait
bash ops/smoke.sh http://localhost:8080
```

Đối chiếu số bản ghi, một đơn hàng và một ảnh đã tải lên với bản sao nguồn.
