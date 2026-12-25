# LuminaBooks — Hệ thống Thương mại Điện tử Nhà sách Trực tuyến & Trợ lý AI

**LuminaBooks** là nền tảng bán sách trực tuyến theo kiến trúc Microservices gồm 3 dịch vụ **Quarkus 3.39 (Java 21)** (`commerce-service`, `content-service`, `ai-service`), giao diện **React 19 + TypeScript + Tailwind CSS v4**, cổng **Nginx** tích hợp rate-limit & security headers, bộ giám sát **Prometheus / Grafana / Alertmanager / Blackbox Exporter** và trợ lý tư vấn sách **Lumina AI** dùng **Google Gemini API** (`gemini-4-hydrogen` kèm cơ chế tự thử lại & chuyển dự phòng `gemini-3.5-flash-lite` / `gemini-3.1-flash-lite`).

> **Tài liệu bản Word đầy đủ (định dạng sẵn để in ấn/nộp báo cáo):** [docs/Huong-Dan-Cai-Dat-Va-Trien-Khai-LuminaBooks.docx](docs/Huong-Dan-Cai-Dat-Va-Trien-Khai-LuminaBooks.docx)

---

## Mục lục
1. [Kiến trúc & Thành phần Hệ thống](#1-kiến-trúc--thành-phần-hệ-thống)
2. [Yêu cầu Hệ thống](#2-yêu-cầu-hệ-thống)
3. [Cài đặt & Chạy Cục bộ (Local)](#3-cài-đặt--chạy-cục-bộ-local)
4. [Cấu hình Biến môi trường, AI & VNPay](#4-cấu-hình-biến-môi-trường-ai--vnpay)
5. [Nạp dữ liệu mẫu vào Cơ sở dữ liệu](#5-nạp-dữ-liệu-mẫu-vào-cơ-sở-dữ-liệu)
6. [Triển khai Thực tế lên Server Production (Linux VPS)](#6-triển-khai-thực-tế-lên-server-production-linux-vps)
7. [Triển khai Tự động (CI/CD, Backup định kỳ & Rollback)](#7-triển-khai-tự-động-cicd-backup-định-kỳ--rollback)
8. [Kiểm thử & Giám sát](#8-kiểm-thử--giám-sát)
9. [Xử lý Sự cố Thường gặp](#9-xử-lý-sự-cố-thường-gặp)

---

## 1. Kiến trúc & Thành phần Hệ thống

```mermaid
flowchart LR
    User["Trình duyệt / Khách hàng & Admin"] -->|"HTTPS 443 (Prod) / HTTP 8080 (Local)"| Edge["Reverse Proxy (TLS / Certbot)"]
    Edge --> Web["web (Nginx + React 19 SPA)"]
    Web -->|"/api/* (trừ banners, contacts, ai)"| Commerce["commerce-service (Quarkus Java 21)"]
    Web -->|"/api/banners, /api/contacts"| Content["content-service (Quarkus Java 21)"]
    Web -->|"/api/ai/*"| AI["ai-service (Quarkus Java 21)"]
    Commerce --> CommerceDB[("commerce-db (MySQL 8.4)")]
    Content --> ContentDB[("content-db (MySQL 8.4)")]
    AI -->|"/internal/ai/context"| Commerce
    AI -->|"Interactions API v1"| Gemini["Google Gemini AI"]
    Commerce -->|"HMAC-SHA512"| VNPay["Cổng thanh toán VNPay"]
    Prom["Prometheus + Blackbox"] -->|"Metrics / Health"| Commerce
    Prom --> Content
    Prom --> AI
    Prom --> Web
    Prom --> Alert["Alertmanager"]
    Prom --> Grafana["Grafana Dashboard (:3001)"]
```

| Thành phần | Thư mục / Container | Vai trò chính |
| --- | --- | --- |
| **Common Library** | `BackEnd_BS/common` | `JpaStore`, `Paging` (trần 200 bản ghi/trang), `FileUploadService` (kiểm tra magic bytes), `GlobalExceptionHandler` |
| **Commerce Service** | `BackEnd_BS/commerce-service` (`commerce`) | Xác thực JWT RS256, sách, tác giả, thể loại, NXB, giỏ hàng, đơn hàng (Mua ngay & chọn món nguyên tử), voucher, VNPay, đánh giá, thống kê, API nội bộ `/internal/ai/context` |
| **Content Service** | `BackEnd_BS/content-service` (`content`) | Quản lý banner trang chủ và liên hệ khách hàng |
| **AI Service** | `BackEnd_BS/ai-service` (`ai`) | Microservice độc lập (stateless) xử lý trợ lý **Lumina AI** (phân tích ý định tiếng Việt, xếp hạng sách, gọi Google Gemini API với retry/fallback & dự phòng cục bộ) |
| **Frontend SPA & Gateway** | `FontEnd_BS` + `BackEnd_BS/ops/nginx` (`web`) | Giao diện khách hàng, cổng quản trị Admin, widget **Lumina AI**, rate-limiting & security headers |
| **Databases** | `commerce-db`, `content-db` | Hai instance MySQL 8.4 tách biệt theo domain, quản lý schema tự động bằng **Flyway** (`V1–V3`) |
| **Observability** | `prometheus`, `grafana`, `alertmanager`, `blackbox` | Thu thập metrics Micrometer, kiểm tra sức khỏe endpoint, dashboard & cảnh báo tự động |

---

## 2. Yêu cầu Hệ thống

### Môi trường máy cá nhân (Local)
- **Cách 1 (Khuyến nghị — Docker):** Docker Desktop (Windows/macOS) hoặc Docker Engine + Docker Compose v2 (Linux), Git, Git Bash (nếu dùng Windows), OpenSSL, `curl`.
- **Cách 2 (Chạy thủ công để code):** JDK 21 (Temurin/Oracle), Node.js 22 LTS + npm 10+, MySQL 8.4.
- **Tài nguyên tối thiểu:** RAM 4 GB trống (khuyến nghị 8 GB), ổ đĩa trống ≥ 6 GB.

### Môi trường máy chủ Production (Linux VPS)
- Hệ điều hành: Ubuntu 22.04 / 24.04 LTS (hoặc Debian 12).
- Cấu hình tối thiểu: 2 vCPU, 4 GB RAM, 40 GB SSD.
- Tên miền trỏ bản ghi `A` về IP máy chủ (ví dụ `luminabooks.vn`) để cấp chứng chỉ SSL/HTTPS tự động.

---

## 3. Cài đặt & Chạy Cục bộ (Local)

### Cách 1: Khởi chạy nhanh tự động 1 lệnh bằng Docker (Khuyến nghị)

1. **Clone mã nguồn:**
   ```bash
   git clone https://github.com/nnk15/LuminaBooks.git
   cd LuminaBooks/BackEnd_BS
   ```
2. **Chạy script khởi tạo & dựng toàn bộ stack** *(trên Windows mở **Git Bash**, trên Linux/macOS dùng Terminal)*:
   ```bash
   bash ops/start-local.sh
   ```
   Script `ops/start-local.sh` sẽ tự động thực hiện trọn gói:
   - Gọi `ops/init-env.sh .runtime` để sinh cặp khóa **JWT RSA-3072** (`public.pem`, `private.pem`) và file cấu hình `.runtime/.env` chứa mật khẩu ngẫu nhiên an toàn.
   - Build 3 Docker image (`commerce`, `content`, `web`) và khởi động 9 container với healthcheck.
   - Tự động chạy Flyway migration tạo bảng DB.
   - Chạy kiểm thử khói `ops/smoke.sh` xác nhận API công khai (`200`) và API bảo vệ (`401`).

3. **Truy cập ứng dụng:**
   - **Cửa hàng & API:** `http://127.0.0.1:8080` *(hoặc cổng `WEB_PORT` trong `.runtime/.env`)*
   - **Grafana Monitoring:** `http://127.0.0.1:3001` *(user: `admin`, mật khẩu `GRAFANA_ADMIN_PASSWORD` trong `.runtime/.env`)*
   - **Tài khoản Admin mặc định:** xem `ADMIN_USERNAME` và `ADMIN_PASSWORD` trong `BackEnd_BS/.runtime/.env`.

4. **Dừng / Khởi động lại hệ thống:**
   ```bash
   # Dừng nhưng giữ nguyên dữ liệu DB
   docker compose --env-file .runtime/.env -f compose.yaml down

   # Dừng và xóa sạch toàn bộ dữ liệu volume (cẩn thận!)
   docker compose --env-file .runtime/.env -f compose.yaml down -v
   ```

### Cách 2: Chạy thủ công phục vụ phát triển (Hot Reload)

1. Khởi động 2 cơ sở dữ liệu MySQL (có thể chỉ bật 2 container DB):
   ```bash
   cd BackEnd_BS
   bash ops/init-env.sh .runtime
   docker compose --env-file .runtime/.env -f compose.yaml up -d commerce-db content-db
   ```
2. Chạy Backend Quarkus Dev Mode (2 terminal riêng):
   ```bash
   # Terminal 1: Commerce Service (port 8080)
   cd BackEnd_BS
   ./mvnw -pl commerce-service quarkus:dev

   # Terminal 2: Content Service (port 8081)
   cd BackEnd_BS
   ./mvnw -pl content-service quarkus:dev -Dquarkus.http.port=8081
   ```
3. Chạy Frontend Vite Dev Server:
   ```bash
   cd FontEnd_BS
   npm ci
   npm run dev
   ```

---

## 4. Cấu hình Biến môi trường, AI & VNPay

File `BackEnd_BS/.runtime/.env` đã nằm trong `.gitignore` (không bao giờ đẩy lên Git). Các biến quan trọng:

| Biến môi trường | Mặc định / Tự sinh | Mô tả |
| --- | --- | --- |
| `COMMERCE_DB_PASSWORD`, `COMMERCE_DB_ROOT_PASSWORD` | Tự sinh (`init-env.sh`) | Mật khẩu DB `commerce` |
| `CONTENT_DB_PASSWORD`, `CONTENT_DB_ROOT_PASSWORD` | Tự sinh (`init-env.sh`) | Mật khẩu DB `content` |
| `JWT_PUBLIC_KEY_FILE`, `JWT_PRIVATE_KEY_FILE` | `.runtime/keys/*.pem` | Đường dẫn cặp khóa RSA-3072 ký và xác thực JWT |
| `ADMIN_USERNAME`, `ADMIN_PASSWORD` | `lumina-admin` / ngẫu nhiên | Tự động tạo tài khoản quản trị lần đầu khởi động |
| `WEB_BIND`, `WEB_PORT` | `127.0.0.1` / `8080` | IP và cổng bind cho Nginx Gateway (`web`) |
| `GRAFANA_PORT`, `GRAFANA_ADMIN_PASSWORD` | `3001` / ngẫu nhiên | Cổng và mật khẩu trang quản trị Grafana |
| `GEMINI_API_KEY` | *(trống)* | API key từ Google AI Studio để bật **Lumina AI** |
| `GEMINI_MODEL` | `gemini-4-hydrogen` | Model chính cho AI (tự chuyển `gemini-3.5-flash-lite` khi quá tải) |
| `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET` | `disabled` | Mã terminal và khóa bí mật HMAC-SHA512 của VNPay |
| `VNPAY_PAY_URL` | Sandbox URL | URL cổng thanh toán VNPay |
| `VNPAY_RETURN_URL`, `VNPAY_FRONTEND_RETURN_URL` | `http://localhost:8080/...` | URL callback Backend & trang hiển thị kết quả thanh toán |
| `BACKUP_RETENTION_DAYS` | `14` | Số ngày giữ bản sao lưu tự động trước khi dọn |

### Kích hoạt Trợ lý AI (Google Gemini)
1. Truy cập https://aistudio.google.com/apikey và tạo API key.
2. Thêm vào cuối file `BackEnd_BS/.runtime/.env`:
   ```env
   GEMINI_API_KEY=your_api_key_here
   GEMINI_MODEL=gemini-4-hydrogen
   ```
3. Khởi tạo lại container `ai`:
   ```bash
   cd BackEnd_BS
   docker compose --env-file .runtime/.env -f compose.yaml up -d --force-recreate ai
   ```
4. Kiểm tra trạng thái: `curl http://127.0.0.1:8080/api/ai/status` → trả về `{"enabled":true,"model":"gemini-4-hydrogen"}`.

---

## 5. Nạp dữ liệu mẫu vào Cơ sở dữ liệu

Hệ thống tách 2 database độc lập nên khi nạp dữ liệu từ file dump SQL:
- **`commerce-db` (`commerce`)** chứa 16 bảng: `users`, `addresses`, `authors`, `categories`, `publishers`, `books`, `book_author`, `book_category`, `carts`, `cart_items`, `orders`, `order_details`, `payments`, `reviews`, `vouchers`, `wishlists`.
- **`content-db` (`content`)** chứa 2 bảng: `banners`, `contacts`.

> **Lưu ý quan trọng:** Luôn dùng `INSERT INTO <table> (<danh_sách_cột>) VALUES ...` và `TRUNCATE` thay vì `DROP TABLE`, để giữ nguyên bảng `flyway_schema_history`, chỉ mục `V2` và cột `addresses.status` của migration `V3`.

Ví dụ nạp file SQL đã tách theo domain:
```bash
# Nạp dữ liệu vào commerce-db
docker cp import_commerce.sql <commerce-db-container>:/tmp/import_commerce.sql
docker exec <commerce-db-container> sh -c 'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD" commerce < /tmp/import_commerce.sql'

# Nạp dữ liệu vào content-db
docker cp import_content.sql <content-db-container>:/tmp/import_content.sql
docker exec <content-db-container> sh -c 'mysql --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD" content < /tmp/import_content.sql'
```

---

## 6. Triển khai Thực tế lên Server Production (Linux VPS)

### Bước 1: Chuẩn bị máy chủ Ubuntu 22.04/24.04
```bash
sudo apt update && sudo apt upgrade -y
sudo apt install -y ca-certificates curl gnupg git openssl ufw

# Cài đặt Docker Engine & Compose Plugin chính thức
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker $USER

# Bật tường lửa: chỉ mở SSH (22), HTTP (80), HTTPS (443)
sudo ufw allow OpenSSH
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw enable
```

### Bước 2: Khởi tạo thư mục trạng thái Production (`/opt/lumina-prod`)
```bash
sudo mkdir -p /opt/lumina-prod/releases
sudo chown -R $USER:$USER /opt/lumina-prod

# Clone bản phát hành đầu tiên
git clone https://github.com/nnk15/LuminaBooks.git /opt/lumina-prod/releases/v1.0.0

# Sinh cặp khóa RSA-3072 và file .env sản xuất
bash /opt/lumina-prod/releases/v1.0.0/BackEnd_BS/ops/init-env.sh /opt/lumina-prod
```

Chỉnh sửa `/opt/lumina-prod/.env` để bổ sung thông tin production:
```env
WEB_BIND=127.0.0.1
WEB_PORT=8080
GRAFANA_PORT=3001
BACKUP_RETENTION_DAYS=14

GEMINI_API_KEY=your_production_gemini_key
GEMINI_MODEL=gemini-4-hydrogen

VNPAY_TMN_CODE=your_vnpay_tmn_code
VNPAY_HASH_SECRET=your_vnpay_hash_secret
VNPAY_PAY_URL=https://pay.vnpay.vn/vpcpay.html
VNPAY_RETURN_URL=https://luminabooks.vn/api/payments/vnpay/return
VNPAY_FRONTEND_RETURN_URL=https://luminabooks.vn/vnpay-return
```

### Bước 3: Cấu hình HTTPS (SSL/TLS) bằng Nginx Host + Certbot
```bash
sudo apt install -y nginx certbot python3-certbot-nginx
```
Tạo file `/etc/nginx/sites-available/luminabooks.vn`:
```nginx
server {
    listen 80;
    server_name luminabooks.vn www.luminabooks.vn;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        client_max_body_size 10m;
    }
}
```
Kích hoạt site và cấp chứng chỉ Let's Encrypt tự động gia hạn:
```bash
sudo ln -s /etc/nginx/sites-available/luminabooks.vn /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
sudo certbot --nginx -d luminabooks.vn -d www.luminabooks.vn --redirect
```

### Bước 4: Triển khai bản phát hành bằng `ops/deploy.sh` (Có tự động Rollback)
Tạo file `images.env` trong thư mục release (`/opt/lumina-prod/releases/v1.0.0/BackEnd_BS/images.env`):
```env
COMMERCE_IMAGE=ghcr.io/nnk15/lumina-commerce:v1.0.0
CONTENT_IMAGE=ghcr.io/nnk15/lumina-content:v1.0.0
WEB_IMAGE=ghcr.io/nnk15/lumina-web:v1.0.0
```
Chạy lệnh deploy an toàn:
```bash
bash /opt/lumina-prod/releases/v1.0.0/BackEnd_BS/ops/deploy.sh \
  /opt/lumina-prod \
  /opt/lumina-prod/releases/v1.0.0/BackEnd_BS \
  lumina-prod
```
Quy trình diễn ra tự động trong `deploy.sh`:
1. Khóa tiến trình bằng `flock` (`deployment.lock`) để không xung đột với lịch backup.
2. Pull sẵn 3 Docker image mới.
3. Nếu đã có bản chạy trước đó (`current`), tự động **backup nóng toàn bộ DB + thư mục uploads** và kiểm tra `gzip -t`.
4. Khởi động bản mới (`up -d --no-build --wait --wait-timeout 240`) và chạy `ops/smoke.sh`.
5. Nếu đạt tất cả kiểm tra → chuyển symlink `current` nguyên tử sang bản mới. Nếu lỗi → **tự động rollback** về bản trước đó!

---

## 7. Triển khai Tự động (CI/CD, Backup định kỳ & Rollback)

### 7.1. CI tự động trên GitHub Actions (`.github/workflows/ci.yml`)
Mỗi khi `push` hoặc tạo Pull Request vào nhánh `main`, GitHub Actions tự động chạy song song:
- **Job `backend`:** JDK 21 (Temurin) + `mvn -B verify` (compile & chạy toàn bộ **44 unit tests**).
- **Job `frontend`:** Node 22 + `npm ci` + `npm run lint` (`tsc --noEmit`) + `npm run build` (`vite build`).

### 7.2. CD triển khai tự động (`.github/workflows/deploy.yml`)
Khi đẩy tag phát hành (ví dụ `git tag v1.0.0 && git push origin v1.0.0`) hoặc bấm **Run workflow** trong tab **Actions → LuminaBooks CD**:
1. Build và push 3 Docker image (`lumina-commerce`, `lumina-content`, `lumina-web`) lên **GitHub Container Registry (GHCR)** theo mã commit SHA.
2. Tạo file `images.env` gắn đúng tag image vừa build.
3. Kết nối SSH sang Production Server, tải thư mục release (`compose.yaml`, `ops/`, `images.env`) và gọi `ops/deploy.sh` để triển khai tự động kèm backup & tự động rollback nếu smoke test thất bại.

**Cấu hình GitHub Repository Secrets cần thiết** (*Settings → Secrets and variables → Actions*):
| Secret | Giá trị |
| --- | --- |
| `DEPLOY_HOST` | IP hoặc tên miền máy chủ Production |
| `DEPLOY_USER` | Tài khoản Linux chạy Docker (ví dụ `deploy`) |
| `DEPLOY_SSH_KEY` | Nội dung Private SSH Key của tài khoản `DEPLOY_USER` |
| `DEPLOY_PORT` | Cổng SSH *(tùy chọn, mặc định `22`)* |
| `DEPLOY_STATE_DIR` | Thư mục trạng thái *(tùy chọn, mặc định `/opt/lumina-prod`)* |

### 7.3. Sao lưu tự động hàng ngày bằng Cron & Khôi phục
Thêm lịch chạy tự động vào `crontab -e` trên server Production (sao lưu lúc 02:00 sáng mỗi ngày và tự xóa bản cũ hơn 14 ngày):
```cron
0 2 * * * /bin/bash /opt/lumina-prod/current/ops/backup.sh /opt/lumina-prod lumina-prod >> /opt/lumina-prod/backup.log 2>&1
```

**Khôi phục (Restore) từ 1 bản snapshot:**
```bash
SNAP=/opt/lumina-prod/backups/<tên-thư-mục-snapshot>
# Khôi phục commerce-db
gunzip -c "$SNAP/commerce.sql.gz" | docker exec -i lumina-prod-commerce-db-1 \
  sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot commerce'
# Khôi phục content-db
gunzip -c "$SNAP/content.sql.gz" | docker exec -i lumina-prod-content-db-1 \
  sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot content'
```

---

## 8. Kiểm thử & Giám sát

### Chạy kiểm thử cục bộ
```bash
# Backend (44 unit tests)
cd BackEnd_BS
./mvnw -B verify

# Frontend (TypeScript + Production build)
cd FontEnd_BS
npm ci
npm run lint
npm run build

# Smoke test toàn hệ thống đang chạy
cd BackEnd_BS
bash ops/smoke.sh http://127.0.0.1:8080
```

### Truy cập Grafana an toàn trên Production
Grafana mặc định chỉ bind vào `127.0.0.1:3001` (không phơi ra Internet). Mở từ máy cá nhân qua SSH Tunnel:
```bash
ssh -L 3001:127.0.0.1:3001 deploy@luminabooks.vn
# Sau đó mở trình duyệt tại http://localhost:3001
```

---

## 9. Xử lý Sự cố Thường gặp

| Triệu chứng | Nguyên nhân | Cách khắc phục |
| --- | --- | --- |
| Cổng `8080` hoặc `3001` báo đã được sử dụng | Dịch vụ khác đang chiếm cổng | Đổi `WEB_PORT=18080`, `GRAFANA_PORT=13001` trong `.runtime/.env` rồi chạy lại `docker compose up -d` |
| Container `commerce` báo lỗi không đọc được khóa JWT | Đường dẫn Windows/quyền file khóa sai | Chạy lại `bash ops/init-env.sh .runtime` và kiểm tra `JWT_PUBLIC_KEY_FILE`, `JWT_PRIVATE_KEY_FILE` |
| Chatbot AI chỉ trả lời cục bộ / báo bận | Chưa thêm `GEMINI_API_KEY` hoặc Google 503 tạm thời | Thêm `GEMINI_API_KEY` vào `.runtime/.env` và `--force-recreate commerce`; hệ thống đã tự chuyển dự phòng sang `gemini-3.5-flash-lite` khi `gemini-4-hydrogen` quá tải |
| `docker compose --build` lỗi `x509: unknown authority` | Mạng nội bộ có proxy chèn chứng chỉ TLS | Thêm CA của mạng vào Docker Desktop / hệ thống, hoặc build artifact cục bộ (`mvnw package` + `npm run build`) |
| `git push` trên Windows lỗi `SEC_E_UNTRUSTED_ROOT` | Git schannel không tin cậy root CA | Chạy `git config --local http.sslBackend openssl` |
