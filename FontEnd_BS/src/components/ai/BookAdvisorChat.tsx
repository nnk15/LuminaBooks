import {
  Fragment,
  useEffect,
  useMemo,
  useRef,
  useState,
  type FormEvent,
  type ReactNode,
} from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import {
  BookOpen,
  Check,
  Copy,
  Maximize2,
  Mic,
  MicOff,
  Minimize2,
  RotateCcw,
  Send,
  ShoppingCart,
  Sparkles,
  Star,
  Tag,
  X,
} from "lucide-react";
import { toast } from "react-toastify";
import {
  getAiStatus,
  sendAiChatMessage,
  type AiBookRecommendation,
  type AiVoucherRecommendation,
} from "../../services/aiService";
import { addToCart } from "../../services/cartService";
import { useAuth } from "../../contexts/AuthContext";
import { useCart } from "../../contexts/CartContext";
import { BOOK_PLACEHOLDER_IMAGE, resolveAssetUrl } from "../../lib/utils";

interface ChatMessage {
  id: string;
  role: "user" | "assistant";
  content: string;
  books?: AiBookRecommendation[];
  vouchers?: AiVoucherRecommendation[];
  suggestedQuestions?: string[];
  aiPowered?: boolean;
  isError?: boolean;
  animate?: boolean;
}

const STORAGE_MESSAGES_KEY = "lumina_ai_chat_messages_v2";
const STORAGE_INTERACTION_KEY = "lumina_ai_chat_interaction_v2";

const DEFAULT_STARTER_PROMPTS = [
  "Gợi ý sách bán chạy nhất hiện nay",
  "Sách kỹ năng dưới 150.000đ",
  "Hiện có mã giảm giá nào không?",
  "Phí ship và thanh toán thế nào?",
];

const PRODUCT_PAGE_PROMPTS = [
  "Đánh giá & tóm tắt cuốn sách này",
  "Gợi ý sách tương tự cuốn này",
  "Có mã giảm giá áp dụng không?",
];

function createWelcomeMessage(hasProductContext: boolean): ChatMessage {
  return {
    id: "welcome",
    role: "assistant",
    content: hasProductContext
      ? "Xin chào! Mình là **Lumina AI**. Bạn muốn mình tóm tắt đánh giá cuốn sách bạn đang xem, tìm sách tương tự hay kiểm tra mã giảm giá?"
      : "Xin chào! Mình là **Lumina AI** — trợ lý tư vấn sách của LuminaBooks. Bạn đang tìm thể loại sách nào, ngân sách khoảng bao nhiêu, hay muốn xem mã giảm giá?",
    suggestedQuestions: hasProductContext
      ? PRODUCT_PAGE_PROMPTS
      : DEFAULT_STARTER_PROMPTS,
  };
}

function formatVnd(amount: number | undefined | null): string {
  const safe = Number.isFinite(Number(amount)) ? Number(amount) : 0;
  return new Intl.NumberFormat("vi-VN", {
    style: "currency",
    currency: "VND",
  }).format(safe);
}

function formatVoucherDiscount(voucher: AiVoucherRecommendation): string {
  const value = Number(voucher.discountValue ?? 0);
  const type = String(voucher.discountType ?? "").toUpperCase();
  if (type === "PERCENT" || type === "PERCENTAGE") {
    return `Giảm ${value}%`;
  }
  return `Giảm ${formatVnd(value)}`;
}

