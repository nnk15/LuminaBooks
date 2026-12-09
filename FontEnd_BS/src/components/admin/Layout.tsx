import React, { useEffect, useState } from "react";
import { Outlet, useLocation } from "react-router-dom";
import { Sidebar } from "./Sidebar";
import { Header } from "./Header";

const ADMIN_ROUTE_TITLES: Record<string, string> = {
  "/admin/dashboard": "Tổng quan",
  "/admin/books": "Quản lý sách",
  "/admin/orders": "Quản lý đơn hàng",
  "/admin/customers": "Khách hàng",
  "/admin/attributes": "Thuộc tính sách",
  "/admin/vouchers": "Mã giảm giá",
  "/admin/banners": "Quản lý banner",
  "/admin/reviews": "Đánh giá sản phẩm",
  "/admin/contact": "Liên hệ khách hàng",
};

interface LayoutProps {
  children?: React.ReactNode;
}

export function Layout({ children }: LayoutProps) {
  const location = useLocation();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const pageTitle = ADMIN_ROUTE_TITLES[location.pathname] ?? "Quản trị Lumina";

  useEffect(() => {
    document.body.classList.add("admin-page");

    return () => {
      document.body.classList.remove("admin-page");
    };
  }, []);

  return (
    <div className="flex h-screen overflow-hidden bg-background">
      <Sidebar isOpen={sidebarOpen} onClose={() => setSidebarOpen(false)} />
      <div className="flex-1 flex flex-col md:ml-[280px] overflow-hidden">
        <Header
          title={pageTitle}
          onMenuToggle={() => setSidebarOpen((prev) => !prev)}
        />
        <main className="flex-1 overflow-y-auto p-4 md:p-8">
          <div className="max-w-[1440px] mx-auto">{children ?? <Outlet />}</div>
        </main>
      </div>
    </div>
  );
}
