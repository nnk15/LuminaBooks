import { Suspense, lazy } from "react";
import {
  BrowserRouter as Router,
  Routes,
  Route,
  Navigate,
} from "react-router-dom";
import Layout from "./components/layout/Layout";
import Home from "./pages/Home";
import Products from "./pages/Products";
import ProductDetail from "./pages/ProductDetail";
import Login from "./pages/Login";
import Register from "./pages/Register";
import UserProtectedRoute from "./components/UserProtectedRoute";
import { ProtectedRoute, RedirectIfAdmin } from "./components/ProtectedRoute";
import ErrorBoundary from "./components/ErrorBoundary";
import ScrollToTop from "./components/ScrollToTop";

const Cart = lazy(() => import("./pages/Cart"));
const Wishlist = lazy(() => import("./pages/Wishlist"));
const Checkout = lazy(() => import("./pages/Checkout"));
const UserProfile = lazy(() => import("./pages/UserProfile"));
const PaymentReturn = lazy(() => import("./pages/PaymentReturn"));
const VnPayReturn = lazy(() => import("./pages/VnPayReturn"));
const PaymentSuccess = lazy(() => import("./pages/PaymentSuccess"));
const Contact = lazy(() => import("./pages/Contact"));
const AboutUs = lazy(() => import("./pages/AboutUs"));
const TopTrending = lazy(() => import("./pages/TopTrending"));
const InfoPage = lazy(() => import("./pages/InfoPage"));
const NotFound = lazy(() => import("./pages/NotFound"));

const AdminLayout = lazy(() =>
  import("./components/admin/Layout").then((m) => ({ default: m.Layout })),
);
const Dashboard = lazy(() =>
  import("./pages/admin/Dashboard").then((m) => ({ default: m.Dashboard })),
);
const BookManagement = lazy(() =>
  import("./pages/admin/BookManagement").then((m) => ({
    default: m.BookManagement,
  })),
);
const OrderManagement = lazy(() =>
  import("./pages/admin/OrderManagement").then((m) => ({
    default: m.OrderManagement,
  })),
);
const CustomerManagement = lazy(() =>
  import("./pages/admin/CustomerManagement").then((m) => ({
    default: m.CustomerManagement,
  })),
);
const VoucherManagement = lazy(() =>
  import("./pages/admin/VoucherManagement").then((m) => ({
    default: m.VoucherManagement,
  })),
);
const AttributeManagement = lazy(() =>
  import("./pages/admin/AttributeManagement").then((m) => ({
    default: m.AttributeManagement,
  })),
);
const ContactManagement = lazy(() =>
  import("./pages/admin/ContactManagement").then((m) => ({
    default: m.ContactManagement,
  })),
);
const BannerManagement = lazy(() =>
  import("./pages/admin/BannerManagement").then((m) => ({
    default: m.BannerManagement,
  })),
);
const ReviewManagement = lazy(() =>
  import("./pages/admin/ReviewManagement").then((m) => ({
    default: m.ReviewManagement,
  })),
);

function RouteLoader() {
  return (
    <div className="min-h-[40vh] flex items-center justify-center">
      <div className="h-10 w-10 rounded-full border-4 border-primary border-t-transparent animate-spin" />
    </div>
  );
}

export default function App() {
  return (
    <ErrorBoundary>
      <Router>
        <ScrollToTop />
        <Suspense fallback={<RouteLoader />}>
          <Routes>
          <Route
            path="/"
            element={
              <RedirectIfAdmin>
                <Layout />
              </RedirectIfAdmin>
            }
          >
            <Route index element={<Home />} />
            <Route path="products" element={<Products />} />
            <Route path="products/:id" element={<ProductDetail />} />
            <Route
              path="cart"
              element={
                <UserProtectedRoute>
                  <Cart />
                </UserProtectedRoute>
              }
            />
            <Route
              path="wishlist"
              element={
                <UserProtectedRoute>
                  <Wishlist />
                </UserProtectedRoute>
              }
            />
            <Route
              path="checkout"
              element={
                <UserProtectedRoute>
                  <Checkout />
                </UserProtectedRoute>
              }
            />
            <Route
              path="profile"
              element={
                <UserProtectedRoute>
                  <UserProfile />
                </UserProtectedRoute>
              }
            />
            <Route path="payment-return" element={<PaymentReturn />} />
            <Route path="vnpay-return" element={<VnPayReturn />} />
            <Route path="payment-success" element={<PaymentSuccess />} />
            <Route path="about" element={<AboutUs />} />
            <Route path="top-trending" element={<TopTrending />} />
            <Route path="contact" element={<Contact />} />
            <Route path="faq" element={<InfoPage topic="faq" />} />
            <Route path="shipping" element={<InfoPage topic="shipping" />} />
            <Route path="returns" element={<InfoPage topic="returns" />} />
            <Route path="privacy" element={<InfoPage topic="privacy" />} />
            <Route path="terms" element={<InfoPage topic="terms" />} />
            <Route path="login" element={<Login />} />
            <Route path="register" element={<Register />} />
            <Route path="*" element={<NotFound />} />
          </Route>

          <Route element={<ProtectedRoute allowedRole="ADMIN" />}>
            <Route path="admin" element={<AdminLayout />}>
              <Route
                index
                element={<Navigate to="/admin/dashboard" replace />}
              />
              <Route path="dashboard" element={<Dashboard />} />
              <Route path="books" element={<BookManagement />} />
              <Route path="orders" element={<OrderManagement />} />
              <Route path="customers" element={<CustomerManagement />} />
              <Route path="vouchers" element={<VoucherManagement />} />
              <Route path="attributes" element={<AttributeManagement />} />
              <Route path="contact" element={<ContactManagement />} />
              <Route path="banners" element={<BannerManagement />} />
              <Route path="reviews" element={<ReviewManagement />} />
            </Route>
          </Route>
          </Routes>
        </Suspense>
      </Router>
    </ErrorBoundary>
  );
}
