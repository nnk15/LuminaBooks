import { useEffect, useRef, useState, type FormEvent } from "react";
import { Link } from "react-router-dom";
import {
  BookOpen,
  RotateCcw,
  Send,
  Sparkles,
  X,
} from "lucide-react";
import {
  getAiStatus,
  sendAiChatMessage,
  type AiBookRecommendation,
} from "../../services/aiService";
import { BOOK_PLACEHOLDER_IMAGE, resolveAssetUrl } from "../../lib/utils";

interface ChatMessage {
  id: string;
  role: "user" | "assistant";
  content: string;
  books?: AiBookRecommendation[];
  suggestedQuestions?: string[];
  aiPowered?: boolean;
  isError?: boolean;
}

const STARTER_PROMPTS = [
  "Gợi ý sách bán chạy nhất hiện nay",
  "Sách kỹ năng sống dưới 150.000đ",
  "Tiểu thuyết hay để đọc cuối tuần",
  "Sách kinh doanh cho người mới bắt đầu",
];

const WELCOME_MESSAGE: ChatMessage = {
  id: "welcome",
  role: "assistant",
  content:
    "Xin chào! Mình là Lumina AI — trợ lý tư vấn sách của LuminaBooks. Bạn đang muốn tìm thể loại sách nào, tác giả nào hay ngân sách khoảng bao nhiêu?",
  suggestedQuestions: STARTER_PROMPTS,
};

function formatVnd(amount: number | undefined | null): string {
  const safe = Number.isFinite(Number(amount)) ? Number(amount) : 0;
  return new Intl.NumberFormat("vi-VN", {
    style: "currency",
    currency: "VND",
  }).format(safe);
}

