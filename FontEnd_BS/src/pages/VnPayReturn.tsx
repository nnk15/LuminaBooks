import { useEffect, useState } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { getAuthToken } from "../lib/authStorage";
import { getOrderDetail } from "../services/userService";

const VERIFIED_PAID_STATUSES = new Set([
  "CONFIRMED",
  "PAID",
  "PACKING",
  "SHIPPING",
  "DELIVERED",
  "COMPLETED",
]);

type VerificationState = "loading" | "success" | "failed" | "unverified";

export default function VnPayReturn() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const orderIdParam = searchParams.get("orderId")?.trim() ?? "";
  const txnRef =
    searchParams.get("vnp_TxnRef") ??
    searchParams.get("vnp_TransactionNo") ??
    "-";
  const rawAmount = Number(searchParams.get("vnp_Amount") ?? "0");
  const fallbackAmountVnd = Number.isFinite(rawAmount) ? rawAmount / 100 : 0;

  const [state, setState] = useState<VerificationState>("loading");
  const [verifiedAmount, setVerifiedAmount] = useState<number>(fallbackAmountVnd);
  const [verifiedOrderId, setVerifiedOrderId] = useState<string>(orderIdParam);
  const [statusMessage, setStatusMessage] = useState<string>(
    "Đang xác minh trạng thái thanh toán từ hệ thống...",
  );

  useEffect(() => {
    let active = true;

    const verifyPaymentWithServer = async () => {
      if (!orderIdParam || !getAuthToken()) {
        if (!active) return;
        setState("unverified");
        setStatusMessage(
          "Không thể xác minh trạng thái giao dịch từ máy chủ. Vui lòng đăng nhập và kiểm tra trong Lịch sử đơn hàng.",
        );
        return;
      }

      try {
        const response = await getOrderDetail(orderIdParam);
        const order = response.data;
        const normalizedStatus = String(order?.status ?? "")
          .trim()
          .toUpperCase();

        if (!active) return;

        if (order?.orderId ?? order?.id) {
          setVerifiedOrderId(String(order.orderId ?? order.id));
        }
        if (typeof order?.totalAmount === "number" && Number.isFinite(order.totalAmount)) {
          setVerifiedAmount(order.totalAmount);
        }

        if (VERIFIED_PAID_STATUSES.has(normalizedStatus)) {
          setState("success");
          setStatusMessage("Cảm ơn bạn, đơn hàng đã được xác nhận thanh toán thành công.");
        } else if (normalizedStatus === "CANCELLED" || normalizedStatus === "FAILED") {
          setState("failed");
          setStatusMessage(
            "Giao dịch thất bại hoặc đã bị hủy. Đơn hàng đã được hủy và hoàn lại tồn kho.",
          );
        } else {
          setState("unverified");
          setStatusMessage(
            "Đơn hàng đang chờ xác nhận thanh toán từ cổng VNPay. Vui lòng kiểm tra lại trong Lịch sử đơn hàng sau ít phút.",
          );
        }
      } catch {
        if (!active) return;
        setState("unverified");
        setStatusMessage(
          "Không thể kết nối máy chủ để xác minh đơn hàng. Vui lòng kiểm tra trong Lịch sử đơn hàng.",
        );
      }
    };

    verifyPaymentWithServer();

    return () => {
      active = false;
    };
  }, [orderIdParam]);

  return (
    <div className="min-h-screen flex items-center justify-center bg-background py-16 px-4">
      <div className="max-w-xl w-full bg-surface rounded-xl border border-outline-variant shadow-sm p-6 sm:p-8">
        <div className="text-center">
          {state === "loading" ? (
            <div className="space-y-4 py-6">
              <div className="h-20 w-20 mx-auto rounded-full border-4 border-primary border-t-transparent animate-spin" />
              <h2 className="text-xl font-semibold">Đang xác minh giao dịch...</h2>
              <p className="text-sm text-on-surface-variant">{statusMessage}</p>
            </div>
          ) : (
            <>
              <div
                className={`mx-auto mb-6 h-24 w-24 rounded-full flex items-center justify-center ${
                  state === "success"
                    ? "bg-emerald-100"
                    : state === "unverified"
                      ? "bg-amber-100"
                      : "bg-rose-100"
                }`}
              >
                <svg
                  className={`h-12 w-12 ${
                    state === "success"
                      ? "text-emerald-600"
                      : state === "unverified"
                        ? "text-amber-600"
                        : "text-rose-600"
                  }`}
                  fill="none"
                  viewBox="0 0 24 24"
                  stroke="currentColor"
                >
                  {state === "success" ? (
                    <path
                      strokeWidth={2}
                      strokeLinecap="round"
                      strokeLinejoin="round"
                      d="M5 13l4 4L19 7"
                    />
                  ) : state === "unverified" ? (
                    <path
                      strokeWidth={2}
                      strokeLinecap="round"
                      strokeLinejoin="round"
                      d="M12 9v4m0 4h.01M12 3a9 9 0 100 18 9 9 0 000-18z"
                    />
                  ) : (
                    <path
                      strokeWidth={2}
                      strokeLinecap="round"
                      strokeLinejoin="round"
                      d="M6 18L18 6M6 6l12 12"
                    />
                  )}
                </svg>
              </div>
              <h2 className="text-2xl font-semibold mb-2">
                {state === "success"
                  ? "Đặt hàng thành công!"
                  : state === "unverified"
                    ? "Chưa xác minh được thanh toán"
                    : "Giao dịch thất bại"}
              </h2>
              <div className="text-sm text-on-surface-variant mb-4 space-y-1">
                <p>{statusMessage}</p>
                {verifiedOrderId && (
                  <p>
                    Mã đơn hàng: <strong>#{verifiedOrderId}</strong>
                  </p>
                )}
                {state === "success" && (
                  <>
                    <p>
                      Mã giao dịch: <strong>{txnRef}</strong>
                    </p>
                    <p>
                      Số tiền:{" "}
                      <strong>
                        {new Intl.NumberFormat("vi-VN", {
                          style: "currency",
                          currency: "VND",
                        }).format(verifiedAmount)}
                      </strong>
                    </p>
                  </>
                )}
              </div>
              <div className="mt-6 flex flex-wrap justify-center gap-3">
                <button
                  onClick={() => navigate("/profile")}
                  className="px-6 py-3 rounded-lg border border-outline font-semibold text-on-surface hover:border-primary hover:text-primary transition-colors"
                >
                  Xem đơn hàng
                </button>
                <button
                  onClick={() => navigate("/products")}
                  className="px-6 py-3 rounded-lg bg-primary text-on-primary font-semibold hover:bg-primary-container transition-colors"
                >
                  Tiếp tục mua sắm
                </button>
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
