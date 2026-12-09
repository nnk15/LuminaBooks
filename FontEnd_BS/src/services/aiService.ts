import apiClient from "./apiClient";

export interface AiBookRecommendation {
  bookId: number;
  title: string;
  authors: string[];
  categories: string[];
  price: number;
  discountPercent: number;
  finalPrice: number;
  coverImage?: string | null;
  stockQuantity?: number | null;
  sold?: number | null;
  averageRating?: number | null;
  reviewCount?: number | null;
}

export interface AiVoucherRecommendation {
  code: string;
  description?: string | null;
  discountType?: string | null;
  discountValue?: number | null;
  minOrderValue?: number | null;
  maxDiscountAmount?: number | null;
}

export interface AiChatRequestPayload {
  message: string;
  interactionId?: string | null;
  currentBookId?: number | null;
  currentPath?: string | null;
}

export interface AiChatResponsePayload {
  reply: string;
  interactionId?: string | null;
  recommendedBooks: AiBookRecommendation[];
  recommendedVouchers?: AiVoucherRecommendation[];
  suggestedQuestions: string[];
  contextBookTitle?: string | null;
  aiPowered: boolean;
}

export interface AiStatusPayload {
  enabled: boolean;
  model: string;
}

export function getAiStatus() {
  return apiClient.get<AiStatusPayload>("/ai/status");
}

export function sendAiChatMessage(payload: AiChatRequestPayload) {
  return apiClient.post<AiChatResponsePayload>("/ai/chat", payload, {
    timeout: 25000,
  });
}
