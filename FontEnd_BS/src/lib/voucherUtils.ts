export const DEFAULT_SHIPPING_FEE = 30000;

export interface VoucherRecord {
  voucherId?: string | number;
  id?: string | number;
  code: string;
  description?: string;
  discountType?: string;
  discountValue?: number;
  minOrderValue?: number;
  maxDiscountAmount?: number;
  usageLimit?: number;
  usedCount?: number;
  startDate?: string;
  endDate?: string;
  expiryDate?: string;
  expiredAt?: string;
  status?: string;
}

export function isVoucherNotStarted(voucher?: VoucherRecord | null): boolean {
  if (!voucher?.startDate) return false;
  const start = new Date(voucher.startDate);
  return !Number.isNaN(start.getTime()) && start.getTime() > Date.now();
}

export function isVoucherExpired(voucher?: VoucherRecord | null): boolean {
  if (!voucher) return false;
  const rawEnd = voucher.endDate ?? voucher.expiryDate ?? voucher.expiredAt;
  if (!rawEnd) return false;
  const parsed = new Date(rawEnd);
  return !Number.isNaN(parsed.getTime()) && parsed.getTime() < Date.now();
}

export function isVoucherExhausted(voucher?: VoucherRecord | null): boolean {
  if (!voucher) return false;
  if (voucher.usageLimit == null) return false;
  return Number(voucher.usedCount ?? 0) >= Number(voucher.usageLimit);
}

export function isVoucherInactive(voucher?: VoucherRecord | null): boolean {
  if (!voucher) return true;
  if (voucher.status && voucher.status.toUpperCase() !== "ACTIVE") {
    return true;
  }
  return (
    isVoucherNotStarted(voucher) ||
    isVoucherExpired(voucher) ||
    isVoucherExhausted(voucher)
  );
}

export function formatVoucherSummary(voucher: VoucherRecord): string {
  const type = (voucher.discountType ?? "").toUpperCase();
  const value = Number(voucher.discountValue ?? 0);

  let discountText = "";
  if (type === "PERCENT" || type === "PERCENTAGE") {
    discountText = `Giảm ${value}%`;
    if (voucher.maxDiscountAmount && Number(voucher.maxDiscountAmount) > 0) {
      discountText += ` (tối đa ${Number(voucher.maxDiscountAmount).toLocaleString("vi-VN")}đ)`;
    }
  } else if (type === "FIXED" || type === "AMOUNT") {
    discountText = `Giảm ${value.toLocaleString("vi-VN")}đ`;
  } else if (voucher.description) {
    discountText = voucher.description;
  }

  if (voucher.minOrderValue && Number(voucher.minOrderValue) > 0) {
    const minText = `đơn từ ${Number(voucher.minOrderValue).toLocaleString("vi-VN")}đ`;
    return discountText ? `${discountText}, ${minText}` : minText;
  }

  return discountText || voucher.description || "Ưu đãi đơn hàng";
}

export function calculateVoucherDiscount(
  voucher: VoucherRecord | null | undefined,
  subtotal: number,
): { valid: boolean; discountAmount: number; reason?: string } {
  if (!voucher) {
    return { valid: false, discountAmount: 0, reason: "Mã giảm giá không hợp lệ." };
  }

  if (voucher.status && voucher.status.toUpperCase() !== "ACTIVE") {
    return { valid: false, discountAmount: 0, reason: "Mã giảm giá hiện không khả dụng." };
  }

  if (isVoucherNotStarted(voucher)) {
    return { valid: false, discountAmount: 0, reason: "Mã giảm giá chưa đến thời gian áp dụng." };
  }

  if (isVoucherExpired(voucher)) {
    return { valid: false, discountAmount: 0, reason: "Mã giảm giá đã hết hạn sử dụng." };
  }

  if (isVoucherExhausted(voucher)) {
    return { valid: false, discountAmount: 0, reason: "Mã giảm giá đã hết lượt sử dụng." };
  }

  const minOrder = Number(voucher.minOrderValue ?? 0);
  if (minOrder > 0 && subtotal < minOrder) {
    return {
      valid: false,
      discountAmount: 0,
      reason: `Đơn hàng tối thiểu ${minOrder.toLocaleString("vi-VN")}đ để dùng mã ${voucher.code}.`,
    };
  }

  const type = (voucher.discountType ?? "").toUpperCase();
  const value = Number(voucher.discountValue ?? 0);
  let discount = 0;

  if (type === "PERCENT" || type === "PERCENTAGE") {
    discount = Math.round((subtotal * value) / 100);
  } else if (type === "FIXED" || type === "AMOUNT") {
    discount = Math.round(value);
  } else {
    return { valid: false, discountAmount: 0, reason: "Loại mã giảm giá không được hỗ trợ." };
  }

  const maxDiscount = Number(voucher.maxDiscountAmount ?? 0);
  if (maxDiscount > 0 && discount > maxDiscount) {
    discount = Math.round(maxDiscount);
  }

  if (discount > subtotal) {
    discount = Math.max(0, Math.round(subtotal));
  }

  return { valid: true, discountAmount: discount };
}