export default function BookAdvisorChat() {
  const [isOpen, setIsOpen] = useState(false);
  const [messages, setMessages] = useState<ChatMessage[]>([WELCOME_MESSAGE]);
  const [input, setInput] = useState("");
  const [loading, setLoading] = useState(false);
  const [interactionId, setInteractionId] = useState<string | null>(null);
  const [aiEnabled, setAiEnabled] = useState<boolean | null>(null);
  const [aiModel, setAiModel] = useState<string>("gemini-4-hydrogen");

  const messagesEndRef = useRef<HTMLDivElement | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);

  useEffect(() => {
    if (!isOpen) {
      return;
    }

    if (aiEnabled === null) {
      getAiStatus()
        .then((res) => {
          setAiEnabled(Boolean(res.data?.enabled));
          if (res.data?.model) {
            setAiModel(res.data.model);
          }
        })
        .catch(() => {
          setAiEnabled(false);
        });
    }

    const timer = window.setTimeout(() => {
      inputRef.current?.focus();
    }, 100);

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        setIsOpen(false);
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => {
      window.clearTimeout(timer);
      window.removeEventListener("keydown", handleKeyDown);
    };
  }, [isOpen, aiEnabled]);

  useEffect(() => {
    if (isOpen) {
      messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
    }
  }, [messages, loading, isOpen]);

  const handleSend = async (rawText: string) => {
    const trimmed = rawText.trim();
    if (!trimmed || loading) {
      return;
    }

    const userMsg: ChatMessage = {
      id: `user-${Date.now()}`,
      role: "user",
      content: trimmed,
    };

    setMessages((prev) => [...prev, userMsg]);
    setInput("");
    setLoading(true);

    try {
      const response = await sendAiChatMessage({
        message: trimmed,
        interactionId,
      });
      const data = response.data;
      if (data?.interactionId) {
        setInteractionId(data.interactionId);
      }
      if (typeof data?.aiPowered === "boolean") {
        setAiEnabled(data.aiPowered);
      }

      const assistantMsg: ChatMessage = {
        id: `assistant-${Date.now()}`,
        role: "assistant",
        content:
          data?.reply ||
          "Mình đã tìm được một số đầu sách có thể phù hợp với bạn.",
        books: Array.isArray(data?.recommendedBooks)
          ? data.recommendedBooks
          : [],
        suggestedQuestions: Array.isArray(data?.suggestedQuestions)
          ? data.suggestedQuestions
          : [],
        aiPowered: Boolean(data?.aiPowered),
      };
      setMessages((prev) => [...prev, assistantMsg]);
    } catch (error: any) {
      const serverMessage =
        error?.response?.data?.message ||
        "Không thể kết nối với trợ lý AI lúc này. Vui lòng thử lại sau.";
      setMessages((prev) => [
        ...prev,
        {
          id: `error-${Date.now()}`,
          role: "assistant",
          content: String(serverMessage),
          isError: true,
        },
      ]);
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void handleSend(input);
  };

  const handleReset = () => {
    setMessages([WELCOME_MESSAGE]);
    setInteractionId(null);
    setInput("");
  };

  return (
    <div className="fixed bottom-5 right-5 z-50 flex flex-col items-end">
      {isOpen && (
        <div
          role="dialog"
          aria-modal="false"
          aria-label="Trợ lý AI tư vấn sách LuminaBooks"
          className="mb-3 flex h-[min(600px,calc(100vh-7rem))] w-[min(400px,calc(100vw-2rem))] flex-col overflow-hidden rounded-3xl border border-outline-variant bg-surface shadow-2xl"
        >
          {/* Header */}
          <div className="flex items-center justify-between gap-2 bg-primary px-4 py-3.5 text-on-primary">
            <div className="flex items-center gap-2.5 min-w-0">
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-on-primary/15">
                <Sparkles className="h-5 w-5" />
              </div>
              <div className="min-w-0">
                <h2 className="truncate text-sm font-bold leading-tight text-on-primary">
                  Lumina AI — Tư vấn sách
                </h2>
                <p className="truncate text-[11px] text-on-primary/85">
                  {aiEnabled
                    ? `Gemini AI (${aiModel})`
                    : aiEnabled === false
                      ? "Tìm kiếm thông minh kho sách"
                      : "Đang kết nối..."}
                </p>
              </div>
            </div>
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={handleReset}
                title="Cuộc trò chuyện mới"
                aria-label="Bắt đầu cuộc trò chuyện mới"
                className="rounded-full p-2 transition hover:bg-on-primary/15"
              >
                <RotateCcw className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={() => setIsOpen(false)}
                title="Đóng"
                aria-label="Đóng khung chat AI"
                className="rounded-full p-2 transition hover:bg-on-primary/15"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
          </div>

          {/* Messages */}
          <div className="flex-1 space-y-4 overflow-y-auto bg-background/50 p-4">
            {messages.map((msg, index) => {
              const isLatestAssistant =
                msg.role === "assistant" && index === messages.length - 1;

              return (
                <div
                  key={msg.id}
                  className={`flex flex-col ${
                    msg.role === "user" ? "items-end" : "items-start"
                  }`}
                >
                  <div
                    className={`max-w-[88%] whitespace-pre-line rounded-2xl px-3.5 py-2.5 text-sm leading-relaxed shadow-xs ${
                      msg.role === "user"
                        ? "rounded-br-sm bg-primary text-on-primary"
                        : msg.isError
                          ? "rounded-bl-sm border border-error/30 bg-error-container/40 text-error"
                          : "rounded-bl-sm border border-outline-variant/40 bg-surface text-on-surface"
                    }`}
                  >
                    {msg.content}
                  </div>

                  {/* Recommended Books */}
                  {msg.books && msg.books.length > 0 && (
                    <div className="mt-2.5 w-full space-y-2">
                      {msg.books.map((book) => {
                        const hasDiscount = (book.discountPercent ?? 0) > 0;
                        const inStock = (book.stockQuantity ?? 0) > 0;
                        return (
                          <Link
                            key={book.bookId}
                            to={`/products/${book.bookId}`}
                            onClick={() => setIsOpen(false)}
                            className="flex gap-3 rounded-2xl border border-outline-variant/50 bg-surface p-2.5 transition hover:border-primary hover:shadow-sm"
                          >
                            <img
                              src={resolveAssetUrl(book.coverImage ?? undefined)}
                              alt={book.title}
                              className="h-16 w-12 shrink-0 rounded-lg bg-surface-container object-cover"
                              onError={(e) => {
                                e.currentTarget.onerror = null;
                                e.currentTarget.src = BOOK_PLACEHOLDER_IMAGE;
                              }}
                            />
                            <div className="min-w-0 flex-1">
                              <p className="line-clamp-2 text-xs font-semibold text-on-surface">
                                {book.title}
                              </p>
                              {book.authors && book.authors.length > 0 && (
                                <p className="mt-0.5 truncate text-[11px] text-on-surface-variant">
                                  {book.authors.join(", ")}
                                </p>
                              )}
                              <div className="mt-1 flex items-center gap-2">
                                <span className="text-xs font-bold text-primary">
                                  {formatVnd(book.finalPrice ?? book.price)}
                                </span>
                                {hasDiscount && (
                                  <span className="rounded bg-error/10 px-1.5 py-0.5 text-[10px] font-semibold text-error">
                                    -{book.discountPercent}%
                                  </span>
                                )}
                                <span
                                  className={`ml-auto text-[10px] font-medium ${
                                    inStock
                                      ? "text-emerald-700"
                                      : "text-on-surface-variant"
                                  }`}
                                >
                                  {inStock ? "Còn hàng" : "Hết hàng"}
                                </span>
                              </div>
                            </div>
                          </Link>
                        );
                      })}
                    </div>
                  )}

                  {/* Quick reply chips */}
                  {isLatestAssistant &&
                    !loading &&
                    msg.suggestedQuestions &&
                    msg.suggestedQuestions.length > 0 && (
                      <div className="mt-2.5 flex flex-wrap gap-1.5">
                        {msg.suggestedQuestions.map((question) => (
                          <button
                            key={question}
                            type="button"
                            onClick={() => void handleSend(question)}
                            className="rounded-full border border-primary/30 bg-surface px-3 py-1 text-xs font-medium text-primary transition hover:border-primary hover:bg-primary/5"
                          >
                            {question}
                          </button>
                        ))}
                      </div>
                    )}
                </div>
              );
            })}

            {loading && (
              <div className="flex items-start">
                <div className="flex items-center gap-2 rounded-2xl rounded-bl-sm border border-outline-variant/40 bg-surface px-3.5 py-2.5 text-xs text-on-surface-variant shadow-xs">
                  <BookOpen className="h-4 w-4 animate-pulse text-primary" />
                  <span>Lumina AI đang chọn sách cho bạn...</span>
                </div>
              </div>
            )}
            <div ref={messagesEndRef} />
          </div>

          {/* Input */}
          <form
            onSubmit={handleSubmit}
            className="flex items-center gap-2 border-t border-outline-variant/50 bg-surface p-3"
          >
            <input
              ref={inputRef}
              type="text"
              value={input}
              onChange={(event) => setInput(event.target.value)}
              maxLength={1000}
              disabled={loading}
              placeholder="Hỏi Lumina AI về sách bạn cần..."
              aria-label="Nhập câu hỏi tư vấn sách"
              className="flex-1 rounded-full border border-outline-variant bg-surface-container px-4 py-2 text-sm text-on-surface focus:border-primary focus:outline-none disabled:opacity-60"
            />
            <button
              type="submit"
              disabled={loading || !input.trim()}
              aria-label="Gửi tin nhắn"
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-primary text-on-primary transition hover:bg-primary-container disabled:cursor-not-allowed disabled:opacity-50"
            >
              <Send className="h-4 w-4" />
            </button>
          </form>
        </div>
      )}

      {/* Floating Toggle Button */}
      <button
        type="button"
        onClick={() => setIsOpen((prev) => !prev)}
        aria-label={isOpen ? "Đóng trợ lý AI" : "Mở trợ lý AI tư vấn sách"}
        className="flex items-center gap-2 rounded-full bg-primary px-4 py-3 text-sm font-semibold text-on-primary shadow-lg transition hover:scale-[1.02] hover:bg-primary-container active:scale-[0.98]"
      >
        {isOpen ? (
          <X className="h-5 w-5" />
        ) : (
          <>
            <Sparkles className="h-5 w-5" />
            <span className="hidden sm:inline">Lumina AI</span>
          </>
        )}
      </button>
    </div>
  );
}
