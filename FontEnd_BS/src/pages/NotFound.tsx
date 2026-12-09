import { Link } from "react-router-dom";

export default function NotFound() {
  return (
    <div className="customer-theme min-h-[calc(100vh-80px)] flex items-center justify-center bg-background text-on-background font-sans px-4 py-16">
      <div className="w-full max-w-xl rounded-xl border border-outline-variant bg-surface p-6 sm:p-10 text-center shadow-md">
        <div className="mb-5 inline-flex h-16 w-16 items-center justify-center rounded-full bg-primary/10 text-primary text-2xl font-bold">
          404
        </div>
        <h1 className="font-serif text-2xl sm:text-3xl font-bold text-on-surface mb-3">
          Trang không tồn tại
        </h1>
        <p className="text-sm md:text-[15px] text-on-surface-variant mb-8">
          Trang bạn vừa truy cập không có trong hệ thống. Vui lòng kiểm tra lại
          đường dẫn hoặc quay về trang chủ.
        </p>
        <Link
          to="/"
          className="inline-flex items-center justify-center rounded-full bg-primary px-8 py-4 text-sm font-semibold text-on-primary transition hover:bg-primary-container"
        >
          Quay về trang chủ
        </Link>
      </div>
    </div>
  );
}