function renderInlineFormatting(text: string): ReactNode[] {
  const tokens = text.split(/(\*\*[^*]+\*\*|`[^`]+`|\*[^*]+\*)/g);
  return tokens.map((token, idx) => {
    if (token.startsWith("**") && token.endsWith("**") && token.length > 4) {
      return (
        <strong key={idx} className="font-semibold">
          {token.slice(2, -2)}
        </strong>
      );
    }
    if (token.startsWith("`") && token.endsWith("`") && token.length > 2) {
      return (
        <code
          key={idx}
          className="rounded bg-surface-container px-1 py-0.5 text-[12px] font-mono"
        >
          {token.slice(1, -1)}
        </code>
      );
    }
    if (token.startsWith("*") && token.endsWith("*") && token.length > 2) {
      return <em key={idx}>{token.slice(1, -1)}</em>;
    }
    return <Fragment key={idx}>{token}</Fragment>;
  });
}

function FormattedChatText({ text }: { text: string }) {
  const lines = text.split("\n");
  return (
    <div className="space-y-1">
      {lines.map((line, index) => {
        const trimmed = line.trim();
        if (!trimmed) {
          return <div key={index} className="h-1" />;
        }
        if (/^[-•*]\s+/.test(trimmed)) {
          return (
            <div key={index} className="flex items-start gap-1.5 pl-1">
              <span className="mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full bg-current opacity-65" />
              <span className="flex-1">
                {renderInlineFormatting(trimmed.replace(/^[-•*]\s+/, ""))}
              </span>
            </div>
          );
        }
        return <p key={index}>{renderInlineFormatting(trimmed)}</p>;
      })}
    </div>
  );
}

function TypewriterChatText({
  text,
  animate,
  onDone,
}: {
  text: string;
  animate?: boolean;
  onDone?: () => void;
}) {
  const [visibleLength, setVisibleLength] = useState(
    animate ? Math.min(8, text.length) : text.length,
  );

  useEffect(() => {
    if (!animate || visibleLength >= text.length) {
      if (animate && visibleLength >= text.length) {
        onDone?.();
      }
      return;
    }

    const step = text.length > 260 ? 6 : 4;
    const timer = window.setTimeout(() => {
      setVisibleLength((prev) => Math.min(text.length, prev + step));
    }, 16);

    return () => window.clearTimeout(timer);
  }, [animate, visibleLength, text.length, onDone]);

  const displayText = animate ? text.slice(0, visibleLength) : text;
  return <FormattedChatText text={displayText} />;
}

type BrowserSpeechRecognition = {
  lang: string;
  interimResults: boolean;
  maxAlternatives: number;
  start: () => void;
  stop: () => void;
  onresult: ((event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
  onerror: (() => void) | null;
  onend: (() => void) | null;
};

function getSpeechRecognitionCtor(): (new () => BrowserSpeechRecognition) | null {
  if (typeof window === "undefined") {
    return null;
  }
  const win = window as unknown as {
    SpeechRecognition?: new () => BrowserSpeechRecognition;
    webkitSpeechRecognition?: new () => BrowserSpeechRecognition;
  };
  return win.SpeechRecognition ?? win.webkitSpeechRecognition ?? null;
}

export default function BookAdvisorChat() {
  const location = useLocation();
  const navigate = useNavigate();
  const { isAuthenticated } = useAuth();
  const { refreshCartCount } = useCart();

  const currentBookId = useMemo(() => {
    const match = location.pathname.match(/^\/products\/(\d+)$/);
    return match ? Number(match[1]) : null;
  }, [location.pathname]);

  const [isOpen, setIsOpen] = useState(false);
  const [isExpanded, setIsExpanded] = useState(false);
  const [messages, setMessages] = useState<ChatMessage[]>(() => {
    try {
      const saved = sessionStorage.getItem(STORAGE_MESSAGES_KEY);
      if (saved) {
        const parsed = JSON.parse(saved);
        if (Array.isArray(parsed) && parsed.length > 0) {
          return (parsed as ChatMessage[]).map((m) => ({ ...m, animate: false }));
        }
      }
    } catch {
      // Ignore storage errors
    }
    return [createWelcomeMessage(false)];
  });
  const [input, setInput] = useState("");
  const [loading, setLoading] = useState(false);
  const [interactionId, setInteractionId] = useState<string | null>(() => {
    try {
      return sessionStorage.getItem(STORAGE_INTERACTION_KEY);
    } catch {
      return null;
    }
  });
  const [aiEnabled, setAiEnabled] = useState<boolean | null>(null);
  const [aiModel, setAiModel] = useState<string>("gemini-4-hydrogen");
  const [contextBookTitle, setContextBookTitle] = useState<string | null>(null);
  const [addingBookIds, setAddingBookIds] = useState<Record<number, boolean>>({});
  const [addedBookIds, setAddedBookIds] = useState<Record<number, boolean>>({});
  const [copiedCode, setCopiedCode] = useState<string | null>(null);
  const [isListening, setIsListening] = useState(false);

  const messagesEndRef = useRef<HTMLDivElement | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);
  const recognitionRef = useRef<BrowserSpeechRecognition | null>(null);
  const speechSupported = useMemo(() => getSpeechRecognitionCtor() !== null, []);

  useEffect(() => {
    setContextBookTitle(null);
    setMessages((prev) => {
      if (prev.length === 1 && prev[0].id === "welcome") {
        return [createWelcomeMessage(currentBookId !== null)];
      }
      return prev;
    });
  }, [currentBookId]);

  useEffect(() => {
    try {
      sessionStorage.setItem(
        STORAGE_MESSAGES_KEY,
        JSON.stringify(messages.slice(-30)),
      );
    } catch {
      // Ignore storage quota errors
    }
  }, [messages]);

  useEffect(() => {
    try {
      if (interactionId) {
        sessionStorage.setItem(STORAGE_INTERACTION_KEY, interactionId);
      } else {
        sessionStorage.removeItem(STORAGE_INTERACTION_KEY);
      }
    } catch {
      // Ignore storage errors
    }
  }, [interactionId]);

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

  useEffect(() => {
    return () => {
      recognitionRef.current?.stop();
    };
  }, []);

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
        currentBookId,
        currentPath: location.pathname,
      });
      const data = response.data;
      if (data?.interactionId) {
        setInteractionId(data.interactionId);
      }
      if (typeof data?.aiPowered === "boolean") {
        setAiEnabled(data.aiPowered);
      }
      if (data?.contextBookTitle) {
        setContextBookTitle(data.contextBookTitle);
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
        vouchers: Array.isArray(data?.recommendedVouchers)
          ? data.recommendedVouchers
          : [],
        suggestedQuestions: Array.isArray(data?.suggestedQuestions)
          ? data.suggestedQuestions
          : [],
        aiPowered: Boolean(data?.aiPowered),
        animate: true,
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

  const handleQuickAddToCart = async (book: AiBookRecommendation) => {
    if (!isAuthenticated) {
      toast.info("Vui lòng đăng nhập để thêm sách vào giỏ hàng.");
      setIsOpen(false);
      navigate("/login");
      return;
    }
    if ((book.stockQuantity ?? 0) <= 0) {
      toast.warning("Cuốn sách này hiện tạm hết hàng.");
      return;
    }

    setAddingBookIds((prev) => ({ ...prev, [book.bookId]: true }));
    try {
      await addToCart(String(book.bookId), 1);
      await refreshCartCount();
      setAddedBookIds((prev) => ({ ...prev, [book.bookId]: true }));
      toast.success(`Đã thêm "${book.title}" vào giỏ hàng!`);
      window.setTimeout(() => {
        setAddedBookIds((prev) => ({ ...prev, [book.bookId]: false }));
      }, 2500);
    } catch (error: any) {
      toast.error(
        error?.response?.data?.message || "Không thể thêm sách vào giỏ hàng.",
      );
    } finally {
      setAddingBookIds((prev) => ({ ...prev, [book.bookId]: false }));
    }
  };

  const handleCopyVoucher = async (code: string) => {
    try {
      await navigator.clipboard.writeText(code);
      setCopiedCode(code);
      toast.success(`Đã sao chép mã ${code}`);
      window.setTimeout(() => {
        setCopiedCode((current) => (current === code ? null : current));
      }, 2000);
    } catch {
      toast.info(`Mã giảm giá: ${code}`);
    }
  };

  const toggleVoiceInput = () => {
    if (isListening) {
      recognitionRef.current?.stop();
      setIsListening(false);
      return;
    }

    const Ctor = getSpeechRecognitionCtor();
    if (!Ctor) {
      toast.info("Trình duyệt hiện chưa hỗ trợ nhập liệu bằng giọng nói.");
      return;
    }

    const recognition = new Ctor();
    recognition.lang = "vi-VN";
    recognition.interimResults = false;
    recognition.maxAlternatives = 1;
    recognition.onresult = (event) => {
      const transcript = event.results?.[0]?.[0]?.transcript?.trim();
      if (transcript) {
        setInput((prev) => (prev ? `${prev} ${transcript}` : transcript));
      }
    };
    recognition.onerror = () => {
      setIsListening(false);
    };
    recognition.onend = () => {
      setIsListening(false);
    };

    recognitionRef.current = recognition;
    setIsListening(true);
    recognition.start();
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void handleSend(input);
  };

  const handleReset = () => {
    setMessages([createWelcomeMessage(currentBookId !== null)]);
    setInteractionId(null);
    setInput("");
  };

  const panelSizeClass = isExpanded
    ? "h-[min(700px,calc(100vh-6rem))] w-[min(520px,calc(100vw-2rem))]"
    : "h-[min(600px,calc(100vh-7rem))] w-[min(410px,calc(100vw-2rem))]";

  return (
    <div className="fixed bottom-5 right-5 z-50 flex flex-col items-end">
      {isOpen && (
        <div
          role="dialog"
          aria-modal="false"
          aria-label="Trợ lý AI tư vấn sách LuminaBooks"
          className={`mb-3 flex ${panelSizeClass} flex-col overflow-hidden rounded-3xl border border-outline-variant bg-surface shadow-2xl transition-all duration-200`}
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
                      ? "Trợ lý kho sách thông minh"
                      : "Đang kết nối..."}
                </p>
              </div>
            </div>
            <div className="flex items-center gap-0.5">
              <button
                type="button"
                onClick={() => setIsExpanded((prev) => !prev)}
                title={isExpanded ? "Thu gọn" : "Mở rộng"}
                aria-label={isExpanded ? "Thu gọn khung chat" : "Mở rộng khung chat"}
                className="hidden sm:inline-flex rounded-full p-2 transition hover:bg-on-primary/15"
              >
                {isExpanded ? (
                  <Minimize2 className="h-4 w-4" />
                ) : (
                  <Maximize2 className="h-4 w-4" />
                )}
              </button>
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

          {/* Active Page Context Bar */}
          {currentBookId !== null && (
            <div className="flex items-center justify-between gap-2 border-b border-outline-variant/40 bg-primary/5 px-4 py-1.5 text-[11px] text-primary">
              <span className="flex items-center gap-1.5 truncate font-medium">
                <BookOpen className="h-3.5 w-3.5 shrink-0" />
                {contextBookTitle
                  ? `Đang xem: ${contextBookTitle}`
                  : `Đang xem sách #${currentBookId}`}
              </span>
              <button
                type="button"
                onClick={() => void handleSend("Đánh giá & tóm tắt cuốn sách này")}
                disabled={loading}
                className="shrink-0 font-semibold underline-offset-2 hover:underline disabled:opacity-50"
              >
                Hỏi về sách này
              </button>
            </div>
          )}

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
                    className={`max-w-[90%] rounded-2xl px-3.5 py-2.5 text-sm leading-relaxed shadow-xs ${
                      msg.role === "user"
                        ? "rounded-br-sm bg-primary text-on-primary"
                        : msg.isError
                          ? "rounded-bl-sm border border-error/30 bg-error-container/40 text-error"
                          : "rounded-bl-sm border border-outline-variant/40 bg-surface text-on-surface"
                    }`}
                  >
                    {msg.role === "user" ? (
                      <p className="whitespace-pre-line">{msg.content}</p>
                    ) : (
                      <TypewriterChatText
                        text={msg.content}
                        animate={Boolean(msg.animate) && isLatestAssistant}
                        onDone={() => {
                          setMessages((prev) =>
                            prev.map((item) =>
                              item.id === msg.id
                                ? { ...item, animate: false }
                                : item,
                            ),
                          );
                        }}
                      />
                    )}
                  </div>

                  {/* Recommended Vouchers */}
                  {msg.vouchers && msg.vouchers.length > 0 && (
                    <div className="mt-2.5 w-full space-y-2">
                      {msg.vouchers.map((voucher) => {
                        const isCopied = copiedCode === voucher.code;
                        return (
                          <div
                            key={voucher.code}
                            className="flex items-center justify-between gap-3 rounded-2xl border border-dashed border-primary/50 bg-primary/5 px-3 py-2.5"
                          >
                            <div className="min-w-0 flex-1">
                              <div className="flex items-center gap-1.5">
                                <Tag className="h-3.5 w-3.5 shrink-0 text-primary" />
                                <span className="font-mono text-xs font-bold text-primary">
                                  {voucher.code}
                                </span>
                                <span className="rounded bg-primary/15 px-1.5 py-0.5 text-[10px] font-semibold text-primary">
                                  {formatVoucherDiscount(voucher)}
                                </span>
                              </div>
                              <p className="mt-0.5 truncate text-[11px] text-on-surface-variant">
                                {voucher.description ||
                                  (voucher.minOrderValue
                                    ? `Đơn tối thiểu ${formatVnd(voucher.minOrderValue)}`
                                    : "Áp dụng tại giỏ hàng")}
                              </p>
                            </div>
                            <button
                              type="button"
                              onClick={() => void handleCopyVoucher(voucher.code)}
                              className="flex shrink-0 items-center gap-1 rounded-full bg-primary px-2.5 py-1.5 text-[11px] font-semibold text-on-primary transition hover:bg-primary-container"
                            >
                              {isCopied ? (
                                <>
                                  <Check className="h-3 w-3" />
                                  <span>Đã chép</span>
                                </>
                              ) : (
                                <>
                                  <Copy className="h-3 w-3" />
                                  <span>Sao chép</span>
                                </>
                              )}
                            </button>
                          </div>
                        );
                      })}
                    </div>
                  )}

                  {/* Recommended Books */}
                  {msg.books && msg.books.length > 0 && (
                    <div className="mt-2.5 w-full space-y-2">
                      {msg.books.map((book) => {
                        const hasDiscount = (book.discountPercent ?? 0) > 0;
                        const inStock = (book.stockQuantity ?? 0) > 0;
                        const isAdding = Boolean(addingBookIds[book.bookId]);
                        const isAdded = Boolean(addedBookIds[book.bookId]);
                        const hasRating = (book.reviewCount ?? 0) > 0;

                        return (
                          <div
                            key={book.bookId}
                            className="flex gap-3 rounded-2xl border border-outline-variant/50 bg-surface p-2.5 transition hover:border-primary/60 hover:shadow-sm"
                          >
                            <Link
                              to={`/products/${book.bookId}`}
                              onClick={() => setIsOpen(false)}
                              className="shrink-0"
                            >
                              <img
                                src={resolveAssetUrl(book.coverImage ?? undefined)}
                                alt={book.title}
                                className="h-20 w-14 rounded-lg bg-surface-container object-cover"
                                onError={(e) => {
                                  e.currentTarget.onerror = null;
                                  e.currentTarget.src = BOOK_PLACEHOLDER_IMAGE;
                                }}
                              />
                            </Link>
                            <div className="min-w-0 flex-1 flex flex-col justify-between">
                              <div>
                                <Link
                                  to={`/products/${book.bookId}`}
                                  onClick={() => setIsOpen(false)}
                                  className="line-clamp-2 text-xs font-semibold text-on-surface hover:text-primary"
                                >
                                  {book.title}
                                </Link>
                                <div className="mt-0.5 flex items-center gap-2 text-[11px] text-on-surface-variant">
                                  {book.authors && book.authors.length > 0 && (
                                    <span className="truncate">
                                      {book.authors.join(", ")}
                                    </span>
                                  )}
                                  {hasRating && (
                                    <span className="inline-flex shrink-0 items-center gap-0.5 font-medium text-amber-600">
                                      <Star className="h-3 w-3 fill-amber-500 text-amber-500" />
                                      {Number(book.averageRating ?? 0).toFixed(1)}
                                      <span className="text-on-surface-variant">
                                        ({book.reviewCount})
                                      </span>
                                    </span>
                                  )}
                                </div>
                              </div>
                              <div className="mt-1.5 flex items-center justify-between gap-2">
                                <div className="flex flex-wrap items-center gap-1.5">
                                  <span className="text-xs font-bold text-primary">
                                    {formatVnd(book.finalPrice ?? book.price)}
                                  </span>
                                  {hasDiscount && (
                                    <>
                                      <span className="text-[10px] text-on-surface-variant line-through">
                                        {formatVnd(book.price)}
                                      </span>
                                      <span className="rounded bg-error/10 px-1 py-0.5 text-[10px] font-semibold text-error">
                                        -{book.discountPercent}%
                                      </span>
                                    </>
                                  )}
                                </div>
                                <button
                                  type="button"
                                  disabled={!inStock || isAdding}
                                  onClick={() => void handleQuickAddToCart(book)}
                                  className={`inline-flex shrink-0 items-center gap-1 rounded-full px-2.5 py-1 text-[11px] font-semibold transition ${
                                    isAdded
                                      ? "bg-emerald-600 text-white"
                                      : inStock
                                        ? "bg-primary text-on-primary hover:bg-primary-container"
                                        : "bg-surface-container text-on-surface-variant cursor-not-allowed"
                                  }`}
                                >
                                  {isAdded ? (
                                    <>
                                      <Check className="h-3 w-3" />
                                      <span>Đã thêm</span>
                                    </>
                                  ) : (
                                    <>
                                      <ShoppingCart className="h-3 w-3" />
                                      <span>
                                        {isAdding
                                          ? "..."
                                          : inStock
                                            ? "Thêm giỏ"
                                            : "Hết hàng"}
                                      </span>
                                    </>
                                  )}
                                </button>
                              </div>
                            </div>
                          </div>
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
                  <Sparkles className="h-3.5 w-3.5 animate-pulse text-primary" />
                  <span>Lumina AI đang suy nghĩ</span>
                  <span className="inline-flex gap-0.5">
                    <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-primary [animation-delay:-0.2s]" />
                    <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-primary [animation-delay:-0.1s]" />
                    <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-primary" />
                  </span>
                </div>
              </div>
            )}
            <div ref={messagesEndRef} />
          </div>

          {/* Input */}
          <form
            onSubmit={handleSubmit}
            className="flex items-center gap-1.5 border-t border-outline-variant/50 bg-surface p-3"
          >
            {speechSupported && (
              <button
                type="button"
                onClick={toggleVoiceInput}
                disabled={loading}
                title={isListening ? "Dừng ghi âm" : "Nói bằng tiếng Việt"}
                aria-label={isListening ? "Dừng nhập giọng nói" : "Nhập bằng giọng nói"}
                className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full border transition ${
                  isListening
                    ? "animate-pulse border-error bg-error/10 text-error"
                    : "border-outline-variant bg-surface-container text-on-surface-variant hover:border-primary hover:text-primary"
                }`}
              >
                {isListening ? (
                  <MicOff className="h-4 w-4" />
                ) : (
                  <Mic className="h-4 w-4" />
                )}
              </button>
            )}
            <input
              ref={inputRef}
              type="text"
              value={input}
              onChange={(event) => setInput(event.target.value)}
              maxLength={1000}
              disabled={loading}
              placeholder={
                isListening
                  ? "Đang nghe giọng nói của bạn..."
                  : "Hỏi sách theo thể loại, giá, mã giảm giá..."
              }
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
        className="flex items-center gap-2 rounded-lg border border-[#203420] bg-[#263D26] px-4 py-2.5 text-sm font-semibold text-[#FFF8E7] shadow-[0_4px_12px_rgba(0,0,0,0.28)] transition hover:scale-[1.02] hover:bg-[#344F32] active:scale-[0.98]"
      >
        {isOpen ? (
          <X className="h-5 w-5" />
        ) : (
          <>
            <Sparkles className="h-4 w-4" />
            <span>Lumina AI</span>
          </>
        )}
      </button>
    </div>
  );
}
