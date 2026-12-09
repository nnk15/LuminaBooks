import { useEffect, useState } from "react";
import { Link, NavLink, useNavigate } from "react-router-dom";
import {
  ShoppingCart,
  User,
  Heart,
  Menu,
  X,
  LogOut,
  UserCircle2,
} from "lucide-react";
import { toast } from "react-toastify";
import { useAuth } from "../../contexts/AuthContext";
import { useCart } from "../../contexts/CartContext";

export default function Header() {
  const navigate = useNavigate();
  const { user, isAuthenticated, logout } = useAuth();
  const { cartCount, clearCartCount } = useCart();
  const [isScrolled, setIsScrolled] = useState(() => window.scrollY > 0);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  useEffect(() => {
    const updateScrollState = () => setIsScrolled(window.scrollY > 0);

    window.addEventListener("scroll", updateScrollState, { passive: true });
    return () => window.removeEventListener("scroll", updateScrollState);
  }, []);

  const handleLogout = () => {
    logout();
    clearCartCount();
    navigate("/login");
  };

  return (
    <header
      className={`sticky top-0 z-50 border-b text-primary transition-[background-color,border-color,box-shadow,backdrop-filter] duration-300 ${
        isScrolled
          ? "bg-background/95 backdrop-blur-lg border-outline-variant shadow-sm"
          : "bg-background border-outline-variant/40 shadow-none"
      }`}
    >
      <div className="max-w-[1440px] mx-auto px-4 md:px-10 min-h-20 md:min-h-24 flex flex-wrap items-center justify-between gap-x-6 gap-y-2 py-2.5 lg:grid lg:grid-cols-[1fr_auto_1fr] lg:py-0">
        <div className="flex shrink-0 items-center gap-3 lg:gap-4">
          <button
            type="button"
            onClick={() => setMobileMenuOpen((prev) => !prev)}
            aria-label={mobileMenuOpen ? "Đóng menu" : "Mở menu điều hướng"}
            aria-expanded={mobileMenuOpen}
            className="md:hidden p-2 -ml-2 text-on-surface-variant hover:bg-surface-variant/50 rounded-full transition-colors"
          >
            {mobileMenuOpen ? (
              <X className="w-7 h-7" />
            ) : (
              <Menu className="w-7 h-7" />
            )}
          </button>
          <Link
            to="/"
            className="text-2xl md:text-3xl lg:text-[34px] font-serif font-bold text-primary tracking-tight whitespace-nowrap leading-none"
          >
            Lumina Books
          </Link>
        </div>

        <nav className="customer-nav order-3 hidden w-full md:flex flex-wrap items-center justify-center gap-x-7 lg:gap-x-9 gap-y-1 text-base lg:text-[18px] font-medium lg:order-none lg:w-auto lg:justify-self-center">
          <NavLink
            to="/"
            className="text-on-surface hover:text-primary transition-colors py-2 relative group"
          >
            Trang chủ
            <span className="absolute bottom-0 left-0 w-full h-[2px] bg-primary scale-x-0 group-hover:scale-x-100 transition-transform origin-left"></span>
          </NavLink>

          <NavLink
            to="/products"
            className="text-on-surface-variant hover:text-primary transition-colors py-2 relative group"
          >
            Sản phẩm
            <span className="absolute bottom-0 left-0 w-full h-[2px] bg-primary scale-x-0 group-hover:scale-x-100 transition-transform origin-left"></span>
          </NavLink>

          <NavLink
            to="/about"
            className="text-on-surface-variant hover:text-primary transition-colors py-2 relative group"
          >
            Về chúng tôi
            <span className="absolute bottom-0 left-0 w-full h-[2px] bg-primary scale-x-0 group-hover:scale-x-100 transition-transform origin-left"></span>
          </NavLink>

          <NavLink
            to="/top-trending"
            className="text-on-surface-variant hover:text-primary transition-colors py-2 relative group"
          >
            BXH Bán Chạy
            <span className="absolute bottom-0 left-0 w-full h-[2px] bg-primary scale-x-0 group-hover:scale-x-100 transition-transform origin-left"></span>
          </NavLink>
        </nav>

        <div className="ml-auto flex max-w-full flex-wrap items-center justify-end gap-1.5 lg:ml-0 lg:gap-2.5 lg:justify-self-end">
          <button
            type="button"
            onClick={() => {
              if (isAuthenticated) {
                navigate("/wishlist");
              } else {
                toast.info("Vui lòng đăng nhập để xem yêu thích.");
                navigate("/login");
              }
            }}
            className="p-2.5 text-on-surface-variant hover:text-primary hover:bg-surface-variant/50 rounded-full transition-all"
          >
            <Heart className="w-6 h-6 md:w-7 md:h-7" />
          </button>
          <button
            type="button"
            onClick={() => {
              if (isAuthenticated) {
                navigate("/cart");
              } else {
                toast.info("Vui lòng đăng nhập để xem giỏ hàng.");
                navigate("/login");
              }
            }}
            className="p-2.5 text-on-surface-variant hover:text-primary hover:bg-surface-variant/50 rounded-full transition-all relative"
          >
            <ShoppingCart className="w-6 h-6 md:w-7 md:h-7" />
            <span className="absolute top-0.5 right-0.5 bg-error text-on-error text-xs font-bold min-w-[20px] h-[20px] px-1 rounded-full flex items-center justify-center translate-x-1/4 -translate-y-1/4 border-2 border-surface leading-none">
              {cartCount}
            </span>
          </button>
          {isAuthenticated && user ? (
            <div className="flex items-center gap-1.5 rounded-lg border border-outline-variant bg-surface px-1.5 py-1">
              <Link
                to="/profile"
                aria-label="Tài khoản của tôi"
                className="flex h-10 w-10 items-center justify-center rounded-full text-on-surface-variant transition hover:bg-surface-variant/50 hover:text-primary"
              >
                <UserCircle2 className="w-6 h-6" />
              </Link>
              <button
                onClick={handleLogout}
                className="flex items-center gap-1.5 rounded-full border border-outline px-3 py-1.5 text-[15px] text-on-surface-variant hover:text-primary hover:border-primary transition"
              >
                <LogOut className="w-4 h-4" />
                Đăng xuất
              </button>
            </div>
          ) : (
            <Link
              to="/login"
              className="p-2.5 text-on-surface-variant hover:text-primary hover:bg-surface-variant/50 rounded-full transition-all"
            >
              <User className="w-6 h-6 md:w-7 md:h-7" />
            </Link>
          )}
        </div>
      </div>

      {mobileMenuOpen && (
        <nav
          aria-label="Điều hướng di động"
          className="md:hidden border-t border-outline-variant/60 bg-background px-4 py-3 flex flex-col gap-1 font-medium"
        >
          {[
            { to: "/", label: "Trang chủ" },
            { to: "/products", label: "Sản phẩm" },
            { to: "/about", label: "Về chúng tôi" },
            { to: "/top-trending", label: "BXH Bán Chạy" },
            { to: "/contact", label: "Liên hệ" },
          ].map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              onClick={() => setMobileMenuOpen(false)}
              className={({ isActive }) =>
                `rounded-xl px-3.5 py-3 text-base transition-colors ${
                  isActive
                    ? "bg-primary/10 text-primary font-semibold"
                    : "text-on-surface-variant hover:bg-surface-variant/40 hover:text-primary"
                }`
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
      )}
    </header>
  );
}
