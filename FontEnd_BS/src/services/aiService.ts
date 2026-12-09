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
}

export interface AiChatRequestPayload {
  message: string;
  interactionId?: string | null;
}

export interface AiChatResponsePayload {
  reply: string;
  interactionId?: string | null;
  recommendedBooks: AiBookRecommendation[];
  suggestedQuestions: string[];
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
