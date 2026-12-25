# Hướng dẫn Deploy LuminaBooks Miễn Phí (0đ, Không Cần Thẻ Tín Dụng)

Kiến trúc miễn phí 100% (khu vực **Singapore** cho độ trễ thấp từ Việt Nam):

| Thành phần | Nền tảng miễn phí | Vai trò |
| --- | --- | --- |
| **Database (`commerce` + `content`)** | **TiDB Cloud Starter** (5 GiB free, tương thích MySQL 8) | Chứa cả 2 database `commerce` và `content` trên 1 cluster |
| **Backend (`commerce` + `content`)** | **Render Free Web Services** (Docker, 512 MB RAM/service) | Chạy 2 microservice Quarkus Java 21 |
| **Frontend + Reverse Proxy** | **Render Free Static Site** (CDN miễn phí, không sleep) | Phục vụ React 19 SPA và rewrite `/api/*`, `/uploads/*` sang 2 backend cùng domain (không lỗi CORS) |

---

## Bước 1: Tạo Database miễn phí trên TiDB Cloud (2 phút)

1. Vào **https://tidbcloud.com** → đăng nhập nhanh bằng tài khoản **GitHub** hoặc **Google** (không cần thẻ tín dụng).
2. Bấm **Create Cluster** → chọn gói **Starter** (Miễn phí) → chọn Region **Singapore (`ap-southeast-1`)** → bấm **Create**.
3. Sau khi cluster sẵn sàng (~30 giây), bấm **Connect** → bấm **Generate Password** và lưu lại 3 thông số:
   - **Host**: dạng `gateway01.ap-southeast-1.prod.aws.tidbcloud.com`
   - **Username**: dạng `2abcXYZ.root`
   - **Password**: chuỗi mật khẩu vừa sinh
4. Mở tab **SQL Editor** trên TiDB Cloud và chạy 2 dòng sau để tạo sẵn 2 database:
   ```sql
   CREATE DATABASE IF NOT EXISTS commerce CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   CREATE DATABASE IF NOT EXISTS content CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```

Chuỗi `DB_URL` để dán vào Render ở Bước 3 sẽ có dạng:
- **Cho `luminabooks-nnk15-commerce`**:
  ```text
  jdbc:mysql://<HOST>:4000/commerce?sslMode=VERIFY_IDENTITY&enabledTLSProtocols=TLSv1.2,TLSv1.3&connectionTimeZone=Asia/Bangkok&forceConnectionTimeZoneToSession=true
  ```
- **Cho `luminabooks-nnk15-content`**:
  ```text
  jdbc:mysql://<HOST>:4000/content?sslMode=VERIFY_IDENTITY&enabledTLSProtocols=TLSv1.2,TLSv1.3&connectionTimeZone=Asia/Bangkok&forceConnectionTimeZoneToSession=true
  ```

---

## Bước 2: Sinh cặp khóa JWT RSA-3072 dạng Base64

Mở **Git Bash** tại thư mục dự án và chạy:
```bash
bash BackEnd_BS/ops/gen-cloud-jwt.sh
```
Lệnh sẽ in ra 2 chuỗi `JWT_PUBLIC_KEY_B64` và `JWT_PRIVATE_KEY_B64` để dán vào Render ở Bước 3.

> Lưu ý: cả `luminabooks-nnk15-commerce` và `luminabooks-nnk15-content` **phải dùng chung cùng 1 giá trị `JWT_PUBLIC_KEY_B64`**.

---

## Bước 3: Deploy 1-Click toàn bộ Web + 2 Backend lên Render (5 phút)

1. Vào **https://dashboard.render.com** → đăng nhập bằng **GitHub** (không cần thẻ tín dụng).
2. Bấm **New +** → chọn **Blueprint**.
3. Chọn repository **`nnk15/LuminaBooks`** (nhánh `main`). Render sẽ tự đọc file `render.yaml` ở thư mục gốc và tạo sẵn 3 dịch vụ:
   - `luminabooks-nnk15-commerce`
   - `luminabooks-nnk15-content`
   - `luminabooks-nnk15-web`
4. Điền các biến môi trường còn trống trên màn hình Blueprint:
   - **`luminabooks-nnk15-commerce`**:
     - `DB_URL`: chuỗi JDBC `.../commerce?...` ở Bước 1
     - `DB_USER`: Username TiDB Cloud
     - `DB_PASSWORD`: Password TiDB Cloud
     - `JWT_PUBLIC_KEY_B64`: chuỗi public key ở Bước 2
     - `JWT_PRIVATE_KEY_B64`: chuỗi private key ở Bước 2
     - `ADMIN_PASSWORD`: mật khẩu đăng nhập Admin (tài khoản là `lumina-admin`)
     - `GEMINI_API_KEY`: API key từ https://aistudio.google.com/apikey *(có thể để trống nếu chưa dùng AI)*
   - **`luminabooks-nnk15-content`**:
     - `DB_URL`: chuỗi JDBC `.../content?...` ở Bước 1
     - `DB_USER`: Username TiDB Cloud
     - `DB_PASSWORD`: Password TiDB Cloud
     - `JWT_PUBLIC_KEY_B64`: **cùng chuỗi** public key ở Bước 2
5. Bấm **Apply** → chờ ~3–5 phút để Render build Docker images và React SPA.
6. Khi cả 3 dịch vụ báo **Live**, mở website tại:
   - **`https://luminabooks-nnk15-web.onrender.com`**
   - Trang Admin: **`https://luminabooks-nnk15-web.onrender.com/admin`** (đăng nhập bằng `lumina-admin` + `ADMIN_PASSWORD`).

> **Kiểm tra tên miền:** Nếu Render tự thêm hậu tố vào tên service backend (ví dụ `luminabooks-nnk15-commerce-xxxx.onrender.com`), vào mục **Redirects/Rewrites** của `luminabooks-nnk15-web` và cập nhật lại URL đích cho khớp.

---

## Bước 4 (Tùy chọn): Nạp dữ liệu mẫu vào TiDB Cloud

Sau khi `commerce` và `content` khởi động xong (Flyway đã tự tạo đầy đủ bảng `V1–V3`), bạn có thể nạp dữ liệu mẫu từ máy cá nhân bằng MySQL CLI:
```bash
mysql --host <HOST> --port 4000 --user <DB_USER> --password --ssl-mode=VERIFY_IDENTITY --default-character-set=utf8mb4 < docs/LuminaBooks_Data.sql
```
*(Nếu không cài MySQL CLI, có thể mở `docs/LuminaBooks_Data.sql` và chạy từng phần `INSERT` trong tab **SQL Editor** của TiDB Cloud).*

---

## Lưu ý khi chạy trên gói Free

- **Cold start:** Hai backend trên Render Free sẽ tự ngủ sau **15 phút** không có truy cập; lần mở đầu tiên sau khi ngủ mất khoảng **30–50 giây** để đánh thức (Frontend đã cấu hình timeout `60s` để chờ ổn định). Có thể dùng **UptimeRobot** miễn phí ping `/q/health/ready` mỗi 14 phút nếu muốn giữ server luôn thức trong buổi demo.
- **Ổ đĩa tạm (Ephemeral disk):** Ảnh mới upload lên `/data/uploads` sẽ bị xóa khi container khởi động lại/ngủ. Đối với ảnh sách/banner cố định, khuyến nghị dùng URL ảnh trực tuyến (`https://...`).
