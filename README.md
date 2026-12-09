# LuminaBooks

Hệ thống thương mại điện tử bán sách **LuminaBooks** gồm hai microservice **Quarkus (Java 21)**, giao diện **React 19 + TypeScript + Tailwind CSS v4**, cổng **Nginx**, giám sát **Prometheus/Grafana/Alertmanager** và trợ lý tư vấn sách **Lumina AI** sử dụng **Google Gemini 4 Hydrogen**.

## Cấu trúc dự án

| Thư mục | Vai trò | Công nghệ chính |
| --- | --- | --- |
| `BackEnd_BS/common` | Thư viện dùng chung (`JpaStore`, `Paging`, `FileUploadService`, `GlobalExceptionHandler`) | Java 21, Quarkus |
| `BackEnd_BS/commerce-service` | Tài khoản, JWT RS256, sách, danh mục, tác giả, NXB, giỏ hàng, đơn hàng, voucher, VNPay, đánh giá, thống kê, **Lumina AI** | Quarkus 3.39, MySQL 8.4, Flyway, Gemini Interactions API |
| `BackEnd_BS/content-service` | Banner và liên hệ khách hàng | Quarkus 3.39, MySQL 8.4, Flyway |
| `FontEnd_BS` | Giao diện khách hàng, cổng quản trị Admin và widget chatbot **Lumina AI** | React 19, Vite 6, TypeScript, Tailwind v4 |

## Chạy cục bộ nhanh

1. Khởi động Docker Desktop (Linux containers).
2. Từ thư mục `BackEnd_BS` (dùng Git Bash trên Windows hoặc Bash trên Linux):
   ```bash
   bash ops/start-local.sh
   ```
3. Mở trình duyệt tại `http://localhost:8080` (hoặc `http://127.0.0.1:18080` theo `WEB_PORT` trong `.runtime/.env`) và Grafana tại `http://localhost:3001`.

## Kích hoạt trợ lý AI (Google Gemini 4 Hydrogen)

1. Tạo API key miễn phí tại https://aistudio.google.com/apikey.
2. Thêm vào file `BackEnd_BS/.runtime/.env` (được `.gitignore`, không đẩy lên Git):
   ```env
   GEMINI_API_KEY=your_api_key_here
   GEMINI_MODEL=gemini-4-hydrogen
   ```
3. Khởi tạo lại container `commerce`:
   ```bash
   docker compose --env-file .runtime/.env up -d --force-recreate commerce
   ```

## Kiểm thử

- **Backend**:
  ```bash
  cd BackEnd_BS
  ./mvnw verify
  ```
- **Frontend**:
  ```bash
  cd FontEnd_BS
  npm ci
  npm run lint
  npm run build
  ```
